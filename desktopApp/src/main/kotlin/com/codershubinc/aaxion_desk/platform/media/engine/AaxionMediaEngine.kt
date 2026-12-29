package com.codershubinc.aaxion_desk.platform.media.engine

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.AspectRatio
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.AudioTrack
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.MediaTechnicalDetails
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.SubtitleTrack
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.VlcOptionsHelper
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.buildMediaTechnicalDetails
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.CallbackVideoSurface
import uk.co.caprica.vlcj.player.embedded.videosurface.VideoSurfaceAdapters
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class MediaPlaybackOwner {
    NONE,
    MUSIC,
    VIDEO
}

data class AudioTelemetrySnapshot(
    val codecLabel: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channels: Int = 0,
    val audioTracks: List<AudioTrack> = emptyList(),
    val selectedAudioTrackId: Int = -1,
    val subtitleTracks: List<SubtitleTrack> = emptyList(),
    val selectedSubtitleTrackId: Int = -1
)

/**
 * Single shared LibVLC (`vlcj`) media engine used by specialized domain controllers
 * ([MusicPlayerController][com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController],
 * [VideoPlayerController][com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController], etc.).
 *
 * Owns native LibVLC initialization, surface frame delivery, stream start/stop, seeking,
 * volume/mute, playback rate, and track/telemetry inspection while routing playback lifecycle
 * events to whichever controller currently owns the active session.
 */
class AaxionMediaEngine {

    interface SessionListener {
        fun onPlaying(owner: MediaPlaybackOwner) {}
        fun onPaused(owner: MediaPlaybackOwner) {}
        fun onBuffering(owner: MediaPlaybackOwner, isBuffering: Boolean) {}
        fun onFinished(owner: MediaPlaybackOwner) {}
        fun onError(owner: MediaPlaybackOwner, message: String) {}
        fun onVideoDimensionsChanged(width: Int, height: Int) {}
        fun onSessionYielded(previousOwner: MediaPlaybackOwner, newOwner: MediaPlaybackOwner) {}
    }

    private val _activeOwner = MutableStateFlow(MediaPlaybackOwner.NONE)
    val activeOwner: StateFlow<MediaPlaybackOwner> = _activeOwner.asStateFlow()

    private val _videoFrame = MutableStateFlow<ImageBitmap?>(null)
    val videoFrame: StateFlow<ImageBitmap?> = _videoFrame.asStateFlow()

    private val _volumePercent = MutableStateFlow(100)
    val volumePercent: StateFlow<Int> = _volumePercent.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val listeners = ConcurrentHashMap<MediaPlaybackOwner, SessionListener>()

    private val initLock = Any()
    private var factory: MediaPlayerFactory? = null
    private var mediaPlayer: EmbeddedMediaPlayer? = null
    private var preMuteVolume: Int = 100
    private var videoWidth = 1280
    private var videoHeight = 720
    private var pendingFrameBytes: ByteArray? = null

    /** Initializes LibVLC proactively on a background thread so first track start has zero plugin-scan delay. */
    fun prewarm() {
        ensureInitialized()
    }

    fun registerListener(owner: MediaPlaybackOwner, listener: SessionListener) {
        listeners[owner] = listener
    }

    fun unregisterListener(owner: MediaPlaybackOwner) {
        listeners.remove(owner)
    }

    /**
     * Transfers playback ownership to [newOwner], notifying the previous owner if a different
     * controller was active so video/music views never collide on the same audio output.
     */
    fun acquireSession(newOwner: MediaPlaybackOwner) {
        val prev = _activeOwner.value
        if (prev != MediaPlaybackOwner.NONE && prev != newOwner) {
            runCatching { mediaPlayer?.controls()?.stop() }
            if (newOwner != MediaPlaybackOwner.VIDEO) {
                _videoFrame.value = null
                pendingFrameBytes = null
            }
            _activeOwner.value = newOwner
            listeners[prev]?.onSessionYielded(previousOwner = prev, newOwner = newOwner)
        } else {
            _activeOwner.value = newOwner
            if (newOwner != MediaPlaybackOwner.VIDEO) {
                _videoFrame.value = null
                pendingFrameBytes = null
            }
        }
    }

    fun releaseSession(owner: MediaPlaybackOwner) {
        if (_activeOwner.value == owner) {
            runCatching { mediaPlayer?.controls()?.stop() }
            if (owner == MediaPlaybackOwner.VIDEO) {
                _videoFrame.value = null
                pendingFrameBytes = null
            }
            _activeOwner.value = MediaPlaybackOwner.NONE
        }
    }

    fun clearVideoFrame() {
        _videoFrame.value = null
        pendingFrameBytes = null
    }

    /**
     * Stops any previous stream cleanly and starts [streamUrl] on LibVLC.
     * Retries once after a brief settle pause if LibVLC was still leaving the `Ended` state.
     */
    suspend fun playStream(
        owner: MediaPlaybackOwner,
        streamUrl: String,
        startPositionMs: Long = 0L,
        audioDelayUs: Long = 0L,
        subtitleDelayUs: Long = 0L
    ): Boolean {
        if (_activeOwner.value != owner) return false
        ensureInitialized() ?: return false
        val mp = mediaPlayer ?: return false

        val isHttp = streamUrl.startsWith("http://") || streamUrl.startsWith("https://")
        val isLoopback = streamUrl.startsWith("http://127.0.0.1:") || streamUrl.startsWith("http://localhost:")
        val baseOptions = when {
            owner == MediaPlaybackOwner.MUSIC && isLoopback -> listOf(":network-caching=150")
            owner == MediaPlaybackOwner.MUSIC && isHttp -> listOf(":network-caching=400", ":http-reconnect")
            owner == MediaPlaybackOwner.MUSIC -> listOf(":network-caching=400")
            isHttp -> listOf(":http-reconnect")
            else -> emptyList()
        }
        val startOptions = if (startPositionMs > 0L) {
            listOf(String.format(Locale.US, ":start-time=%.3f", startPositionMs / 1000.0))
        } else {
            emptyList()
        }
        val mediaOptions = (baseOptions + startOptions).toTypedArray()

        runCatching { mp.controls().stop() }
        var started = runCatching { mp.media().play(streamUrl, *mediaOptions) }.getOrDefault(false)
        if (!started) {
            delay(120L)
            if (_activeOwner.value != owner) return false
            runCatching { mp.controls().stop() }
            started = runCatching { mp.media().play(streamUrl, *mediaOptions) }.getOrDefault(false)
        }

        if (!started) return false

        if (startPositionMs > 0L && !isLoopback && owner != MediaPlaybackOwner.MUSIC) {
            delay(650L)
            if (_activeOwner.value == owner) {
                runCatching { mp.controls().setTime(startPositionMs) }
            }
        }

        val speed = _playbackSpeed.value
        if (speed != 1.0f) {
            runCatching { mp.controls().setRate(speed) }
        }
        if (owner == MediaPlaybackOwner.VIDEO) {
            runCatching {
                if (audioDelayUs != 0L) mp.audio().setDelay(audioDelayUs)
                if (subtitleDelayUs != 0L) mp.subpictures().setDelay(subtitleDelayUs)
            }
        }
        return true
    }

    fun isCurrentlyPlaying(): Boolean = runCatching { mediaPlayer?.status()?.isPlaying == true }.getOrDefault(false)

    fun togglePlayPause(restartStreamUrl: String? = null, isEnded: Boolean = false) {
        val mp = mediaPlayer ?: return
        if (mp.status().isPlaying) {
            mp.controls().pause()
        } else if (isEnded && !restartStreamUrl.isNullOrBlank()) {
            mp.controls().stop()
            mp.media().play(restartStreamUrl)
        } else {
            mp.controls().play()
        }
    }

    fun play() {
        val mp = mediaPlayer ?: return
        if (!mp.status().isPlaying) {
            mp.controls().play()
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        if (mp.status().isPlaying) {
            mp.controls().pause()
        }
    }

    fun seekTo(positionMs: Long): Long {
        val clamped = positionMs.coerceAtLeast(0L)
        runCatching { mediaPlayer?.controls()?.setTime(clamped) }
        return clamped
    }

    fun currentTimeMs(fallbackMs: Long = 0L): Long =
        runCatching { mediaPlayer?.status()?.time() }.getOrNull()?.takeIf { it >= 0L } ?: fallbackMs

    fun pollPositionAndDuration(durationFloorMs: Long = 0L): Pair<Long, Long> {
        val mp = mediaPlayer ?: return 0L to durationFloorMs
        val pos = runCatching { mp.status().time() }.getOrDefault(0L).coerceAtLeast(0L)
        val dur = runCatching { mp.status().length() }.getOrDefault(0L).coerceAtLeast(durationFloorMs)
        return pos to dur
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        runCatching { mediaPlayer?.controls()?.setRate(clamped) }
        _playbackSpeed.value = clamped
    }

    fun setVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 150)
        if (clamped > 0) {
            preMuteVolume = clamped
        }
        runCatching {
            mediaPlayer?.audio()?.setMute(clamped == 0)
            mediaPlayer?.audio()?.setVolume(clamped)
        }
        _volumePercent.value = clamped
        _isMuted.value = clamped == 0
    }

    fun toggleMute() {
        if (_isMuted.value || _volumePercent.value == 0) {
            setVolume(preMuteVolume.coerceIn(10, 150))
        } else {
            preMuteVolume = _volumePercent.value
            runCatching {
                mediaPlayer?.audio()?.setMute(true)
                mediaPlayer?.audio()?.setVolume(0)
            }
            _volumePercent.value = 0
            _isMuted.value = true
        }
    }

    fun setAspectRatio(ratio: AspectRatio) {
        runCatching { mediaPlayer?.video()?.setAspectRatio(ratio.vlcRatio) }
    }

    fun selectAudioTrack(trackId: Int) {
        runCatching { mediaPlayer?.audio()?.setTrack(trackId) }
    }

    fun selectSubtitleTrack(trackId: Int) {
        runCatching { mediaPlayer?.subpictures()?.setTrack(trackId) }
    }

    fun setAudioDelay(delayUs: Long): Long {
        val clamped = delayUs.coerceIn(-10_000_000L, 10_000_000L)
        runCatching { mediaPlayer?.audio()?.setDelay(clamped) }
        return clamped
    }

    fun setSubtitleDelay(delayUs: Long): Long {
        val clamped = delayUs.coerceIn(-10_000_000L, 10_000_000L)
        runCatching { mediaPlayer?.subpictures()?.setDelay(clamped) }
        return clamped
    }

    fun attachSubtitleUri(uri: String) {
        runCatching { mediaPlayer?.subpictures()?.setSubTitleUri(uri) }
    }

    fun readTrackTelemetry(
        fallbackRawPath: String = "",
        knownFileSize: Long = 0L,
        durationMs: Long = 0L
    ): AudioTelemetrySnapshot {
        val mp = mediaPlayer ?: return AudioTelemetrySnapshot(
            codecLabel = normalizeCodecLabel(null, fallbackRawPath)
        )
        val currentAudio = runCatching { mp.audio().track() }.getOrDefault(-1)
        val audioTracks = runCatching {
            mp.audio().trackDescriptions().map {
                AudioTrack(id = it.id(), name = it.description(), isSelected = it.id() == currentAudio)
            }
        }.getOrDefault(emptyList())

        val currentSub = runCatching { mp.subpictures().track() }.getOrDefault(-1)
        val subTracks = runCatching {
            mp.subpictures().trackDescriptions().map {
                SubtitleTrack(id = it.id(), name = it.description(), isSelected = it.id() == currentSub)
            }
        }.getOrDefault(emptyList())

        val audioInfo = runCatching { mp.media().info()?.audioTracks()?.firstOrNull() }.getOrNull()
        val demuxBitrateKbps = runCatching {
            val demux = mp.media().info()?.statistics()?.demuxBitrate() ?: 0f
            if (demux in 0.05f..20f) (demux * 8000f).toInt() else 0
        }.getOrDefault(0)

        val rawCodec = audioInfo?.codecName()?.takeIf { it.isNotBlank() }
            ?: audioInfo?.originalCodecName()?.takeIf { it.isNotBlank() }
        val resolvedCodec = normalizeCodecLabel(rawCodec, fallbackRawPath)
        val trackBitrateKbps = audioInfo?.bitRate()?.takeIf { it > 0 }?.div(1000) ?: 0
        val estimatedKbps = if (knownFileSize > 0L && durationMs > 1000L) {
            ((knownFileSize * 8L) / durationMs).toInt()
        } else 0
        val resolvedBitrate = when {
            trackBitrateKbps > 0 -> trackBitrateKbps
            demuxBitrateKbps > 0 -> demuxBitrateKbps
            else -> estimatedKbps
        }
        val resolvedSampleRate = audioInfo?.rate()?.takeIf { it > 0 } ?: 0
        val resolvedChannels = audioInfo?.channels()?.takeIf { it > 0 } ?: 0

        return AudioTelemetrySnapshot(
            codecLabel = resolvedCodec,
            bitrateKbps = resolvedBitrate,
            sampleRateHz = resolvedSampleRate,
            channels = resolvedChannels,
            audioTracks = audioTracks,
            selectedAudioTrackId = currentAudio,
            subtitleTracks = subTracks,
            selectedSubtitleTrackId = currentSub
        )
    }

    fun readVideoTechnicalDetails(
        rawPath: String,
        fileSize: Long,
        durationMs: Long,
        fallbackWidth: Int = 0,
        fallbackHeight: Int = 0
    ): MediaTechnicalDetails {
        val mp = mediaPlayer
        val mediaInfo = runCatching { mp?.media()?.info() }.getOrNull()
        val videoTrack = runCatching { mediaInfo?.videoTracks()?.firstOrNull() }.getOrNull()
        val currentAudioId = runCatching { mp?.audio()?.track() ?: -1 }.getOrDefault(-1)
        val audioTracksInfo = runCatching { mediaInfo?.audioTracks().orEmpty() }.getOrDefault(emptyList())
        val activeAudio = audioTracksInfo.firstOrNull { it.id() == currentAudioId }
            ?: audioTracksInfo.firstOrNull()
        val droppedFrames = runCatching { mediaInfo?.statistics()?.picturesLost() ?: 0 }.getOrDefault(0)

        val width = videoTrack?.width()?.takeIf { it > 0 } ?: fallbackWidth
        val height = videoTrack?.height()?.takeIf { it > 0 } ?: fallbackHeight

        return buildMediaTechnicalDetails(
            rawPath = rawPath,
            fileSize = fileSize,
            durationMs = durationMs,
            width = width,
            height = height,
            videoCodecRaw = videoTrack?.originalCodecName()?.takeIf { it.isNotBlank() } ?: videoTrack?.codecName(),
            frameRateNum = videoTrack?.frameRate() ?: 0,
            frameRateDen = videoTrack?.frameRateBase() ?: 0,
            videoBitrateBps = videoTrack?.bitRate() ?: 0,
            audioCodecRaw = activeAudio?.originalCodecName()?.takeIf { it.isNotBlank() } ?: activeAudio?.codecName(),
            audioChannels = activeAudio?.channels() ?: 0,
            audioSampleRateHz = activeAudio?.rate() ?: 0,
            audioBitrateBps = activeAudio?.bitRate() ?: 0,
            droppedFrames = droppedFrames
        )
    }

    fun release() = synchronized(initLock) {
        runCatching { mediaPlayer?.controls()?.stop() }
        _videoFrame.value = null
        pendingFrameBytes = null
        _activeOwner.value = MediaPlaybackOwner.NONE
        runCatching { mediaPlayer?.release() }
        runCatching { factory?.release() }
        mediaPlayer = null
        factory = null
    }

    private fun ensureInitialized(): MediaPlayerFactory? = synchronized(initLock) {
        if (factory != null && mediaPlayer != null) return factory
        return try {
            val opts = VlcOptionsHelper.buildOptions(enableHardwareAcceleration = true, isDebug = false)
            val fac = MediaPlayerFactory(opts)
            val player = fac.mediaPlayers().newEmbeddedMediaPlayer()

            val bufferCallback = object : BufferFormatCallback {
                override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                    videoWidth = sourceWidth.coerceAtLeast(2)
                    videoHeight = sourceHeight.coerceAtLeast(2)
                    pendingFrameBytes = ByteArray(videoWidth * videoHeight * 4)
                    listeners[_activeOwner.value]?.onVideoDimensionsChanged(videoWidth, videoHeight)
                    return RV32BufferFormat(videoWidth, videoHeight)
                }

                override fun newFormatSize(
                    bufferWidth: Int,
                    bufferHeight: Int,
                    displayWidth: Int,
                    displayHeight: Int
                ) {
                    if (bufferWidth > 0 && bufferHeight > 0) {
                        videoWidth = bufferWidth
                        videoHeight = bufferHeight
                        listeners[_activeOwner.value]?.onVideoDimensionsChanged(bufferWidth, bufferHeight)
                    }
                }

                override fun allocatedBuffers(buffers: Array<ByteBuffer>) = Unit
            }

            val renderCallback = object : RenderCallback {
                override fun lock(mediaPlayer: MediaPlayer) = Unit

                override fun display(
                    mediaPlayer: MediaPlayer,
                    nativeBuffers: Array<ByteBuffer>,
                    bufferFormat: BufferFormat,
                    displayWidth: Int,
                    displayHeight: Int
                ) {
                    if (_activeOwner.value != MediaPlaybackOwner.VIDEO) return
                    val buf = nativeBuffers.firstOrNull() ?: return
                    val w = bufferFormat.width.coerceAtLeast(2)
                    val h = bufferFormat.height.coerceAtLeast(2)
                    val expected = w * h * 4
                    val byteArr = pendingFrameBytes?.takeIf { it.size == expected } ?: ByteArray(expected).also {
                        pendingFrameBytes = it
                    }
                    buf.rewind()
                    if (buf.remaining() >= expected) {
                        buf.get(byteArr, 0, expected)
                        val skiaBmp = Bitmap()
                        skiaBmp.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
                        skiaBmp.installPixels(byteArr)
                        _videoFrame.value = skiaBmp.asComposeImageBitmap()
                    }
                }

                override fun unlock(mediaPlayer: MediaPlayer) = Unit
            }

            player.videoSurface().set(
                CallbackVideoSurface(
                    bufferCallback,
                    renderCallback,
                    true,
                    VideoSurfaceAdapters.getVideoSurfaceAdapter()
                )
            )

            player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                override fun playing(mediaPlayer: MediaPlayer) {
                    val owner = _activeOwner.value
                    runCatching {
                        mediaPlayer.audio().setMute(_isMuted.value)
                        mediaPlayer.audio().setVolume(_volumePercent.value)
                        if (_playbackSpeed.value != 1.0f) {
                            mediaPlayer.controls().setRate(_playbackSpeed.value)
                        }
                    }
                    listeners[owner]?.onPlaying(owner)
                }

                override fun paused(mediaPlayer: MediaPlayer) {
                    val owner = _activeOwner.value
                    listeners[owner]?.onPaused(owner)
                }

                override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
                    val owner = _activeOwner.value
                    listeners[owner]?.onBuffering(owner, newCache < 99f)
                }

                override fun finished(mediaPlayer: MediaPlayer) {
                    val owner = _activeOwner.value
                    listeners[owner]?.onFinished(owner)
                }

                override fun error(mediaPlayer: MediaPlayer) {
                    val owner = _activeOwner.value
                    listeners[owner]?.onError(owner, "LibVLC playback error for this stream")
                }
            })

            factory = fac
            mediaPlayer = player
            fac
        } catch (e: Throwable) {
            val owner = _activeOwner.value
            listeners[owner]?.onError(
                owner,
                "LibVLC unavailable (${e.message ?: "install vlc package on Linux"})"
            )
            null
        }
    }

    companion object {
        fun normalizeCodecLabel(rawCodec: String?, rawPath: String): String {
            val ext = rawPath.substringBefore('?').substringAfterLast('.', "").uppercase()
            val codec = rawCodec?.trim()?.lowercase().orEmpty()
            return when {
                codec.contains("flac") -> "FLAC"
                codec.contains("alac") -> "ALAC"
                codec.contains("opus") -> "OPUS"
                codec.contains("vorb") -> "OGG"
                codec.contains("mp4a") || codec.contains("aac") -> "AAC"
                codec.contains("mpga") || codec.contains("mp3") || codec.contains("mpega") -> "MP3"
                codec.contains("pcm") || codec.contains("araw") -> "WAV"
                codec.isNotBlank() -> codec.uppercase()
                ext.isNotBlank() -> ext
                else -> ""
            }
        }
    }
}

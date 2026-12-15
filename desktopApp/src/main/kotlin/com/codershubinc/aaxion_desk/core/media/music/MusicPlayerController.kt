package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.media.RecentMediaItem
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.core.media.engine.MediaPlaybackOwner
import com.codershubinc.aaxion_desk.core.media.mediasession.DesktopMediaSessionManager
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionCallbacks
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated controller for Music playback, queue/shuffle/repeat progression,
 * Immersive Stage state, audio stream telemetry, and MPRIS2 media session integration.
 * Delegates low-level LibVLC transport to the shared [AaxionMediaEngine].
 */
class MusicPlayerController(
    private val mediaEngine: AaxionMediaEngine,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val mediaSessionManager: DesktopMediaSessionManager? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
) {
    private val queueHandler = MusicQueueHandler()

    private val _uiState = MutableStateFlow(MusicPlayerState())
    val uiState: StateFlow<MusicPlayerState> = _uiState.asStateFlow()

    private var playJob: Job? = null
    private var progressJob: Job? = null
    private var autoAdvanceJob: Job? = null

    var onRaiseWindow: (() -> Unit)? = null

    private val mediaSessionCallbacks = object : MediaSessionCallbacks {
        override fun onPlay() {
            if (!mediaEngine.isCurrentlyPlaying()) togglePlayPause()
        }

        override fun onPause() {
            if (mediaEngine.isCurrentlyPlaying()) mediaEngine.pause()
        }

        override fun onPlayPause() = togglePlayPause()
        override fun onStop() = stop()
        override fun onNext() = playNext()
        override fun onPrevious() = playPrevious()
        override fun onSeekTo(positionMs: Long) = seekTo(positionMs)
        override fun onSeekBy(deltaMs: Long) = seekBy(deltaMs)
        override fun onSetVolume(volumeFraction: Double) =
            setVolume((volumeFraction * 100.0).toInt().coerceIn(0, 150))

        override fun onSetRate(rate: Float) = setPlaybackSpeed(rate)
        override fun onSetShuffle(shuffle: Boolean) = setShuffle(shuffle)
        override fun onSetRepeat(repeat: Boolean) = setRepeat(repeat)
        override fun onRaiseWindow() {
            onRaiseWindow?.invoke()
        }
    }

    init {
        mediaEngine.registerListener(MediaPlaybackOwner.MUSIC, object : AaxionMediaEngine.SessionListener {
            override fun onPlaying(owner: MediaPlaybackOwner) {
                if (!_uiState.value.isActive) return
                _uiState.update { it.copy(isPlaying = true, isBuffering = false, errorMessage = null) }
                refreshAudioTelemetry()
                publishMediaSession()
            }

            override fun onPaused(owner: MediaPlaybackOwner) {
                if (!_uiState.value.isActive) return
                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                publishMediaSession()
            }

            override fun onBuffering(owner: MediaPlaybackOwner, isBuffering: Boolean) {
                if (!_uiState.value.isActive) return
                _uiState.update { it.copy(isBuffering = isBuffering) }
            }

            override fun onFinished(owner: MediaPlaybackOwner) {
                val curr = _uiState.value
                if (!curr.isActive) return
                val repeatSingle = curr.isRepeat && curr.queue.size <= 1
                if (repeatSingle || curr.hasNext) {
                    // Dispatch off LibVLC's native callback thread so Ended state settles cleanly.
                    autoAdvanceJob?.cancel()
                    autoAdvanceJob = scope.launch(Dispatchers.Default) {
                        delay(100L)
                        val latest = _uiState.value
                        if (!latest.isActive) return@launch
                        if (latest.isRepeat && latest.queue.size <= 1) {
                            val currentUrl = latest.streamUrl
                            if (currentUrl.isNotBlank()) {
                                withContext(Dispatchers.IO) {
                                    mediaEngine.playStream(MediaPlaybackOwner.MUSIC, currentUrl)
                                }
                            }
                        } else {
                            playNext()
                        }
                    }
                    return
                }
                _uiState.update { it.copy(isPlaying = false, isBuffering = false, isEnded = true) }
                publishMediaSession()
            }

            override fun onError(owner: MediaPlaybackOwner, message: String) {
                if (!_uiState.value.isActive) return
                _uiState.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = message) }
                mediaSessionManager?.clear()
            }

            override fun onSessionYielded(previousOwner: MediaPlaybackOwner, newOwner: MediaPlaybackOwner) {
                clearSessionState(stopEngine = false)
            }
        })
    }

    fun playTrack(
        title: String,
        streamUrl: String,
        rawPath: String? = null,
        subtitle: String = "Audio Track",
        artworkUrl: String? = null,
        durationMs: Long = 0L,
        artist: String = "",
        album: String = "",
        fileSize: Long = 0L,
        trackId: Long? = null,
        subsPath: String = "",
        ytUri: String = ""
    ) {
        val single = AudioQueueItem(
            id = trackId,
            title = title,
            subtitle = subtitle,
            streamUrl = streamUrl,
            rawPath = rawPath ?: streamUrl,
            artworkUrl = artworkUrl,
            durationMs = durationMs,
            artist = artist,
            album = album,
            fileSize = fileSize,
            subsPath = subsPath,
            ytUri = ytUri
        )
        playQueue(items = listOf(single), startIndex = 0, shuffle = false, allowInitialShuffle = true)
    }

    fun playQueue(
        items: List<AudioQueueItem>,
        startIndex: Int = 0,
        shuffle: Boolean = _uiState.value.isShuffle,
        allowInitialShuffle: Boolean = true
    ) {
        if (items.isEmpty()) return
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()

        mediaEngine.acquireSession(MediaPlaybackOwner.MUSIC)
        mediaSessionManager?.setCallbacks(mediaSessionCallbacks)

        val snap = queueHandler.startQueue(
            items = items,
            startIndex = startIndex,
            shuffle = shuffle,
            repeat = _uiState.value.isRepeat,
            allowInitialShuffle = allowInitialShuffle
        )
        val item = snap.activeTrack ?: return
        startTrackPlayback(item, snap)
    }

    fun playNext() {
        val snap = queueHandler.advanceNext() ?: return
        val item = snap.activeTrack ?: return
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        mediaEngine.acquireSession(MediaPlaybackOwner.MUSIC)
        startTrackPlayback(item, snap)
    }

    fun playPrevious() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        if (state.currentPositionMs > 3000L) {
            seekTo(0L)
            return
        }
        val snap = queueHandler.stepPrevious() ?: return
        val item = snap.activeTrack ?: return
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        mediaEngine.acquireSession(MediaPlaybackOwner.MUSIC)
        startTrackPlayback(item, snap)
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (!state.isActive) return
        mediaEngine.togglePlayPause(restartStreamUrl = state.streamUrl, isEnded = state.isEnded)
        if (state.isEnded && state.streamUrl.isNotBlank()) {
            _uiState.update { it.copy(isEnded = false, isBuffering = true) }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = mediaEngine.seekTo(positionMs)
        _uiState.update { it.copy(currentPositionMs = clamped) }
        publishMediaSession()
        mediaSessionManager?.notifySeeked(clamped)
    }

    fun seekBy(deltaMs: Long) {
        val current = mediaEngine.currentTimeMs(_uiState.value.currentPositionMs)
        seekTo((current + deltaMs).coerceAtLeast(0L))
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        mediaEngine.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        publishMediaSession()
    }

    fun setVolume(percent: Int) {
        mediaEngine.setVolume(percent)
        _uiState.update {
            it.copy(
                volumePercent = mediaEngine.volumePercent.value,
                isMuted = mediaEngine.isMuted.value
            )
        }
        publishMediaSession()
    }

    fun toggleMute() {
        mediaEngine.toggleMute()
        _uiState.update {
            it.copy(
                volumePercent = mediaEngine.volumePercent.value,
                isMuted = mediaEngine.isMuted.value
            )
        }
        publishMediaSession()
    }

    fun setShuffle(enabled: Boolean) {
        val snap = queueHandler.setShuffle(enabled)
        _uiState.update {
            it.copy(
                isShuffle = snap.isShuffle,
                queue = snap.queue,
                queueIndex = snap.queueIndex
            )
        }
        publishMediaSession()
    }

    fun toggleShuffle() = setShuffle(!_uiState.value.isShuffle)

    fun setRepeat(enabled: Boolean) {
        val snap = queueHandler.setRepeat(enabled)
        _uiState.update { it.copy(isRepeat = snap.isRepeat) }
        publishMediaSession()
    }

    fun toggleRepeat() = setRepeat(!_uiState.value.isRepeat)

    fun stop() {
        clearSessionState(stopEngine = true)
    }

    fun updateTrackSubsPath(trackId: Long, subsPath: String) {
        if (subsPath.isBlank()) return
        val snap = queueHandler.updateTrackSubsPath(trackId, subsPath)
        _uiState.update { state ->
            state.copy(
                queue = snap.queue,
                subsPath = if (state.trackId == trackId) subsPath else state.subsPath
            )
        }
    }

    private fun clearSessionState(stopEngine: Boolean) {
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        queueHandler.clear()
        if (stopEngine) {
            mediaEngine.releaseSession(MediaPlaybackOwner.MUSIC)
        }
        _uiState.value = MusicPlayerState(
            volumePercent = mediaEngine.volumePercent.value,
            isMuted = mediaEngine.isMuted.value,
            playbackSpeed = mediaEngine.playbackSpeed.value
        )
        mediaSessionManager?.clear()
    }

    private fun startTrackPlayback(item: AudioQueueItem, snap: MusicQueueHandler.QueueSnapshot) {
        _uiState.value = MusicPlayerState(
            isActive = true,
            title = item.title,
            artist = item.artist,
            album = item.album,
            subtitle = item.subtitle,
            rawPath = item.rawPath,
            streamUrl = item.streamUrl,
            artworkUrl = item.artworkUrl,
            fileSize = item.fileSize,
            subsPath = item.subsPath,
            ytUri = item.ytUri,
            trackId = item.id,
            currentPositionMs = 0L,
            durationMs = item.durationMs,
            isPlaying = true,
            isBuffering = true,
            isEnded = false,
            playbackSpeed = mediaEngine.playbackSpeed.value,
            volumePercent = mediaEngine.volumePercent.value,
            isMuted = mediaEngine.isMuted.value,
            queue = snap.queue,
            queueIndex = snap.queueIndex,
            isShuffle = snap.isShuffle,
            isRepeat = snap.isRepeat,
            codecLabel = AaxionMediaEngine.normalizeCodecLabel(rawCodec = null, rawPath = item.rawPath)
        )

        publishMediaSession()

        if (item.rawPath.isNotBlank()) {
            recentPlaybackManager?.recordPlayback(
                RecentMediaItem(
                    id = item.rawPath,
                    title = item.title,
                    subtitle = item.subtitle,
                    rawPath = item.rawPath,
                    isVideo = false,
                    isAudio = true,
                    durationMs = item.durationMs,
                    artworkUrl = item.artworkUrl
                )
            )
        }

        playJob = scope.launch(Dispatchers.Default) {
            val started = withContext(Dispatchers.IO) {
                mediaEngine.playStream(MediaPlaybackOwner.MUSIC, item.streamUrl)
            }
            if (started) {
                startProgressMonitor(item)
            }
        }
    }

    private fun startProgressMonitor(item: AudioQueueItem) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                if (!_uiState.value.isActive) break
                val (pos, dur) = mediaEngine.pollPositionAndDuration(item.durationMs)
                val snap = _uiState.value
                if (snap.sampleRateHz == 0 || snap.bitrateKbps == 0) {
                    refreshAudioTelemetry()
                }
                _uiState.update { state ->
                    if (state.isActive) {
                        state.copy(
                            currentPositionMs = pos,
                            durationMs = dur,
                            volumePercent = mediaEngine.volumePercent.value,
                            isMuted = mediaEngine.isMuted.value
                        )
                    } else state
                }
                publishMediaSession()
                delay(500L)
            }
        }
    }

    private fun refreshAudioTelemetry() {
        val state = _uiState.value
        val telemetry = mediaEngine.readTrackTelemetry(
            fallbackRawPath = state.rawPath,
            knownFileSize = state.fileSize,
            durationMs = state.durationMs
        )
        _uiState.update { current ->
            current.copy(
                codecLabel = telemetry.codecLabel.ifBlank { current.codecLabel },
                bitrateKbps = telemetry.bitrateKbps.takeIf { it > 0 } ?: current.bitrateKbps,
                sampleRateHz = telemetry.sampleRateHz.takeIf { it > 0 } ?: current.sampleRateHz,
                channels = telemetry.channels.takeIf { it > 0 } ?: current.channels
            )
        }
    }

    private fun publishMediaSession() {
        val manager = mediaSessionManager ?: return
        val state = _uiState.value
        if (!state.isActive || state.title.isBlank()) {
            manager.clear()
            return
        }
        val livePos = mediaEngine.currentTimeMs(state.currentPositionMs)
        val volFraction = if (state.isMuted) 0.0 else (state.volumePercent / 100.0).coerceIn(0.0, 1.5)
        val metaArtist = state.artist.ifBlank { state.subtitle.ifBlank { "Aaxion Audio" } }
        val metaAlbum = state.album.ifBlank { "Aaxion Music" }

        manager.update(
            MediaSessionMetadata(
                title = state.title,
                subtitle = metaArtist,
                album = metaAlbum,
                durationMs = state.durationMs,
                positionMs = livePos,
                artworkUrl = state.artworkUrl,
                isPlaying = state.isPlaying,
                speed = state.playbackSpeed,
                trackId = state.rawPath.ifBlank { state.title },
                isActive = true,
                volumeFraction = volFraction,
                canGoNext = state.hasNext || state.queue.size > 1,
                canGoPrevious = state.queue.isNotEmpty(),
                shuffle = state.isShuffle,
                repeatOne = state.isRepeat
            )
        )
    }
}

package com.codershubinc.aaxion_desk.platform.media.video

import androidx.compose.ui.graphics.ImageBitmap
import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.RecentMediaItem
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.platform.media.engine.AudioTelemetrySnapshot
import com.codershubinc.aaxion_desk.platform.media.engine.MediaPlaybackOwner
import com.codershubinc.aaxion_desk.core.media.mediasession.DesktopMediaSessionManager
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionCallbacks
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionMetadata
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.Fetcher
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.AspectRatio
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.EpisodeItem
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.PlaybackSpeed
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TrackPreferenceManager
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.VlcPlayerState
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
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
 * Dedicated controller for Video playback from Drive, Home Continue Playing, and MediaHub.
 * Manages episodes, sidecar subtitles, resume timestamps, persisted A/V sync delays,
 * OMDB enrichment, and 50% Watch Library auto-scrobbling while delegating LibVLC transport
 * and frame decoding to the shared [AaxionMediaEngine].
 */
class VideoPlayerController(
    private val mediaEngine: AaxionMediaEngine,
    private val videoDb: VideoMetadataCacheDb,
    private val watchLibraryManager: WatchLibraryManager,
    private val omdbClient: OmdbClient,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val tokenManager: TokenManager? = null,
    private val mediaSessionManager: DesktopMediaSessionManager? = null,
    private val preferencesStore: PreferencesStore? = null,
    private val statsSyncManager: StatsSyncManager? = null,
    private val liveStatsWsClient: LiveStatsWsClient? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
) {
    companion object {
        val SUBTITLE_EXTS = setOf("srt", "ass", "ssa", "vtt", "sub", "smi")

        fun findMatchingSubtitles(videoFile: FileItem, siblings: List<FileItem>): List<FileItem> {
            val stem = videoFile.nameWithoutExtension.lowercase().trim()
            if (stem.isBlank()) return emptyList()
            val subs = siblings.filter { !it.isDir && it.extension in SUBTITLE_EXTS }
            val exactOrPrefix = subs.filter { sub ->
                val subStem = sub.nameWithoutExtension.lowercase().trim()
                subStem == stem || subStem.startsWith("$stem.") || subStem.startsWith("$stem ") || subStem.startsWith("${stem}_")
            }
            return exactOrPrefix.sortedWith(
                compareBy<FileItem>(
                    { if (it.nameWithoutExtension.lowercase() == stem) 0 else 1 },
                    { it.name.lowercase() }
                )
            )
        }
    }

    private val _uiState = MutableStateFlow(VlcPlayerState())
    val uiState: StateFlow<VlcPlayerState> = _uiState.asStateFlow()

    val videoFrame: StateFlow<ImageBitmap?> = mediaEngine.videoFrame

    private val _isPlayerOpen = MutableStateFlow(false)
    val isPlayerOpen: StateFlow<Boolean> = _isPlayerOpen.asStateFlow()

    private val _currentStreamUrl = MutableStateFlow("")
    val currentStreamUrl: StateFlow<String> = _currentStreamUrl.asStateFlow()

    private var playJob: Job? = null
    private var progressJob: Job? = null
    private var upNextJob: Job? = null
    private var siblingDiscoveryJob: Job? = null
    private var connectionTimeoutJob: Job? = null
    private var lastKnownPositionMs: Long = 0L
    private var autoRecoveryAttempted: Boolean = false
    private var userPausedDuringRecovery: Boolean = false
    private var currentFile: FileItem? = null
    private var currentSiblingVideos: List<FileItem> = emptyList()
    private var currentStreamBuilder: ((FileItem) -> String)? = null
    private var currentIsSeries: Boolean = false
    private var pendingSidecarSubtitles: List<Pair<String, String>> = emptyList()
    private var attachedSidecarForPath: String? = null
    private var hasAutoScrobbled50 = false
    private var userSelectedAudioId: Int? = null
    private var userSelectedSubtitleId: Int? = null
    private var hasAutoAppliedAudio = false
    private var hasAutoAppliedSubtitles = false
    private var lastAutoCheckedSubCount = -1
    private var currentVideoMetaSubtitle: String = "Aaxion Video"
    private var currentVideoMetaAlbum: String = "Aaxion Library"
    private var currentVideoMetaArtworkUrl: String? = null
    private var currentVideoMediaType: String = "video"
    private var currentVideoTitle: String = ""
    private var lastPlaybackSyncAtMs: Long = 0L

    var onRaiseWindow: (() -> Unit)? = null

    private val mediaSessionCallbacks = object : MediaSessionCallbacks {
        override fun onPlay() {
            if (!mediaEngine.isCurrentlyPlaying()) togglePlayPause()
        }

        override fun onPause() {
            if (mediaEngine.isCurrentlyPlaying()) mediaEngine.pause()
        }

        override fun onPlayPause() = togglePlayPause()
        override fun onStop() = closePlayer()
        override fun onNext() = playNextEpisode()
        override fun onPrevious() = playPreviousEpisode()
        override fun onSeekTo(positionMs: Long) = seekTo(positionMs)
        override fun onSeekBy(deltaMs: Long) = seekBy(deltaMs)
        override fun onSetVolume(volumeFraction: Double) =
            setVolume((volumeFraction * 100.0).toInt().coerceIn(0, 150))

        override fun onSetRate(rate: Float) = setPlaybackSpeed(rate)
        override fun onSetShuffle(shuffle: Boolean) = Unit
        override fun onSetRepeat(repeat: Boolean) = Unit
        override fun onRaiseWindow() {
            onRaiseWindow?.invoke()
        }
    }

    init {
        mediaEngine.registerListener(MediaPlaybackOwner.VIDEO, object : AaxionMediaEngine.SessionListener {
            override fun onPlaying(owner: MediaPlaybackOwner) {
                if (!_isPlayerOpen.value) return
                cancelConnectionTimeout()
                autoRecoveryAttempted = false
                userPausedDuringRecovery = false
                _uiState.update {
                    it.copy(
                        isPlaying = true,
                        isBuffering = false,
                        isEnded = false,
                        isRecoveringConnection = false,
                        errorMessage = null
                    )
                }
                refreshTracks()
                refreshTechnicalDetails()
                currentFile?.rawPath?.let { rawPath -> attachFirstSidecarSubtitle(rawPath) }
                publishMediaSession()
            }

            override fun onPaused(owner: MediaPlaybackOwner) {
                if (!_isPlayerOpen.value) return
                userPausedDuringRecovery = true
                cancelConnectionTimeout()
                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                publishMediaSession()
                saveCurrentProgress()
            }

            override fun onBuffering(owner: MediaPlaybackOwner, isBuffering: Boolean) {
                if (!_isPlayerOpen.value) return
                if (isBuffering && _uiState.value.isPlaying) {
                    val savedPos = _uiState.value.currentPositionMs.coerceAtLeast(lastKnownPositionMs)
                    val formatted = TimeFormatHelper.formatDuration(savedPos)
                    startConnectionTimeout("Buffering timed out at $formatted. Click Reload to reconnect.")
                } else if (!isBuffering && _uiState.value.isPlaying) {
                    cancelConnectionTimeout()
                }
                _uiState.update { it.copy(isBuffering = isBuffering) }
            }

            override fun onFinished(owner: MediaPlaybackOwner) {
                val currState = _uiState.value
                if (!_isPlayerOpen.value) return
                val livePos = mediaEngine.currentTimeMs(currState.currentPositionMs)
                    .coerceAtLeast(lastKnownPositionMs)
                    .coerceAtLeast(0L)

                if (!isGenuineCompletionPosition(livePos, currState.durationMs)) {
                    saveCurrentProgress(forceSync = true, explicitPositionMs = livePos)
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = true,
                            isEnded = false,
                            isRecoveringConnection = true,
                            errorMessage = null,
                            currentPositionMs = livePos,
                            areControlsVisible = true
                        )
                    }
                    publishMediaSession()
                    val formatted = TimeFormatHelper.formatDuration(livePos)
                    startConnectionTimeout("Stream connection dropped at $formatted. Check your network and try again.")
                    return
                }

                cancelConnectionTimeout()
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isEnded = true,
                        isRecoveringConnection = false
                    )
                }
                publishMediaSession()
                saveCurrentProgress()
                if (currState.hasNextEpisode && !currState.isUpNextDismissed && currentStreamBuilder != null) {
                    upNextJob?.cancel()
                    upNextJob = scope.launch {
                        for (sec in 5 downTo 1) {
                            _uiState.update { it.copy(upNextCountdownSeconds = sec) }
                            delay(1000L)
                        }
                        _uiState.update { it.copy(upNextCountdownSeconds = null) }
                        playNextEpisode()
                    }
                }
            }

            override fun onError(owner: MediaPlaybackOwner, message: String) {
                if (!_isPlayerOpen.value) return
                val savedPos = mediaEngine.currentTimeMs(_uiState.value.currentPositionMs)
                    .coerceAtLeast(lastKnownPositionMs)
                    .coerceAtLeast(0L)
                saveCurrentProgress(forceSync = true, explicitPositionMs = savedPos)
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = true,
                        isEnded = false,
                        isRecoveringConnection = true,
                        errorMessage = null,
                        currentPositionMs = savedPos,
                        areControlsVisible = true
                    )
                }
                userSelectedAudioId = null
                userSelectedSubtitleId = null
                hasAutoAppliedAudio = false
                hasAutoAppliedSubtitles = false
                lastAutoCheckedSubCount = -1
                mediaSessionManager?.clear()
                startConnectionTimeout("$message Click Reload to retry loading.")
            }

            override fun onVideoDimensionsChanged(width: Int, height: Int) {
                _uiState.update { it.copy(videoWidth = width, videoHeight = height) }
                refreshTechnicalDetails()
            }

            override fun onSessionYielded(previousOwner: MediaPlaybackOwner, newOwner: MediaPlaybackOwner) {
                clearSessionState(stopEngine = false)
            }
        })
    }

    fun retryPlayback() {
        cancelConnectionTimeout()
        autoRecoveryAttempted = false
        userPausedDuringRecovery = false
        launchReloadFromCurrentPosition(startTimeoutGuard = true)
    }

    fun refreshTechnicalDetails() {
        val file = currentFile ?: return
        val snap = _uiState.value
        val details = mediaEngine.readVideoTechnicalDetails(
            rawPath = file.rawPath,
            fileSize = file.size,
            durationMs = snap.durationMs,
            fallbackWidth = snap.videoWidth,
            fallbackHeight = snap.videoHeight
        )
        _uiState.update { it.copy(technicalDetails = details) }
    }

    private fun resolveLatestStreamUrl(): String {
        val file = currentFile ?: return _currentStreamUrl.value
        val srv = tokenManager?.getServerUri()?.takeIf { it.isNotBlank() }
        val tok = tokenManager?.getAccessToken().orEmpty()
        return if (!srv.isNullOrBlank()) {
            file.buildStreamUrl(srv, tok)
        } else {
            currentStreamBuilder?.invoke(file) ?: _currentStreamUrl.value
        }
    }

    private fun launchReloadFromCurrentPosition(startTimeoutGuard: Boolean) {
        val file = currentFile ?: return
        val resumePos = _uiState.value.currentPositionMs
            .coerceAtLeast(lastKnownPositionMs)
            .coerceAtLeast(0L)
        val refreshedUrl = resolveLatestStreamUrl()
        if (refreshedUrl.isBlank()) return
        _currentStreamUrl.value = refreshedUrl

        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = true,
                isEnded = false,
                isRecoveringConnection = true,
                errorMessage = null,
                areControlsVisible = true,
                currentPositionMs = resumePos
            )
        }

        playJob?.cancel()
        playJob = scope.launch(Dispatchers.Default) {
            val started = withContext(Dispatchers.IO) {
                mediaEngine.playStream(
                    owner = MediaPlaybackOwner.VIDEO,
                    streamUrl = refreshedUrl,
                    startPositionMs = resumePos,
                    audioDelayUs = _uiState.value.audioDelayUs,
                    subtitleDelayUs = _uiState.value.subtitleDelayUs
                )
            }
            if (started) {
                startVideoProgressMonitor(file, _uiState.value.title, currentIsSeries, null, null)
            }
        }

        if (startTimeoutGuard) {
            val formatted = TimeFormatHelper.formatDuration(resumePos)
            startConnectionTimeout("Connection lost at $formatted. Check your network and try again.")
        }
    }

    private fun startConnectionTimeout(timeoutMessage: String) {
        if (connectionTimeoutJob?.isActive == true) return
        connectionTimeoutJob = scope.launch {
            if (!autoRecoveryAttempted) {
                delay(3_500L)
                val stillRecovering = _isPlayerOpen.value &&
                    !userPausedDuringRecovery &&
                    _uiState.value.isBuffering &&
                    !_uiState.value.isPlaying &&
                    !_uiState.value.isEnded
                val serverPresent = !tokenManager?.getServerUri().isNullOrBlank()
                if (stillRecovering && serverPresent) {
                    autoRecoveryAttempted = true
                    launchReloadFromCurrentPosition(startTimeoutGuard = false)
                }
                delay(6_500L)
            } else {
                delay(DESKTOP_STREAM_RECOVERY_TIMEOUT_MS)
            }

            if (_isPlayerOpen.value && !_uiState.value.isPlaying && !_uiState.value.isEnded) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        isRecoveringConnection = false,
                        areControlsVisible = true,
                        errorMessage = timeoutMessage
                    )
                }
            }
        }
    }

    private fun cancelConnectionTimeout() {
        connectionTimeoutJob?.cancel()
        connectionTimeoutJob = null
    }

    fun playVideo(
        file: FileItem,
        streamUrl: String,
        title: String,
        resume: Boolean = true,
        isSeries: Boolean = false,
        season: Int? = null,
        episode: Int? = null,
        siblingVideos: List<FileItem> = emptyList(),
        siblingSubtitles: List<FileItem> = emptyList(),
        streamUrlProvider: ((FileItem) -> String)? = null
    ) {
        playJob?.cancel()
        upNextJob?.cancel()
        siblingDiscoveryJob?.cancel()
        progressJob?.cancel()
        cancelConnectionTimeout()
        autoRecoveryAttempted = false
        userPausedDuringRecovery = false

        mediaEngine.acquireSession(MediaPlaybackOwner.VIDEO)
        mediaSessionManager?.setCallbacks(mediaSessionCallbacks)

        currentFile = file
        currentSiblingVideos = siblingVideos
        currentIsSeries = isSeries
        attachedSidecarForPath = null

        val effectiveUrlBuilder = streamUrlProvider ?: tokenManager?.let { tm ->
            val srv = tm.getServerUri().orEmpty()
            val tok = tm.getAccessToken().orEmpty()
            if (srv.isNotBlank()) { item: FileItem -> item.buildStreamUrl(srv, tok) } else null
        }
        currentStreamBuilder = effectiveUrlBuilder

        pendingSidecarSubtitles = if (effectiveUrlBuilder != null && siblingSubtitles.isNotEmpty()) {
            findMatchingSubtitles(file, siblingSubtitles).map { it.name to effectiveUrlBuilder(it) }
        } else {
            emptyList()
        }

        _currentStreamUrl.value = streamUrl
        hasAutoScrobbled50 = false
        userSelectedAudioId = null
        userSelectedSubtitleId = null
        hasAutoAppliedAudio = false
        hasAutoAppliedSubtitles = false
        lastAutoCheckedSubCount = -1
        mediaEngine.clearVideoFrame()
        _isPlayerOpen.value = true

        val episodeItems = buildEpisodePlaylist(file, siblingVideos, isSeries)
        val existingMeta = videoDb.get(file.rawPath) ?: videoDb.findBySizeAndFilename(file.name, file.size)
        val savedAudioDelay = existingMeta?.audioDelayUs ?: 0L
        val savedSubDelay = existingMeta?.subtitleDelayUs ?: 0L

        val startPosMs = if (resume && existingMeta != null && existingMeta.positionMs >= 5000L) existingMeta.positionMs else 0L
        lastKnownPositionMs = startPosMs

        _uiState.value = VlcPlayerState(
            title = title,
            curatedSubtitle = buildVideoSessionSubtitle(isSeries, season ?: MediaTitleParser.parse(file.name, isSeriesHint = isSeries).seasonNumber, null),
            rawPath = file.rawPath,
            fileSize = file.size,
            currentPositionMs = startPosMs,
            durationMs = existingMeta?.durationMs ?: 0L,
            isBuffering = true,
            isPlaying = false,
            volumePercent = mediaEngine.volumePercent.value,
            isMuted = mediaEngine.isMuted.value,
            playbackSpeed = mediaEngine.playbackSpeed.value,
            areControlsVisible = true,
            audioDelayUs = savedAudioDelay,
            subtitleDelayUs = savedSubDelay,
            episodes = episodeItems,
            isSeriesContext = isSeries,
            errorMessage = null
        )
        refreshTechnicalDetails()

        val parsedForSession = MediaTitleParser.parse(file.name, isSeriesHint = isSeries)
        val cachedOmdbForSession = omdbClient.getCachedForMedia(parsedForSession, file.rawPath)
        currentVideoTitle = title
        currentVideoMediaType = when {
            isSeries -> "series"
            cachedOmdbForSession != null && !cachedOmdbForSession.isNotFound -> "movie"
            parsedForSession.year != null -> "movie"
            else -> "video"
        }
        currentVideoMetaSubtitle = buildVideoSessionSubtitle(isSeries, season ?: parsedForSession.seasonNumber, cachedOmdbForSession)
        currentVideoMetaAlbum = cachedOmdbForSession?.genre?.takeIf { it.isNotBlank() }
            ?: if (isSeries) "TV Series" else "Aaxion Video"
        currentVideoMetaArtworkUrl = cachedOmdbForSession?.posterUrl?.takeIf { cachedOmdbForSession.hasPoster }
        _uiState.update {
            it.copy(
                curatedSubtitle = currentVideoMetaSubtitle,
                curatedRating = cachedOmdbForSession?.rating?.takeIf { r -> r.isNotBlank() && !r.equals("N/A", ignoreCase = true) }?.let { r -> "★ $r" },
                curatedPosterUrl = currentVideoMetaArtworkUrl,
                omdbItem = cachedOmdbForSession?.takeIf { o -> !o.isNotFound }
            )
        }
        publishMediaSession()

        if (cachedOmdbForSession == null) {
            scope.launch(Dispatchers.IO) {
                val fetched = omdbClient.fetchMovieMetadata(file.name, file.rawPath, isSeries = isSeries)
                if (fetched != null && currentFile?.rawPath == file.rawPath) {
                    currentVideoMetaSubtitle = buildVideoSessionSubtitle(isSeries, season ?: parsedForSession.seasonNumber, fetched)
                    currentVideoMetaAlbum = fetched.genre.takeIf { it.isNotBlank() }
                        ?: if (isSeries) "TV Series" else "Aaxion Video"
                    currentVideoMetaArtworkUrl = fetched.posterUrl.takeIf { fetched.hasPoster }
                    _uiState.update {
                        it.copy(
                            curatedSubtitle = currentVideoMetaSubtitle,
                            curatedRating = fetched.rating.takeIf { r -> r.isNotBlank() && !r.equals("N/A", ignoreCase = true) }?.let { r -> "★ $r" },
                            curatedPosterUrl = currentVideoMetaArtworkUrl,
                            omdbItem = fetched.takeIf { o -> !o.isNotFound }
                        )
                    }
                    publishMediaSession()
                }
            }
        }

        recentPlaybackManager?.recordPlayback(
            RecentMediaItem(
                id = file.rawPath,
                title = title,
                subtitle = if (isSeries) "Series" else "Video",
                rawPath = file.rawPath,
                isVideo = true,
                isAudio = false,
                durationMs = existingMeta?.durationMs ?: 0L,
                progressMs = existingMeta?.positionMs ?: 0L,
                size = file.size
            )
        )

        if (siblingVideos.isEmpty() || siblingSubtitles.isEmpty()) {
            discoverSiblingsAndSubtitles(file, isSeries)
        }

        playJob = scope.launch(Dispatchers.Default) {
            val started = withContext(Dispatchers.IO) {
                mediaEngine.playStream(
                    owner = MediaPlaybackOwner.VIDEO,
                    streamUrl = streamUrl,
                    startPositionMs = startPosMs,
                    audioDelayUs = savedAudioDelay,
                    subtitleDelayUs = savedSubDelay
                )
            }
            if (started) {
                startVideoProgressMonitor(file, title, isSeries, season, episode)
            }
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        val url = _currentStreamUrl.value
        mediaEngine.togglePlayPause(restartStreamUrl = url, isEnded = state.isEnded)
        if (state.isEnded && url.isNotBlank()) {
            _uiState.update { it.copy(isEnded = false, isBuffering = true) }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = mediaEngine.seekTo(positionMs)
        _uiState.update { it.copy(currentPositionMs = clamped) }
        publishMediaSession()
        mediaSessionManager?.notifySeeked(clamped)
        saveCurrentProgress(forceSync = true)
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

    fun setPlaybackSpeed(speed: PlaybackSpeed) = setPlaybackSpeed(speed.speed)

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

    fun setAspectRatio(ratio: AspectRatio) {
        mediaEngine.setAspectRatio(ratio)
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun dismissUpNext() {
        upNextJob?.cancel()
        _uiState.update { it.copy(isUpNextDismissed = true, upNextCountdownSeconds = null) }
    }

    fun playNextEpisode() {
        val next = _uiState.value.nextEpisode ?: return
        playSiblingEpisode(next)
    }

    fun playPreviousEpisode() {
        val state = _uiState.value
        val prev = state.episodes.getOrNull(state.currentEpisodeIndex - 1) ?: return
        playSiblingEpisode(prev)
    }

    fun selectAudioTrack(trackId: Int) {
        userSelectedAudioId = trackId
        mediaEngine.selectAudioTrack(trackId)
        val selectedTrack = _uiState.value.audioTracks.firstOrNull { it.id == trackId }
            ?: mediaEngine.readTrackTelemetry().audioTracks.firstOrNull { it.id == trackId }
        if (trackId != -1 && selectedTrack != null) {
            preferencesStore?.let { store ->
                TrackPreferenceManager.setPreferredAudio(store, selectedTrack.name)
            }
        }
        refreshTracks()
    }

    fun selectSubtitleTrack(trackId: Int) {
        userSelectedSubtitleId = trackId
        mediaEngine.selectSubtitleTrack(trackId)
        preferencesStore?.let { store ->
            if (trackId == -1) {
                TrackPreferenceManager.disableSubtitles(store)
            } else {
                val selectedTrack = _uiState.value.subtitleTracks.firstOrNull { it.id == trackId }
                    ?: mediaEngine.readTrackTelemetry().subtitleTracks.firstOrNull { it.id == trackId }
                if (selectedTrack != null) {
                    TrackPreferenceManager.setPreferredSubtitle(store, selectedTrack.name)
                } else {
                    TrackPreferenceManager.setSubtitlesEnabled(store, true)
                }
            }
        }
        refreshTracks()
    }

    fun adjustAudioDelay(delayUs: Long) {
        val clamped = mediaEngine.setAudioDelay(delayUs)
        _uiState.update { it.copy(audioDelayUs = clamped) }
        currentFile?.rawPath?.let { path ->
            videoDb.saveDelays(path, clamped, _uiState.value.subtitleDelayUs)
            triggerPlaybackSync(force = true)
        }
    }

    fun adjustSubtitleDelay(delayUs: Long) {
        val clamped = mediaEngine.setSubtitleDelay(delayUs)
        _uiState.update { it.copy(subtitleDelayUs = clamped) }
        currentFile?.rawPath?.let { path ->
            videoDb.saveDelays(path, _uiState.value.audioDelayUs, clamped)
            triggerPlaybackSync(force = true)
        }
    }

    fun setControlsVisible(visible: Boolean) {
        _uiState.update { it.copy(areControlsVisible = visible) }
    }

    fun toggleControls() {
        _uiState.update { it.copy(areControlsVisible = !it.areControlsVisible) }
    }

    fun closePlayer() {
        clearSessionState(stopEngine = true)
    }

    private fun clearSessionState(stopEngine: Boolean) {
        saveCurrentProgress()
        playJob?.cancel()
        progressJob?.cancel()
        upNextJob?.cancel()
        siblingDiscoveryJob?.cancel()
        cancelConnectionTimeout()
        lastKnownPositionMs = 0L
        autoRecoveryAttempted = false
        userPausedDuringRecovery = false
        if (stopEngine) {
            mediaEngine.releaseSession(MediaPlaybackOwner.VIDEO)
        } else {
            mediaEngine.clearVideoFrame()
        }
        _isPlayerOpen.value = false
        _currentStreamUrl.value = ""
        _uiState.value = VlcPlayerState(
            volumePercent = mediaEngine.volumePercent.value,
            isMuted = mediaEngine.isMuted.value,
            playbackSpeed = mediaEngine.playbackSpeed.value
        )
        currentFile = null
        currentSiblingVideos = emptyList()
        currentStreamBuilder = null
        pendingSidecarSubtitles = emptyList()
        attachedSidecarForPath = null
        userSelectedAudioId = null
        userSelectedSubtitleId = null
        hasAutoAppliedAudio = false
        hasAutoAppliedSubtitles = false
        lastAutoCheckedSubCount = -1
        mediaSessionManager?.clear()
    }

    private fun playSiblingEpisode(episodeItem: EpisodeItem) {
        val urlBuilder = currentStreamBuilder ?: return
        val file = episodeItem.file
        val parsed = episodeItem.parsed
        val cachedOmdb = omdbClient.getCachedForMedia(parsed, file.rawPath)
        playVideo(
            file = file,
            streamUrl = urlBuilder(file),
            title = parsed.getFormattedTitle(cachedOmdb?.title),
            resume = true,
            isSeries = currentIsSeries || parsed.isSeries,
            season = parsed.seasonNumber,
            episode = parsed.episodeNumber,
            siblingVideos = currentSiblingVideos,
            streamUrlProvider = urlBuilder
        )
    }

    private fun discoverSiblingsAndSubtitles(file: FileItem, isSeries: Boolean) {
        val tm = tokenManager ?: return
        val serverUri = tm.getServerUri().orEmpty()
        val token = tm.getAccessToken().orEmpty()
        if (serverUri.isBlank() || file.rawPath.isBlank()) return

        val parentDir = file.rawPath.substringBeforeLast('/', "").ifBlank { "/" }
        siblingDiscoveryJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val res = Fetcher.getInstance().getService(serverUri).listFiles(parentDir, "Bearer $token")
                if (!res.isSuccessful) return@launch
                val allSiblings = res.body().orEmpty()
                val videos = allSiblings.filter { !it.isDir && it.isVideo }
                val streamBuilder: (FileItem) -> String = { item -> item.buildStreamUrl(serverUri, token) }

                if (currentSiblingVideos.isEmpty() && videos.size > 1) {
                    currentSiblingVideos = videos
                    if (currentStreamBuilder == null) {
                        currentStreamBuilder = streamBuilder
                    }
                    val isSeriesFolder = isSeries || videos.any { MediaTitleParser.parse(it.name).isSeries }
                    val updatedEpisodes = buildEpisodePlaylist(file, videos, isSeriesFolder)
                    _uiState.update { it.copy(episodes = updatedEpisodes, isSeriesContext = isSeriesFolder) }
                    publishMediaSession()
                }

                if (pendingSidecarSubtitles.isEmpty()) {
                    val matchedSubs = findMatchingSubtitles(file, allSiblings)
                    if (matchedSubs.isNotEmpty()) {
                        pendingSidecarSubtitles = matchedSubs.map { it.name to streamBuilder(it) }
                        if (_uiState.value.isPlaying && currentFile?.rawPath == file.rawPath) {
                            attachFirstSidecarSubtitle(file.rawPath)
                        }
                    }
                }
            }
        }
    }

    private fun attachFirstSidecarSubtitle(rawPath: String) {
        if (attachedSidecarForPath == rawPath) return
        if (pendingSidecarSubtitles.isEmpty()) return
        val store = preferencesStore
        val preferredSub = if (store != null && TrackPreferenceManager.areSubtitlesEnabled(store)) {
            val prefLang = TrackPreferenceManager.getPreferredSubtitleLanguage(store)
            val prefRaw = TrackPreferenceManager.getPreferredSubtitleRawName(store)
            pendingSidecarSubtitles.firstOrNull { (name, _) ->
                (!prefRaw.isNullOrBlank() && name.equals(prefRaw, ignoreCase = true)) ||
                    (!prefLang.isNullOrBlank() && TrackPreferenceManager.normalizeLanguage(name) == prefLang)
            }
        } else {
            null
        }
        val chosenSub = preferredSub ?: pendingSidecarSubtitles.firstOrNull() ?: return
        attachedSidecarForPath = rawPath
        scope.launch {
            mediaEngine.attachSubtitleUri(chosenSub.second)
            _uiState.update { it.copy(loadedSidecarSubtitles = pendingSidecarSubtitles.map { sub -> sub.first }) }
            delay(350)
            refreshTracks()
        }
    }

    private fun buildEpisodePlaylist(
        current: FileItem,
        siblings: List<FileItem>,
        isSeries: Boolean
    ): List<EpisodeItem> {
        if (siblings.size <= 1) return emptyList()
        return siblings
            .filter { !it.isDir && it.isVideo }
            .map { item ->
                val parsed = MediaTitleParser.parse(item.name, isSeriesHint = isSeries)
                val meta = videoDb.get(item.rawPath)
                EpisodeItem(
                    file = item,
                    parsed = parsed,
                    isCurrent = item.rawPath == current.rawPath,
                    progressMs = meta?.positionMs ?: 0L,
                    durationMs = meta?.durationMs ?: 0L
                )
            }
            .sortedWith(
                compareBy<EpisodeItem>(
                    { it.parsed.seasonNumber ?: Int.MAX_VALUE },
                    { it.parsed.episodeNumber ?: Int.MAX_VALUE },
                    { it.file.name.lowercase() }
                )
            )
    }

    private fun refreshTracks() {
        val telemetry = mediaEngine.readTrackTelemetry()
        val (activeAudioId, activeSubId) = resolveAndApplyTrackSelection(telemetry)
        _uiState.update {
            it.copy(
                audioTracks = telemetry.audioTracks.map { track -> track.copy(isSelected = track.id == activeAudioId) },
                selectedAudioTrackId = activeAudioId,
                subtitleTracks = telemetry.subtitleTracks.map { track -> track.copy(isSelected = track.id == activeSubId) },
                selectedSubtitleTrackId = activeSubId
            )
        }
        refreshTechnicalDetails()
    }

    internal fun resolveAndApplyTrackSelection(telemetry: AudioTelemetrySnapshot): Pair<Int, Int> {
        val actualAudio = telemetry.audioTracks.filter { it.id != -1 }
        val actualSubs = telemetry.subtitleTracks.filter { it.id != -1 }
        val store = preferencesStore

        // 1. Audio track selection & persistence
        var activeAudioId = userSelectedAudioId
        if (activeAudioId != null) {
            if (actualAudio.any { it.id == activeAudioId }) {
                if (telemetry.selectedAudioTrackId != activeAudioId) {
                    mediaEngine.selectAudioTrack(activeAudioId)
                }
            } else {
                activeAudioId = telemetry.selectedAudioTrackId
            }
        } else if (!hasAutoAppliedAudio && actualAudio.isNotEmpty() && store != null) {
            val prefLang = TrackPreferenceManager.getPreferredAudioLanguage(store)
            val prefRaw = TrackPreferenceManager.getPreferredAudioRawName(store)
            val matchedAudio = TrackPreferenceManager.matchAudioTrack(actualAudio, prefLang, prefRaw)
            activeAudioId = if (matchedAudio != null) {
                if (telemetry.selectedAudioTrackId != matchedAudio.id) {
                    mediaEngine.selectAudioTrack(matchedAudio.id)
                }
                matchedAudio.id
            } else {
                telemetry.selectedAudioTrackId
            }
            hasAutoAppliedAudio = true
        } else {
            activeAudioId = telemetry.selectedAudioTrackId
        }

        // 2. Subtitle track selection & persistence
        var activeSubId = userSelectedSubtitleId
        if (activeSubId != null) {
            if (activeSubId == -1) {
                if (telemetry.selectedSubtitleTrackId != -1) {
                    mediaEngine.selectSubtitleTrack(-1)
                }
            } else if (actualSubs.any { it.id == activeSubId }) {
                if (telemetry.selectedSubtitleTrackId != activeSubId) {
                    mediaEngine.selectSubtitleTrack(activeSubId)
                }
            } else {
                activeSubId = telemetry.selectedSubtitleTrackId
            }
        } else if (store != null && TrackPreferenceManager.hasExplicitSubtitlePreference(store)) {
            if (!TrackPreferenceManager.areSubtitlesEnabled(store)) {
                if (telemetry.selectedSubtitleTrackId != -1) {
                    mediaEngine.selectSubtitleTrack(-1)
                }
                activeSubId = -1
                hasAutoAppliedSubtitles = true
            } else if (actualSubs.isNotEmpty() && (!hasAutoAppliedSubtitles || actualSubs.size != lastAutoCheckedSubCount)) {
                lastAutoCheckedSubCount = actualSubs.size
                val prefLang = TrackPreferenceManager.getPreferredSubtitleLanguage(store)
                val prefRaw = TrackPreferenceManager.getPreferredSubtitleRawName(store)
                val matchedSub = TrackPreferenceManager.matchSubtitleTrack(actualSubs, prefLang, prefRaw)
                activeSubId = if (matchedSub != null) {
                    if (telemetry.selectedSubtitleTrackId != matchedSub.id) {
                        mediaEngine.selectSubtitleTrack(matchedSub.id)
                    }
                    hasAutoAppliedSubtitles = true
                    matchedSub.id
                } else {
                    telemetry.selectedSubtitleTrackId
                }
            } else {
                activeSubId = telemetry.selectedSubtitleTrackId
            }
        } else {
            activeSubId = telemetry.selectedSubtitleTrackId
            if (actualSubs.isNotEmpty()) {
                hasAutoAppliedSubtitles = true
            }
        }

        return activeAudioId to activeSubId
    }

    private fun startVideoProgressMonitor(
        file: FileItem,
        title: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                if (!_isPlayerOpen.value) break
                val (pos, dur) = mediaEngine.pollPositionAndDuration()
                if (pos > 0L) {
                    lastKnownPositionMs = pos
                }
                _uiState.update {
                    it.copy(
                        currentPositionMs = pos,
                        durationMs = dur,
                        volumePercent = mediaEngine.volumePercent.value,
                        isMuted = mediaEngine.isMuted.value
                    )
                }
                refreshTechnicalDetails()
                publishMediaSession()
                if (dur > 0L && pos > 0L) {
                    videoDb.saveProgress(
                        rawPath = file.rawPath,
                        positionMs = pos,
                        durationMs = dur,
                        mediaType = currentVideoMediaType,
                        title = currentVideoTitle.ifBlank { title },
                        subtitle = currentVideoMetaSubtitle,
                        artworkHint = currentVideoMetaArtworkUrl,
                        fileSize = file.size
                    )
                    recentPlaybackManager?.updateProgress(file.rawPath, pos, dur, persist = false)
                    triggerPlaybackSync(force = false)
                    val pct = pos.toDouble() / dur.toDouble()
                    if (!hasAutoScrobbled50 && pct >= 0.50 && watchLibraryManager.isConfigured()) {
                        hasAutoScrobbled50 = true
                        val cachedOmdb = omdbClient.fetchMovieMetadata(file.name, file.rawPath, isSeries = isSeries)
                        val imdb = cachedOmdb?.imdbId?.takeIf { it.isNotBlank() && it != "NOT_FOUND" }
                        if (imdb != null && !watchLibraryManager.isNeverAdd(imdb, cachedOmdb.title)) {
                            watchLibraryManager.scrobble(
                                imdbId = imdb,
                                type = if (isSeries) "series" else "movie",
                                title = cachedOmdb.title.ifBlank { title },
                                season = season,
                                episode = episode
                            )
                        }
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun saveCurrentProgress(forceSync: Boolean = true, explicitPositionMs: Long? = null) {
        val file = currentFile ?: return
        val state = _uiState.value
        val savePos = explicitPositionMs ?: state.currentPositionMs
        if (state.durationMs > 0L && savePos > 0L) {
            videoDb.saveProgress(
                rawPath = file.rawPath,
                positionMs = savePos,
                durationMs = state.durationMs,
                mediaType = currentVideoMediaType,
                title = currentVideoTitle.ifBlank { state.title },
                subtitle = currentVideoMetaSubtitle,
                artworkHint = currentVideoMetaArtworkUrl,
                fileSize = file.size
            )
            recentPlaybackManager?.updateProgress(file.rawPath, savePos, state.durationMs, persist = true)
            triggerPlaybackSync(force = forceSync)
        }
    }

    private fun triggerPlaybackSync(force: Boolean) {
        val sync = statsSyncManager
        val ws = liveStatsWsClient
        if (sync == null && ws == null) return
        val now = System.currentTimeMillis()
        if (!force && (now - lastPlaybackSyncAtMs) < 15_000L) return
        lastPlaybackSyncAtMs = now
        val rawPath = currentFile?.rawPath ?: return
        videoDb.get(rawPath)?.let { meta ->
            ws?.sendPlaybackProgress(meta)
        }
        if (sync != null) {
            scope.launch(Dispatchers.IO) {
                sync.syncPlaybackProgress()
            }
        }
    }

    private fun buildVideoSessionSubtitle(
        isSeries: Boolean,
        seasonNumber: Int?,
        omdb: OmdbMediaItem?
    ): String {
        val parts = mutableListOf<String>()
        if (isSeries) {
            parts.add("Season ${seasonNumber ?: 1}")
        }
        omdb?.year?.takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }?.let { parts.add(it) }
        omdb?.rating?.takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }?.let { parts.add("★ $it") }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else "Aaxion Video"
    }

    private fun publishMediaSession() {
        val manager = mediaSessionManager ?: return
        val state = _uiState.value
        if (!_isPlayerOpen.value || state.title.isBlank()) {
            manager.clear()
            return
        }
        val livePos = mediaEngine.currentTimeMs(state.currentPositionMs)
        val volFraction = if (state.isMuted) 0.0 else (state.volumePercent / 100.0).coerceIn(0.0, 1.5)

        manager.update(
            MediaSessionMetadata(
                title = state.title,
                subtitle = currentVideoMetaSubtitle,
                album = currentVideoMetaAlbum,
                durationMs = state.durationMs,
                positionMs = livePos,
                artworkUrl = currentVideoMetaArtworkUrl,
                isPlaying = state.isPlaying,
                speed = state.playbackSpeed,
                trackId = state.rawPath.ifBlank { state.title },
                isActive = true,
                volumeFraction = volFraction,
                canGoNext = state.hasNextEpisode,
                canGoPrevious = state.hasPreviousEpisode,
                shuffle = false,
                repeatOne = false
            )
        )
    }
}

internal const val DESKTOP_STREAM_RECOVERY_TIMEOUT_MS = 10_000L

internal fun isGenuineCompletionPosition(
    currentPositionMs: Long,
    durationMs: Long
): Boolean {
    if (durationMs <= 0L) return false
    val nearEndThreshold = (durationMs - 15_000L).coerceAtLeast((durationMs * 0.92).toLong())
    return currentPositionMs >= nearEndThreshold
}

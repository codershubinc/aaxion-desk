package com.codershubinc.aaxion_desk.platform.media.music

import com.codershubinc.aaxion_desk.core.media.music.*
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.platform.media.engine.MediaPlaybackOwner
import com.codershubinc.aaxion_desk.core.media.mediasession.DesktopMediaSessionManager
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionCallbacks
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionMetadata
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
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
import kotlin.math.abs

/**
 * Dedicated controller for Music playback, queue/shuffle/repeat progression,
 * Immersive Stage state, audio stream telemetry, and MPRIS2 media session integration.
 * Delegates low-level LibVLC transport to the shared [AaxionMediaEngine].
 */
class MusicPlayerController(
    private val mediaEngine: AaxionMediaEngine,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val mediaSessionManager: DesktopMediaSessionManager? = null,
    private val sessionTracker: MusicSessionTracker? = null,
    private val statsSyncManager: StatsSyncManager? = null,
    private val liveStatsWsClient: LiveStatsWsClient? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val queueHandler = MusicQueueHandler()

    private val _uiState = MutableStateFlow(MusicPlayerState())
    val uiState: StateFlow<MusicPlayerState> = _uiState.asStateFlow()

    private var playJob: Job? = null
    private var progressJob: Job? = null
    private var autoAdvanceJob: Job? = null
    private var lastQueueProgressSyncAt: Long = 0L
    private var lastQueueCursorWsSentAt: Long = 0L
    private var seekGuardTargetMs: Long = -1L
    private var seekGuardUntilElapsedMs: Long = 0L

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
                val snap = sessionTracker?.onStateChanged(
                    isPlaying = true,
                    isBuffering = false,
                    durationMs = _uiState.value.durationMs
                )
                refreshAudioTelemetry()
                publishMediaSession()
                pushLiveTick(playbackStatus = "Playing", snapshot = snap, force = true)
            }

            override fun onPaused(owner: MediaPlaybackOwner) {
                if (!_uiState.value.isActive) return
                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                val snap = sessionTracker?.onStateChanged(
                    isPlaying = false,
                    isBuffering = false,
                    durationMs = _uiState.value.durationMs,
                    forceFlush = true
                )
                if (snap?.flushedToDb == true || snap?.crossedPlayThreshold == true) {
                    emitSessionDeltaAndTriggerSync(snap.toRecord(nowMsProvider()))
                }
                persistQueueProgressNow(force = true, sendCursor = true)
                publishMediaSession()
                pushLiveTick(playbackStatus = "Paused", snapshot = snap, force = true)
            }

            override fun onBuffering(owner: MediaPlaybackOwner, isBuffering: Boolean) {
                if (!_uiState.value.isActive) return
                _uiState.update { it.copy(isBuffering = isBuffering) }
                sessionTracker?.onStateChanged(
                    isPlaying = _uiState.value.isPlaying,
                    isBuffering = isBuffering,
                    durationMs = _uiState.value.durationMs
                )
            }

            override fun onFinished(owner: MediaPlaybackOwner) {
                val curr = _uiState.value
                if (!curr.isActive) return
                persistQueueProgressNow(force = true)
                val repeatSingle = curr.isRepeat && curr.queue.size <= 1
                if (repeatSingle) {
                    val item = curr.activeTrack
                    if (item != null) {
                        val (completedRec, _) = sessionTracker?.onLoopRestart(item, curr.durationMs) ?: (null to null)
                        if (completedRec != null) {
                            emitSessionDeltaAndTriggerSync(completedRec)
                        }
                    }
                    autoAdvanceJob?.cancel()
                    autoAdvanceJob = scope.launch(Dispatchers.Default) {
                        delay(100L)
                        val latest = _uiState.value
                        if (!latest.isActive) return@launch
                        val currentUrl = latest.streamUrl
                        if (currentUrl.isNotBlank()) {
                            withContext(Dispatchers.IO) {
                                mediaEngine.playStream(MediaPlaybackOwner.MUSIC, currentUrl)
                            }
                        }
                    }
                    return
                }
                val finishedRec = sessionTracker?.finishSession(markCompleted = true)
                if (finishedRec != null) {
                    emitSessionDeltaAndTriggerSync(finishedRec)
                }
                if (curr.hasNext) {
                    // Dispatch off LibVLC's native callback thread so Ended state settles cleanly.
                    autoAdvanceJob?.cancel()
                    autoAdvanceJob = scope.launch(Dispatchers.Default) {
                        delay(100L)
                        val latest = _uiState.value
                        if (!latest.isActive) return@launch
                        playNext()
                    }
                    return
                }
                _uiState.update { it.copy(isPlaying = false, isBuffering = false, isEnded = true) }
                publishMediaSession()
                pushLiveTick(playbackStatus = "Stopped", snapshot = null, force = true)
            }

            override fun onError(owner: MediaPlaybackOwner, message: String) {
                if (!_uiState.value.isActive) return
                sessionTracker?.finishSession(markCompleted = false)?.let {
                    emitSessionDeltaAndTriggerSync(it)
                }
                _uiState.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = message) }
                mediaSessionManager?.clear()
                pushLiveTick(playbackStatus = "Stopped", snapshot = null, force = true)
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
        imagePath: String = "",
        subsPath: String = "",
        ytUri: String = "",
        isLibraryTrack: Boolean = true,
        queueLabel: String = "Music Queue"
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
            imagePath = imagePath,
            subsPath = subsPath,
            ytUri = ytUri,
            isLibraryTrack = isLibraryTrack
        )
        playQueue(
            items = listOf(single),
            startIndex = 0,
            shuffle = false,
            allowInitialShuffle = true,
            initialPositionMs = 0L,
            queueLabel = queueLabel
        )
    }

    fun playQueue(
        items: List<AudioQueueItem>,
        startIndex: Int = 0,
        shuffle: Boolean = _uiState.value.isShuffle,
        allowInitialShuffle: Boolean = true,
        initialPositionMs: Long = 0L,
        queueLabel: String = _uiState.value.queueLabel.ifBlank { "Music Queue" }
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
        startTrackPlayback(
            item = item,
            snap = snap,
            initialPositionMs = initialPositionMs,
            queueLabel = queueLabel
        )
        saveFullQueueSession(positionMs = initialPositionMs.coerceAtLeast(0L))
    }

    fun resumeSavedQueue(
        session: SavedAudioQueueSession,
        serverUri: String,
        token: String
    ) {
        if (session.items.isEmpty()) return
        val cleanBase = serverUri.trim().trimEnd('/')
        val rebuilt = session.items.map { track ->
            val streamUrl = when {
                track.isLibraryTrack && track.id != null && cleanBase.isNotBlank() ->
                    AaxionUrlBuilder.buildMusicStreamUrl(cleanBase, track.id!!, token)
                cleanBase.isNotBlank() ->
                    AaxionUrlBuilder.buildStreamUrl(cleanBase, track.rawPath, token)
                else -> track.rawPath
            }
            val artworkUrl = when {
                track.imagePath.isNotBlank() && cleanBase.isNotBlank() ->
                    AaxionUrlBuilder.buildMusicArtworkUrl(cleanBase, track.imagePath, token).takeIf { it.isNotBlank() }
                else -> track.artworkUrl
            }
            val resolvedArtist = track.artist.ifBlank { "Unknown Artist" }
            val resolvedAlbum = track.album.ifBlank { "Single" }
            AudioQueueItem(
                id = track.id,
                title = track.title,
                subtitle = "$resolvedArtist • $resolvedAlbum",
                streamUrl = streamUrl,
                rawPath = track.rawPath,
                artworkUrl = artworkUrl,
                durationMs = track.durationMs,
                artist = track.artist,
                album = track.album,
                fileSize = track.size,
                imagePath = track.imagePath,
                subsPath = track.subsPath,
                ytUri = track.ytUri,
                isLibraryTrack = track.isLibraryTrack
            )
        }
        val targetIndex = session.currentIndex.coerceIn(0, rebuilt.lastIndex)
        val activeDur = session.durationMs.takeIf { it > 0L } ?: rebuilt[targetIndex].durationMs
        val targetPos = if (session.positionMs > 0L && (activeDur <= 0L || session.positionMs < activeDur)) {
            session.positionMs
        } else {
            0L
        }
        playQueue(
            items = rebuilt,
            startIndex = targetIndex,
            shuffle = session.isShuffled,
            allowInitialShuffle = false,
            initialPositionMs = targetPos,
            queueLabel = session.queueLabel.ifBlank { "Music Queue" }
        )
    }

    fun enqueuePlayNext(item: AudioQueueItem) {
        val hadActive = _uiState.value.isActive && _uiState.value.queue.isNotEmpty()
        if (!hadActive) {
            playQueue(items = listOf(item), startIndex = 0, allowInitialShuffle = false)
            return
        }
        val snap = queueHandler.enqueuePlayNext(item)
        _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
        saveFullQueueSession()
        publishMediaSession()
    }

    fun enqueueAddToEnd(item: AudioQueueItem) {
        val hadActive = _uiState.value.isActive && _uiState.value.queue.isNotEmpty()
        if (!hadActive) {
            playQueue(items = listOf(item), startIndex = 0, allowInitialShuffle = false)
            return
        }
        val snap = queueHandler.enqueueAddToEnd(item)
        _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
        saveFullQueueSession()
        publishMediaSession()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val snap = queueHandler.moveQueueItem(fromIndex, toIndex)
        _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
        saveFullQueueSession()
        publishMediaSession()
    }

    fun removeQueueItem(index: Int) {
        val currentIdx = _uiState.value.queueIndex
        val snap = queueHandler.removeQueueItem(index)
        if (snap.queue.isEmpty()) {
            stop()
            return
        }
        val activeTrack = snap.activeTrack
        if (index == currentIdx && activeTrack != null) {
            playJob?.cancel()
            progressJob?.cancel()
            autoAdvanceJob?.cancel()
            mediaEngine.acquireSession(MediaPlaybackOwner.MUSIC)
            startTrackPlayback(activeTrack, snap)
            saveFullQueueSession(positionMs = 0L)
            return
        }
        _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
        saveFullQueueSession()
        publishMediaSession()
    }

    fun playQueueItemNext(index: Int) {
        val snap = queueHandler.playQueueItemNext(index)
        _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
        saveFullQueueSession()
        publishMediaSession()
    }

    fun playNext() {
        val prevQueue = _uiState.value.queue
        val snap = queueHandler.advanceNext() ?: return
        val item = snap.activeTrack ?: return
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        mediaEngine.acquireSession(MediaPlaybackOwner.MUSIC)
        startTrackPlayback(item, snap)
        if (snap.queue != prevQueue) {
            saveFullQueueSession(positionMs = 0L)
        } else {
            persistQueueProgressNow(force = true, sendCursor = true)
        }
    }

    fun playPrevious() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        if (state.currentPositionMs > 3000L) {
            seekTo(0L)
            return
        }
        val prevQueue = state.queue
        val snap = queueHandler.stepPrevious() ?: return
        val item = snap.activeTrack ?: return
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        mediaEngine.acquireSession(MediaPlaybackOwner.MUSIC)
        startTrackPlayback(item, snap)
        if (snap.queue != prevQueue) {
            saveFullQueueSession(positionMs = 0L)
        } else {
            persistQueueProgressNow(force = true, sendCursor = true)
        }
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
        seekGuardTargetMs = clamped
        seekGuardUntilElapsedMs = nowMsProvider() + SEEK_GUARD_DURATION_MS
        _uiState.update { it.copy(currentPositionMs = clamped) }
        persistQueueProgressNow(force = true, sendCursor = true)
        publishMediaSession()
        mediaSessionManager?.notifySeeked(clamped)
        pushLiveTick(
            playbackStatus = if (_uiState.value.isPlaying) "Playing" else "Paused",
            snapshot = sessionTracker?.currentSnapshot(),
            force = true
        )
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
        saveFullQueueSession()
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
        persistQueueProgressNow(force = true)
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
        if (_uiState.value.isActive && snap.queue.isNotEmpty()) {
            saveFullQueueSession()
        }
    }

    private fun clearSessionState(stopEngine: Boolean) {
        val finalized = sessionTracker?.finishSession(markCompleted = false)
        if (finalized != null) {
            emitSessionDeltaAndTriggerSync(finalized)
        }
        pushLiveTick(playbackStatus = "Stopped", snapshot = null, force = true)
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        seekGuardTargetMs = -1L
        seekGuardUntilElapsedMs = 0L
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

    private fun startTrackPlayback(
        item: AudioQueueItem,
        snap: MusicQueueHandler.QueueSnapshot,
        initialPositionMs: Long = 0L,
        queueLabel: String = _uiState.value.queueLabel.ifBlank { "Music Queue" }
    ) {
        val safeStartPos = initialPositionMs.coerceAtLeast(0L)
        if (safeStartPos > 0L) {
            seekGuardTargetMs = safeStartPos
            seekGuardUntilElapsedMs = nowMsProvider() + STARTUP_SEEK_GUARD_DURATION_MS
        } else {
            seekGuardTargetMs = -1L
            seekGuardUntilElapsedMs = 0L
        }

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
            imagePath = item.imagePath,
            subsPath = item.subsPath,
            ytUri = item.ytUri,
            trackId = item.id,
            isLibraryTrack = item.isLibraryTrack,
            queueLabel = queueLabel.ifBlank { "Music Queue" },
            currentPositionMs = safeStartPos,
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
        val prevFinalized = sessionTracker?.finishSession(markCompleted = false)
        if (prevFinalized != null) {
            emitSessionDeltaAndTriggerSync(prevFinalized)
        }
        sessionTracker?.startSession(item = item, isPlaying = true, isBuffering = true)

        playJob = scope.launch(Dispatchers.Default) {
            val started = withContext(Dispatchers.IO) {
                mediaEngine.playStream(
                    owner = MediaPlaybackOwner.MUSIC,
                    streamUrl = item.streamUrl,
                    startPositionMs = safeStartPos
                )
            }
            if (started) {
                startProgressMonitor(item)
            }
        }
    }

    internal fun resolvePolledPositionMs(nativePosMs: Long, nowMs: Long = nowMsProvider()): Long {
        val guardTarget = seekGuardTargetMs
        if (guardTarget >= 0L) {
            val reachedTarget = abs(nativePosMs - guardTarget) <= 2_000L
            if (reachedTarget || nowMs >= seekGuardUntilElapsedMs) {
                seekGuardTargetMs = -1L
                seekGuardUntilElapsedMs = 0L
                return nativePosMs.coerceAtLeast(0L)
            }
            return guardTarget
        }
        return nativePosMs.coerceAtLeast(0L)
    }

    private fun saveFullQueueSession(positionMs: Long = _uiState.value.currentPositionMs) {
        val manager = recentPlaybackManager ?: return
        val snap = queueHandler.current()
        if (snap.queue.isEmpty()) return
        val activeIdx = snap.queueIndex.coerceIn(0, snap.queue.lastIndex)
        val state = _uiState.value
        val activeDur = state.durationMs.takeIf { it > 0L } ?: snap.queue[activeIdx].durationMs
        val savedItems = snap.queue.map { item ->
            SavedAudioQueueTrack(
                id = item.id,
                title = item.title,
                artist = item.artist,
                album = item.album,
                durationMs = item.durationMs,
                imagePath = item.imagePath,
                artworkUrl = item.artworkUrl,
                rawPath = item.rawPath,
                size = item.fileSize,
                ytUri = item.ytUri,
                subsPath = item.subsPath,
                isLibraryTrack = item.isLibraryTrack
            )
        }
        val session = SavedAudioQueueSession(
            queueLabel = state.queueLabel.ifBlank { "Music Queue" },
            currentIndex = activeIdx,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = activeDur.coerceAtLeast(0L),
            isShuffled = snap.isShuffle,
            items = savedItems
        )
        manager.saveAudioQueueSession(session)
        lastQueueProgressSyncAt = nowMsProvider()
        val rev = statsSyncManager?.getLocalQueueRevision() ?: 0L
        val sentWs = liveStatsWsClient?.sendQueueReplace(session, rev) ?: false
        if (!sentWs && statsSyncManager != null) {
            scope.launch(Dispatchers.IO) {
                statsSyncManager.syncQueueStructure(session)
            }
        }
    }

    private fun persistQueueProgressNow(force: Boolean, sendCursor: Boolean = false) {
        val manager = recentPlaybackManager ?: return
        val state = _uiState.value
        if (!state.isActive || state.queue.isEmpty()) return
        val nowMs = nowMsProvider()
        if (force || (nowMs - lastQueueProgressSyncAt) >= PROGRESS_SYNC_INTERVAL_MS) {
            lastQueueProgressSyncAt = nowMs
            manager.updateAudioQueueProgress(
                index = state.queueIndex,
                positionMs = state.currentPositionMs.coerceAtLeast(0L),
                durationMs = state.durationMs.coerceAtLeast(0L)
            )
        }
        val shouldSendCursor = sendCursor ||
            (state.isPlaying && (nowMs - lastQueueCursorWsSentAt) >= QUEUE_CURSOR_INTERVAL_MS)
        if (shouldSendCursor) {
            val ws = liveStatsWsClient ?: return
            lastQueueCursorWsSentAt = nowMs
            ws.sendQueueCursor(
                revision = statsSyncManager?.getLocalQueueRevision() ?: 0L,
                currentIndex = state.queueIndex,
                positionMs = state.currentPositionMs.coerceAtLeast(0L),
                durationMs = state.durationMs.coerceAtLeast(0L),
                isShuffled = state.isShuffle,
                updatedAtMs = nowMs
            )
        }
    }

    private fun startProgressMonitor(item: AudioQueueItem) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                if (!_uiState.value.isActive) break
                val (rawPos, dur) = mediaEngine.pollPositionAndDuration(item.durationMs)
                val pos = resolvePolledPositionMs(rawPos)
                val prevDur = _uiState.value.durationMs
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
                val durationJustResolved = dur > 0L && prevDur <= 0L
                val prevPos = snap.currentPositionMs
                if (snap.isRepeat && snap.queue.size <= 1 && dur >= 15_000L && prevPos > dur - 5_000L && pos < 3_000L) {
                    val (completedRec, _) = sessionTracker?.onLoopRestart(item, dur) ?: (null to null)
                    if (completedRec != null) {
                        emitSessionDeltaAndTriggerSync(completedRec)
                    }
                }
                val trackerSnap = sessionTracker?.tick(durationMs = dur)
                if (trackerSnap != null && (trackerSnap.crossedPlayThreshold || trackerSnap.flushedToDb)) {
                    emitSessionDeltaAndTriggerSync(trackerSnap.toRecord(nowMsProvider()))
                }
                if (snap.isPlaying && !snap.isBuffering) {
                    pushLiveTick(playbackStatus = "Playing", snapshot = trackerSnap, force = false)
                }
                persistQueueProgressNow(force = durationJustResolved)
                publishMediaSession()
                delay(500L)
            }
        }
    }

    companion object {
        private const val PROGRESS_SYNC_INTERVAL_MS = 3_000L
        private const val QUEUE_CURSOR_INTERVAL_MS = 15_000L
        private const val SEEK_GUARD_DURATION_MS = 800L
        private const val STARTUP_SEEK_GUARD_DURATION_MS = 1_500L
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

    private fun pushLiveTick(
        playbackStatus: String,
        snapshot: MusicSessionTracker.ActiveSessionSnapshot?,
        force: Boolean
    ) {
        val ws = liveStatsWsClient ?: return
        val state = _uiState.value
        val activeSessionId = snapshot?.sessionId ?: sessionTracker?.currentSessionId().orEmpty()
        ws.sendLiveTick(
            sessionId = activeSessionId,
            playbackStatus = playbackStatus,
            title = state.title,
            artists = SongKeyHelper.splitArtists(state.artist),
            album = state.album,
            trackId = state.trackId ?: 0L,
            positionMs = state.currentPositionMs,
            durationMs = state.durationMs,
            listenedMs = snapshot?.listenedMs ?: 0L,
            sourceApp = "aaxion_desk",
            force = force
        )
    }

    private fun emitSessionDeltaAndTriggerSync(record: LocalPlaySessionRecord) {
        liveStatsWsClient?.sendSessionDelta(record)
        statsSyncManager?.let { sync ->
            scope.launch(Dispatchers.IO) {
                sync.syncMusicStats()
            }
        }
    }

    private fun MusicSessionTracker.ActiveSessionSnapshot.toRecord(updatedAtMs: Long): LocalPlaySessionRecord =
        LocalPlaySessionRecord(
            sessionId = sessionId,
            songKey = songKey,
            trackId = trackId,
            rawPath = rawPath,
            title = title,
            artists = artists,
            album = album,
            sourceApp = sourceApp,
            startedAtMs = startedAtMs,
            dateLocal = dateLocal,
            tzOffsetMin = tzOffsetMin,
            listenedMs = listenedMs,
            durationMs = durationMs,
            countedPlay = countedPlay,
            completed = completed,
            dirty = true,
            updatedAtMs = updatedAtMs
        )
}

package com.codershubinc.aaxion_desk.platform.media.music

import com.codershubinc.aaxion_desk.core.media.music.*
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.core.model.RemoteQueueAction
import com.codershubinc.aaxion_desk.core.model.RemoteQueueCursor
import com.codershubinc.aaxion_desk.core.model.RemoteVolumeSync
import com.codershubinc.aaxion_desk.core.model.SyncedAudioQueueDto
import com.codershubinc.aaxion_desk.core.model.toSavedAudioQueueSession
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.roundToInt
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.platform.media.engine.MediaPlaybackOwner
import com.codershubinc.aaxion_desk.core.media.mediasession.DesktopMediaSessionManager
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionCallbacks
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaSessionMetadata
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import java.util.concurrent.atomic.AtomicLong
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
    private val tokenManager: TokenManager? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val tokenRefreshAction: (serverUri: String) -> Boolean = { serverUri ->
        HttpClientFactory.currentRefreshAction?.invoke(serverUri) ?: false
    },
    private val offlineCacheManager: MusicOfflineCacheManager? = MusicOfflineCacheManager.instance
) {
    private val queueHandler = MusicQueueHandler()

    private val _uiState = MutableStateFlow(MusicPlayerState())
    val uiState: StateFlow<MusicPlayerState> = _uiState.asStateFlow()

    private var playJob: Job? = null
    private var progressJob: Job? = null
    private var volumeDebounceJob: Job? = null
    private val gson = Gson()
    private var autoAdvanceJob: Job? = null
    private var autoRetryJob: Job? = null
    private var autoRetryAttempt: Int = 0
    private var lastKnownPositionMs: Long = 0L
    private var userPausedExplicitly: Boolean = false
    private var lastQueueProgressSyncAt: Long = 0L
    private var lastQueueCursorWsSentAt: Long = 0L
    private var seekGuardTargetMs: Long = -1L
    private var seekGuardUntilElapsedMs: Long = 0L
    private val playbackGeneration = AtomicLong(0L)
    @Volatile
    private var activeRangeFetcher: RangeByteCacheFetcher? = null
    @Volatile
    private var activeProxySessionId: String? = null
    @Volatile
    private var activeProxyUrl: String? = null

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
                autoRetryJob?.cancel()
                autoRetryJob = null
                autoRetryAttempt = 0
                userPausedExplicitly = false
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
                userPausedExplicitly = true
                autoRetryJob?.cancel()
                autoRetryJob = null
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
                val livePos = mediaEngine.currentTimeMs(curr.currentPositionMs).coerceAtLeast(lastKnownPositionMs)
                val isHttp = curr.streamUrl.startsWith("http://") || curr.streamUrl.startsWith("https://")
                if (!userPausedExplicitly &&
                    !curr.isRepeat &&
                    isPrematureAudioCompletion(livePos, curr.durationMs, isHttp) &&
                    autoRetryAttempt < 2 &&
                    scheduleAudioAutoRetry(resumePosMs = livePos, reason = "premature completion at ${livePos}ms")
                ) {
                    return
                }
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
                        val currentUrl = activeProxyUrl ?: latest.streamUrl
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
                val curr = _uiState.value
                val resumePos = mediaEngine.currentTimeMs(curr.currentPositionMs)
                    .coerceAtLeast(lastKnownPositionMs)
                    .coerceAtLeast(0L)
                val isHttp = curr.streamUrl.startsWith("http://") || curr.streamUrl.startsWith("https://")
                if (!userPausedExplicitly &&
                    isHttp &&
                    scheduleAudioAutoRetry(resumePosMs = resumePos, reason = message)
                ) {
                    return
                }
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
        cancelPlaybackJobs(resetRetryState = true)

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
        val restartUrl = activeProxyUrl ?: state.streamUrl
        mediaEngine.togglePlayPause(restartStreamUrl = restartUrl, isEnded = state.isEnded)
        if (state.isEnded && restartUrl.isNotBlank()) {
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

    fun setVolume(percent: Int, broadcastSync: Boolean = true) {
        mediaEngine.setVolume(percent)
        val clampedPct = mediaEngine.volumePercent.value
        _uiState.update {
            it.copy(
                volumePercent = clampedPct,
                isMuted = mediaEngine.isMuted.value
            )
        }
        publishMediaSession()
        if (broadcastSync) {
            volumeDebounceJob?.cancel()
            volumeDebounceJob = scope.launch {
                delay(120L)
                liveStatsWsClient?.sendVolumeSync(
                    action = "vol_set",
                    volume = clampedPct.coerceIn(0, 100) / 100f
                )
            }
        }
    }

    fun toggleMute(broadcastSync: Boolean = true) {
        mediaEngine.toggleMute()
        val nowMuted = mediaEngine.isMuted.value
        _uiState.update {
            it.copy(
                volumePercent = mediaEngine.volumePercent.value,
                isMuted = nowMuted
            )
        }
        publishMediaSession()
        if (broadcastSync) {
            liveStatsWsClient?.sendVolumeSync(
                action = if (nowMuted) "vol_mute" else "vol_unmute",
                muted = nowMuted
            )
        }
    }

    fun handleRemoteVolumeSync(cmd: RemoteVolumeSync) {
        when (cmd.action.lowercase()) {
            "vol_set" -> {
                val vol = cmd.volume ?: return
                setVolume((vol.coerceIn(0f, 1f) * 100f).roundToInt(), broadcastSync = false)
            }
            "vol_inc" -> {
                val current = _uiState.value.volumePercent / 100f
                val next = (current + cmd.step.coerceIn(0f, 1f)).coerceIn(0f, 1f)
                setVolume((next * 100f).roundToInt(), broadcastSync = false)
            }
            "vol_dec" -> {
                val current = _uiState.value.volumePercent / 100f
                val next = (current - cmd.step.coerceIn(0f, 1f)).coerceIn(0f, 1f)
                setVolume((next * 100f).roundToInt(), broadcastSync = false)
            }
            "vol_mute" -> if (!_uiState.value.isMuted) toggleMute(broadcastSync = false)
            "vol_unmute" -> if (_uiState.value.isMuted) toggleMute(broadcastSync = false)
            "vol_toggle_mute" -> toggleMute(broadcastSync = false)
        }
    }

    fun handleRemoteQueueReplace(dto: SyncedAudioQueueDto) {
        val session = dto.toSavedAudioQueueSession()
        if (session == null || session.items.isEmpty()) {
            stop()
            return
        }
        val items = session.items.map { track ->
            AudioQueueItem(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                subtitle = track.artist,
                rawPath = track.rawPath,
                streamUrl = track.rawPath,
                artworkUrl = track.imagePath,
                durationMs = track.durationMs,
                imagePath = track.imagePath,
                subsPath = track.subsPath,
                ytUri = track.ytUri,
                isLibraryTrack = track.isLibraryTrack
            )
        }
        val snap = queueHandler.startQueue(
            items = items,
            startIndex = session.currentIndex.coerceIn(0, items.lastIndex),
            shuffle = session.isShuffled,
            repeat = false,
            allowInitialShuffle = false
        )
        val target = snap.activeTrack ?: return
        if (_uiState.value.isPlaying) {
            startTrackPlayback(target, snap, initialPositionMs = session.positionMs, queueLabel = session.queueLabel.ifBlank { "Music Queue" })
        } else {
            _uiState.update {
                it.copy(
                    isActive = true,
                    title = target.title,
                    artist = target.artist,
                    album = target.album,
                    subtitle = target.subtitle,
                    rawPath = target.rawPath,
                    streamUrl = target.streamUrl,
                    artworkUrl = target.artworkUrl,
                    queueLabel = session.queueLabel.ifBlank { "Music Queue" },
                    currentPositionMs = session.positionMs,
                    durationMs = target.durationMs,
                    queue = snap.queue,
                    queueIndex = snap.queueIndex,
                    isShuffle = snap.isShuffle,
                    isRepeat = snap.isRepeat
                )
            }
        }
    }

    fun handleRemoteQueueCursor(cursor: RemoteQueueCursor) {
        val currentQueue = _uiState.value.queue
        if (cursor.currentIndex !in currentQueue.indices) return
        if (cursor.currentIndex == _uiState.value.queueIndex) return
        val snap = queueHandler.selectIndex(cursor.currentIndex)
        val target = snap.activeTrack ?: return
        startTrackPlayback(target, snap, initialPositionMs = cursor.positionMs)
    }

    fun handleRemoteQueueAction(action: RemoteQueueAction) {
        val payload = runCatching { JsonParser.parseString(action.payloadJson).asJsonObject }.getOrNull()
            ?: JsonObject()
        when (action.action.lowercase()) {
            "queue_move" -> {
                val fromIdx = payload.get("fromIndex")?.takeIf { it.isJsonPrimitive }?.asInt
                val toIdx = payload.get("toIndex")?.takeIf { it.isJsonPrimitive }?.asInt
                if (fromIdx != null && toIdx != null) {
                    moveQueueItem(fromIdx, toIdx)
                } else {
                    val idx = payload.get("index")?.takeIf { it.isJsonPrimitive }?.asInt ?: return
                    val dir = payload.get("direction")?.takeIf { it.isJsonPrimitive }?.asString?.lowercase()
                    val targetIdx = when (dir) {
                        "up" -> (idx - 1).coerceAtLeast(0)
                        "down" -> (idx + 1).coerceAtMost(_uiState.value.queue.lastIndex.coerceAtLeast(0))
                        else -> return
                    }
                    moveQueueItem(idx, targetIdx)
                }
            }
            "queue_play_next" -> {
                val trackEl = payload.get("track") ?: return
                val item = parseQueueItem(trackEl) ?: return
                enqueuePlayNext(item)
            }
            "queue_append" -> {
                val tracksEl = payload.getAsJsonArray("tracks") ?: return
                tracksEl.mapNotNull { parseQueueItem(it) }.forEach { enqueueAddToEnd(it) }
            }
            "queue_insert" -> {
                val idx = payload.get("index")?.takeIf { it.isJsonPrimitive }?.asInt ?: return
                val tracksEl = payload.getAsJsonArray("tracks") ?: return
                val items = tracksEl.mapNotNull { parseQueueItem(it) }
                if (items.isNotEmpty()) {
                    val snap = queueHandler.insertQueueItems(idx, items)
                    _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
                    saveFullQueueSession()
                }
            }
            "queue_remove" -> {
                val idx = payload.get("index")?.takeIf { it.isJsonPrimitive }?.asInt
                if (idx != null) {
                    removeQueueItem(idx)
                } else {
                    val itemId = payload.get("itemId")?.takeIf { it.isJsonPrimitive }?.asString ?: return
                    val matchedIdx = _uiState.value.queue.indexOfFirst { it.id.toString() == itemId }
                    if (matchedIdx >= 0) removeQueueItem(matchedIdx)
                }
            }
            "queue_clear" -> {
                val keepCurrent = payload.get("keepCurrent")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                val snap = queueHandler.clearQueue(keepCurrent)
                if (!keepCurrent || snap.queue.isEmpty()) {
                    stop()
                } else {
                    _uiState.update { it.copy(queue = snap.queue, queueIndex = snap.queueIndex) }
                    saveFullQueueSession()
                }
            }
            "queue_jump" -> {
                val idx = payload.get("index")?.takeIf { it.isJsonPrimitive }?.asInt
                    ?: payload.get("itemId")?.takeIf { it.isJsonPrimitive }?.asString?.let { id ->
                        _uiState.value.queue.indexOfFirst { it.id.toString() == id }.takeIf { it >= 0 }
                    }
                    ?: return
                val snap = queueHandler.selectIndex(idx)
                val target = snap.activeTrack ?: return
                startTrackPlayback(target, snap, initialPositionMs = 0L)
            }
            "queue_shuffle" -> {
                val enabled = payload.get("enabled")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: return
                setShuffle(enabled)
            }
            "queue_repeat" -> {
                val mode = payload.get("mode")?.takeIf { it.isJsonPrimitive }?.asString?.lowercase() ?: return
                setRepeat(mode == "one" || mode == "all")
            }
        }
    }

    private fun parseQueueItem(el: com.google.gson.JsonElement): AudioQueueItem? =
        runCatching { gson.fromJson(el, AudioQueueItem::class.java) }.getOrNull()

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
        playbackGeneration.incrementAndGet()
        cancelPlaybackJobs(resetRetryState = true)
        closeActiveRangeSession()
        lastKnownPositionMs = 0L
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

    private fun closeActiveRangeSession() {
        LocalRangeHttpProxy.shared.unregister(activeProxySessionId)
        runCatching { activeRangeFetcher?.close() }
        activeProxySessionId = null
        activeRangeFetcher = null
        activeProxyUrl = null
    }

    private fun startTrackPlayback(
        item: AudioQueueItem,
        snap: MusicQueueHandler.QueueSnapshot,
        initialPositionMs: Long = 0L,
        queueLabel: String = _uiState.value.queueLabel.ifBlank { "Music Queue" }
    ) {
        val generation = playbackGeneration.incrementAndGet()
        cancelPlaybackJobs(resetRetryState = false)
        closeActiveRangeSession()

        val safeStartPos = initialPositionMs.coerceAtLeast(0L)
        lastKnownPositionMs = safeStartPos
        userPausedExplicitly = false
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
            bufferedFraction = 0f,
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
            val prepared = withContext(Dispatchers.IO) {
                preparePlaybackWithRangeCache(item = item, generation = generation)
            } ?: return@launch
            if (playbackGeneration.get() != generation || !_uiState.value.isActive) return@launch

            val started = withContext(Dispatchers.IO) {
                mediaEngine.playStream(
                    owner = MediaPlaybackOwner.MUSIC,
                    streamUrl = prepared.engineUrl,
                    startPositionMs = safeStartPos
                )
            }
            if (playbackGeneration.get() != generation) return@launch
            if (started) {
                startProgressMonitor(prepared.item)
            }
        }
    }

    private data class PreparedPlayback(
        val item: AudioQueueItem,
        val engineUrl: String
    )

    private fun preparePlaybackWithRangeCache(
        item: AudioQueueItem,
        generation: Long
    ): PreparedPlayback? {
        if (playbackGeneration.get() != generation) return null
        val offlinePath = offlineCacheManager?.resolvePlayablePath(item.rawPath)
        if (!offlinePath.isNullOrBlank()) {
            val offlineArt = offlineCacheManager?.resolveLocalArtworkUri(item.rawPath)
            val resolvedItem = if (!offlineArt.isNullOrBlank() && item.artworkUrl.isNullOrBlank()) {
                item.copy(artworkUrl = offlineArt)
            } else {
                item
            }
            _uiState.update { state ->
                if (playbackGeneration.get() == generation && state.isActive) {
                    state.copy(
                        bufferedFraction = 1f,
                        artworkUrl = resolvedItem.artworkUrl ?: state.artworkUrl
                    )
                } else state
            }
            return PreparedPlayback(item = resolvedItem, engineUrl = offlinePath)
        }

        val url = item.streamUrl
        val isRemoteHttp = (url.startsWith("http://") || url.startsWith("https://")) &&
            !url.startsWith("http://127.0.0.1") &&
            !url.startsWith("http://localhost")
        if (!isRemoteHttp) {
            return PreparedPlayback(item = item, engineUrl = url)
        }

        val fetcher = RangeByteCacheFetcher(
            initialStreamUrl = url,
            durationHintMs = item.durationMs
        )
        var effectiveItem = item
        var warmResult = fetcher.warmUpInitialChunk()
        if (playbackGeneration.get() != generation) {
            runCatching { fetcher.close() }
            return null
        }

        if (warmResult is RangeWarmResult.HttpError && (warmResult.code == 401 || warmResult.code == 403)) {
            val serverUri = tokenManager?.getServerUri()?.trim()?.trimEnd('/').orEmpty()
            val refreshed = serverUri.isNotBlank() && runCatching { tokenRefreshAction(serverUri) }.getOrDefault(false)
            if (refreshed) {
                val updatedUrl = rebuildStreamUrlForRetry(item)
                effectiveItem = item.copy(streamUrl = updatedUrl)
                fetcher.updateStreamUrl(updatedUrl)
                _uiState.update { state ->
                    if (playbackGeneration.get() == generation && state.isActive) {
                        state.copy(streamUrl = updatedUrl)
                    } else state
                }
                warmResult = fetcher.warmUpInitialChunk()
                if (playbackGeneration.get() != generation) {
                    runCatching { fetcher.close() }
                    return null
                }
            }
        }

        if (warmResult is RangeWarmResult.Ready) {
            val fileName = effectiveItem.rawPath.substringAfterLast('/').ifBlank { effectiveItem.title }
            val (sessionId, proxyUrl) = LocalRangeHttpProxy.shared.register(fetcher, fileName = fileName)
            if (playbackGeneration.get() != generation) {
                LocalRangeHttpProxy.shared.unregister(sessionId)
                runCatching { fetcher.close() }
                return null
            }
            activeRangeFetcher = fetcher
            activeProxySessionId = sessionId
            activeProxyUrl = proxyUrl
            return PreparedPlayback(item = effectiveItem, engineUrl = proxyUrl)
        }

        runCatching { fetcher.close() }
        return PreparedPlayback(item = effectiveItem, engineUrl = effectiveItem.streamUrl)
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
                if (pos > 0L) {
                    lastKnownPositionMs = pos
                }
                val prevDur = _uiState.value.durationMs
                val snap = _uiState.value
                if (snap.sampleRateHz == 0 || snap.bitrateKbps == 0) {
                    refreshAudioTelemetry()
                }
                val fetcher = activeRangeFetcher
                val bufferedFraction = when {
                    fetcher == null && !offlineCacheManager?.resolvePlayablePath(item.rawPath).isNullOrBlank() -> 1f
                    fetcher != null && fetcher.totalLength > 0L && dur > 0L -> {
                        val approxBytePos = ((pos.toDouble() / dur.toDouble()).coerceIn(0.0, 1.0) * fetcher.totalLength.toDouble()).toLong()
                        fetcher.bufferedFraction(approxBytePos)
                    }
                    else -> fetcher?.bufferedFraction() ?: 0f
                }
                _uiState.update { state ->
                    if (state.isActive) {
                        state.copy(
                            currentPositionMs = pos,
                            durationMs = dur,
                            bufferedFraction = bufferedFraction,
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
                if (!snap.isBuffering && snap.isActive) {
                    pushLiveTick(
                        playbackStatus = if (snap.isPlaying) "Playing" else "Paused",
                        snapshot = trackerSnap,
                        force = false
                    )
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
                aaxionTrackId = state.trackId?.takeIf { it > 0L },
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

    private fun cancelPlaybackJobs(resetRetryState: Boolean) {
        playJob?.cancel()
        progressJob?.cancel()
        autoAdvanceJob?.cancel()
        autoRetryJob?.cancel()
        autoRetryJob = null
        if (resetRetryState) {
            autoRetryAttempt = 0
            userPausedExplicitly = false
        }
    }

    private fun scheduleAudioAutoRetry(resumePosMs: Long, reason: String): Boolean {
        val delayMs = nextAudioRetryDelayMs(autoRetryAttempt) ?: return false
        val item = _uiState.value.activeTrack ?: return false
        autoRetryAttempt++
        _uiState.update {
            it.copy(
                isBuffering = true,
                isPlaying = false,
                errorMessage = null,
                currentPositionMs = resumePosMs
            )
        }
        publishMediaSession()

        val retryGeneration = playbackGeneration.get()
        autoRetryJob?.cancel()
        autoRetryJob = scope.launch(Dispatchers.Default) {
            delay(delayMs)
            if (userPausedExplicitly || !_uiState.value.isActive || playbackGeneration.get() != retryGeneration) return@launch
            closeActiveRangeSession()
            val refreshedUrl = rebuildStreamUrlForRetry(item)
            val updatedItem = item.copy(streamUrl = refreshedUrl)
            _uiState.update { it.copy(streamUrl = refreshedUrl, isBuffering = true, bufferedFraction = 0f, errorMessage = null) }
            val prepared = withContext(Dispatchers.IO) {
                preparePlaybackWithRangeCache(item = updatedItem, generation = retryGeneration)
            } ?: return@launch
            if (playbackGeneration.get() != retryGeneration || !_uiState.value.isActive) return@launch
            val started = withContext(Dispatchers.IO) {
                mediaEngine.playStream(
                    owner = MediaPlaybackOwner.MUSIC,
                    streamUrl = prepared.engineUrl,
                    startPositionMs = resumePosMs
                )
            }
            if (playbackGeneration.get() != retryGeneration) return@launch
            if (started) {
                startProgressMonitor(prepared.item)
            } else {
                scheduleAudioAutoRetry(resumePosMs = resumePosMs, reason = "playStream restart failed")
            }
        }
        return true
    }

    private fun rebuildStreamUrlForRetry(item: AudioQueueItem): String {
        val srv = tokenManager?.getServerUri()?.trim()?.trimEnd('/').orEmpty()
        val tok = tokenManager?.getAccessToken().orEmpty()
        if (srv.isBlank()) return item.streamUrl
        return if (item.isLibraryTrack && item.id != null) {
            AaxionUrlBuilder.buildMusicStreamUrl(srv, item.id!!, tok)
        } else {
            AaxionUrlBuilder.buildStreamUrl(srv, item.rawPath, tok)
        }
    }
}

internal val DESKTOP_AUDIO_RETRY_DELAYS_MS = longArrayOf(1_500L, 3_000L, 5_000L, 8_000L)

internal fun nextAudioRetryDelayMs(attempt: Int): Long? =
    if (attempt in DESKTOP_AUDIO_RETRY_DELAYS_MS.indices) DESKTOP_AUDIO_RETRY_DELAYS_MS[attempt] else null

internal fun isPrematureAudioCompletion(
    currentPositionMs: Long,
    durationMs: Long,
    isHttpStream: Boolean
): Boolean {
    if (!isHttpStream || durationMs <= 30_000L) return false
    return currentPositionMs > 1_000L &&
        currentPositionMs < (durationMs * 0.85).toLong() &&
        (durationMs - currentPositionMs) > 30_000L
}

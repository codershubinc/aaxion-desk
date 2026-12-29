package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.model.AudioQueueMetaDto
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncItem
import com.codershubinc.aaxion_desk.core.model.RemoteDailySummaryDto
import com.codershubinc.aaxion_desk.core.model.RemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.model.RemotePlaybackCommand
import com.codershubinc.aaxion_desk.core.model.RemoteQueueAction
import com.codershubinc.aaxion_desk.core.model.RemoteQueueCursor
import com.codershubinc.aaxion_desk.core.model.RemoteVolumeSync
import com.codershubinc.aaxion_desk.core.model.SyncedAudioQueueDto
import com.codershubinc.aaxion_desk.core.model.ServerMusicStatsSummary
import com.codershubinc.aaxion_desk.core.model.sanitized
import com.codershubinc.aaxion_desk.core.model.toSyncedQueueDto
import com.codershubinc.aaxion_desk.core.model.toVideoPlaybackMeta
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.random.Random

/**
 * Live OkHttp WebSocket client to `/api/v1/music/stats/ws` for lightweight real-time sync:
 * `HELLO_SNAPSHOT` hydration (zero extra REST calls), throttled `LIVE_TICK` (< 2 KB, no base64),
 * `SESSION_DELTA` + `SESSION_ACK`, `PLAYBACK_PROGRESS` / `RESUME_UPDATED`, `STATS_UPDATED`,
 * `NOW_PLAYING`, `ARTWORK_NEEDED`, and remote `COMMAND` dispatch.
 * Gracefully halts reconnect attempts if the server responds `404`/`501` (pre-upgrade).
 */
class LiveStatsWsClient(
    private val statsDb: MusicStatsDb,
    private val videoDb: VideoMetadataCacheDb,
    private val preferencesStore: PreferencesStore,
    private val tokenManager: TokenManager,
    private val syncManager: StatsSyncManager,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val baseClient: OkHttpClient = HttpClientFactory.baseClient,
    private val refreshTokenAction: ((String) -> Boolean)? = { uri -> HttpClientFactory.currentRefreshAction?.invoke(uri) ?: false },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val gson = Gson()
    private val deviceListType = object : TypeToken<List<RemoteNowPlayingState>>() {}.type
    private val started = AtomicBoolean(false)
    private val pendingDeltas = ConcurrentHashMap<String, AckedSessionSnapshot>()
    private val lastLiveTickSentMs = AtomicLong(0L)

    @Volatile
    private var wsScope: CoroutineScope? = null

    @Volatile
    private var connectionJob: Job? = null

    @Volatile
    private var heartbeatJob: Job? = null

    @Volatile
    private var activeSocket: WebSocket? = null

    var onRemoteCommand: ((RemotePlaybackCommand) -> Unit)? = null
    var onVolumeSync: ((RemoteVolumeSync) -> Unit)? = null
    var onQueueReplace: ((SyncedAudioQueueDto) -> Unit)? = null
    var onQueueCursor: ((RemoteQueueCursor) -> Unit)? = null
    var onQueueAction: ((RemoteQueueAction) -> Unit)? = null
    var onNotification: ((unreadCount: Int?, title: String, message: String) -> Unit)? = null
    var onPermissionsUpdated: ((role: String, scopes: List<String>) -> Unit)? = null

    /**
     * Returns `true` if [rawPath] is currently open/playing locally, so inbound `RESUME_UPDATED`
     * frames from other devices do not interrupt or overwrite active local playback.
     */
    var isLocalPathPlayingProvider: ((rawPath: String) -> Boolean)? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _activeNowPlaying = MutableStateFlow<RemoteNowPlayingState?>(null)
    val activeNowPlaying: StateFlow<RemoteNowPlayingState?> = _activeNowPlaying.asStateFlow()

    // Alias retained for callers observing remoteNowPlaying
    val remoteNowPlaying: StateFlow<RemoteNowPlayingState?> = _activeNowPlaying.asStateFlow()

    private val _deviceStates = MutableStateFlow<List<RemoteNowPlayingState>>(emptyList())
    val deviceStates: StateFlow<List<RemoteNowPlayingState>> = _deviceStates.asStateFlow()

    private val _lastRemoteStatsUpdateMs = MutableStateFlow(0L)
    val lastRemoteStatsUpdateMs: StateFlow<Long> = _lastRemoteStatsUpdateMs.asStateFlow()

    private val _lastWsError = MutableStateFlow<String?>(null)
    val lastWsError: StateFlow<String?> = _lastWsError.asStateFlow()

    fun start(scope: CoroutineScope) {
        wsScope = scope
        if (!started.compareAndSet(false, true)) return
        launchReconnectLoop(scope)
    }

    fun restart(scope: CoroutineScope? = wsScope) {
        val targetScope = scope ?: return
        stop()
        wsScope = targetScope
        started.set(true)
        launchReconnectLoop(targetScope)
    }

    fun stop() {
        started.set(false)
        heartbeatJob?.cancel()
        heartbeatJob = null
        connectionJob?.cancel()
        connectionJob = null
        activeSocket?.let { sock ->
            runCatching { sock.close(1000, "client shutdown") }
        }
        activeSocket = null
        _isConnected.value = false
    }

    private fun launchReconnectLoop(scope: CoroutineScope) {
        connectionJob?.cancel()
        connectionJob = scope.launch(Dispatchers.IO) {
            var backoffMs = INITIAL_BACKOFF_MS
            while (isActive && started.get()) {
                val session = tokenManager.currentSession
                if (session == null || session.serverUri.isBlank() || session.accessToken.isBlank()) {
                    delay(3_000L)
                    continue
                }
                if (syncManager.status.value.serverSupport == ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE) {
                    // Server hasn't implemented sync routes yet; wait cleanly for next probe/restart.
                    break
                }

                val url = buildWsUrl(
                    serverUri = session.serverUri,
                    deviceId = preferencesStore.getOrCreateStatsDeviceId(),
                    deviceName = preferencesStore.getStatsDeviceName()
                )
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .build()

                val failureResult = connectOnceSuspending(req, session.serverUri)
                _isConnected.value = false
                heartbeatJob?.cancel()

                when (failureResult) {
                    WsAttemptOutcome.UNSUPPORTED_PRE_UPGRADE -> break
                    WsAttemptOutcome.AUTH_REFRESHED -> backoffMs = 500L
                    WsAttemptOutcome.CONNECTED_THEN_CLOSED -> backoffMs = INITIAL_BACKOFF_MS
                    WsAttemptOutcome.FAILED -> {
                        val jitter = Random.nextLong(0L, (backoffMs / 4L).coerceAtLeast(250L))
                        delay(backoffMs + jitter)
                        backoffMs = min(backoffMs * 2L, MAX_BACKOFF_MS)
                    }
                }
            }
        }
    }

    private enum class WsAttemptOutcome {
        CONNECTED_THEN_CLOSED,
        AUTH_REFRESHED,
        UNSUPPORTED_PRE_UPGRADE,
        FAILED
    }

    private suspend fun connectOnceSuspending(request: Request, serverUri: String): WsAttemptOutcome {
        val doneSignal = CompletableDeferred<WsAttemptOutcome>()
        var wasOpened = false

        val socket = baseClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    wasOpened = true
                    activeSocket = webSocket
                    _isConnected.value = true
                    _lastWsError.value = null
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingMessage(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeSocket === webSocket) activeSocket = null
                    doneSignal.complete(
                        if (wasOpened) WsAttemptOutcome.CONNECTED_THEN_CLOSED else WsAttemptOutcome.FAILED
                    )
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (activeSocket === webSocket) activeSocket = null
                    val code = response?.code
                    val outcome = when {
                        code == 404 || code == 501 -> {
                            syncManager.markUnsupportedPreUpgrade(code)
                            WsAttemptOutcome.UNSUPPORTED_PRE_UPGRADE
                        }
                        code == 401 -> {
                            val refreshed = runCatching { refreshTokenAction?.invoke(serverUri) ?: false }.getOrDefault(false)
                            if (refreshed) WsAttemptOutcome.AUTH_REFRESHED else WsAttemptOutcome.FAILED
                        }
                        wasOpened -> WsAttemptOutcome.CONNECTED_THEN_CLOSED
                        else -> WsAttemptOutcome.FAILED
                    }
                    doneSignal.complete(outcome)
                }
            }
        )

        return try {
            doneSignal.await()
        } catch (t: Throwable) {
            runCatching { socket.cancel() }
            throw t
        }
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        val scope = wsScope ?: return
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive && activeSocket === webSocket) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (activeSocket !== webSocket) break
                val ok = runCatching {
                    webSocket.send(gson.toJson(mapOf("type" to "PING", "ts" to nowMsProvider())))
                }.getOrDefault(false)
                if (!ok) break
            }
        }
    }

    fun sendLiveTick(
        sessionId: String,
        playbackStatus: String,
        title: String,
        artists: List<String>,
        album: String,
        trackId: Long,
        positionMs: Long,
        durationMs: Long,
        listenedMs: Long,
        sourceApp: String = "aaxion_desk",
        artworkHash: String = "",
        force: Boolean = false
    ): Boolean {
        val sock = activeSocket ?: return false
        val now = nowMsProvider()
        if (!force && (now - lastLiveTickSentMs.get()) < LIVE_TICK_THROTTLE_MS) {
            return false
        }
        lastLiveTickSentMs.set(now)
        val payload = buildMap<String, Any> {
            put("type", "LIVE_TICK")
            put("sessionId", sessionId)
            put("playbackStatus", playbackStatus)
            put("title", title)
            put("artists", artists)
            put("album", album)
            put("trackId", trackId)
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("durationMs", durationMs.coerceAtLeast(0L))
            put("listenedMs", listenedMs.coerceAtLeast(0L))
            put("sourceApp", sourceApp)
            if (artworkHash.isNotBlank()) {
                put("artworkHash", artworkHash)
            }
        }
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    fun sendSessionDelta(record: LocalPlaySessionRecord): Boolean {
        val sock = activeSocket ?: return false
        pendingDeltas[record.sessionId] = AckedSessionSnapshot(
            sessionId = record.sessionId,
            listenedMs = record.listenedMs,
            countedPlay = record.countedPlay
        )
        val payload = mapOf(
            "type" to "SESSION_DELTA",
            "deviceId" to preferencesStore.getOrCreateStatsDeviceId(),
            "deviceName" to preferencesStore.getStatsDeviceName(),
            "platform" to "desktop",
            "event" to mapOf(
                "eventId" to record.sessionId,
                "songKey" to record.songKey,
                "trackId" to record.trackId,
                "rawPath" to record.rawPath,
                "title" to record.title,
                "artists" to record.artists,
                "album" to record.album,
                "sourceApp" to record.sourceApp,
                "playedAtMs" to record.startedAtMs,
                "dateLocal" to record.dateLocal,
                "tzOffsetMin" to record.tzOffsetMin,
                "listenedMs" to record.listenedMs,
                "durationMs" to record.durationMs,
                "countedPlay" to record.countedPlay,
                "playCountWeight" to if (record.countedPlay) 1 else 0,
                "completed" to record.completed
            )
        )
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    fun sendPlaybackProgress(meta: VideoPlaybackMeta): Boolean {
        val sock = activeSocket ?: return false
        if (meta.rawPath.isBlank()) return false
        val payload = mapOf(
            "type" to "PLAYBACK_PROGRESS",
            "item" to PlaybackSyncItem(
                rawPath = meta.rawPath,
                mediaType = meta.mediaType,
                title = meta.title,
                subtitle = meta.subtitle,
                artworkHint = VideoMetadataCacheDb.sanitizeArtworkHint(meta.artworkHint),
                musicTrackId = 0L,
                positionMs = meta.positionMs,
                durationMs = meta.durationMs,
                isWatched = meta.isWatched,
                audioDelayUs = meta.audioDelayUs,
                subtitleDelayUs = meta.subtitleDelayUs,
                fileSize = meta.fileSize,
                updatedAtMs = meta.lastUpdatedTs
            )
        )
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    fun sendCommand(targetDeviceId: String, action: String, positionMs: Long = 0L): Boolean {
        val sock = activeSocket ?: return false
        val payload = mapOf(
            "type" to "COMMAND",
            "targetDeviceId" to targetDeviceId,
            "action" to action.lowercase(),
            "positionMs" to positionMs.coerceAtLeast(0L)
        )
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    fun sendVolumeSync(
        action: String,
        volume: Float? = null,
        step: Float? = null,
        muted: Boolean? = null,
        targetDeviceId: String? = null
    ): Boolean {
        val sock = activeSocket ?: return false
        val payload = linkedMapOf<String, Any>(
            "type" to "VOLUME_SYNC",
            "senderId" to preferencesStore.getOrCreateStatsDeviceId(),
            "action" to action
        )
        if (!targetDeviceId.isNullOrBlank()) {
            payload["targetDeviceId"] = targetDeviceId
        }
        if (volume != null) {
            payload["volume"] = volume.coerceIn(0f, 1f)
        }
        if (step != null) {
            payload["step"] = step.coerceIn(0f, 1f)
        }
        if (muted != null) {
            payload["muted"] = muted
        }
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    fun sendQueueAction(
        action: String,
        payload: Map<String, Any?> = emptyMap(),
        targetDeviceId: String? = null
    ): Boolean {
        val sock = activeSocket ?: return false
        val frame = linkedMapOf<String, Any>(
            "type" to "COMMAND",
            "senderId" to preferencesStore.getOrCreateStatsDeviceId(),
            "action" to action,
            "payload" to payload
        )
        if (!targetDeviceId.isNullOrBlank()) {
            frame["targetDeviceId"] = targetDeviceId
        }
        return runCatching { sock.send(gson.toJson(frame)) }.getOrDefault(false)
    }

    fun sendQueueReplace(session: SavedAudioQueueSession, revision: Long): Boolean {
        val sock = activeSocket ?: return false
        if (session.items.isEmpty()) return false
        val deviceId = preferencesStore.getOrCreateStatsDeviceId()
        val deviceName = preferencesStore.getStatsDeviceName()
        val payload = mapOf(
            "type" to "QUEUE_REPLACE",
            "queue" to session.toSyncedQueueDto(
                revision = revision,
                deviceId = deviceId,
                deviceName = deviceName
            )
        )
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    fun sendQueueCursor(
        revision: Long,
        currentIndex: Int,
        positionMs: Long,
        durationMs: Long,
        isShuffled: Boolean,
        updatedAtMs: Long = nowMsProvider()
    ): Boolean {
        val sock = activeSocket ?: return false
        val payload = mapOf(
            "type" to "QUEUE_CURSOR",
            "revision" to revision.coerceAtLeast(0L),
            "currentIndex" to currentIndex.coerceAtLeast(0),
            "positionMs" to positionMs.coerceAtLeast(0L),
            "durationMs" to durationMs.coerceAtLeast(0L),
            "isShuffled" to isShuffled,
            "updatedAtMs" to updatedAtMs
        )
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    internal fun handleIncomingMessage(rawJson: String) {
        val obj = runCatching { JsonParser.parseString(rawJson).asJsonObject }.getOrNull() ?: return
        val type = obj.stringOrEmpty("type").uppercase()
        val localDeviceId = preferencesStore.getOrCreateStatsDeviceId()
        val senderId = obj.stringOrEmpty("senderId").ifBlank { obj.stringOrEmpty("deviceId") }
        val isSelfBroadcast = senderId.isNotBlank() && senderId == localDeviceId
        if (isSelfBroadcast && type in setOf("VOLUME_SYNC", "QUEUE_REPLACE", "QUEUE_CURSOR", "QUEUE_ACTION", "COMMAND")) {
            return
        }
        when (type) {
            "HELLO_SNAPSHOT" -> {
                val serverTimeMs = obj.longOrZero("serverTimeMs")
                syncManager.markServerSupported(serverTimeMs)

                // Hydrate live state & summary directly from HELLO_SNAPSHOT (zero extra REST /summary calls!)
                parseAndApplySummary(obj)
                parseAndApplyTodaySummary(obj)
                parseAndApplyNowPlaying(obj)
                val shouldPullQueue = parseAndHandleQueueMeta(obj)

                val needsPush = syncManager.hasPendingLocalDirty()
                val needsInitialPull = (statsDb.getMeta(MusicStatsDb.META_LAST_MUSIC_PULL_MS)?.toLongOrNull() ?: 0L) <= 0L
                if (needsPush || needsInitialPull || shouldPullQueue) {
                    wsScope?.launch(Dispatchers.IO) {
                        if (needsInitialPull) {
                            syncManager.pullInitialRestore(force = true)
                        }
                        if (shouldPullQueue) {
                            syncManager.pullSyncedQueueIfNeeded()
                        }
                        if (needsPush) {
                            syncManager.syncAll(force = true)
                        }
                    }
                }
            }
            "SESSION_ACK" -> {
                val serverTimeMs = obj.longOrZero("serverTimeMs")
                if (serverTimeMs > 0L) {
                    syncManager.markServerSupported(serverTimeMs)
                }
                parseAndApplyTodaySummary(obj)

                val ackedIds = mutableListOf<String>()
                obj.getAsJsonArray("ackedIds")?.forEach { el ->
                    el?.asString?.takeIf { it.isNotBlank() }?.let(ackedIds::add)
                }
                obj.stringOrEmpty("sessionId").takeIf { it.isNotBlank() }?.let(ackedIds::add)
                obj.stringOrEmpty("eventId").takeIf { it.isNotBlank() }?.let(ackedIds::add)
                val snapshots = ackedIds.distinct().mapNotNull { id -> pendingDeltas.remove(id) }
                if (snapshots.isNotEmpty()) {
                    statsDb.markSessionsAcked(snapshots)
                }

                val missingArt = mutableListOf<String>()
                obj.getAsJsonArray("missingArtworkSongIds")?.forEach { el ->
                    el?.asString?.takeIf { it.isNotBlank() }?.let(missingArt::add)
                }
                if (missingArt.isNotEmpty()) {
                    wsScope?.launch(Dispatchers.IO) {
                        missingArt.forEach { songKey -> syncManager.uploadArtworkIfNeeded(songKey) }
                    }
                }
            }
            "STATS_UPDATED" -> {
                _lastRemoteStatsUpdateMs.value = nowMsProvider()
                val hydratedInline = parseAndApplySummary(obj)
                parseAndApplyTodaySummary(obj)
                val maybePull = obj.get("requiresPull")?.asBoolean ?: false
                if (!hydratedInline && maybePull) {
                    wsScope?.launch(Dispatchers.IO) { syncManager.pullInitialRestore() }
                }
            }
            "NOW_PLAYING" -> {
                parseAndApplyNowPlaying(obj)
            }
            "RESUME_UPDATED" -> {
                val itemObj = obj.getAsJsonObject("item") ?: obj.getAsJsonObject("data") ?: obj
                val meta = runCatching { gson.fromJson(itemObj, PlaybackSyncItem::class.java) }
                    .getOrNull()
                    ?.toVideoPlaybackMeta(dirty = false)
                if (meta != null) {
                    // Never interrupt or overwrite a file currently playing locally.
                    if (isLocalPathPlayingProvider?.invoke(meta.rawPath) == true) return
                    val tombstones = statsDb.getTombstones().associate { it.rawPath to it.deletedAtMs }
                    val deletedAt = tombstones[meta.rawPath]
                    if (deletedAt == null || meta.lastUpdatedTs > deletedAt) {
                        val updated = videoDb.mergeRemoteItems(listOf(meta), allowEqualTimestamp = false, markMergedAsDirty = false)
                        if (updated > 0) {
                            recentPlaybackManager?.refreshFromCache()
                        }
                    }
                }
            }
            "ARTWORK_NEEDED" -> {
                val songId = obj.stringOrEmpty("songKey").ifBlank { obj.stringOrEmpty("songId") }
                if (songId.isNotBlank()) {
                    wsScope?.launch(Dispatchers.IO) {
                        syncManager.uploadArtworkIfNeeded(songId)
                    }
                }
            }
            "QUEUE_ACK" -> {
                val ackRev = obj.longOrZero("revision").takeIf { it > 0L }
                    ?: obj.getAsJsonObject("meta")?.longOrZero("revision")
                    ?: 0L
                if (ackRev > 0L) {
                    syncManager.setLocalQueueRevision(ackRev)
                }
            }
            "QUEUE_UPDATED" -> {
                if (parseAndHandleQueueMeta(obj)) {
                    wsScope?.launch(Dispatchers.IO) {
                        syncManager.pullSyncedQueueIfNeeded()
                    }
                }
            }
            "VOLUME_SYNC" -> {
                val action = obj.stringOrEmpty("action").lowercase()
                if (action.isNotBlank()) {
                    val vol = obj.get("volume")?.takeIf { it.isJsonPrimitive }?.asFloat
                    val step = obj.get("step")?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0.05f
                    val muted = obj.get("muted")?.takeIf { it.isJsonPrimitive }?.asBoolean
                    onVolumeSync?.invoke(
                        RemoteVolumeSync(
                            action = action,
                            volume = vol,
                            step = step,
                            muted = muted
                        )
                    )
                }
            }
            "QUEUE_REPLACE" -> {
                val queueEl = obj.get("queue") ?: obj
                val dto = runCatching { gson.fromJson(queueEl, SyncedAudioQueueDto::class.java) }.getOrNull()
                if (dto != null) {
                    onQueueReplace?.invoke(dto)
                }
            }
            "QUEUE_CURSOR" -> {
                val cursorIdx = obj.get("currentIndex")?.takeIf { it.isJsonPrimitive }?.asInt
                    ?: obj.get("cursorIndex")?.takeIf { it.isJsonPrimitive }?.asInt
                    ?: 0
                onQueueCursor?.invoke(
                    RemoteQueueCursor(
                        revision = obj.longOrZero("revision"),
                        currentIndex = cursorIdx.coerceAtLeast(0),
                        positionMs = obj.longOrZero("positionMs").coerceAtLeast(0L),
                        durationMs = obj.longOrZero("durationMs").coerceAtLeast(0L),
                        isShuffled = obj.get("isShuffled")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                    )
                )
            }
            "QUEUE_ACTION" -> {
                val action = obj.stringOrEmpty("action").lowercase()
                if (action.isNotBlank()) {
                    val payloadJson = obj.getAsJsonObject("payload")?.toString() ?: obj.toString()
                    onQueueAction?.invoke(RemoteQueueAction(action = action, payloadJson = payloadJson))
                }
            }
            "COMMAND" -> {
                val cmdName = obj.stringOrEmpty("command").ifBlank { obj.stringOrEmpty("action") }.lowercase()
                val cmd = when (cmdName) {
                    "playpause", "play_pause", "toggle" -> RemotePlaybackCommand.PlayPause
                    "next" -> RemotePlaybackCommand.Next
                    "previous", "prev" -> RemotePlaybackCommand.Previous
                    "seek" -> RemotePlaybackCommand.Seek(obj.longOrZero("positionMs").coerceAtLeast(0L))
                    else -> null
                }
                if (cmd != null) {
                    onRemoteCommand?.invoke(cmd)
                } else if (cmdName.startsWith("queue_")) {
                    val payloadJson = obj.getAsJsonObject("payload")?.toString() ?: obj.toString()
                    onQueueAction?.invoke(RemoteQueueAction(action = cmdName, payloadJson = payloadJson))
                }
            }
            "ERROR" -> {
                val code = obj.stringOrEmpty("code")
                val msg = obj.stringOrEmpty("message")
                val formatted = listOf(code, msg).filter { it.isNotBlank() }.joinToString(": ")
                if (formatted.isNotBlank()) {
                    _lastWsError.value = formatted
                }
            }
            "NOTIFICATION" -> {
                val unread = obj.get("unreadCount")?.takeIf { it.isJsonPrimitive }?.asInt
                val notifObj = obj.getAsJsonObject("notification")
                val title = notifObj?.stringOrEmpty("title").orEmpty()
                val msg = notifObj?.stringOrEmpty("message").orEmpty()
                onNotification?.invoke(unread, title, msg)
            }
            "PERMISSIONS_UPDATED" -> {
                val role = obj.stringOrEmpty("role")
                val scopes = buildList {
                    obj.getAsJsonArray("scopes")?.forEach { el ->
                        if (el.isJsonPrimitive && el.asString.isNotBlank()) add(el.asString)
                    }
                }
                tokenManager.updateUserScopes(role, scopes)
                onPermissionsUpdated?.invoke(role, scopes)
            }
        }
    }

    private fun parseAndApplySummary(obj: JsonObject): Boolean {
        val summaryEl = obj.get("summary")
        if (summaryEl != null && summaryEl.isJsonObject) {
            val summary = runCatching { gson.fromJson(summaryEl, ServerMusicStatsSummary::class.java) }.getOrNull()
            if (summary != null) {
                syncManager.applyServerSummary(summary)
                _lastRemoteStatsUpdateMs.value = nowMsProvider()
                return true
            }
        }
        return false
    }

    private fun parseAndApplyTodaySummary(obj: JsonObject) {
        val todayEl = obj.get("todaySummary")
        if (todayEl != null && todayEl.isJsonObject) {
            val today = runCatching { gson.fromJson(todayEl, RemoteDailySummaryDto::class.java) }.getOrNull()
            if (today != null) {
                syncManager.applyTodaySummary(today)
            }
        }
    }

    private fun parseAndHandleQueueMeta(obj: JsonObject): Boolean {
        val metaEl = obj.get("queueMeta") ?: obj.get("meta")
        val targetObj = if (metaEl != null && metaEl.isJsonObject) metaEl.asJsonObject else return false
        val meta = runCatching { gson.fromJson(targetObj, AudioQueueMetaDto::class.java) }.getOrNull() ?: return false
        return syncManager.handleIncomingQueueMeta(meta)
    }

    private fun parseAndApplyNowPlaying(obj: JsonObject) {
        val activeEl = obj.get("activeNowPlaying")
        if (activeEl != null && activeEl.isJsonObject) {
            val np = runCatching { gson.fromJson(activeEl, RemoteNowPlayingState::class.java)?.sanitized() }.getOrNull()
            if (np != null) _activeNowPlaying.value = np
        } else if (activeEl != null && activeEl.isJsonNull) {
            _activeNowPlaying.value = null
        } else {
            val dataObj = obj.getAsJsonObject("data")
            if (dataObj != null) {
                val np = runCatching { gson.fromJson(dataObj, RemoteNowPlayingState::class.java)?.sanitized() }.getOrNull()
                if (np != null) _activeNowPlaying.value = np
            }
        }

        val devicesEl = obj.get("deviceStates")
        if (devicesEl != null && devicesEl.isJsonArray) {
            val list = runCatching {
                gson.fromJson<List<RemoteNowPlayingState>>(devicesEl, deviceListType).orEmpty().map { it.sanitized() }
            }.getOrNull()
            if (list != null) {
                _deviceStates.value = list
            }
        }
    }

    private fun JsonObject.stringOrEmpty(key: String): String =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asString }.getOrNull().orEmpty()

    private fun JsonObject.longOrZero(key: String): Long =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asLong }.getOrNull() ?: 0L

    companion object {
        const val INITIAL_BACKOFF_MS = 2_000L
        const val MAX_BACKOFF_MS = 60_000L
        const val HEARTBEAT_INTERVAL_MS = 25_000L
        const val LIVE_TICK_THROTTLE_MS = 1_500L

        fun buildWsUrl(serverUri: String, deviceId: String, deviceName: String): String {
            val cleanBase = serverUri.trim().trimEnd('/')
            val wsBase = when {
                cleanBase.startsWith("https://", ignoreCase = true) ->
                    "wss://" + cleanBase.removePrefix("https://").removePrefix("HTTPS://")
                cleanBase.startsWith("http://", ignoreCase = true) ->
                    "ws://" + cleanBase.removePrefix("http://").removePrefix("HTTP://")
                else -> "ws://$cleanBase"
            }
            val encId = URLEncoder.encode(deviceId, StandardCharsets.UTF_8)
            val encName = URLEncoder.encode(deviceName, StandardCharsets.UTF_8)
            return "$wsBase${ApiEndpoints.MUSIC_STATS.WS}?deviceId=$encId&deviceName=$encName"
        }
    }
}

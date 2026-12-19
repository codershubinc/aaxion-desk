package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncItem
import com.codershubinc.aaxion_desk.core.model.RemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.model.RemotePlaybackCommand
import com.codershubinc.aaxion_desk.core.model.sanitized
import com.codershubinc.aaxion_desk.core.model.toVideoPlaybackMeta
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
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
 * Live OkHttp WebSocket client to `/api/v1/music/stats/ws` for real-time `LIVE_TICK`,
 * `SESSION_DELTA` + `SESSION_ACK`, remote `STATS_UPDATED`/`RESUME_UPDATED`, `ARTWORK_NEEDED`,
 * and remote playback commands (`PlayPause`/`Next`/`Previous`/`Seek`).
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

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _remoteNowPlaying = MutableStateFlow<RemoteNowPlayingState?>(null)
    val remoteNowPlaying: StateFlow<RemoteNowPlayingState?> = _remoteNowPlaying.asStateFlow()

    private val _lastRemoteStatsUpdateMs = MutableStateFlow(0L)
    val lastRemoteStatsUpdateMs: StateFlow<Long> = _lastRemoteStatsUpdateMs.asStateFlow()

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
        val doneSignal = kotlinx.coroutines.CompletableDeferred<WsAttemptOutcome>()
        var wasOpened = false

        val socket = baseClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    wasOpened = true
                    activeSocket = webSocket
                    _isConnected.value = true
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
        force: Boolean = false
    ): Boolean {
        val sock = activeSocket ?: return false
        val now = nowMsProvider()
        if (!force && (now - lastLiveTickSentMs.get()) < LIVE_TICK_THROTTLE_MS) {
            return false
        }
        lastLiveTickSentMs.set(now)
        val payload = mapOf(
            "type" to "LIVE_TICK",
            "sessionId" to sessionId,
            "playbackStatus" to playbackStatus,
            "title" to title,
            "artists" to artists,
            "album" to album,
            "trackId" to trackId,
            "positionMs" to positionMs.coerceAtLeast(0L),
            "durationMs" to durationMs.coerceAtLeast(0L),
            "listenedMs" to listenedMs.coerceAtLeast(0L),
            "sourceApp" to sourceApp
        )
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
                "completed" to record.completed
            )
        )
        return runCatching { sock.send(gson.toJson(payload)) }.getOrDefault(false)
    }

    internal fun handleIncomingMessage(rawJson: String) {
        val obj = runCatching { JsonParser.parseString(rawJson).asJsonObject }.getOrNull() ?: return
        val type = obj.stringOrEmpty("type").uppercase()
        when (type) {
            "HELLO_SNAPSHOT" -> {
                val serverTimeMs = obj.longOrZero("serverTimeMs")
                syncManager.markServerSupported(serverTimeMs)
                wsScope?.launch(Dispatchers.IO) {
                    syncManager.pullInitialRestore(force = true)
                    syncManager.syncAll(force = true)
                }
            }
            "SESSION_ACK" -> {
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
            }
            "STATS_UPDATED" -> {
                _lastRemoteStatsUpdateMs.value = nowMsProvider()
                val maybePull = obj.get("requiresPull")?.asBoolean ?: false
                if (maybePull) {
                    wsScope?.launch(Dispatchers.IO) { syncManager.pullInitialRestore() }
                }
            }
            "NOW_PLAYING" -> {
                val dataObj = obj.getAsJsonObject("data") ?: obj
                val np = runCatching { gson.fromJson(dataObj, RemoteNowPlayingState::class.java)?.sanitized() }.getOrNull()
                if (np != null) {
                    _remoteNowPlaying.value = np
                }
            }
            "RESUME_UPDATED" -> {
                val itemObj = obj.getAsJsonObject("item") ?: obj.getAsJsonObject("data") ?: obj
                val meta = runCatching { gson.fromJson(itemObj, PlaybackSyncItem::class.java) }
                    .getOrNull()
                    ?.toVideoPlaybackMeta(dirty = false)
                if (meta != null) {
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
                val songId = obj.stringOrEmpty("songId").ifBlank { obj.stringOrEmpty("songKey") }
                if (songId.isNotBlank()) {
                    wsScope?.launch(Dispatchers.IO) {
                        syncManager.uploadArtworkIfNeeded(songId)
                    }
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
                }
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

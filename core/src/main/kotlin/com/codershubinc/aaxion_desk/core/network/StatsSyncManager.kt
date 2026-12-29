package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.model.AudioQueueMetaDto
import com.codershubinc.aaxion_desk.core.model.AudioQueueSaveRequest
import com.codershubinc.aaxion_desk.core.model.ImportReport
import com.codershubinc.aaxion_desk.core.model.MusicPlayEventView
import com.codershubinc.aaxion_desk.core.model.MusicPlaySyncEvent
import com.codershubinc.aaxion_desk.core.model.MusicStatsSyncRequest
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncItem
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncPrefs
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncRequest
import com.codershubinc.aaxion_desk.core.model.RemoteDailySummaryDto
import com.codershubinc.aaxion_desk.core.model.ServerMusicStatsSummary
import com.codershubinc.aaxion_desk.core.model.ServerSongStat
import com.codershubinc.aaxion_desk.core.model.toLocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.model.toSavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.model.toSyncedQueueDto
import com.codershubinc.aaxion_desk.core.model.toVideoPlaybackMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap

enum class ServerSyncSupport {
    UNKNOWN,
    SUPPORTED,
    UNSUPPORTED_PRE_UPGRADE
}

data class StatsSyncStatus(
    val serverSupport: ServerSyncSupport = ServerSyncSupport.UNKNOWN,
    val isSyncing: Boolean = false,
    val lastSyncMs: Long = 0L,
    val lastPullMs: Long = 0L,
    val clockOffsetMs: Long = 0L,
    val statusNote: String = "Local tracking active"
)

/**
 * Coordinates chunked idempotent REST delta sync (`POST /api/v1/music/stats/sync` <= 75 events,
 * `POST /api/v1/playback/sync` <= 50 items), incremental watermark pulls, tombstones,
 * persisted on-demand artwork JPEG uploads, streaming backups, and Synker `.json`/`.json.gz` imports
 * while gracefully backing off against pre-upgrade `404`/`501` servers.
 */
class StatsSyncManager(
    private val statsDb: MusicStatsDb,
    private val videoDb: VideoMetadataCacheDb,
    private val preferencesStore: PreferencesStore,
    private val tokenManager: TokenManager,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val apiServiceProvider: (String) -> ApiService = { uri -> AaxionRetrofitFactory.getApiService(uri) },
    private val uploadApiServiceProvider: (String) -> ApiService = { uri ->
        AaxionRetrofitFactory.getApiService(uri, client = HttpClientFactory.uploadClient)
    },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val localDateProvider: () -> LocalDate = { LocalDate.now(ZoneId.systemDefault()) }
) {
    private val syncMutex = Mutex()
    private val uploadedArtworkKeys = ConcurrentHashMap.newKeySet<String>().apply {
        addAll(statsDb.getUploadedArtworkKeys())
    }
    private val inFlightArtworkKeys = ConcurrentHashMap.newKeySet<String>()

    var artworkBytesProvider: (suspend (songKey: String) -> ByteArray?)? = null

    /**
     * Returns `true` when local music is actively playing so incoming queue updates from
     * another device prompt instead of hijacking playback mid-song.
     */
    var isLocalMusicPlayingProvider: (() -> Boolean)? = null

    private val _status = MutableStateFlow(
        StatsSyncStatus(
            serverSupport = when (statsDb.getMeta(MusicStatsDb.META_SERVER_SYNC_SUPPORTED)) {
                "true" -> ServerSyncSupport.SUPPORTED
                "false" -> ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE
                else -> ServerSyncSupport.UNKNOWN
            },
            lastPullMs = statsDb.getMeta(MusicStatsDb.META_LAST_MUSIC_PULL_MS)?.toLongOrNull() ?: 0L
        )
    )
    val status: StateFlow<StatsSyncStatus> = _status.asStateFlow()

    private val _serverSummary = MutableStateFlow<ServerMusicStatsSummary?>(null)
    val serverSummary: StateFlow<ServerMusicStatsSummary?> = _serverSummary.asStateFlow()

    private val _todaySummary = MutableStateFlow<RemoteDailySummaryDto?>(null)
    val todaySummary: StateFlow<RemoteDailySummaryDto?> = _todaySummary.asStateFlow()

    private val _remoteQueuePrompt = MutableStateFlow<AudioQueueMetaDto?>(null)
    val remoteQueuePrompt: StateFlow<AudioQueueMetaDto?> = _remoteQueuePrompt.asStateFlow()

    @Volatile
    private var backedOffThisSession: Boolean = false

    fun getLocalQueueRevision(): Long =
        statsDb.getMeta(MusicStatsDb.META_QUEUE_REVISION)?.toLongOrNull() ?: 0L

    fun setLocalQueueRevision(revision: Long) {
        if (revision >= 0L) {
            statsDb.setMeta(MusicStatsDb.META_QUEUE_REVISION, revision.toString())
        }
    }

    fun dismissRemoteQueuePrompt() {
        _remoteQueuePrompt.value = null
    }

    /**
     * Evaluates an incoming `queueMeta` from `HELLO_SNAPSHOT` or `QUEUE_UPDATED`.
     * Returns `true` if the client should pull the full queue immediately (not playing locally).
     */
    fun handleIncomingQueueMeta(meta: AudioQueueMetaDto): Boolean {
        val localDeviceId = preferencesStore.getOrCreateStatsDeviceId()
        if (meta.lastDeviceId == localDeviceId) {
            if (meta.revision > getLocalQueueRevision()) {
                setLocalQueueRevision(meta.revision)
            }
            return false
        }
        val localRev = getLocalQueueRevision()
        if (meta.revision <= 0L || meta.revision == localRev) return false
        _remoteQueuePrompt.value = meta
        return isLocalMusicPlayingProvider?.invoke() != true
    }

    fun applyServerSummary(summary: ServerMusicStatsSummary) {
        _serverSummary.value = summary
        summary.today?.let { _todaySummary.value = it }
    }

    fun applyTodaySummary(today: RemoteDailySummaryDto) {
        _todaySummary.value = today
    }

    fun resetServerSupportProbe() {
        backedOffThisSession = false
        inFlightArtworkKeys.clear()
        if (_status.value.serverSupport == ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE) {
            _status.value = _status.value.copy(
                serverSupport = ServerSyncSupport.UNKNOWN,
                statusNote = "Ready to check server sync"
            )
        }
    }

    fun markServerSupported(serverTimeMs: Long = 0L) {
        backedOffThisSession = false
        statsDb.setMeta(MusicStatsDb.META_SERVER_SYNC_SUPPORTED, "true")
        statsDb.setMeta(MusicStatsDb.META_SERVER_SYNC_CHECKED_MS, nowMsProvider().toString())
        val offset = if (serverTimeMs > 0L) serverTimeMs - nowMsProvider() else _status.value.clockOffsetMs
        _status.value = _status.value.copy(
            serverSupport = ServerSyncSupport.SUPPORTED,
            clockOffsetMs = offset,
            statusNote = "Server sync active"
        )
    }

    fun markUnsupportedPreUpgrade(httpCode: Int) {
        backedOffThisSession = true
        statsDb.setMeta(MusicStatsDb.META_SERVER_SYNC_SUPPORTED, "false")
        statsDb.setMeta(MusicStatsDb.META_SERVER_SYNC_CHECKED_MS, nowMsProvider().toString())
        _status.value = _status.value.copy(
            serverSupport = ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE,
            isSyncing = false,
            statusNote = "Local mode (stats sync not supported on this server)"
        )
    }

    fun hasPendingLocalDirty(): Boolean =
        statsDb.getDirtySessions(limit = 1).isNotEmpty() ||
            videoDb.getDirtyItems(limit = 1).isNotEmpty() ||
            preferencesStore.current.trackPrefsDirty ||
            statsDb.getTombstones().isNotEmpty()

    suspend fun onLoggedIn(): Boolean {
        resetServerSupportProbe()
        val pulled = pullInitialRestore(force = true)
        val pushed = syncAll(force = true)
        return pulled || pushed
    }

    suspend fun syncAll(force: Boolean = false): Boolean = syncMutex.withLock {
        if (!force && backedOffThisSession) return false
        val session = tokenManager.currentSession ?: return false
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        _status.value = _status.value.copy(isSyncing = true)
        return try {
            val musicOk = pushMusicStatsLocked(baseUri, token)
            val tombOk = if (force || !backedOffThisSession) flushTombstonesLocked(baseUri, token) else false
            val videoOk = if (force || !backedOffThisSession) pushPlaybackProgressLocked(baseUri, token) else false
            val anyOk = musicOk || tombOk || videoOk
            if (anyOk) {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncMs = nowMsProvider(),
                    statusNote = "Synced"
                )
            } else {
                _status.value = _status.value.copy(isSyncing = false)
            }
            anyOk
        } catch (ce: CancellationException) {
            _status.value = _status.value.copy(isSyncing = false)
            throw ce
        } catch (_: Exception) {
            _status.value = _status.value.copy(isSyncing = false)
            false
        }
    }

    suspend fun syncMusicStats(force: Boolean = false): Boolean = syncMutex.withLock {
        if (!force && backedOffThisSession) return false
        val session = tokenManager.currentSession ?: return false
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        _status.value = _status.value.copy(isSyncing = true)
        return try {
            val ok = pushMusicStatsLocked(baseUri, token)
            _status.value = _status.value.copy(
                isSyncing = false,
                lastSyncMs = if (ok) nowMsProvider() else _status.value.lastSyncMs
            )
            ok
        } catch (ce: CancellationException) {
            _status.value = _status.value.copy(isSyncing = false)
            throw ce
        } catch (_: Exception) {
            _status.value = _status.value.copy(isSyncing = false)
            false
        }
    }

    suspend fun syncPlaybackProgress(force: Boolean = false): Boolean = syncMutex.withLock {
        if (!force && backedOffThisSession) return false
        val session = tokenManager.currentSession ?: return false
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        return try {
            val tombOk = flushTombstonesLocked(baseUri, token)
            val pbOk = pushPlaybackProgressLocked(baseUri, token)
            tombOk || pbOk
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            false
        }
    }

    suspend fun pullInitialRestore(
        force: Boolean = false,
        fullResync: Boolean = false
    ): Boolean = syncMutex.withLock {
        if (!force && backedOffThisSession) return false
        val session = tokenManager.currentSession ?: return false
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        val api = apiServiceProvider(baseUri)
        val bearer = "Bearer $token"
        var restoredAny = false

        // 1. Restore Movies / Series / Continue Playing state + Track Preferences using incremental watermark
        try {
            val pbSinceMs = if (fullResync || videoDb.getAllItems().isEmpty()) {
                0L
            } else {
                statsDb.getMeta(MusicStatsDb.META_LAST_PLAYBACK_PULL_MS)?.toLongOrNull() ?: 0L
            }
            val pbResp = api.getPlaybackState(sinceMs = pbSinceMs, limit = PLAYBACK_SYNC_BATCH_SIZE, token = bearer)
            when {
                pbResp.code() == 404 || pbResp.code() == 501 -> {
                    markUnsupportedPreUpgrade(pbResp.code())
                    return false
                }
                pbResp.isSuccessful -> {
                    val body = pbResp.body()
                    markServerSupported(body?.serverTimeMs ?: 0L)
                    if (body != null) {
                        val tombstones = statsDb.getTombstones().associate { it.rawPath to it.deletedAtMs }
                        val filteredMetas = body.items.mapNotNull { item ->
                            val meta = item.toVideoPlaybackMeta(dirty = false) ?: return@mapNotNull null
                            val deletedAt = tombstones[meta.rawPath]
                            if (deletedAt != null && meta.lastUpdatedTs <= deletedAt) return@mapNotNull null
                            meta
                        }
                        val mergedCount = videoDb.mergeRemoteItems(
                            remoteItems = filteredMetas,
                            allowEqualTimestamp = false,
                            markMergedAsDirty = false
                        )
                        body.prefs?.let { rp ->
                            preferencesStore.applyRemoteTrackPreferencesIfNewer(
                                preferredAudioLang = rp.preferredAudioLang,
                                preferredSubtitleLang = rp.preferredSubtitleLang,
                                subtitlesEnabled = rp.subtitlesEnabled,
                                updatedAtMs = rp.updatedAtMs
                            )
                        }
                        val nextPbWatermark = maxOf(
                            pbSinceMs,
                            body.items.maxOfOrNull { it.updatedAtMs } ?: 0L,
                            body.serverTimeMs
                        )
                        if (nextPbWatermark > 0L) {
                            statsDb.setMeta(MusicStatsDb.META_LAST_PLAYBACK_PULL_MS, nextPbWatermark.toString())
                        }
                        if (mergedCount > 0) {
                            recentPlaybackManager?.refreshFromCache()
                            restoredAny = true
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Best-effort offline tolerance
        }

        // 2. Pull historical music sessions from server using deterministic cursor pagination
        try {
            val backfillDone = statsDb.getMeta(MusicStatsDb.META_PULL_CURSOR_V2_DONE) == "true"
            var cursorSinceMs = if (fullResync || !backfillDone || statsDb.getAllSessions(limit = 1).isEmpty()) {
                0L
            } else {
                statsDb.getMeta(MusicStatsDb.META_LAST_MUSIC_PULL_MS)?.toLongOrNull() ?: 0L
            }
            var afterEventId = ""
            var pages = 0
            var lastServerTimeMs = 0L
            while (pages < 100) {
                pages++
                val pullResp = api.pullMusicStats(
                    sinceMs = cursorSinceMs,
                    afterEventId = afterEventId.takeIf { it.isNotBlank() },
                    limit = PULL_PAGE_SIZE,
                    scope = "user",
                    token = bearer
                )
                if (pullResp.code() == 404 || pullResp.code() == 501) {
                    markUnsupportedPreUpgrade(pullResp.code())
                    break
                }
                if (!pullResp.isSuccessful) break
                val body = pullResp.body() ?: break
                markServerSupported(body.serverTimeMs)
                if (body.serverTimeMs > 0L) {
                    lastServerTimeMs = maxOf(lastServerTimeMs, body.serverTimeMs)
                }
                val mapped = body.events.mapNotNull { it.toLocalPlaySessionRecord() }
                if (mapped.isNotEmpty()) {
                    statsDb.mergePulledSessions(mapped, markUnsyncedDirty = false)
                    restoredAny = true
                }

                val pageExhausted = !body.hasMore && body.events.size < PULL_PAGE_SIZE
                if (pageExhausted || body.events.isEmpty()) {
                    val finalWatermark = maxOf(cursorSinceMs, lastServerTimeMs, nowMsProvider())
                    statsDb.setMeta(MusicStatsDb.META_LAST_MUSIC_PULL_MS, finalWatermark.toString())
                    statsDb.setMeta(MusicStatsDb.META_PULL_CURSOR_V2_DONE, "true")
                    _status.value = _status.value.copy(lastPullMs = finalWatermark)
                    break
                }

                val nextSince = body.nextSinceMs.takeIf { it > 0L }
                    ?: body.events.maxOfOrNull { it.updatedAtMs }
                    ?: cursorSinceMs
                val nextAfter = body.nextAfterEventId.ifBlank {
                    body.events.lastOrNull()?.eventId.orEmpty()
                }
                if (nextSince == cursorSinceMs && nextAfter == afterEventId) {
                    cursorSinceMs = nextSince + 1L
                    afterEventId = ""
                } else {
                    cursorSinceMs = nextSince
                    afterEventId = nextAfter
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Preserve local DB cleanly when server unreachable
        }

        return restoredAny
    }

    suspend fun fetchSummary(deviceId: String? = null): ServerMusicStatsSummary? {
        if (backedOffThisSession) return null
        val session = tokenManager.currentSession ?: return null
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return null

        return runCatching {
            val resp = apiServiceProvider(baseUri).getMusicStatsSummary(
                date = localDateProvider().toString(),
                deviceId = deviceId?.takeIf { it.isNotBlank() },
                token = "Bearer $token"
            )
            when {
                resp.code() == 404 || resp.code() == 501 -> {
                    markUnsupportedPreUpgrade(resp.code())
                    null
                }
                resp.isSuccessful -> {
                    resp.body()?.also { summary ->
                        markServerSupported()
                        if (deviceId.isNullOrBlank()) {
                            applyServerSummary(summary)
                        }
                    }
                }
                else -> null
            }
        }.getOrNull()
    }

    suspend fun fetchTracksPage(
        limit: Int = 50,
        offset: Int = 0,
        sort: String = "play_count",
        deviceId: String? = null,
        query: String? = null
    ): List<ServerSongStat>? {
        if (backedOffThisSession) return null
        val session = tokenManager.currentSession ?: return null
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return null

        return runCatching {
            val resp = apiServiceProvider(baseUri).getMusicStatsTracks(
                limit = limit.coerceIn(1, 100),
                offset = offset.coerceAtLeast(0),
                sort = sort,
                deviceId = deviceId?.takeIf { it.isNotBlank() },
                q = query?.takeIf { it.isNotBlank() },
                token = "Bearer $token"
            )
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return@runCatching null
            }
            if (resp.isSuccessful) resp.body().orEmpty() else null
        }.getOrNull()
    }

    suspend fun fetchPlaysPage(
        limit: Int = 50,
        offset: Int = 0,
        fromMs: Long? = null,
        toMs: Long? = null,
        deviceId: String? = null,
        songId: String? = null
    ): List<MusicPlayEventView>? {
        if (backedOffThisSession) return null
        val session = tokenManager.currentSession ?: return null
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return null

        return runCatching {
            val resp = apiServiceProvider(baseUri).getMusicStatsPlays(
                limit = limit.coerceIn(1, 100),
                offset = offset.coerceAtLeast(0),
                fromMs = fromMs,
                toMs = toMs,
                deviceId = deviceId?.takeIf { it.isNotBlank() },
                songId = songId?.takeIf { it.isNotBlank() },
                token = "Bearer $token"
            )
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return@runCatching null
            }
            if (resp.isSuccessful) resp.body().orEmpty() else null
        }.getOrNull()
    }

    suspend fun fetchDailyRange(
        fromDate: String,
        toDate: String,
        deviceId: String? = null
    ): List<RemoteDailySummaryDto>? {
        if (backedOffThisSession) return null
        val session = tokenManager.currentSession ?: return null
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return null

        return runCatching {
            val resp = apiServiceProvider(baseUri).getMusicStatsDaily(
                from = fromDate,
                to = toDate,
                deviceId = deviceId?.takeIf { it.isNotBlank() },
                token = "Bearer $token"
            )
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return@runCatching null
            }
            if (resp.isSuccessful) resp.body().orEmpty() else null
        }.getOrNull()
    }

    /**
     * Streams `GET /api/v1/music/stats/backup` directly to [destFile] without buffering the
     * compressed backup archive in JVM heap.
     */
    suspend fun exportServerBackupToFile(destFile: Path): Result<Path> = withContext(Dispatchers.IO) {
        val session = tokenManager.currentSession
            ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing server credentials"))
        }

        runCatching {
            val resp = apiServiceProvider(baseUri).downloadMusicStatsBackup("Bearer $token")
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                error("Server backup is not available on this server.")
            }
            if (!resp.isSuccessful) {
                error(
                    ApiErrorFormatter.formatRetrofitError(
                        response = resp,
                        fallbackMessage = "Server backup failed. Please try again."
                    )
                )
            }
            val body = resp.body() ?: error("Empty backup response")
            destFile.parent?.let { Files.createDirectories(it) }
            body.use { responseBody ->
                responseBody.byteStream().use { input ->
                    Files.newOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                }
            }
            destFile
        }
    }

    /**
     * Streams a local Synker `.json` or `.json.gz` file directly from disk via OkHttp multipart
     * without loading the full archive into JVM memory.
     */
    suspend fun uploadSynkerImportFile(
        file: Path,
        dryRun: Boolean = true,
        tzOffsetMin: Int = ZonedDateTime.now(ZoneId.systemDefault()).offset.totalSeconds / 60
    ): Result<ImportReport> = uploadStatsImportMultipart(
        file = file,
        dryRun = dryRun,
        tzOffsetMin = tzOffsetMin,
        isSynker = true
    )

    suspend fun uploadServerRestoreFile(
        file: Path,
        dryRun: Boolean = true,
        tzOffsetMin: Int = ZonedDateTime.now(ZoneId.systemDefault()).offset.totalSeconds / 60
    ): Result<ImportReport> = uploadStatsImportMultipart(
        file = file,
        dryRun = dryRun,
        tzOffsetMin = tzOffsetMin,
        isSynker = false
    )

    private suspend fun uploadStatsImportMultipart(
        file: Path,
        dryRun: Boolean,
        tzOffsetMin: Int,
        isSynker: Boolean
    ): Result<ImportReport> = withContext(Dispatchers.IO) {
        val session = tokenManager.currentSession
            ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing server credentials"))
        }
        if (!Files.isRegularFile(file)) {
            return@withContext Result.failure(IllegalArgumentException("File does not exist: $file"))
        }

        runCatching {
            val fileName = file.fileName.toString()
            val mediaType = if (fileName.endsWith(".gz", ignoreCase = true)) {
                "application/gzip".toMediaType()
            } else {
                "application/json".toMediaType()
            }
            val streamingBody = StreamingFileRequestBody(file, mediaType)
            val part = MultipartBody.Part.createFormData("file", fileName, streamingBody)
            val api = uploadApiServiceProvider(baseUri)
            val resp = if (isSynker) {
                api.importSynkerBackup(part, dryRun = dryRun, tzOffsetMin = tzOffsetMin, token = "Bearer $token")
            } else {
                api.restoreMusicStatsBackup(part, dryRun = dryRun, tzOffsetMin = tzOffsetMin, token = "Bearer $token")
            }
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                error("Server import is not available on this server.")
            }
            if (!resp.isSuccessful) {
                error(
                    ApiErrorFormatter.formatRetrofitError(
                        response = resp,
                        fallbackMessage = "Import failed. Please try again."
                    )
                )
            }
            resp.body() ?: error("Empty import report")
        }
    }

    suspend fun uploadArtworkIfNeeded(songId: String) {
        val cleanKey = songId.trim()
        if (cleanKey.isBlank() || backedOffThisSession) return
        if (cleanKey in uploadedArtworkKeys) return
        if (!inFlightArtworkKeys.add(cleanKey)) return

        try {
            val session = tokenManager.currentSession ?: return
            val baseUri = session.serverUri.trim().trimEnd('/')
            val token = session.accessToken.trim()
            if (baseUri.isBlank() || token.isBlank()) return

            val bytes = runCatching { artworkBytesProvider?.invoke(cleanKey) }.getOrNull() ?: return
            if (bytes.isEmpty()) return

            val api = apiServiceProvider(baseUri)
            val body = bytes.toRequestBody("image/jpeg".toMediaType())
            val resp = api.uploadMusicStatArtwork(songId = cleanKey, jpegBytes = body, token = "Bearer $token")
            when {
                resp.code() == 404 || resp.code() == 501 -> markUnsupportedPreUpgrade(resp.code())
                resp.isSuccessful -> {
                    uploadedArtworkKeys.add(cleanKey)
                    statsDb.markArtworkUploaded(cleanKey)
                }
            }
        } catch (_: Exception) {
            // Leave un-persisted so a future ARTWORK_NEEDED can retry cleanly
        } finally {
            inFlightArtworkKeys.remove(cleanKey)
        }
    }

    private suspend fun pushMusicStatsLocked(baseUri: String, token: String): Boolean {
        val api = apiServiceProvider(baseUri)
        val bearer = "Bearer $token"
        val deviceId = preferencesStore.getOrCreateStatsDeviceId()
        val deviceName = preferencesStore.getStatsDeviceName()
        var pushedAny = false
        var batches = 0

        while (batches < MAX_BATCHES_PER_SYNC) {
            batches++
            val dirtyBatch = statsDb.getDirtySessions(limit = SYNC_BATCH_SIZE)
            if (dirtyBatch.isEmpty()) break

            val snapshotById = dirtyBatch.associate { rec ->
                rec.sessionId to AckedSessionSnapshot(
                    sessionId = rec.sessionId,
                    listenedMs = rec.listenedMs,
                    countedPlay = rec.countedPlay
                )
            }

            val req = MusicStatsSyncRequest(
                deviceId = deviceId,
                deviceName = deviceName,
                platform = "desktop",
                clientTimeMs = nowMsProvider(),
                events = dirtyBatch.map { rec ->
                    MusicPlaySyncEvent(
                        eventId = rec.sessionId,
                        songKey = rec.songKey,
                        trackId = rec.trackId,
                        rawPath = rec.rawPath,
                        title = rec.title,
                        artists = rec.artists,
                        album = rec.album,
                        sourceApp = rec.sourceApp,
                        playedAtMs = rec.startedAtMs,
                        dateLocal = rec.dateLocal,
                        tzOffsetMin = rec.tzOffsetMin,
                        listenedMs = rec.listenedMs,
                        durationMs = rec.durationMs,
                        countedPlay = rec.countedPlay,
                        playCountWeight = if (rec.countedPlay) rec.playCountWeight.coerceAtLeast(1) else 0,
                        completed = rec.completed,
                        hasArtwork = rec.trackId > 0L
                    )
                }
            )

            val resp = api.syncMusicStats(req, bearer)
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return false
            }
            if (!resp.isSuccessful) {
                return pushedAny
            }
            val body = resp.body() ?: return pushedAny
            markServerSupported(body.serverTimeMs)
            body.todaySummary?.let { applyTodaySummary(it) }

            val acked = body.ackedIds.mapNotNull { id -> snapshotById[id] }
            if (acked.isNotEmpty()) {
                statsDb.markSessionsAcked(acked)
                pushedAny = true
            }
            body.missingArtworkSongIds.forEach { songId ->
                uploadArtworkIfNeeded(songId)
            }

            // Avoid infinite retry if the server returns partial/empty acks in this pass
            if (acked.isEmpty() || dirtyBatch.size < SYNC_BATCH_SIZE) break
        }
        return pushedAny
    }

    private suspend fun pushPlaybackProgressLocked(baseUri: String, token: String): Boolean {
        val dirtyItems = videoDb.getDirtyItems(limit = PLAYBACK_SYNC_BATCH_SIZE)
        val prefs = preferencesStore.current
        val shouldSendPrefs = prefs.trackPrefsDirty && prefs.trackPrefsUpdatedAtMs > 0L
        if (dirtyItems.isEmpty() && !shouldSendPrefs) return false

        val snapshotPairs = dirtyItems.map { it.rawPath to it.lastUpdatedTs }
        val prefsTsSnapshot = prefs.trackPrefsUpdatedAtMs
        val request = PlaybackSyncRequest(
            deviceId = preferencesStore.getOrCreateStatsDeviceId(),
            items = dirtyItems.map { meta ->
                PlaybackSyncItem(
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
            },
            prefs = if (shouldSendPrefs) {
                PlaybackSyncPrefs(
                    preferredAudioLang = prefs.preferredAudioLang,
                    preferredSubtitleLang = prefs.preferredSubtitleLang,
                    subtitlesEnabled = prefs.subtitlesEnabled,
                    updatedAtMs = prefsTsSnapshot
                )
            } else null
        )

        val api = apiServiceProvider(baseUri)
        val resp = api.syncPlaybackState(request, "Bearer $token")
        if (resp.code() == 404 || resp.code() == 501) {
            markUnsupportedPreUpgrade(resp.code())
            return false
        }
        if (!resp.isSuccessful) return false

        val body = resp.body()
        markServerSupported(body?.serverTimeMs ?: 0L)
        val ackedSet = body?.ackedPaths?.toSet().orEmpty()
        val toClear = if (ackedSet.isEmpty()) {
            snapshotPairs
        } else {
            snapshotPairs.filter { (path, _) -> path in ackedSet }
        }
        videoDb.markSynced(toClear)
        if (shouldSendPrefs) {
            preferencesStore.markTrackPrefsSynced(prefsTsSnapshot)
        }
        return true
    }

    suspend fun syncQueueStructure(session: SavedAudioQueueSession): Boolean = syncMutex.withLock {
        if (backedOffThisSession) return false
        val auth = tokenManager.currentSession ?: return false
        val baseUri = auth.serverUri.trim().trimEnd('/')
        val token = auth.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        val deviceId = preferencesStore.getOrCreateStatsDeviceId()
        val deviceName = preferencesStore.getStatsDeviceName()
        val req = AudioQueueSaveRequest(
            deviceId = deviceId,
            deviceName = deviceName,
            queue = session.toSyncedQueueDto(
                revision = getLocalQueueRevision(),
                deviceId = deviceId,
                deviceName = deviceName
            )
        )
        return runCatching {
            val resp = apiServiceProvider(baseUri).saveSyncedAudioQueue(req, "Bearer $token")
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return@runCatching false
            }
            if (!resp.isSuccessful) return@runCatching false
            val body = resp.body()
            markServerSupported(body?.serverTimeMs ?: 0L)
            val newRev = body?.revision?.takeIf { it > 0L } ?: body?.meta?.revision ?: 0L
            if (newRev > 0L) setLocalQueueRevision(newRev)
            _remoteQueuePrompt.value = null
            true
        }.getOrDefault(false)
    }

    suspend fun pullSyncedQueueIfNeeded(
        force: Boolean = false,
        saveToLocalWhenIdle: Boolean = true
    ): SavedAudioQueueSession? = syncMutex.withLock {
        if (!force && backedOffThisSession) return null
        val auth = tokenManager.currentSession ?: return null
        val baseUri = auth.serverUri.trim().trimEnd('/')
        val token = auth.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return null

        val sinceRev = if (force) 0L else getLocalQueueRevision()
        return runCatching {
            val resp = apiServiceProvider(baseUri).getSyncedAudioQueue(sinceRevision = sinceRev, token = "Bearer $token")
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return@runCatching null
            }
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body() ?: return@runCatching null
            markServerSupported(body.serverTimeMs)
            if (body.unchanged) return@runCatching null
            val remoteDto = body.queue ?: return@runCatching null
            val converted = remoteDto.toSavedAudioQueueSession() ?: return@runCatching null
            val rev = remoteDto.revision.takeIf { it > 0L } ?: body.meta?.revision ?: 0L
            if (rev > 0L) setLocalQueueRevision(rev)
            if (saveToLocalWhenIdle && isLocalMusicPlayingProvider?.invoke() != true) {
                recentPlaybackManager?.saveAudioQueueSession(converted)
            }
            converted
        }.getOrNull()
    }

    suspend fun deleteSyncedQueue(): Boolean = syncMutex.withLock {
        if (backedOffThisSession) return false
        val auth = tokenManager.currentSession ?: return false
        val baseUri = auth.serverUri.trim().trimEnd('/')
        val token = auth.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        return runCatching {
            val resp = apiServiceProvider(baseUri).deleteSyncedAudioQueue("Bearer $token")
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
                return@runCatching false
            }
            if (resp.isSuccessful) {
                setLocalQueueRevision(0L)
                _remoteQueuePrompt.value = null
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private suspend fun flushTombstonesLocked(baseUri: String, token: String): Boolean {
        val tombstones = statsDb.getTombstones()
        if (tombstones.isEmpty()) return false
        val api = apiServiceProvider(baseUri)
        val bearer = "Bearer $token"
        var cleared = false
        for (tomb in tombstones) {
            val resp = api.deletePlaybackState(rawPath = tomb.rawPath, token = bearer)
            when {
                resp.code() == 404 || resp.code() == 501 -> {
                    markUnsupportedPreUpgrade(resp.code())
                    return cleared
                }
                resp.isSuccessful -> {
                    statsDb.removeTombstone(tomb.rawPath)
                    cleared = true
                }
            }
        }
        return cleared
    }

    private class StreamingFileRequestBody(
        private val file: Path,
        private val mediaType: MediaType
    ) : RequestBody() {
        override fun contentType(): MediaType = mediaType
        override fun contentLength(): Long = runCatching { Files.size(file) }.getOrDefault(-1L)
        override fun writeTo(sink: BufferedSink) {
            Files.newInputStream(file).source().use { src ->
                sink.writeAll(src)
            }
        }
    }

    companion object {
        const val SYNC_BATCH_SIZE = 75
        const val PLAYBACK_SYNC_BATCH_SIZE = 50
        const val PULL_PAGE_SIZE = 200
        private const val MAX_BATCHES_PER_SYNC = 25
        private const val MAX_PULL_PAGES = 20
    }
}

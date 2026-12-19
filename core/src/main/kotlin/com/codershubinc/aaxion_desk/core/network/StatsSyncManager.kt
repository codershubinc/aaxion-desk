package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.core.model.MusicPlaySyncEvent
import com.codershubinc.aaxion_desk.core.model.MusicStatsSyncRequest
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncItem
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncPrefs
import com.codershubinc.aaxion_desk.core.model.PlaybackSyncRequest
import com.codershubinc.aaxion_desk.core.model.toLocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.model.toVideoPlaybackMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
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
 * Coordinates idempotent REST delta sync (`POST /api/v1/music/stats/sync`, `POST /api/v1/playback/sync`),
 * restore pulls (`GET /api/v1/playback/state`, `GET /api/v1/music/stats/pull`), tombstones,
 * and on-demand artwork JPEG uploads while gracefully backing off against pre-upgrade `404`/`501` servers.
 */
class StatsSyncManager(
    private val statsDb: MusicStatsDb,
    private val videoDb: VideoMetadataCacheDb,
    private val preferencesStore: PreferencesStore,
    private val tokenManager: TokenManager,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val apiServiceProvider: (String) -> ApiService = { uri -> AaxionRetrofitFactory.getApiService(uri) },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val syncMutex = Mutex()
    private val attemptedArtworkUploads = ConcurrentHashMap.newKeySet<String>()

    var artworkBytesProvider: (suspend (songKey: String) -> ByteArray?)? = null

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

    @Volatile
    private var backedOffThisSession: Boolean = false

    fun resetServerSupportProbe() {
        backedOffThisSession = false
        attemptedArtworkUploads.clear()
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
            statusNote = "Local mode (server returned HTTP $httpCode)"
        )
    }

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
            val musicOk = pushMusicStatsLocked(baseUri, token, force)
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
            val ok = pushMusicStatsLocked(baseUri, token, force)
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

    suspend fun pullInitialRestore(force: Boolean = false): Boolean = syncMutex.withLock {
        if (!force && backedOffThisSession) return false
        val session = tokenManager.currentSession ?: return false
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return false

        val api = apiServiceProvider(baseUri)
        val bearer = "Bearer $token"
        var restoredAny = false

        // 1. Restore Movies / Series / Continue Playing state + Track Preferences
        try {
            val pbResp = api.getPlaybackState(sinceMs = 0L, limit = 50, token = bearer)
            when {
                pbResp.code() == 404 || pbResp.code() == 501 -> {
                    markUnsupportedPreUpgrade(pbResp.code())
                    return false
                }
                pbResp.isSuccessful -> {
                    markServerSupported(pbResp.body()?.serverTimeMs ?: 0L)
                    val body = pbResp.body()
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

        // 2. Pull historical music sessions from server
        try {
            var sinceMs = statsDb.getMeta(MusicStatsDb.META_LAST_MUSIC_PULL_MS)?.toLongOrNull() ?: 0L
            var pages = 0
            while (pages < 10) {
                pages++
                val pullResp = api.pullMusicStats(sinceMs = sinceMs, limit = 500, scope = "user", token = bearer)
                if (pullResp.code() == 404 || pullResp.code() == 501) {
                    markUnsupportedPreUpgrade(pullResp.code())
                    break
                }
                if (!pullResp.isSuccessful) break
                val body = pullResp.body() ?: break
                markServerSupported(body.serverTimeMs)
                val mapped = body.events.mapNotNull { it.toLocalPlaySessionRecord() }
                if (mapped.isNotEmpty()) {
                    statsDb.mergePulledSessions(mapped, markUnsyncedDirty = false)
                    val maxPlayed = body.events.maxOfOrNull { it.playedAtMs } ?: sinceMs
                    sinceMs = maxOf(sinceMs, maxPlayed)
                    statsDb.setMeta(MusicStatsDb.META_LAST_MUSIC_PULL_MS, sinceMs.toString())
                    _status.value = _status.value.copy(lastPullMs = sinceMs)
                    restoredAny = true
                }
                if (!body.hasMore || body.events.isEmpty()) break
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Preserve local DB cleanly when server unreachable
        }

        return restoredAny
    }

    suspend fun uploadArtworkIfNeeded(songId: String) {
        if (songId.isBlank() || backedOffThisSession) return
        if (!attemptedArtworkUploads.add(songId)) return
        val session = tokenManager.currentSession ?: return
        val baseUri = session.serverUri.trim().trimEnd('/')
        val token = session.accessToken.trim()
        if (baseUri.isBlank() || token.isBlank()) return

        val bytes = runCatching { artworkBytesProvider?.invoke(songId) }.getOrNull() ?: return
        if (bytes.isEmpty()) return

        runCatching {
            val api = apiServiceProvider(baseUri)
            val body = bytes.toRequestBody("image/jpeg".toMediaType())
            val resp = api.uploadMusicStatArtwork(songId = songId, jpegBytes = body, token = "Bearer $token")
            if (resp.code() == 404 || resp.code() == 501) {
                markUnsupportedPreUpgrade(resp.code())
            }
        }
    }

    private suspend fun pushMusicStatsLocked(baseUri: String, token: String, force: Boolean): Boolean {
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
        val dirtyItems = videoDb.getDirtyItems(limit = SYNC_BATCH_SIZE)
        val prefs = preferencesStore.current
        if (dirtyItems.isEmpty() && prefs.trackPrefsUpdatedAtMs <= 0L) return false

        val snapshotPairs = dirtyItems.map { it.rawPath to it.lastUpdatedTs }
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
            prefs = if (prefs.trackPrefsUpdatedAtMs > 0L) {
                PlaybackSyncPrefs(
                    preferredAudioLang = prefs.preferredAudioLang,
                    preferredSubtitleLang = prefs.preferredSubtitleLang,
                    subtitlesEnabled = prefs.subtitlesEnabled,
                    updatedAtMs = prefs.trackPrefsUpdatedAtMs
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
        return true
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

    companion object {
        const val SYNC_BATCH_SIZE = 200
        private const val MAX_BATCHES_PER_SYNC = 25
    }
}

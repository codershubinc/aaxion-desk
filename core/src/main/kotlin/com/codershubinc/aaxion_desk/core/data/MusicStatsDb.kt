package com.codershubinc.aaxion_desk.core.data

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class LocalPlaySessionRecord(
    @SerializedName("session_id") val sessionId: String,
    @SerializedName("song_key") val songKey: String,
    @SerializedName("track_id") val trackId: Long = 0L,
    @SerializedName("raw_path") val rawPath: String = "",
    @SerializedName("title") val title: String,
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("source_app") val sourceApp: String = "aaxion_desk",
    @SerializedName("started_at_ms") val startedAtMs: Long,
    @SerializedName("date_local") val dateLocal: String,
    @SerializedName("tz_offset_min") val tzOffsetMin: Int,
    @SerializedName("listened_ms") val listenedMs: Long = 0L,
    @SerializedName("duration_ms") val durationMs: Long = 0L,
    @SerializedName("counted_play") val countedPlay: Boolean = false,
    @SerializedName("play_count_weight") val playCountWeight: Int = 1,
    @SerializedName("completed") val completed: Boolean = false,
    @SerializedName("dirty") val dirty: Boolean = true,
    @SerializedName("synced_listened_ms") val syncedListenedMs: Long = 0L,
    @SerializedName("synced_counted") val syncedCounted: Boolean = false,
    @SerializedName("updated_at_ms") val updatedAtMs: Long = startedAtMs
)

data class AckedSessionSnapshot(
    val sessionId: String,
    val listenedMs: Long,
    val countedPlay: Boolean
)

data class LocalSongStatRecord(
    @SerializedName("song_key") val songKey: String,
    @SerializedName("track_id") val trackId: Long = 0L,
    @SerializedName("title") val title: String,
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("play_count") val playCount: Long = 0L,
    @SerializedName("total_listen_ms") val totalListenMs: Long = 0L,
    @SerializedName("first_played_ms") val firstPlayedMs: Long = 0L,
    @SerializedName("last_played_ms") val lastPlayedMs: Long = 0L
)

data class LocalDailyStatRecord(
    @SerializedName("date_local") val dateLocal: String,
    @SerializedName("play_count") val playCount: Long = 0L,
    @SerializedName("total_listen_ms") val totalListenMs: Long = 0L
)

data class PlaybackTombstoneRecord(
    @SerializedName("raw_path") val rawPath: String,
    @SerializedName("deleted_at_ms") val deletedAtMs: Long
)

data class LocalMusicStatsSummary(
    val totalPlays: Long = 0L,
    val totalListenMs: Long = 0L,
    val todayPlays: Long = 0L,
    val todayListenMs: Long = 0L,
    val unsyncedCount: Int = 0,
    val topSongs: List<LocalSongStatRecord> = emptyList()
)

/**
 * Local-first SQLite store (`music_stats.db`) for music play sessions, rollup stats,
 * sync metadata, and Continue Playing tombstones.
 */
class MusicStatsDb(
    private val dataDir: Path = DesktopAppPaths.dataDir,
    private val todayDateProvider: () -> String = { LocalDate.now(ZoneId.systemDefault()).toString() }
) {
    private val dbPath: Path = dataDir.resolve("music_stats.db")
    private val lock = Any()
    private val gson = Gson()
    private val stringListType = object : TypeToken<List<String>>() {}.type

    private val _summary = MutableStateFlow(LocalMusicStatsSummary())
    val summary: StateFlow<LocalMusicStatsSummary> = _summary.asStateFlow()

    init {
        Files.createDirectories(dataDir)
        initSchema()
        refreshSummaryState()
    }

    private fun openConnection(): Connection {
        val conn = DriverManager.getConnection("jdbc:sqlite:${dbPath.toAbsolutePath()}")
        conn.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA busy_timeout=5000")
            st.execute("PRAGMA foreign_keys=ON")
        }
        return conn
    }

    private fun initSchema() {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.createStatement().use { st ->
                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS local_play_sessions (
                            session_id TEXT PRIMARY KEY,
                            song_key TEXT NOT NULL,
                            track_id INTEGER NOT NULL DEFAULT 0,
                            raw_path TEXT NOT NULL DEFAULT '',
                            title TEXT NOT NULL,
                            artists_json TEXT NOT NULL,
                            album TEXT NOT NULL DEFAULT '',
                            source_app TEXT NOT NULL DEFAULT 'aaxion_desk',
                            started_at_ms INTEGER NOT NULL,
                            date_local TEXT NOT NULL,
                            tz_offset_min INTEGER NOT NULL,
                            listened_ms INTEGER NOT NULL DEFAULT 0,
                            duration_ms INTEGER NOT NULL DEFAULT 0,
                            counted_play INTEGER NOT NULL DEFAULT 0,
                            play_count_weight INTEGER NOT NULL DEFAULT 1,
                            completed INTEGER NOT NULL DEFAULT 0,
                            dirty INTEGER NOT NULL DEFAULT 1,
                            synced_listened_ms INTEGER NOT NULL DEFAULT 0,
                            synced_counted INTEGER NOT NULL DEFAULT 0,
                            updated_at_ms INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    st.execute("CREATE INDEX IF NOT EXISTS idx_lps_dirty ON local_play_sessions(dirty)")
                    st.execute("CREATE INDEX IF NOT EXISTS idx_lps_date_local ON local_play_sessions(date_local)")
                    st.execute("CREATE INDEX IF NOT EXISTS idx_lps_started_at ON local_play_sessions(started_at_ms DESC)")
                    st.execute("CREATE INDEX IF NOT EXISTS idx_lps_song_key ON local_play_sessions(song_key)")

                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS local_song_stats (
                            song_key TEXT PRIMARY KEY,
                            track_id INTEGER NOT NULL DEFAULT 0,
                            title TEXT NOT NULL,
                            artists_json TEXT NOT NULL,
                            album TEXT NOT NULL DEFAULT '',
                            play_count INTEGER NOT NULL DEFAULT 0,
                            total_listen_ms INTEGER NOT NULL DEFAULT 0,
                            first_played_ms INTEGER NOT NULL,
                            last_played_ms INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS local_daily_stats (
                            date_local TEXT PRIMARY KEY,
                            play_count INTEGER NOT NULL DEFAULT 0,
                            total_listen_ms INTEGER NOT NULL DEFAULT 0
                        )
                        """.trimIndent()
                    )
                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS local_sync_meta (
                            meta_key TEXT PRIMARY KEY,
                            meta_value TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS local_playback_tombstones (
                            raw_path TEXT PRIMARY KEY,
                            deleted_at_ms INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    var hasWeightCol = false
                    st.executeQuery("PRAGMA table_info(local_play_sessions)").use { rs ->
                        while (rs.next()) {
                            if (rs.getString("name") == "play_count_weight") {
                                hasWeightCol = true
                                break
                            }
                        }
                    }
                    if (!hasWeightCol) {
                        st.execute("ALTER TABLE local_play_sessions ADD COLUMN play_count_weight INTEGER NOT NULL DEFAULT 1")
                    }
                }
            }
        }
    }

    fun recordOrUpdateSession(record: LocalPlaySessionRecord) {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.autoCommit = false
                try {
                    upsertSessionInTx(
                        conn = conn,
                        record = record,
                        fromServerPull = false
                    )
                    conn.commit()
                } catch (e: Exception) {
                    runCatching { conn.rollback() }
                    throw e
                }
            }
            refreshSummaryState()
        }
    }

    fun mergePulledSessions(records: List<LocalPlaySessionRecord>, markUnsyncedDirty: Boolean) {
        if (records.isEmpty()) return
        synchronized(lock) {
            openConnection().use { conn ->
                conn.autoCommit = false
                try {
                    records.forEach { rec ->
                        upsertSessionInTx(
                            conn = conn,
                            record = rec,
                            fromServerPull = !markUnsyncedDirty
                        )
                    }
                    conn.commit()
                } catch (e: Exception) {
                    runCatching { conn.rollback() }
                    throw e
                }
            }
            refreshSummaryState()
        }
    }

    private fun upsertSessionInTx(
        conn: Connection,
        record: LocalPlaySessionRecord,
        fromServerPull: Boolean
    ) {
        val cleanRawPath = sanitizePersistableRawPath(record.rawPath)
        val artistsJson = gson.toJson(record.artists)
        val requestedListened = record.listenedMs.coerceAtLeast(0L)
        val requestedCounted = if (record.countedPlay) 1 else 0
        val requestedWeight = record.playCountWeight.coerceAtLeast(1)
        val requestedCompleted = if (record.completed) 1 else 0

        var existingListened = 0L
        var existingCounted = 0
        var existingWeight = 1
        var existingCompleted = 0
        var existingSyncedListened = 0L
        var existingSyncedCounted = 0
        var exists = false

        conn.prepareStatement(
            """
            SELECT listened_ms, counted_play, COALESCE(play_count_weight, 1) AS play_count_weight, completed, synced_listened_ms, synced_counted
            FROM local_play_sessions
            WHERE session_id = ?
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, record.sessionId)
            ps.executeQuery().use { rs ->
                if (rs.next()) {
                    exists = true
                    existingListened = rs.getLong("listened_ms")
                    existingCounted = rs.getInt("counted_play")
                    existingWeight = rs.getInt("play_count_weight").coerceAtLeast(1)
                    existingCompleted = rs.getInt("completed")
                    existingSyncedListened = rs.getLong("synced_listened_ms")
                    existingSyncedCounted = rs.getInt("synced_counted")
                }
            }
        }

        val finalListened = if (exists) maxOf(existingListened, requestedListened) else requestedListened
        val finalCounted = if (exists) maxOf(existingCounted, requestedCounted) else requestedCounted
        val finalWeight = if (exists) maxOf(existingWeight, requestedWeight) else requestedWeight
        val finalCompleted = if (exists) maxOf(existingCompleted, requestedCompleted) else requestedCompleted

        val finalSyncedListened = if (fromServerPull) {
            maxOf(existingSyncedListened, requestedListened)
        } else {
            existingSyncedListened
        }
        val finalSyncedCounted = if (fromServerPull) {
            maxOf(existingSyncedCounted, requestedCounted)
        } else {
            existingSyncedCounted
        }

        val dirtyInt = if (finalListened > finalSyncedListened || finalCounted > finalSyncedCounted) {
            1
        } else if (fromServerPull) {
            0
        } else if (!exists && record.dirty) {
            1
        } else if (finalListened == finalSyncedListened && finalCounted == finalSyncedCounted) {
            if (exists) 0 else if (record.dirty) 1 else 0
        } else {
            1
        }

        conn.prepareStatement(
            """
            INSERT INTO local_play_sessions (
                session_id, song_key, track_id, raw_path, title, artists_json, album, source_app,
                started_at_ms, date_local, tz_offset_min, listened_ms, duration_ms,
                counted_play, play_count_weight, completed, dirty, synced_listened_ms, synced_counted, updated_at_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(session_id) DO UPDATE SET
                track_id = CASE WHEN excluded.track_id > 0 THEN excluded.track_id ELSE local_play_sessions.track_id END,
                raw_path = CASE WHEN excluded.raw_path != '' THEN excluded.raw_path ELSE local_play_sessions.raw_path END,
                title = CASE WHEN excluded.title != '' THEN excluded.title ELSE local_play_sessions.title END,
                artists_json = CASE WHEN excluded.artists_json != '[]' THEN excluded.artists_json ELSE local_play_sessions.artists_json END,
                album = CASE WHEN excluded.album != '' THEN excluded.album ELSE local_play_sessions.album END,
                duration_ms = MAX(local_play_sessions.duration_ms, excluded.duration_ms),
                listened_ms = excluded.listened_ms,
                counted_play = excluded.counted_play,
                play_count_weight = MAX(COALESCE(local_play_sessions.play_count_weight, 1), excluded.play_count_weight),
                completed = excluded.completed,
                dirty = excluded.dirty,
                synced_listened_ms = excluded.synced_listened_ms,
                synced_counted = excluded.synced_counted,
                updated_at_ms = MAX(local_play_sessions.updated_at_ms, excluded.updated_at_ms)
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, record.sessionId)
            ps.setString(2, record.songKey)
            ps.setLong(3, record.trackId)
            ps.setString(4, cleanRawPath)
            ps.setString(5, record.title)
            ps.setString(6, artistsJson)
            ps.setString(7, record.album)
            ps.setString(8, record.sourceApp)
            ps.setLong(9, record.startedAtMs)
            ps.setString(10, record.dateLocal)
            ps.setInt(11, record.tzOffsetMin)
            ps.setLong(12, finalListened)
            ps.setLong(13, record.durationMs.coerceAtLeast(0L))
            ps.setInt(14, finalCounted)
            ps.setInt(15, finalWeight)
            ps.setInt(16, finalCompleted)
            ps.setInt(17, dirtyInt)
            ps.setLong(18, finalSyncedListened)
            ps.setInt(19, finalSyncedCounted)
            ps.setLong(20, record.updatedAtMs)
            ps.executeUpdate()
        }

        val deltaListened = (finalListened - existingListened).coerceAtLeast(0L)
        val oldPlayUnits = if (exists && existingCounted == 1) existingWeight.toLong() else 0L
        val newPlayUnits = if (finalCounted == 1) finalWeight.toLong() else 0L
        val deltaPlays = (newPlayUnits - oldPlayUnits).coerceAtLeast(0L)
        val isLegacySeed = record.sessionId.startsWith("klient_seed:") || record.sessionId.startsWith("synkerd_seed:")

        if (!exists || deltaListened > 0L || deltaPlays > 0L) {
            conn.prepareStatement(
                """
                INSERT INTO local_song_stats (
                    song_key, track_id, title, artists_json, album, play_count, total_listen_ms, first_played_ms, last_played_ms
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(song_key) DO UPDATE SET
                    track_id = CASE WHEN excluded.track_id > 0 THEN excluded.track_id ELSE local_song_stats.track_id END,
                    title = CASE WHEN excluded.title != '' THEN excluded.title ELSE local_song_stats.title END,
                    artists_json = CASE WHEN excluded.artists_json != '[]' THEN excluded.artists_json ELSE local_song_stats.artists_json END,
                    album = CASE WHEN excluded.album != '' THEN excluded.album ELSE local_song_stats.album END,
                    play_count = local_song_stats.play_count + ?,
                    total_listen_ms = local_song_stats.total_listen_ms + ?,
                    first_played_ms = MIN(local_song_stats.first_played_ms, excluded.first_played_ms),
                    last_played_ms = MAX(local_song_stats.last_played_ms, excluded.last_played_ms)
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, record.songKey)
                ps.setLong(2, record.trackId)
                ps.setString(3, record.title)
                ps.setString(4, artistsJson)
                ps.setString(5, record.album)
                ps.setLong(6, deltaPlays)
                ps.setLong(7, deltaListened)
                ps.setLong(8, record.startedAtMs)
                ps.setLong(9, record.startedAtMs)
                ps.setLong(10, deltaPlays)
                ps.setLong(11, deltaListened)
                ps.executeUpdate()
            }

            if (!isLegacySeed) {
                conn.prepareStatement(
                    """
                    INSERT INTO local_daily_stats (date_local, play_count, total_listen_ms)
                    VALUES (?, ?, ?)
                    ON CONFLICT(date_local) DO UPDATE SET
                        play_count = local_daily_stats.play_count + ?,
                        total_listen_ms = local_daily_stats.total_listen_ms + ?
                    """.trimIndent()
                ).use { ps ->
                    ps.setString(1, record.dateLocal)
                    ps.setLong(2, deltaPlays)
                    ps.setLong(3, deltaListened)
                    ps.setLong(4, deltaPlays)
                    ps.setLong(5, deltaListened)
                    ps.executeUpdate()
                }
            }
        }
    }

    fun getDirtySessions(limit: Int = 200): List<LocalPlaySessionRecord> {
        synchronized(lock) {
            val results = mutableListOf<LocalPlaySessionRecord>()
            openConnection().use { conn ->
                conn.prepareStatement(
                    """
                    SELECT * FROM local_play_sessions
                    WHERE dirty = 1
                    ORDER BY started_at_ms ASC
                    LIMIT ?
                    """.trimIndent()
                ).use { ps ->
                    ps.setInt(1, limit.coerceAtLeast(1))
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            results.add(readSessionRow(rs))
                        }
                    }
                }
            }
            return results
        }
    }

    fun getAllSessions(limit: Int = 10_000): List<LocalPlaySessionRecord> {
        synchronized(lock) {
            val results = mutableListOf<LocalPlaySessionRecord>()
            openConnection().use { conn ->
                conn.prepareStatement(
                    """
                    SELECT * FROM local_play_sessions
                    ORDER BY started_at_ms DESC
                    LIMIT ?
                    """.trimIndent()
                ).use { ps ->
                    ps.setInt(1, limit.coerceAtLeast(1))
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            results.add(readSessionRow(rs))
                        }
                    }
                }
            }
            return results
        }
    }

    fun getSessionById(sessionId: String): LocalPlaySessionRecord? {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.prepareStatement("SELECT * FROM local_play_sessions WHERE session_id = ?").use { ps ->
                    ps.setString(1, sessionId)
                    ps.executeQuery().use { rs ->
                        return if (rs.next()) readSessionRow(rs) else null
                    }
                }
            }
        }
    }

    /**
     * Marks server-acknowledged sessions clean (`dirty = 0`) ONLY if their local `listened_ms`
     * and `counted_play` have not advanced past the values sent in that batch.
     */
    fun markSessionsAcked(acked: List<AckedSessionSnapshot>) {
        if (acked.isEmpty()) return
        synchronized(lock) {
            openConnection().use { conn ->
                conn.autoCommit = false
                try {
                    conn.prepareStatement(
                        """
                        UPDATE local_play_sessions
                        SET synced_listened_ms = MAX(synced_listened_ms, ?),
                            synced_counted = MAX(synced_counted, ?),
                            dirty = CASE
                                WHEN listened_ms <= ? AND counted_play <= ? THEN 0
                                ELSE 1
                            END
                        WHERE session_id = ?
                        """.trimIndent()
                    ).use { ps ->
                        acked.forEach { snap ->
                            val countedInt = if (snap.countedPlay) 1 else 0
                            ps.setLong(1, snap.listenedMs)
                            ps.setInt(2, countedInt)
                            ps.setLong(3, snap.listenedMs)
                            ps.setInt(4, countedInt)
                            ps.setString(5, snap.sessionId)
                            ps.addBatch()
                        }
                        ps.executeBatch()
                    }
                    conn.commit()
                } catch (e: Exception) {
                    runCatching { conn.rollback() }
                    throw e
                }
            }
            refreshSummaryState()
        }
    }

    fun getTopSongs(limit: Int = 25): List<LocalSongStatRecord> {
        synchronized(lock) {
            val list = mutableListOf<LocalSongStatRecord>()
            openConnection().use { conn ->
                conn.prepareStatement(
                    """
                    SELECT * FROM local_song_stats
                    ORDER BY play_count DESC, total_listen_ms DESC
                    LIMIT ?
                    """.trimIndent()
                ).use { ps ->
                    ps.setInt(1, limit.coerceAtLeast(1))
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val artistsJson = rs.getString("artists_json").orEmpty()
                            val artists: List<String> = runCatching {
                                gson.fromJson<List<String>>(artistsJson, stringListType)
                            }.getOrDefault(emptyList())
                            list.add(
                                LocalSongStatRecord(
                                    songKey = rs.getString("song_key").orEmpty(),
                                    trackId = rs.getLong("track_id"),
                                    title = rs.getString("title").orEmpty(),
                                    artists = artists,
                                    album = rs.getString("album").orEmpty(),
                                    playCount = rs.getLong("play_count"),
                                    totalListenMs = rs.getLong("total_listen_ms"),
                                    firstPlayedMs = rs.getLong("first_played_ms"),
                                    lastPlayedMs = rs.getLong("last_played_ms")
                                )
                            )
                        }
                    }
                }
            }
            return list
        }
    }

    fun getDailyStats(fromDate: String? = null, toDate: String? = null): List<LocalDailyStatRecord> {
        synchronized(lock) {
            val list = mutableListOf<LocalDailyStatRecord>()
            openConnection().use { conn ->
                val sql = buildString {
                    append("SELECT * FROM local_daily_stats WHERE 1=1")
                    if (!fromDate.isNullOrBlank()) append(" AND date_local >= ?")
                    if (!toDate.isNullOrBlank()) append(" AND date_local <= ?")
                    append(" ORDER BY date_local DESC")
                }
                conn.prepareStatement(sql).use { ps ->
                    var idx = 1
                    if (!fromDate.isNullOrBlank()) ps.setString(idx++, fromDate)
                    if (!toDate.isNullOrBlank()) ps.setString(idx, toDate)
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            list.add(
                                LocalDailyStatRecord(
                                    dateLocal = rs.getString("date_local").orEmpty(),
                                    playCount = rs.getLong("play_count"),
                                    totalListenMs = rs.getLong("total_listen_ms")
                                )
                            )
                        }
                    }
                }
            }
            return list
        }
    }

    fun getMeta(key: String): String? {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.prepareStatement("SELECT meta_value FROM local_sync_meta WHERE meta_key = ?").use { ps ->
                    ps.setString(1, key)
                    ps.executeQuery().use { rs ->
                        return if (rs.next()) rs.getString("meta_value") else null
                    }
                }
            }
        }
    }

    fun setMeta(key: String, value: String) {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.prepareStatement(
                    """
                    INSERT INTO local_sync_meta (meta_key, meta_value)
                    VALUES (?, ?)
                    ON CONFLICT(meta_key) DO UPDATE SET meta_value = excluded.meta_value
                    """.trimIndent()
                ).use { ps ->
                    ps.setString(1, key)
                    ps.setString(2, value)
                    ps.executeUpdate()
                }
            }
        }
    }

    fun getUploadedArtworkKeys(): Set<String> {
        val raw = getMeta(META_UPLOADED_ARTWORK_KEYS).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split('\n').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    fun markArtworkUploaded(songKey: String) {
        val clean = songKey.trim()
        if (clean.isBlank()) return
        synchronized(lock) {
            val existing = getUploadedArtworkKeys().toMutableSet()
            if (existing.add(clean)) {
                setMeta(META_UPLOADED_ARTWORK_KEYS, existing.joinToString("\n"))
            }
        }
    }

    fun isArtworkUploaded(songKey: String): Boolean {
        val clean = songKey.trim()
        if (clean.isBlank()) return false
        return clean in getUploadedArtworkKeys()
    }

    fun addTombstone(rawPath: String, deletedAtMs: Long = System.currentTimeMillis()) {
        if (rawPath.isBlank()) return
        synchronized(lock) {
            openConnection().use { conn ->
                conn.prepareStatement(
                    """
                    INSERT INTO local_playback_tombstones (raw_path, deleted_at_ms)
                    VALUES (?, ?)
                    ON CONFLICT(raw_path) DO UPDATE SET deleted_at_ms = MAX(local_playback_tombstones.deleted_at_ms, excluded.deleted_at_ms)
                    """.trimIndent()
                ).use { ps ->
                    ps.setString(1, rawPath)
                    ps.setLong(2, deletedAtMs)
                    ps.executeUpdate()
                }
            }
        }
    }

    fun getTombstones(): List<PlaybackTombstoneRecord> {
        synchronized(lock) {
            val out = mutableListOf<PlaybackTombstoneRecord>()
            openConnection().use { conn ->
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT raw_path, deleted_at_ms FROM local_playback_tombstones ORDER BY deleted_at_ms ASC")
                        .use { rs ->
                            while (rs.next()) {
                                out.add(
                                    PlaybackTombstoneRecord(
                                        rawPath = rs.getString("raw_path").orEmpty(),
                                        deletedAtMs = rs.getLong("deleted_at_ms")
                                    )
                                )
                            }
                        }
                }
            }
            return out
        }
    }

    fun removeTombstone(rawPath: String) {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.prepareStatement("DELETE FROM local_playback_tombstones WHERE raw_path = ?").use { ps ->
                    ps.setString(1, rawPath)
                    ps.executeUpdate()
                }
            }
        }
    }

    fun wipeAllData() {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.autoCommit = false
                try {
                    conn.createStatement().use { st ->
                        st.executeUpdate("DELETE FROM local_play_sessions")
                        st.executeUpdate("DELETE FROM local_song_stats")
                        st.executeUpdate("DELETE FROM local_daily_stats")
                        st.executeUpdate("DELETE FROM local_playback_tombstones")
                        st.executeUpdate("DELETE FROM local_sync_meta")
                    }
                    conn.commit()
                } catch (e: Exception) {
                    runCatching { conn.rollback() }
                    throw e
                }
            }
            refreshSummaryState()
        }
    }

    fun refreshSummaryState() {
        val today = todayDateProvider()
        val computed = synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    var totalPlays = 0L
                    var totalListenMs = 0L
                    var todayPlays = 0L
                    var todayListenMs = 0L
                    var unsynced = 0

                    conn.createStatement().use { st ->
                        st.executeQuery("SELECT COALESCE(SUM(play_count), 0), COALESCE(SUM(total_listen_ms), 0) FROM local_daily_stats")
                            .use { rs ->
                                if (rs.next()) {
                                    totalPlays = rs.getLong(1)
                                    totalListenMs = rs.getLong(2)
                                }
                            }
                        st.executeQuery("SELECT COUNT(*) FROM local_play_sessions WHERE dirty = 1").use { rs ->
                            if (rs.next()) unsynced = rs.getInt(1)
                        }
                    }

                    conn.prepareStatement("SELECT play_count, total_listen_ms FROM local_daily_stats WHERE date_local = ?")
                        .use { ps ->
                            ps.setString(1, today)
                            ps.executeQuery().use { rs ->
                                if (rs.next()) {
                                    todayPlays = rs.getLong(1)
                                    todayListenMs = rs.getLong(2)
                                }
                            }
                        }

                    LocalMusicStatsSummary(
                        totalPlays = totalPlays,
                        totalListenMs = totalListenMs,
                        todayPlays = todayPlays,
                        todayListenMs = todayListenMs,
                        unsyncedCount = unsynced,
                        topSongs = getTopSongs(limit = 10)
                    )
                }
            }.getOrDefault(LocalMusicStatsSummary())
        }
        _summary.value = computed
    }

    private fun readSessionRow(rs: java.sql.ResultSet): LocalPlaySessionRecord {
        val artistsJson = rs.getString("artists_json").orEmpty()
        val artists: List<String> = runCatching {
            gson.fromJson<List<String>>(artistsJson, stringListType)
        }.getOrDefault(emptyList())
        return LocalPlaySessionRecord(
            sessionId = rs.getString("session_id").orEmpty(),
            songKey = rs.getString("song_key").orEmpty(),
            trackId = rs.getLong("track_id"),
            rawPath = rs.getString("raw_path").orEmpty(),
            title = rs.getString("title").orEmpty(),
            artists = artists,
            album = rs.getString("album").orEmpty(),
            sourceApp = rs.getString("source_app").orEmpty(),
            startedAtMs = rs.getLong("started_at_ms"),
            dateLocal = rs.getString("date_local").orEmpty(),
            tzOffsetMin = rs.getInt("tz_offset_min"),
            listenedMs = rs.getLong("listened_ms"),
            durationMs = rs.getLong("duration_ms"),
            countedPlay = rs.getInt("counted_play") == 1,
            playCountWeight = runCatching { rs.getInt("play_count_weight") }.getOrDefault(1).coerceAtLeast(1),
            completed = rs.getInt("completed") == 1,
            dirty = rs.getInt("dirty") == 1,
            syncedListenedMs = rs.getLong("synced_listened_ms"),
            syncedCounted = rs.getInt("synced_counted") == 1,
            updatedAtMs = rs.getLong("updated_at_ms")
        )
    }

    fun clearAll() {
        synchronized(lock) {
            try {
                openConnection().use { conn ->
                    conn.autoCommit = false
                    conn.createStatement().use { st ->
                        st.executeUpdate("DELETE FROM local_play_sessions")
                        st.executeUpdate("DELETE FROM local_song_stats")
                        st.executeUpdate("DELETE FROM local_daily_stats")
                        st.executeUpdate("DELETE FROM local_sync_meta")
                        runCatching { st.executeUpdate("DELETE FROM local_playback_tombstones") }
                    }
                    conn.commit()
                }
            } catch (_: Exception) {
                // Best-effort local reset on account switch
            }
            refreshSummaryState()
        }
    }

    companion object {
        const val META_LAST_MUSIC_PULL_MS = "last_music_pull_ms"
        const val META_PULL_CURSOR_V2_DONE = "pull_cursor_v2_done"
        const val META_LAST_PLAYBACK_PULL_MS = "last_playback_pull_ms"
        const val META_LAST_BACKUP_MS = "last_backup_ms"
        const val META_SERVER_SYNC_SUPPORTED = "server_sync_supported"
        const val META_SERVER_SYNC_CHECKED_MS = "server_sync_checked_ms"
        const val META_UPLOADED_ARTWORK_KEYS = "uploaded_artwork_keys"
        const val META_QUEUE_REVISION = "synced_queue_revision"

        fun formatDateLocal(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Pair<String, Int> {
            val instant = Instant.ofEpochMilli(epochMs)
            val zoned = instant.atZone(zoneId)
            val dateLocal = zoned.toLocalDate().toString()
            val offsetMin = zoned.offset.totalSeconds / 60
            return dateLocal to offsetMin
        }

        fun sanitizePersistableRawPath(rawPath: String): String {
            val trimmed = rawPath.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return ""
            }
            return trimmed
        }
    }
}

package com.codershubinc.aaxion_desk.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

data class VideoPlaybackMeta(
    val rawPath: String,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val subtitleDelayUs: Long = 0L,
    val audioDelayUs: Long = 0L,
    val lastUpdatedTs: Long = System.currentTimeMillis(),
    val mediaType: String = "video",
    val title: String = "",
    val subtitle: String = "",
    val artworkHint: String = "",
    val fileSize: Long = 0L,
    val isWatched: Boolean = false,
    val dirty: Boolean = true
) {
    val formattedPosition: String
        get() {
            if (positionMs <= 0L) return "0:00"
            val totalSeconds = positionMs / 1000
            val sec = totalSeconds % 60
            val min = (totalSeconds / 60) % 60
            val hrs = totalSeconds / 3600
            return if (hrs > 0) "%d:%02d:%02d".format(hrs, min, sec) else "%d:%02d".format(min, sec)
        }
}

/**
 * SQLite-backed video resume, watch completion, and track delay metadata store
 * with WAL durability, token sanitization, and LWW cross-device sync support.
 */
class VideoMetadataCacheDb(
    dataDir: Path = DesktopAppPaths.dataDir
) {
    private val dbPath: Path = dataDir.resolve("video_metadata_cache.db")
    private val lock = Any()
    private val _progressMap = MutableStateFlow<Map<String, VideoPlaybackMeta>>(emptyMap())
    val progressMap: StateFlow<Map<String, VideoPlaybackMeta>> = _progressMap.asStateFlow()

    init {
        Files.createDirectories(dataDir)
        initSchema()
        reload()
    }

    private fun openConnection(): Connection {
        val conn = DriverManager.getConnection("jdbc:sqlite:${dbPath.toAbsolutePath()}")
        conn.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA busy_timeout=5000")
        }
        return conn
    }

    private fun initSchema() {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.createStatement().use { st ->
                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS video_metadata (
                            raw_path TEXT PRIMARY KEY,
                            position_ms INTEGER,
                            duration_ms INTEGER,
                            subtitle_delay_us INTEGER,
                            audio_delay_us INTEGER,
                            last_updated_ts INTEGER,
                            media_type TEXT NOT NULL DEFAULT 'video',
                            title TEXT NOT NULL DEFAULT '',
                            subtitle TEXT NOT NULL DEFAULT '',
                            artwork_hint TEXT NOT NULL DEFAULT '',
                            file_size INTEGER NOT NULL DEFAULT 0,
                            is_watched INTEGER NOT NULL DEFAULT 0,
                            dirty INTEGER NOT NULL DEFAULT 1
                        )
                        """.trimIndent()
                    )
                    val existingCols = mutableSetOf<String>()
                    st.executeQuery("PRAGMA table_info(video_metadata)").use { rs ->
                        while (rs.next()) {
                            existingCols.add(rs.getString("name").orEmpty().lowercase())
                        }
                    }
                    val missingColumns = listOf(
                        "media_type" to "TEXT NOT NULL DEFAULT 'video'",
                        "title" to "TEXT NOT NULL DEFAULT ''",
                        "subtitle" to "TEXT NOT NULL DEFAULT ''",
                        "artwork_hint" to "TEXT NOT NULL DEFAULT ''",
                        "file_size" to "INTEGER NOT NULL DEFAULT 0",
                        "is_watched" to "INTEGER NOT NULL DEFAULT 0",
                        "dirty" to "INTEGER NOT NULL DEFAULT 1"
                    )
                    missingColumns.forEach { (col, def) ->
                        if (col !in existingCols) {
                            st.execute("ALTER TABLE video_metadata ADD COLUMN $col $def")
                        }
                    }
                }
            }
        }
    }

    private fun reload() {
        val map = mutableMapOf<String, VideoPlaybackMeta>()
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.createStatement().use { st ->
                        st.executeQuery("SELECT * FROM video_metadata").use { rs ->
                            while (rs.next()) {
                                val meta = VideoPlaybackMeta(
                                    rawPath = rs.getString("raw_path").orEmpty(),
                                    positionMs = rs.getLong("position_ms"),
                                    durationMs = rs.getLong("duration_ms"),
                                    subtitleDelayUs = rs.getLong("subtitle_delay_us"),
                                    audioDelayUs = rs.getLong("audio_delay_us"),
                                    lastUpdatedTs = rs.getLong("last_updated_ts"),
                                    mediaType = rs.getString("media_type").orEmpty().ifBlank { "video" },
                                    title = rs.getString("title").orEmpty(),
                                    subtitle = rs.getString("subtitle").orEmpty(),
                                    artworkHint = sanitizeArtworkHint(rs.getString("artwork_hint")),
                                    fileSize = rs.getLong("file_size"),
                                    isWatched = rs.getInt("is_watched") == 1,
                                    dirty = rs.getInt("dirty") == 1
                                )
                                map[meta.rawPath] = meta
                            }
                        }
                    }
                }
            }
        }
        _progressMap.value = map
    }

    fun get(rawPath: String): VideoPlaybackMeta? = _progressMap.value[rawPath]

    /**
     * Fallback matching by `(fileName, fileSize)` when a movie/series file has been relocated.
     */
    fun findBySizeAndFilename(fileName: String, fileSize: Long): VideoPlaybackMeta? {
        if (fileName.isBlank() || fileSize <= 0L) return null
        val targetName = fileName.trim().lowercase()
        return _progressMap.value.values.firstOrNull { meta ->
            meta.fileSize == fileSize && meta.rawPath.substringAfterLast('/').lowercase() == targetName
        }
    }

    fun saveProgress(
        rawPath: String,
        positionMs: Long,
        durationMs: Long,
        mediaType: String? = null,
        title: String? = null,
        subtitle: String? = null,
        artworkHint: String? = null,
        fileSize: Long? = null,
        forceResetZero: Boolean = false
    ) {
        if (rawPath.isBlank()) return
        val existing = _progressMap.value[rawPath]
        // 0ms resume guard: never clobber a non-zero resume position during initial attach before playback starts
        val safePos = if (!forceResetZero && positionMs <= 0L && existing != null && existing.positionMs > 0L) {
            existing.positionMs
        } else {
            positionMs.coerceAtLeast(0L)
        }
        val resolvedDur = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L)
        val watched = (existing?.isWatched == true) || isWatchedThresholdMet(safePos, resolvedDur)
        val sanitizedHint = artworkHint?.let(::sanitizeArtworkHint)?.takeIf { it.isNotBlank() }
            ?: existing?.artworkHint.orEmpty()

        val updated = (existing ?: VideoPlaybackMeta(rawPath = rawPath)).copy(
            positionMs = safePos,
            durationMs = resolvedDur,
            lastUpdatedTs = System.currentTimeMillis(),
            mediaType = mediaType?.takeIf { it.isNotBlank() } ?: existing?.mediaType ?: "video",
            title = title?.takeIf { it.isNotBlank() } ?: existing?.title.orEmpty(),
            subtitle = subtitle?.takeIf { it.isNotBlank() } ?: existing?.subtitle.orEmpty(),
            artworkHint = sanitizedHint,
            fileSize = fileSize?.takeIf { it > 0L } ?: existing?.fileSize ?: 0L,
            isWatched = watched,
            dirty = true
        )
        upsert(updated)
    }

    fun saveDelays(rawPath: String, audioDelayUs: Long, subtitleDelayUs: Long) {
        if (rawPath.isBlank()) return
        val existing = _progressMap.value[rawPath]
        val updated = (existing ?: VideoPlaybackMeta(rawPath = rawPath)).copy(
            audioDelayUs = audioDelayUs,
            subtitleDelayUs = subtitleDelayUs,
            lastUpdatedTs = System.currentTimeMillis(),
            dirty = true
        )
        upsert(updated)
    }

    fun clearPositionForDismiss(rawPath: String) {
        if (rawPath.isBlank()) return
        val existing = _progressMap.value[rawPath] ?: return
        val updated = existing.copy(
            positionMs = 0L,
            lastUpdatedTs = System.currentTimeMillis(),
            dirty = true
        )
        upsert(updated)
    }

    fun remove(rawPath: String) {
        if (rawPath.isBlank()) return
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.prepareStatement("DELETE FROM video_metadata WHERE raw_path = ?").use { ps ->
                        ps.setString(1, rawPath)
                        ps.executeUpdate()
                    }
                }
            }
            val map = _progressMap.value.toMutableMap()
            if (map.remove(rawPath) != null) {
                _progressMap.value = map
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.createStatement().use { st ->
                        st.executeUpdate("DELETE FROM video_metadata")
                    }
                }
            }
            _progressMap.value = emptyMap()
        }
    }

    fun getDirtyItems(limit: Int = 200): List<VideoPlaybackMeta> {
        return _progressMap.value.values
            .filter { it.dirty && it.rawPath.isNotBlank() }
            .sortedBy { it.lastUpdatedTs }
            .take(limit)
    }

    fun getAllItems(): List<VideoPlaybackMeta> = _progressMap.value.values.toList()

    fun markSynced(syncedPathsAndTimestamps: List<Pair<String, Long>>) {
        if (syncedPathsAndTimestamps.isEmpty()) return
        synchronized(lock) {
            val map = _progressMap.value.toMutableMap()
            runCatching {
                openConnection().use { conn ->
                    conn.autoCommit = false
                    conn.prepareStatement(
                        """
                        UPDATE video_metadata
                        SET dirty = CASE WHEN last_updated_ts <= ? THEN 0 ELSE dirty END
                        WHERE raw_path = ?
                        """.trimIndent()
                    ).use { ps ->
                        syncedPathsAndTimestamps.forEach { (rawPath, syncedTs) ->
                            ps.setLong(1, syncedTs)
                            ps.setString(2, rawPath)
                            ps.addBatch()
                            val current = map[rawPath]
                            if (current != null && current.lastUpdatedTs <= syncedTs) {
                                map[rawPath] = current.copy(dirty = false)
                            }
                        }
                        ps.executeBatch()
                    }
                    conn.commit()
                }
            }
            _progressMap.value = map
        }
    }

    /**
     * Last-Write-Wins merge for remote playback state or backup restore items.
     */
    fun mergeRemoteItems(
        remoteItems: List<VideoPlaybackMeta>,
        allowEqualTimestamp: Boolean = false,
        markMergedAsDirty: Boolean = false
    ): Int {
        if (remoteItems.isEmpty()) return 0
        var applied = 0
        synchronized(lock) {
            val map = _progressMap.value.toMutableMap()
            runCatching {
                openConnection().use { conn ->
                    conn.autoCommit = false
                    val ps = conn.prepareStatement(
                        """
                        INSERT OR REPLACE INTO video_metadata (
                            raw_path, position_ms, duration_ms, subtitle_delay_us, audio_delay_us, last_updated_ts,
                            media_type, title, subtitle, artwork_hint, file_size, is_watched, dirty
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    )
                    ps.use { stmt ->
                        remoteItems.forEach { rawRemote ->
                            if (rawRemote.rawPath.isBlank()) return@forEach
                            val existing = map[rawRemote.rawPath]
                            val isNewer = existing == null ||
                                if (allowEqualTimestamp) rawRemote.lastUpdatedTs >= existing.lastUpdatedTs
                                else rawRemote.lastUpdatedTs > existing.lastUpdatedTs
                            if (!isNewer) return@forEach

                            val cleanHint = sanitizeArtworkHint(rawRemote.artworkHint)
                                .ifBlank { existing?.artworkHint.orEmpty() }
                            val watched = rawRemote.isWatched ||
                                isWatchedThresholdMet(rawRemote.positionMs, rawRemote.durationMs)
                            val merged = rawRemote.copy(
                                artworkHint = cleanHint,
                                title = rawRemote.title.ifBlank { existing?.title.orEmpty() },
                                subtitle = rawRemote.subtitle.ifBlank { existing?.subtitle.orEmpty() },
                                fileSize = if (rawRemote.fileSize > 0L) rawRemote.fileSize else (existing?.fileSize ?: 0L),
                                isWatched = watched,
                                dirty = markMergedAsDirty
                            )
                            bindUpsertParams(stmt, merged)
                            stmt.addBatch()
                            map[merged.rawPath] = merged
                            applied++
                        }
                        stmt.executeBatch()
                    }
                    conn.commit()
                }
            }
            _progressMap.value = map
        }
        return applied
    }

    fun upsert(meta: VideoPlaybackMeta) {
        val clean = meta.copy(
            artworkHint = sanitizeArtworkHint(meta.artworkHint),
            isWatched = meta.isWatched || isWatchedThresholdMet(meta.positionMs, meta.durationMs)
        )
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.prepareStatement(
                        """
                        INSERT OR REPLACE INTO video_metadata (
                            raw_path, position_ms, duration_ms, subtitle_delay_us, audio_delay_us, last_updated_ts,
                            media_type, title, subtitle, artwork_hint, file_size, is_watched, dirty
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ).use { ps ->
                        bindUpsertParams(ps, clean)
                        ps.executeUpdate()
                    }
                }
            }
            val map = _progressMap.value.toMutableMap()
            map[clean.rawPath] = clean
            _progressMap.value = map
        }
    }

    private fun bindUpsertParams(ps: java.sql.PreparedStatement, meta: VideoPlaybackMeta) {
        ps.setString(1, meta.rawPath)
        ps.setLong(2, meta.positionMs)
        ps.setLong(3, meta.durationMs)
        ps.setLong(4, meta.subtitleDelayUs)
        ps.setLong(5, meta.audioDelayUs)
        ps.setLong(6, meta.lastUpdatedTs)
        ps.setString(7, meta.mediaType.ifBlank { "video" })
        ps.setString(8, meta.title)
        ps.setString(9, meta.subtitle)
        ps.setString(10, meta.artworkHint)
        ps.setLong(11, meta.fileSize)
        ps.setInt(12, if (meta.isWatched) 1 else 0)
        ps.setInt(13, if (meta.dirty) 1 else 0)
    }

    companion object {
        fun isWatchedThresholdMet(positionMs: Long, durationMs: Long): Boolean {
            if (durationMs <= 0L || positionMs <= 0L) return false
            return positionMs.toDouble() / durationMs.toDouble() >= 0.90
        }

        /**
         * Strips or rejects authenticated Aaxion server URLs (`?tkn=` or `/api/v1/`) so expiring
         * access tokens are never written to local DBs, JSON caches, or cross-device sync payloads.
         */
        fun sanitizeArtworkHint(rawUrl: String?): String {
            val trimmed = rawUrl?.trim().orEmpty()
            if (trimmed.isBlank()) return ""
            val lower = trimmed.lowercase()
            if (lower.contains("tkn=") || lower.contains("/api/v1/")) {
                return ""
            }
            return trimmed
        }
    }
}

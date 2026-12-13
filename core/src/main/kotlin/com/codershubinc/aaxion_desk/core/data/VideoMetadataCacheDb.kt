package com.codershubinc.aaxion_desk.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager

data class VideoPlaybackMeta(
    val rawPath: String,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val subtitleDelayUs: Long = 0L,
    val audioDelayUs: Long = 0L,
    val lastUpdatedTs: Long = System.currentTimeMillis()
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
 * SQLite-backed video resume & track delay metadata store.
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

    private fun openConnection() = DriverManager.getConnection("jdbc:sqlite:${dbPath.toAbsolutePath()}")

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
                            last_updated_ts INTEGER
                        )
                        """.trimIndent()
                    )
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
                                    lastUpdatedTs = rs.getLong("last_updated_ts")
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

    fun saveProgress(rawPath: String, positionMs: Long, durationMs: Long) {
        val existing = _progressMap.value[rawPath]
        val updated = (existing ?: VideoPlaybackMeta(rawPath = rawPath)).copy(
            positionMs = positionMs,
            durationMs = durationMs,
            lastUpdatedTs = System.currentTimeMillis()
        )
        upsert(updated)
    }

    fun saveDelays(rawPath: String, audioDelayUs: Long, subtitleDelayUs: Long) {
        val existing = _progressMap.value[rawPath]
        val updated = (existing ?: VideoPlaybackMeta(rawPath = rawPath)).copy(
            audioDelayUs = audioDelayUs,
            subtitleDelayUs = subtitleDelayUs,
            lastUpdatedTs = System.currentTimeMillis()
        )
        upsert(updated)
    }

    fun upsert(meta: VideoPlaybackMeta) {
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.prepareStatement(
                        """
                        INSERT OR REPLACE INTO video_metadata (
                            raw_path, position_ms, duration_ms, subtitle_delay_us, audio_delay_us, last_updated_ts
                        ) VALUES (?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ).use { ps ->
                        ps.setString(1, meta.rawPath)
                        ps.setLong(2, meta.positionMs)
                        ps.setLong(3, meta.durationMs)
                        ps.setLong(4, meta.subtitleDelayUs)
                        ps.setLong(5, meta.audioDelayUs)
                        ps.setLong(6, meta.lastUpdatedTs)
                        ps.executeUpdate()
                    }
                }
            }
            val map = _progressMap.value.toMutableMap()
            map[meta.rawPath] = meta
            _progressMap.value = map
        }
    }
}

package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.media.ParsedMediaInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.Locale

/**
 * SQLite-backed desktop cache for server-fetched IMDb / OMDb movie/series metadata and poster URLs.
 */
class OmdbMetadataCacheDb(
    dataDir: Path = DesktopAppPaths.dataDir
) {
    private val dbPath: Path = dataDir.resolve("omdb_metadata_cache.db")
    private val lock = Any()
    private val _cachedItems = MutableStateFlow<Map<String, OmdbMediaItem>>(emptyMap())
    val cachedItems: StateFlow<Map<String, OmdbMediaItem>> = _cachedItems.asStateFlow()

    init {
        Files.createDirectories(dataDir)
        initSchema()
        reloadIntoState()
    }

    private fun openConnection() = DriverManager.getConnection("jdbc:sqlite:${dbPath.toAbsolutePath()}")

    private fun initSchema() {
        synchronized(lock) {
            openConnection().use { conn ->
                conn.createStatement().use { st ->
                    st.execute(
                        """
                        CREATE TABLE IF NOT EXISTS omdb_metadata_cache (
                            query_key TEXT PRIMARY KEY,
                            raw_path TEXT,
                            imdb_id TEXT,
                            title TEXT,
                            year TEXT,
                            type TEXT,
                            poster_url TEXT,
                            plot TEXT,
                            genre TEXT,
                            rating TEXT,
                            runtime TEXT,
                            director TEXT,
                            actors TEXT,
                            rated TEXT DEFAULT '',
                            released TEXT DEFAULT '',
                            imdb_votes TEXT DEFAULT '',
                            is_custom INTEGER DEFAULT 0,
                            last_updated_ts INTEGER
                        )
                        """.trimIndent()
                    )
                    runCatching { st.execute("ALTER TABLE omdb_metadata_cache ADD COLUMN rated TEXT DEFAULT ''") }
                    runCatching { st.execute("ALTER TABLE omdb_metadata_cache ADD COLUMN released TEXT DEFAULT ''") }
                    runCatching { st.execute("ALTER TABLE omdb_metadata_cache ADD COLUMN imdb_votes TEXT DEFAULT ''") }
                    runCatching { st.execute("ALTER TABLE omdb_metadata_cache ADD COLUMN is_custom INTEGER DEFAULT 0") }
                }
            }
        }
    }

    private fun reloadIntoState() {
        val map = mutableMapOf<String, OmdbMediaItem>()
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.createStatement().use { st ->
                        st.executeQuery("SELECT * FROM omdb_metadata_cache").use { rs ->
                            while (rs.next()) {
                                val item = rs.toOmdbMediaItem()
                                map[item.queryKey] = item
                                if (item.rawPath.isNotBlank()) {
                                    map[item.rawPath] = item
                                }
                            }
                        }
                    }
                }
            }
        }
        _cachedItems.value = map
    }

    fun get(key: String): OmdbMediaItem? {
        val clean = key.lowercase(Locale.US).trim()
        return _cachedItems.value[clean] ?: _cachedItems.value[key]
    }

    fun getByPath(rawPath: String): OmdbMediaItem? = _cachedItems.value[rawPath]

    fun getForMedia(info: ParsedMediaInfo?, rawPath: String): OmdbMediaItem? {
        val map = _cachedItems.value
        map[rawPath]?.let { return it }
        if (info != null) {
            map[info.queryKey]?.let { return it }
            if (info.isSeries) {
                info.seasonKey?.let { key -> map[key]?.let { return it } }
                map[info.seriesKey]?.let { return it }
            }
        }
        return null
    }

    fun put(item: OmdbMediaItem) {
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.prepareStatement(
                        """
                        INSERT OR REPLACE INTO omdb_metadata_cache (
                            query_key, raw_path, imdb_id, title, year, type,
                            poster_url, plot, genre, rating, runtime, director, actors,
                            rated, released, imdb_votes, is_custom, last_updated_ts
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ).use { ps ->
                        ps.setString(1, item.queryKey)
                        ps.setString(2, item.rawPath)
                        ps.setString(3, item.imdbId)
                        ps.setString(4, item.title)
                        ps.setString(5, item.year)
                        ps.setString(6, item.type)
                        ps.setString(7, item.posterUrl)
                        ps.setString(8, item.plot)
                        ps.setString(9, item.genre)
                        ps.setString(10, item.rating)
                        ps.setString(11, item.runtime)
                        ps.setString(12, item.director)
                        ps.setString(13, item.actors)
                        ps.setString(14, item.rated)
                        ps.setString(15, item.released)
                        ps.setString(16, item.imdbVotes)
                        ps.setInt(17, if (item.isCustom) 1 else 0)
                        ps.setLong(18, item.lastUpdatedTs)
                        ps.executeUpdate()
                    }
                }
            }
            val mutable = _cachedItems.value.toMutableMap()
            mutable[item.queryKey] = item
            if (item.rawPath.isNotBlank()) mutable[item.rawPath] = item
            _cachedItems.value = mutable
        }
    }

    fun delete(rawPath: String, queryKey: String? = null) {
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    val whereParts = mutableListOf<String>()
                    val args = mutableListOf<String>()
                    if (rawPath.isNotBlank()) {
                        whereParts.add("raw_path = ?")
                        args.add(rawPath)
                    }
                    if (!queryKey.isNullOrBlank()) {
                        whereParts.add("query_key = ?")
                        args.add(queryKey.lowercase(Locale.US).trim())
                    }
                    if (whereParts.isNotEmpty()) {
                        conn.prepareStatement("DELETE FROM omdb_metadata_cache WHERE ${whereParts.joinToString(" OR ")}").use { ps ->
                            args.forEachIndexed { idx, arg -> ps.setString(idx + 1, arg) }
                            ps.executeUpdate()
                        }
                    }
                }
            }
            val mutable = _cachedItems.value.toMutableMap()
            if (rawPath.isNotBlank()) {
                mutable.remove(rawPath)
                mutable.entries.removeAll { it.value.rawPath == rawPath }
            }
            if (!queryKey.isNullOrBlank()) {
                mutable.remove(queryKey.lowercase(Locale.US).trim())
                mutable.remove(queryKey)
            }
            _cachedItems.value = mutable
        }
    }

    fun clear() {
        synchronized(lock) {
            runCatching {
                openConnection().use { conn ->
                    conn.createStatement().use { st -> st.execute("DELETE FROM omdb_metadata_cache") }
                }
            }
            _cachedItems.value = emptyMap()
        }
    }

    private fun ResultSet.toOmdbMediaItem(): OmdbMediaItem = OmdbMediaItem(
        queryKey = getString("query_key").orEmpty(),
        rawPath = getString("raw_path").orEmpty(),
        imdbId = getString("imdb_id").orEmpty(),
        title = getString("title").orEmpty(),
        year = getString("year").orEmpty(),
        type = getString("type").orEmpty(),
        posterUrl = getString("poster_url").orEmpty(),
        plot = getString("plot").orEmpty(),
        genre = getString("genre").orEmpty(),
        rating = getString("rating").orEmpty(),
        runtime = getString("runtime").orEmpty(),
        director = getString("director").orEmpty(),
        actors = getString("actors").orEmpty(),
        rated = runCatching { getString("rated").orEmpty() }.getOrDefault(""),
        released = runCatching { getString("released").orEmpty() }.getOrDefault(""),
        imdbVotes = runCatching { getString("imdb_votes").orEmpty() }.getOrDefault(""),
        isCustom = runCatching { getInt("is_custom") == 1 }.getOrDefault(false),
        lastUpdatedTs = getLong("last_updated_ts")
    )
}

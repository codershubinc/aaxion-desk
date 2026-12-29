package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private val SHARED_URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

/**
 * Extracts the first HTTP(S) URL from clipboard or shared text (e.g., YouTube Music share payloads).
 */
fun extractSharedMusicUrl(rawText: String?): String? {
    val text = rawText?.trim().orEmpty()
    if (text.isEmpty()) return null
    val rawMatch = SHARED_URL_REGEX.find(text)?.value ?: return null
    return rawMatch.trimEnd('.', ',', ';', ')', ']', '"', '\'')
        .takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
}

/** Category filter pills for Music Library matching AaxionMob. */
enum class MusicFilterTab(val label: String) {
    ALL("All"),
    LOSSLESS("Lossless"),
    MP3("MP3"),
    RECENTLY_ADDED("Recently Added"),
    FAVORITES("Favorites"),
    OFFLINE("Offline")
}

data class MusicLibraryStats(
    val totalTracks: Int = 0,
    val totalMinutes: Int = 0,
    val losslessCount: Int = 0,
    val mp3Count: Int = 0
) {
    val formattedSummary: String
        get() {
            if (totalTracks == 0) return "0 tracks"
            val trackWord = if (totalTracks == 1) "track" else "tracks"
            val qualityTag = if (losslessCount > 0) " • High-Res Lossless" else ""
            return "$totalTracks $trackWord • $totalMinutes min$qualityTag"
        }
}

private val LOSSLESS_EXTENSIONS = setOf("FLAC", "WAV", "ALAC", "AIFF")

fun isLosslessTrackPath(filePath: String): Boolean {
    val ext = filePath.substringBefore('?').substringAfterLast('.', "").trim().uppercase()
    return ext in LOSSLESS_EXTENSIONS
}

fun computeMusicStatsSummary(tracks: List<MusicTrack>): MusicLibraryStats {
    val totalMinutes = if (tracks.isEmpty()) 0 else {
        (tracks.sumOf { it.duration.coerceAtLeast(0.0) } / 60.0).roundToInt().coerceAtLeast(1)
    }
    val losslessCount = tracks.count { isLosslessTrackPath(it.filePath) }
    val mp3Count = tracks.count {
        it.filePath.substringBefore('?').substringAfterLast('.', "").trim().equals("mp3", ignoreCase = true)
    }
    return MusicLibraryStats(
        totalTracks = tracks.size,
        totalMinutes = totalMinutes,
        losslessCount = losslessCount,
        mp3Count = mp3Count
    )
}

fun filterMusicTracks(
    tracks: List<MusicTrack>,
    query: String,
    filter: MusicFilterTab,
    favoriteIds: Set<Long>,
    offlinePaths: Set<String> = emptySet()
): List<MusicTrack> {
    val q = query.trim()
    val queryMatched = if (q.isEmpty()) {
        tracks
    } else {
        tracks.filter { track ->
            track.displayTitle.contains(q, ignoreCase = true) ||
                track.title.contains(q, ignoreCase = true) ||
                track.displayArtist.contains(q, ignoreCase = true) ||
                track.album.contains(q, ignoreCase = true) ||
                track.filePath.substringAfterLast('/').contains(q, ignoreCase = true)
        }
    }

    return when (filter) {
        MusicFilterTab.ALL -> queryMatched
        MusicFilterTab.LOSSLESS -> queryMatched.filter { isLosslessTrackPath(it.filePath) }
        MusicFilterTab.MP3 -> queryMatched.filter {
            it.filePath.substringBefore('?').substringAfterLast('.', "").trim().equals("mp3", ignoreCase = true)
        }
        MusicFilterTab.RECENTLY_ADDED -> queryMatched.sortedWith(
            compareByDescending<MusicTrack> { it.createdAt }.thenByDescending { it.id }
        )
        MusicFilterTab.FAVORITES -> queryMatched.filter { it.id in favoriteIds }
        MusicFilterTab.OFFLINE -> queryMatched.filter { it.filePath in offlinePaths }
    }
}

/** Persistent user music playlist matching AaxionMob's `MusicPlaylist`. */
data class MusicPlaylist(
    val id: String,
    val name: String,
    val items: List<SavedAudioQueueTrack>,
    val createdAtTs: Long = System.currentTimeMillis()
) {
    val totalMinutes: Int
        get() = ((items.sumOf { it.durationMs }.coerceAtLeast(0L)) / 60_000L).toInt()

    fun toMusicTracks(): List<MusicTrack> {
        return items.map { item ->
            MusicTrack(
                id = item.id ?: item.rawPath.hashCode().toLong(),
                title = item.title,
                artist = item.artist,
                album = item.album,
                duration = item.durationMs / 1000.0,
                releaseYear = 0,
                filePath = item.rawPath,
                ytUri = item.ytUri,
                imagePath = item.imagePath,
                subsPath = item.subsPath,
                size = item.size,
                createdAt = ""
            )
        }
    }
}

fun MusicTrack.toSavedQueueTrack(): SavedAudioQueueTrack = SavedAudioQueueTrack(
    id = id,
    title = displayTitle,
    artist = displayArtist,
    album = album,
    durationMs = (duration * 1000.0).toLong().coerceAtLeast(0L),
    imagePath = imagePath,
    artworkUrl = null,
    rawPath = filePath,
    size = size,
    ytUri = ytUri,
    subsPath = subsPath,
    isLibraryTrack = true
)

fun AudioQueueItem.toSavedQueueTrack(): SavedAudioQueueTrack = SavedAudioQueueTrack(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    imagePath = imagePath,
    artworkUrl = artworkUrl,
    rawPath = rawPath,
    size = fileSize,
    ytUri = ytUri,
    subsPath = subsPath,
    isLibraryTrack = isLibraryTrack
)

class MusicFavoritesStore(
    configDir: Path = DesktopAppPaths.configDir
) {
    private val gson = Gson()
    private val lock = Any()
    private val file = configDir.resolve("music_favorites.json")
    private val _favoriteIds = MutableStateFlow<Set<Long>>(emptySet())
    val favoriteIds: StateFlow<Set<Long>> = _favoriteIds.asStateFlow()

    init {
        load()
    }

    fun isFavorite(trackId: Long): Boolean = trackId in _favoriteIds.value

    fun toggleFavorite(trackId: Long): Boolean {
        var added = false
        synchronized(lock) {
            val next = _favoriteIds.value.toMutableSet()
            added = if (trackId in next) {
                next.remove(trackId)
                false
            } else {
                next.add(trackId)
                true
            }
            _favoriteIds.value = next
            saveLocked(next)
        }
        return added
    }

    private fun load() {
        synchronized(lock) {
            if (!Files.exists(file)) return
            val setType = object : TypeToken<List<Long>>() {}.type
            val ids = runCatching {
                gson.fromJson<List<Long>>(Files.readString(file), setType)
            }.getOrNull().orEmpty()
            _favoriteIds.value = ids.toSet()
        }
    }

    private fun saveLocked(ids: Set<Long>) {
        runCatching {
            file.parent?.let { Files.createDirectories(it) }
            val tmp = file.resolveSibling("${file.fileName}.tmp")
            Files.writeString(tmp, gson.toJson(ids.toList()))
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    companion object {
        val instance: MusicFavoritesStore by lazy { MusicFavoritesStore() }
    }
}

class MusicPlaylistRepository(
    configDir: Path = DesktopAppPaths.configDir
) {
    private val gson = Gson()
    private val lock = Any()
    private val file = configDir.resolve("music_playlists.json")
    private val _playlists = MutableStateFlow<List<MusicPlaylist>>(emptyList())
    val playlists: StateFlow<List<MusicPlaylist>> = _playlists.asStateFlow()

    init {
        load()
    }

    fun createPlaylist(name: String, initialItems: List<SavedAudioQueueTrack> = emptyList()): MusicPlaylist? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return null
        val playlist = MusicPlaylist(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            items = initialItems.distinctBy { it.rawPath }
        )
        synchronized(lock) {
            val next = listOf(playlist) + _playlists.value
            _playlists.value = next
            saveLocked(next)
        }
        return playlist
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        synchronized(lock) {
            val next = _playlists.value.map { pl ->
                if (pl.id == playlistId) pl.copy(name = clean) else pl
            }
            _playlists.value = next
            saveLocked(next)
        }
    }

    fun deletePlaylist(playlistId: String) {
        synchronized(lock) {
            val next = _playlists.value.filterNot { it.id == playlistId }
            _playlists.value = next
            saveLocked(next)
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: SavedAudioQueueTrack) {
        synchronized(lock) {
            val next = _playlists.value.map { pl ->
                if (pl.id == playlistId && pl.items.none { it.rawPath == track.rawPath }) {
                    pl.copy(items = pl.items + track)
                } else {
                    pl
                }
            }
            _playlists.value = next
            saveLocked(next)
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, rawPath: String) {
        synchronized(lock) {
            val next = _playlists.value.map { pl ->
                if (pl.id == playlistId) pl.copy(items = pl.items.filterNot { it.rawPath == rawPath }) else pl
            }
            _playlists.value = next
            saveLocked(next)
        }
    }

    private fun load() {
        synchronized(lock) {
            if (!Files.exists(file)) return
            val listType = object : TypeToken<List<MusicPlaylist>>() {}.type
            val parsed = runCatching {
                gson.fromJson<List<MusicPlaylist>>(Files.readString(file), listType)
            }.getOrNull().orEmpty()
            _playlists.value = parsed.filter { it.id.isNotBlank() && it.name.isNotBlank() }
        }
    }

    private fun saveLocked(list: List<MusicPlaylist>) {
        runCatching {
            file.parent?.let { Files.createDirectories(it) }
            val tmp = file.resolveSibling("${file.fileName}.tmp")
            Files.writeString(tmp, gson.toJson(list))
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    companion object {
        val instance: MusicPlaylistRepository by lazy { MusicPlaylistRepository() }
    }
}

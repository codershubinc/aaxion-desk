package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path

/**
 * Persisted recent playback manager powering Continue Playing on HomeScreen.
 * Reconciles JSON history with SQLite video resume & OMDB poster caches.
 */
class RecentPlaybackManager(
    dataDir: Path = DesktopAppPaths.dataDir,
    private val videoDb: VideoMetadataCacheDb? = null,
    private val omdbDb: OmdbMetadataCacheDb? = null,
    private val musicStatsDb: MusicStatsDb? = null
) {
    var onTombstoneAdded: ((String) -> Unit)? = null
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val historyFile: Path = dataDir.resolve("recent_playback.json")
    private val savedAudioQueueFile: Path = dataDir.resolve("saved_audio_queue_session.json")
    private val lock = Any()
    private val maxItems = 24

    private val _recentItems = MutableStateFlow<List<RecentMediaItem>>(emptyList())
    val recentItems: StateFlow<List<RecentMediaItem>> = _recentItems.asStateFlow()

    private val _savedAudioQueue = MutableStateFlow<SavedAudioQueueSession?>(null)
    val savedAudioQueue: StateFlow<SavedAudioQueueSession?> = _savedAudioQueue.asStateFlow()

    init {
        Files.createDirectories(dataDir)
        _recentItems.value = loadFromDisk()
        refreshFromCache()
        _savedAudioQueue.value = loadSavedAudioQueueFromDisk()
    }

    fun recordPlayback(item: RecentMediaItem) {
        if (!item.isVideo) return
        val sanitizedArtwork = VideoMetadataCacheDb.sanitizeArtworkHint(item.artworkUrl).takeIf { it.isNotBlank() }
        val cleanItem = item.copy(artworkUrl = sanitizedArtwork)
        musicStatsDb?.removeTombstone(cleanItem.rawPath)
        synchronized(lock) {
            val current = _recentItems.value.toMutableList()
            val idx = current.indexOfFirst { it.rawPath == cleanItem.rawPath }
            val merged = if (idx >= 0) {
                val prev = current.removeAt(idx)
                cleanItem.copy(
                    artworkUrl = cleanItem.artworkUrl?.takeIf { it.isNotBlank() } ?: prev.artworkUrl,
                    durationMs = if (cleanItem.durationMs > 0L) cleanItem.durationMs else prev.durationMs,
                    progressMs = if (cleanItem.progressMs > 0L) cleanItem.progressMs else prev.progressMs,
                    size = if (cleanItem.size > 0L) cleanItem.size else prev.size
                )
            } else {
                cleanItem
            }
            current.add(0, merged)
            val trimmed = current.take(maxItems)
            _recentItems.value = trimmed
            saveToDisk(trimmed)
        }
    }

    fun updateProgress(rawPath: String, positionMs: Long, durationMs: Long, persist: Boolean = false) {
        if (rawPath.isBlank()) return
        synchronized(lock) {
            val current = _recentItems.value.toMutableList()
            val idx = current.indexOfFirst { it.rawPath == rawPath }
            if (idx < 0) return
            val existing = current[idx]
            val updated = existing.copy(
                progressMs = positionMs.coerceAtLeast(0L),
                durationMs = if (durationMs > 0L) durationMs else existing.durationMs,
                lastPlayedTs = System.currentTimeMillis()
            )
            current[idx] = updated
            _recentItems.value = current
            if (persist) {
                saveToDisk(current)
            }
        }
    }

    fun refreshFromCache() {
        val tombstonesByPath = musicStatsDb?.getTombstones()?.associate { it.rawPath to it.deletedAtMs }.orEmpty()
        synchronized(lock) {
            val existing = _recentItems.value.associateBy { it.rawPath }.toMutableMap()
            videoDb?.progressMap?.value?.forEach { (rawPath, meta) ->
                if (rawPath.isBlank()) return@forEach
                val deletedAt = tombstonesByPath[rawPath]
                if (deletedAt != null && meta.lastUpdatedTs <= deletedAt) {
                    existing.remove(rawPath)
                    return@forEach
                }
                val fileName = rawPath.substringAfterLast('/')
                val parsed = MediaTitleParser.parse(fileName)
                val omdb = omdbDb?.getForMedia(parsed, rawPath)
                val resolvedTitle = meta.title.takeIf { it.isNotBlank() }
                    ?: parsed.getFormattedTitle(omdb?.title)
                val poster = omdb?.posterUrl?.takeIf { omdb.hasPoster }
                    ?: meta.artworkHint.takeIf { it.isNotBlank() }
                val prev = existing[rawPath]
                if (prev != null) {
                    existing[rawPath] = prev.copy(
                        title = resolvedTitle.ifBlank { prev.title },
                        subtitle = meta.subtitle.takeIf { it.isNotBlank() } ?: prev.subtitle,
                        progressMs = meta.positionMs.takeIf { it > 0L } ?: prev.progressMs,
                        durationMs = meta.durationMs.takeIf { it > 0L } ?: prev.durationMs,
                        artworkUrl = poster ?: VideoMetadataCacheDb.sanitizeArtworkHint(prev.artworkUrl).takeIf { it.isNotBlank() },
                        size = meta.fileSize.takeIf { it > 0L } ?: prev.size,
                        lastPlayedTs = maxOf(prev.lastPlayedTs, meta.lastUpdatedTs)
                    )
                } else if (meta.positionMs > 0L) {
                    val subtitle = meta.subtitle.takeIf { it.isNotBlank() }
                        ?: omdb?.year?.takeIf { it.isNotBlank() }
                        ?: if (meta.mediaType.equals("series", ignoreCase = true)) "Series" else "Video"
                    existing[rawPath] = RecentMediaItem(
                        id = rawPath,
                        title = resolvedTitle.ifBlank { fileName },
                        subtitle = subtitle,
                        rawPath = rawPath,
                        isVideo = true,
                        isAudio = false,
                        durationMs = meta.durationMs,
                        progressMs = meta.positionMs,
                        artworkUrl = poster,
                        size = meta.fileSize,
                        lastPlayedTs = meta.lastUpdatedTs
                    )
                }
            }

            // Enrich any stored video entries with newly fetched OMDB posters/titles
            val enriched = existing.values
                .filter { it.isVideo }
                .map { item ->
                    val fileName = item.rawPath.substringAfterLast('/')
                    val parsed = MediaTitleParser.parse(fileName)
                    val omdb = omdbDb?.getForMedia(parsed, item.rawPath)
                    val poster = omdb?.posterUrl?.takeIf { omdb.hasPoster }
                        ?: VideoMetadataCacheDb.sanitizeArtworkHint(item.artworkUrl).takeIf { it.isNotBlank() }
                    val title = if (omdb != null && !omdb.isNotFound && omdb.title.isNotBlank()) {
                        parsed.getFormattedTitle(omdb.title)
                    } else item.title
                    item.copy(title = title, artworkUrl = poster)
                }.sortedByDescending { it.lastPlayedTs }.take(maxItems)

            _recentItems.value = enriched
            saveToDisk(enriched)
        }
    }

    fun removeItem(rawPath: String) {
        synchronized(lock) {
            val next = _recentItems.value.filterNot { it.rawPath == rawPath }
            _recentItems.value = next
            saveToDisk(next)
        }
        videoDb?.clearPositionForDismiss(rawPath)
        musicStatsDb?.addTombstone(rawPath)
        onTombstoneAdded?.invoke(rawPath)
    }

    fun clearAll() {
        synchronized(lock) {
            _recentItems.value = emptyList()
            saveToDisk(emptyList())
        }
    }

    fun saveAudioQueueSession(session: SavedAudioQueueSession) {
        val cappedItems = session.items.take(MAX_SAVED_QUEUE_ITEMS).map { track ->
            track.copy(
                artworkUrl = VideoMetadataCacheDb.sanitizeArtworkHint(track.artworkUrl).takeIf { it.isNotBlank() }
            )
        }
        if (cappedItems.isEmpty()) {
            clearAudioQueueSession()
            return
        }
        val clampedIndex = session.currentIndex.coerceIn(0, cappedItems.lastIndex)
        val activeDur = cappedItems[clampedIndex].durationMs
        val cleanSession = session.copy(
            queueLabel = session.queueLabel.ifBlank { "Music Queue" },
            currentIndex = clampedIndex,
            positionMs = session.positionMs.coerceAtLeast(0L),
            durationMs = session.durationMs.takeIf { it > 0L } ?: activeDur.coerceAtLeast(0L),
            items = cappedItems,
            updatedAtTs = session.updatedAtTs.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
        synchronized(lock) {
            _savedAudioQueue.value = cleanSession
            saveAudioQueueToDisk(cleanSession)
        }
    }

    fun updateAudioQueueProgress(index: Int, positionMs: Long, durationMs: Long = 0L) {
        synchronized(lock) {
            val current = _savedAudioQueue.value ?: return
            if (current.items.isEmpty()) return
            val clampedIndex = index.coerceIn(0, current.items.lastIndex)
            val resolvedDuration = when {
                durationMs > 0L -> durationMs
                clampedIndex == current.currentIndex && current.durationMs > 0L -> current.durationMs
                else -> current.items[clampedIndex].durationMs.coerceAtLeast(0L)
            }
            val updatedItems = if (durationMs > 0L && current.items[clampedIndex].durationMs <= 0L) {
                current.items.mapIndexed { idx, track ->
                    if (idx == clampedIndex) track.copy(durationMs = durationMs) else track
                }
            } else {
                current.items
            }
            val updated = current.copy(
                currentIndex = clampedIndex,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = resolvedDuration,
                items = updatedItems,
                updatedAtTs = System.currentTimeMillis()
            )
            _savedAudioQueue.value = updated
            saveAudioQueueToDisk(updated)
        }
    }

    fun clearAudioQueueSession() {
        synchronized(lock) {
            _savedAudioQueue.value = null
            runCatching { Files.deleteIfExists(savedAudioQueueFile) }
        }
    }

    private fun loadFromDisk(): List<RecentMediaItem> {
        if (!Files.exists(historyFile)) return emptyList()
        return runCatching {
            val json = Files.readString(historyFile)
            val listType = object : TypeToken<List<RecentMediaItem>>() {}.type
            gson.fromJson<List<RecentMediaItem>>(json, listType).orEmpty().filter { it.isVideo }
        }.getOrDefault(emptyList())
    }

    private fun saveToDisk(items: List<RecentMediaItem>) {
        runCatching {
            Files.createDirectories(historyFile.parent)
            Files.writeString(historyFile, gson.toJson(items))
        }
    }

    private fun loadSavedAudioQueueFromDisk(): SavedAudioQueueSession? {
        if (!Files.exists(savedAudioQueueFile)) return null
        return runCatching {
            val json = Files.readString(savedAudioQueueFile)
            val parsed = gson.fromJson(json, SavedAudioQueueSession::class.java) ?: return@runCatching null
            val cappedItems = parsed.items.take(MAX_SAVED_QUEUE_ITEMS)
            if (cappedItems.isEmpty()) return@runCatching null
            val clampedIndex = parsed.currentIndex.coerceIn(0, cappedItems.lastIndex)
            parsed.copy(
                queueLabel = parsed.queueLabel.ifBlank { "Music Queue" },
                currentIndex = clampedIndex,
                positionMs = parsed.positionMs.coerceAtLeast(0L),
                durationMs = parsed.durationMs.coerceAtLeast(0L),
                items = cappedItems
            )
        }.getOrNull()
    }

    private fun saveAudioQueueToDisk(session: SavedAudioQueueSession) {
        runCatching {
            Files.createDirectories(savedAudioQueueFile.parent)
            Files.writeString(savedAudioQueueFile, gson.toJson(session))
        }
    }

    companion object {
        private const val MAX_SAVED_QUEUE_ITEMS = 250
    }
}

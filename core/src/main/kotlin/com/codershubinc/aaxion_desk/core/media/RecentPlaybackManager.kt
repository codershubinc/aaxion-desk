package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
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
    private val omdbDb: OmdbMetadataCacheDb? = null
) {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val historyFile: Path = dataDir.resolve("recent_playback.json")
    private val lock = Any()
    private val maxItems = 24

    private val _recentItems = MutableStateFlow<List<RecentMediaItem>>(emptyList())
    val recentItems: StateFlow<List<RecentMediaItem>> = _recentItems.asStateFlow()

    init {
        Files.createDirectories(dataDir)
        _recentItems.value = loadFromDisk()
        refreshFromCache()
    }

    fun recordPlayback(item: RecentMediaItem) {
        synchronized(lock) {
            val current = _recentItems.value.toMutableList()
            val idx = current.indexOfFirst { it.rawPath == item.rawPath }
            val merged = if (idx >= 0) {
                val prev = current.removeAt(idx)
                item.copy(
                    artworkUrl = item.artworkUrl?.takeIf { it.isNotBlank() } ?: prev.artworkUrl,
                    durationMs = if (item.durationMs > 0L) item.durationMs else prev.durationMs,
                    progressMs = if (item.progressMs > 0L) item.progressMs else prev.progressMs,
                    size = if (item.size > 0L) item.size else prev.size
                )
            } else {
                item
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
        synchronized(lock) {
            val existing = _recentItems.value.associateBy { it.rawPath }.toMutableMap()
            videoDb?.progressMap?.value?.forEach { (rawPath, meta) ->
                if (rawPath.isBlank()) return@forEach
                val fileName = rawPath.substringAfterLast('/')
                val parsed = MediaTitleParser.parse(fileName)
                val omdb = omdbDb?.getForMedia(parsed, rawPath)
                val resolvedTitle = parsed.getFormattedTitle(omdb?.title)
                val poster = omdb?.posterUrl?.takeIf { omdb.hasPoster }
                val prev = existing[rawPath]
                if (prev != null) {
                    existing[rawPath] = prev.copy(
                        title = resolvedTitle.ifBlank { prev.title },
                        progressMs = meta.positionMs.takeIf { it > 0L } ?: prev.progressMs,
                        durationMs = meta.durationMs.takeIf { it > 0L } ?: prev.durationMs,
                        artworkUrl = poster ?: prev.artworkUrl,
                        lastPlayedTs = maxOf(prev.lastPlayedTs, meta.lastUpdatedTs)
                    )
                } else if (meta.positionMs > 0L) {
                    existing[rawPath] = RecentMediaItem(
                        id = rawPath,
                        title = resolvedTitle.ifBlank { fileName },
                        subtitle = omdb?.year?.takeIf { it.isNotBlank() } ?: "Video",
                        rawPath = rawPath,
                        isVideo = true,
                        isAudio = false,
                        durationMs = meta.durationMs,
                        progressMs = meta.positionMs,
                        artworkUrl = poster,
                        lastPlayedTs = meta.lastUpdatedTs
                    )
                }
            }

            // Enrich any stored entries with newly fetched OMDB posters/titles
            val enriched = existing.values.map { item ->
                if (!item.isVideo) item
                else {
                    val fileName = item.rawPath.substringAfterLast('/')
                    val parsed = MediaTitleParser.parse(fileName)
                    val omdb = omdbDb?.getForMedia(parsed, item.rawPath)
                    val poster = omdb?.posterUrl?.takeIf { omdb.hasPoster } ?: item.artworkUrl
                    val title = if (omdb != null && !omdb.isNotFound && omdb.title.isNotBlank()) {
                        parsed.getFormattedTitle(omdb.title)
                    } else item.title
                    item.copy(title = title, artworkUrl = poster)
                }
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
    }

    fun clearAll() {
        synchronized(lock) {
            _recentItems.value = emptyList()
            saveToDisk(emptyList())
        }
    }

    private fun loadFromDisk(): List<RecentMediaItem> {
        if (!Files.exists(historyFile)) return emptyList()
        return runCatching {
            val json = Files.readString(historyFile)
            val listType = object : TypeToken<List<RecentMediaItem>>() {}.type
            gson.fromJson<List<RecentMediaItem>>(json, listType).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun saveToDisk(items: List<RecentMediaItem>) {
        runCatching {
            Files.createDirectories(historyFile.parent)
            Files.writeString(historyFile, gson.toJson(items))
        }
    }
}

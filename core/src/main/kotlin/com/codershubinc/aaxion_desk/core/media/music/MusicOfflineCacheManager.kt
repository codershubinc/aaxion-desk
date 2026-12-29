package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class OfflineMusicRecord(
    val id: Long? = null,
    val rawPath: String,
    val localFilePath: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Double,
    val releaseYear: Int = 0,
    val ytUri: String = "",
    val imagePath: String = "",
    val subsPath: String = "",
    val size: Long = 0L,
    val createdAt: String = "",
    val localArtworkPath: String = "",
    val downloadedAtTs: Long = System.currentTimeMillis()
) {
    fun toMusicTrack(): MusicTrack = MusicTrack(
        id = id ?: rawPath.hashCode().toLong(),
        title = title,
        artist = artist,
        album = album,
        duration = durationSec,
        releaseYear = releaseYear,
        filePath = rawPath,
        ytUri = ytUri,
        imagePath = imagePath,
        subsPath = subsPath,
        size = size,
        createdAt = createdAt
    )

    companion object {
        fun fromMusicTrack(
            track: MusicTrack,
            localFilePath: String,
            size: Long = track.size,
            localArtworkPath: String = "",
            downloadedAtTs: Long = System.currentTimeMillis()
        ): OfflineMusicRecord = OfflineMusicRecord(
            id = track.id,
            rawPath = track.filePath,
            localFilePath = localFilePath,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationSec = track.duration,
            releaseYear = track.releaseYear,
            ytUri = track.ytUri,
            imagePath = track.imagePath,
            subsPath = track.subsPath,
            size = size,
            createdAt = track.createdAt,
            localArtworkPath = localArtworkPath,
            downloadedAtTs = downloadedAtTs
        )
    }
}

data class OfflineBatchDownloadState(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val failed: Int = 0,
    val currentTitle: String = ""
)

/**
 * Persistent desktop offline music cache storing audio tracks and cover artwork locally
 * for zero-latency disk playback and offline listening parity with AaxionMob.
 */
class MusicOfflineCacheManager(
    configRoot: Path = DesktopAppPaths.configDir,
    cacheRoot: Path = DesktopAppPaths.cacheDir,
    private val client: OkHttpClient = HttpClientFactory.uploadClient
) {
    private val gson = Gson()
    private val indexLock = Any()
    private val offlineRoot = cacheRoot.resolve("offline_music")
    private val audioDir = offlineRoot.resolve("audio")
    private val artworkDir = offlineRoot.resolve("artwork")
    private val indexFile = configRoot.resolve("music_offline_index.json")
    private val managerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var batchJob: Job? = null

    private val _offlineRecords = MutableStateFlow<Map<String, OfflineMusicRecord>>(emptyMap())
    val offlineRecords: StateFlow<Map<String, OfflineMusicRecord>> = _offlineRecords.asStateFlow()

    private val _downloadingProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadingProgress: StateFlow<Map<String, Float>> = _downloadingProgress.asStateFlow()

    private val _batchDownloadState = MutableStateFlow(OfflineBatchDownloadState())
    val batchDownloadState: StateFlow<OfflineBatchDownloadState> = _batchDownloadState.asStateFlow()

    init {
        Files.createDirectories(audioDir)
        Files.createDirectories(artworkDir)
        loadIndex()
    }

    fun isDownloaded(rawPath: String): Boolean = resolvePlayablePath(rawPath) != null

    fun resolvePlayablePath(rawPath: String): String? {
        val record = _offlineRecords.value[rawPath] ?: return null
        val path = runCatching { Path.of(record.localFilePath) }.getOrNull() ?: return null
        return if (Files.exists(path) && runCatching { Files.size(path) > 0L }.getOrDefault(false)) {
            path.toAbsolutePath().toString()
        } else {
            null
        }
    }

    fun resolveLocalArtworkUri(rawPath: String): String? {
        val record = _offlineRecords.value[rawPath] ?: return null
        if (record.localArtworkPath.isBlank()) return null
        val path = runCatching { Path.of(record.localArtworkPath) }.getOrNull() ?: return null
        return if (Files.exists(path) && runCatching { Files.size(path) > 0L }.getOrDefault(false)) {
            path.toUri().toString()
        } else {
            null
        }
    }

    fun getOfflineMusicTracks(): List<MusicTrack> {
        return _offlineRecords.value.values
            .filter { record ->
                val p = runCatching { Path.of(record.localFilePath) }.getOrNull()
                p != null && Files.exists(p) && runCatching { Files.size(p) > 0L }.getOrDefault(false)
            }
            .sortedByDescending { it.downloadedAtTs }
            .map { it.toMusicTrack() }
    }

    suspend fun downloadTrackOffline(
        track: MusicTrack,
        baseUrl: String,
        token: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (track.filePath.isBlank() || baseUrl.isBlank()) return@withContext false
        if (isDownloaded(track.filePath)) {
            val existing = _offlineRecords.value[track.filePath]
            val artUrl = track.imagePath.takeIf { it.isNotBlank() }?.let {
                AaxionUrlBuilder.buildMusicArtworkUrl(baseUrl, it, token)
            }
            if (existing != null && !artUrl.isNullOrBlank() && resolveLocalArtworkUri(track.filePath) == null) {
                val artPath = downloadArtwork(artUrl, track.filePath)
                if (artPath != null) {
                    upsertRecord(existing.copy(localArtworkPath = artPath))
                }
            }
            return@withContext true
        }

        val streamUrl = if (track.id > 0L) {
            AaxionUrlBuilder.buildMusicStreamUrl(baseUrl, track.id, token)
        } else {
            AaxionUrlBuilder.buildStreamUrl(baseUrl, track.filePath, token)
        }
        val ext = track.filePath.substringAfterLast('.', "mp3").substringBefore('?').ifBlank { "mp3" }
        val targetPath = audioDir.resolve("${sha256Hex(track.filePath)}.$ext")
        val partPath = targetPath.resolveSibling("${targetPath.fileName}.part")

        _downloadingProgress.update { it + (track.filePath to 0f) }
        return@withContext try {
            val req = Request.Builder().url(streamUrl).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    runCatching { Files.deleteIfExists(partPath) }
                    return@withContext false
                }
                val body = res.body ?: return@withContext false
                val total = body.contentLength()
                var readTotal = 0L

                body.byteStream().use { input ->
                    Files.newOutputStream(partPath).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (currentCoroutineContext().isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            readTotal += read
                            if (total > 0L) {
                                _downloadingProgress.update { map ->
                                    map + (track.filePath to (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                if (!currentCoroutineContext().isActive) {
                    runCatching { Files.deleteIfExists(partPath) }
                    return@withContext false
                }
                try {
                    Files.move(partPath, targetPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {
                    Files.move(partPath, targetPath, StandardCopyOption.REPLACE_EXISTING)
                }
                val artUrl = track.imagePath.takeIf { it.isNotBlank() }?.let {
                    AaxionUrlBuilder.buildMusicArtworkUrl(baseUrl, it, token)
                }
                val localArt = artUrl?.let { downloadArtwork(it, track.filePath) }.orEmpty()
                val record = OfflineMusicRecord.fromMusicTrack(
                    track = track,
                    localFilePath = targetPath.toAbsolutePath().toString(),
                    size = runCatching { Files.size(targetPath) }.getOrDefault(track.size),
                    localArtworkPath = localArt
                )
                upsertRecord(record)
                true
            }
        } catch (_: Exception) {
            runCatching { Files.deleteIfExists(partPath) }
            false
        } finally {
            _downloadingProgress.update { it - track.filePath }
        }
    }

    fun downloadAllOffline(
        tracks: List<MusicTrack>,
        baseUrl: String,
        token: String,
        onComplete: ((completed: Int, failed: Int) -> Unit)? = null
    ) {
        if (batchJob?.isActive == true || baseUrl.isBlank()) return
        val pending = tracks.filter { !isDownloaded(it.filePath) }
        if (pending.isEmpty()) {
            onComplete?.invoke(tracks.size, 0)
            return
        }
        batchJob = managerScope.launch {
            var completed = 0
            var failed = 0
            _batchDownloadState.value = OfflineBatchDownloadState(
                isRunning = true,
                completed = 0,
                total = pending.size,
                failed = 0,
                currentTitle = pending.firstOrNull()?.displayTitle.orEmpty()
            )
            val semaphore = Semaphore(3)
            coroutineScope {
                pending.map { track ->
                    async {
                        semaphore.withPermit {
                            if (!isActive) return@withPermit
                            _batchDownloadState.update { it.copy(currentTitle = track.displayTitle) }
                            val ok = downloadTrackOffline(track, baseUrl, token)
                            synchronized(indexLock) {
                                if (ok) completed++ else failed++
                                _batchDownloadState.update {
                                    it.copy(completed = completed, failed = failed)
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
            _batchDownloadState.value = OfflineBatchDownloadState(
                isRunning = false,
                completed = completed,
                total = pending.size,
                failed = failed
            )
            onComplete?.invoke(completed, failed)
        }
    }

    fun cancelAllDownloads() {
        batchJob?.cancel()
        batchJob = null
        _batchDownloadState.value = OfflineBatchDownloadState()
    }

    fun removeTrackOffline(rawPath: String) {
        val removed = synchronized(indexLock) {
            val map = _offlineRecords.value.toMutableMap()
            val prev = map.remove(rawPath)
            _offlineRecords.value = map
            persistIndexLocked(map)
            prev
        }
        removed?.let { rec ->
            runCatching { Files.deleteIfExists(Path.of(rec.localFilePath)) }
            if (rec.localArtworkPath.isNotBlank()) {
                runCatching { Files.deleteIfExists(Path.of(rec.localArtworkPath)) }
            }
        }
    }

    fun clearAllOfflineCache() {
        cancelAllDownloads()
        synchronized(indexLock) {
            _offlineRecords.value = emptyMap()
            persistIndexLocked(emptyMap())
        }
        runCatching {
            listOf(audioDir, artworkDir).forEach { dir ->
                if (Files.exists(dir)) {
                    Files.list(dir).use { s -> s.forEach { runCatching { Files.deleteIfExists(it) } } }
                }
            }
        }
    }

    fun getCacheSizeBytes(): Long = runCatching {
        listOf(audioDir, artworkDir).sumOf { dir ->
            if (!Files.exists(dir)) 0L else Files.list(dir).use { stream ->
                stream.filter { Files.isRegularFile(it) }
                    .mapToLong { runCatching { Files.size(it) }.getOrDefault(0L) }
                    .sum()
            }
        }
    }.getOrDefault(0L)

    private fun downloadArtwork(artworkUrl: String, trackRawPath: String): String? {
        return runCatching {
            val target = artworkDir.resolve("${sha256Hex(trackRawPath)}.jpg")
            if (Files.exists(target) && Files.size(target) > 0L) {
                return target.toAbsolutePath().toString()
            }
            val tmp = target.resolveSibling("${target.fileName}.part")
            val req = Request.Builder().url(artworkUrl).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val bytes = res.body?.bytes()?.takeIf { it.isNotEmpty() } ?: return@runCatching null
                Files.write(tmp, bytes)
                try {
                    Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
                }
                target.toAbsolutePath().toString()
            }
        }.getOrNull()
    }

    private fun upsertRecord(record: OfflineMusicRecord) {
        synchronized(indexLock) {
            val next = _offlineRecords.value.toMutableMap()
            next[record.rawPath] = record
            _offlineRecords.value = next
            persistIndexLocked(next)
        }
    }

    private fun loadIndex() {
        synchronized(indexLock) {
            if (!Files.exists(indexFile)) return
            val listType = object : TypeToken<List<OfflineMusicRecord>>() {}.type
            val parsed = runCatching {
                gson.fromJson<List<OfflineMusicRecord>>(Files.readString(indexFile), listType)
            }.getOrNull().orEmpty()
            val valid = parsed.filter { rec ->
                val p = runCatching { Path.of(rec.localFilePath) }.getOrNull()
                p != null && Files.exists(p) && runCatching { Files.size(p) > 0L }.getOrDefault(false)
            }
            val map = valid.associateBy { it.rawPath }
            _offlineRecords.value = map
            if (valid.size != parsed.size) {
                persistIndexLocked(map)
            }
        }
    }

    private fun persistIndexLocked(map: Map<String, OfflineMusicRecord>) {
        runCatching {
            indexFile.parent?.let { Files.createDirectories(it) }
            val tmp = indexFile.resolveSibling("${indexFile.fileName}.tmp")
            Files.writeString(tmp, gson.toJson(map.values.toList()))
            try {
                Files.move(tmp, indexFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
                Files.move(tmp, indexFile, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        val instance: MusicOfflineCacheManager by lazy { MusicOfflineCacheManager() }
    }
}

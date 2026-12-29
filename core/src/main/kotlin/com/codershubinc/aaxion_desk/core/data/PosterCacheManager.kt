package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.AuthInterceptor
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Persistent bounded local artwork & poster cache under `<cacheDir>/posters`.
 * Uses token-agnostic canonical keys so LAN <-> Tunnel switches and 4h token refreshes
 * reuse cached bytes on disk, deduplicates concurrent fetches, and evicts oldest files
 * beyond [maxCacheBytes].
 */
class PosterCacheManager(
    cacheDir: Path = DesktopAppPaths.cacheDir,
    private val maxCacheBytes: Long = MAX_CACHE_BYTES
) {
    private val postersDir: Path = cacheDir.resolve("posters")
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<ByteArray?>>()
    private val pruneLock = Any()

    init {
        Files.createDirectories(postersDir)
    }

    fun getCachedFile(url: String?): Path? {
        val clean = url?.trim().orEmpty()
        if (clean.isBlank() || clean.equals("N/A", ignoreCase = true) || clean == "NOT_FOUND") return null
        val key = AaxionUrlBuilder.canonicalImageCacheKey(clean).ifBlank { clean }
        val file = postersDir.resolve(hashKey(key))
        return if (Files.exists(file) && runCatching { Files.size(file) > 0L }.getOrDefault(false)) file else null
    }

    suspend fun fetchOrGetPosterBytes(url: String?): ByteArray? = withContext(Dispatchers.IO) {
        val clean = url?.trim().orEmpty()
        if (clean.isBlank() || clean.equals("N/A", ignoreCase = true) || clean == "NOT_FOUND") return@withContext null

        getCachedFile(clean)?.let { cached ->
            return@withContext runCatching { Files.readAllBytes(cached) }.getOrNull()
        }

        val canonical = AaxionUrlBuilder.canonicalImageCacheKey(clean).ifBlank { clean }
        inFlight[canonical]?.let { existing ->
            return@withContext runCatching { existing.get() }.getOrNull()
        }

        val created = CompletableFuture<ByteArray?>()
        val raced = inFlight.putIfAbsent(canonical, created)
        if (raced != null) {
            return@withContext runCatching { raced.get() }.getOrNull()
        }

        try {
            getCachedFile(clean)?.let { cached ->
                val diskBytes = runCatching { Files.readAllBytes(cached) }.getOrNull()
                if (diskBytes != null && diskBytes.isNotEmpty()) {
                    created.complete(diskBytes)
                    return@withContext diskBytes
                }
            }

            val host = runCatching { URI(clean).host.orEmpty() }.getOrDefault("")
            val isExternal = AuthInterceptor.isExternalHost(host) && !clean.contains("/api/v1/")
            val client = if (isExternal) HttpClientFactory.baseClient else HttpClientFactory.apiClient
            val reqBuilder = Request.Builder().url(clean).get()
            if (isExternal) {
                reqBuilder.header("User-Agent", "Mozilla/5.0 (AaxionDesk)")
            }

            val fetched = client.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return@use null
                res.body?.bytes()?.takeIf { it.isNotEmpty() }
            }

            if (fetched != null) {
                writeAtomically(postersDir.resolve(hashKey(canonical)), fetched)
                pruneIfNeeded()
            }
            created.complete(fetched)
            fetched
        } catch (_: Exception) {
            created.complete(null)
            null
        } finally {
            inFlight.remove(canonical, created)
        }
    }

    fun getCacheSizeBytes(): Long = runCatching {
        if (!Files.exists(postersDir)) return 0L
        Files.list(postersDir).use { stream ->
            stream.filter { Files.isRegularFile(it) }.mapToLong { runCatching { Files.size(it) }.getOrDefault(0L) }.sum()
        }
    }.getOrDefault(0L)

    fun clearCache(): Boolean = runCatching {
        synchronized(pruneLock) {
            if (Files.exists(postersDir)) {
                Files.list(postersDir).use { stream ->
                    stream.filter { Files.isRegularFile(it) }.forEach { runCatching { Files.deleteIfExists(it) } }
                }
            }
        }
        true
    }.getOrDefault(false)

    private fun writeAtomically(target: Path, bytes: ByteArray) {
        Files.createDirectories(postersDir)
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        Files.write(tmp, bytes)
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Exception) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun pruneIfNeeded() {
        if (maxCacheBytes <= 0L) return
        synchronized(pruneLock) {
            val files = runCatching {
                Files.list(postersDir).use { stream ->
                    stream.filter { Files.isRegularFile(it) && !it.fileName.toString().endsWith(".tmp") }
                        .map { it to (runCatching { Files.size(it) }.getOrDefault(0L) to runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L)) }
                        .toList()
                }
            }.getOrDefault(emptyList())

            var total = files.sumOf { it.second.first }
            if (total <= maxCacheBytes) return
            val oldestFirst = files.sortedBy { it.second.second }
            for ((path, meta) in oldestFirst) {
                if (total <= maxCacheBytes) break
                if (runCatching { Files.deleteIfExists(path) }.getOrDefault(false)) {
                    total -= meta.first
                }
            }
        }
    }

    private fun hashKey(canonicalKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(canonicalKey.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) } + ".img"
    }

    companion object {
        const val MAX_CACHE_BYTES = 256L * 1024L * 1024L

        val shared: PosterCacheManager by lazy { PosterCacheManager() }
    }
}

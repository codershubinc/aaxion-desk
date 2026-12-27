package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent local poster image cache under [DesktopAppPaths.cacheDir]/posters.
 */
class PosterCacheManager(
    cacheDir: Path = DesktopAppPaths.cacheDir
) {
    private val postersDir: Path = cacheDir.resolve("posters")
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    init {
        Files.createDirectories(postersDir)
    }

    fun getCachedFile(url: String?): Path? {
        if (url.isNullOrBlank() || url.equals("N/A", ignoreCase = true) || url == "NOT_FOUND") return null
        val file = postersDir.resolve(hashKey(url))
        return if (Files.exists(file) && Files.size(file) > 0L) file else null
    }

    suspend fun fetchOrGetPosterBytes(url: String?): ByteArray? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank() || url.equals("N/A", ignoreCase = true) || url == "NOT_FOUND") return@withContext null
        getCachedFile(url)?.let { cached ->
            return@withContext runCatching { Files.readAllBytes(cached) }.getOrNull()
        }
        if (!inFlight.add(url)) {
            return@withContext null
        }
        try {
            val client = if (url.contains("/api/v1/")) {
                HttpClientFactory.apiClient
            } else {
                HttpClientFactory.baseClient
            }
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val bytes = res.body?.bytes() ?: return@withContext null
                if (bytes.isEmpty()) return@withContext null
                Files.write(postersDir.resolve(hashKey(url)), bytes)
                bytes
            }
        } catch (_: Exception) {
            null
        } finally {
            inFlight.remove(url)
        }
    }

    private fun hashKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return digest.joinToString("") { "%02x".format(it) } + ".img"
    }
}

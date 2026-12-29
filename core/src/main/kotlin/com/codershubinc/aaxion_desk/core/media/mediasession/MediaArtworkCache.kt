package com.codershubinc.aaxion_desk.core.media.mediasession

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.AuthInterceptor
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import okhttp3.Request
import java.awt.image.BufferedImage
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * Downloads, center-crops to a square JPEG (up to [maxSquareSidePx]x[maxSquareSidePx]), and
 * persists artwork to local `file://` URIs so OS MediaSession / MPRIS2 notifications and
 * stats artwork sync share the exact same cropped artwork without auth headers or redundant fetches.
 */
class MediaArtworkCache(
    private val cacheDir: Path = DesktopAppPaths.cacheDir.resolve("media-session-art"),
    private val maxSquareSidePx: Int = SquareArtworkEncoder.MAX_SIZE_PX,
    private val jpegQuality: Float = SquareArtworkEncoder.JPEG_QUALITY,
    private val rawBytesLookup: ((url: String) -> ByteArray?)? = null,
    private val fallbackImageDecoder: ((bytes: ByteArray, contentType: String, url: String, maxSidePx: Int) -> BufferedImage?)? = null
) {
    private val memoryCache = ConcurrentHashMap<String, String>()
    private val inFlightFetches = ConcurrentHashMap<String, CompletableFuture<String?>>()

    fun getCachedFileUri(url: String): String? {
        val clean = url.trim()
        if (clean.isBlank()) return null
        if (clean.startsWith("file://", ignoreCase = true)) return clean
        val canonicalKey = AaxionUrlBuilder.canonicalImageCacheKey(clean).ifBlank { clean }
        memoryCache[canonicalKey]?.let { return it }

        val croppedFile = resolveCroppedFile(canonicalKey)
        if (Files.exists(croppedFile) && runCatching { Files.size(croppedFile) > 0L }.getOrDefault(false)) {
            val uri = croppedFile.toUri().toString()
            memoryCache[canonicalKey] = uri
            return uri
        }

        for (ext in listOf("jpg", "png", "webp", "gif")) {
            val fallback = resolveRawFallbackFile(canonicalKey, ext)
            if (Files.exists(fallback) && runCatching { Files.size(fallback) > 0L }.getOrDefault(false)) {
                val uri = fallback.toUri().toString()
                memoryCache[canonicalKey] = uri
                return uri
            }
        }
        return null
    }

    fun getOrFetchFileUri(url: String): String? {
        getCachedFileUri(url)?.let { return it }
        val clean = url.trim()
        if (clean.isBlank() || clean == "N/A" || clean == "NOT_FOUND") return null
        val canonicalKey = AaxionUrlBuilder.canonicalImageCacheKey(clean).ifBlank { clean }

        inFlightFetches[canonicalKey]?.let { existing ->
            return runCatching { existing.get() }.getOrNull()
        }
        val future = CompletableFuture<String?>()
        val race = inFlightFetches.putIfAbsent(canonicalKey, future)
        if (race != null) {
            return runCatching { race.get() }.getOrNull()
        }

        return try {
            val resolved = fetchCropAndPersist(clean, canonicalKey)
            future.complete(resolved)
            resolved
        } catch (t: Throwable) {
            future.complete(null)
            null
        } finally {
            inFlightFetches.remove(canonicalKey, future)
        }
    }

    /**
     * Returns the exact center-cropped square JPEG bytes used for OS MediaSession notifications
     * and stats artwork uploads, fetching and caching on disk if not yet present.
     */
    fun getOrFetchCroppedJpegBytes(url: String): ByteArray? {
        val clean = url.trim()
        if (clean.isBlank() || clean == "N/A" || clean == "NOT_FOUND") return null
        val canonicalKey = AaxionUrlBuilder.canonicalImageCacheKey(clean).ifBlank { clean }

        val croppedFile = resolveCroppedFile(canonicalKey)
        if (Files.exists(croppedFile) && runCatching { Files.size(croppedFile) > 0L }.getOrDefault(false)) {
            return runCatching { Files.readAllBytes(croppedFile) }.getOrNull()
        }

        getOrFetchFileUri(clean) ?: return null
        return if (Files.exists(croppedFile) && runCatching { Files.size(croppedFile) > 0L }.getOrDefault(false)) {
            runCatching { Files.readAllBytes(croppedFile) }.getOrNull()
        } else {
            null
        }
    }

    private fun fetchCropAndPersist(cleanUrl: String, canonicalKey: String): String? {
        getCachedFileUri(cleanUrl)?.let { return it }

        var contentType = ""
        val cachedRaw = runCatching { rawBytesLookup?.invoke(cleanUrl) }.getOrNull()?.takeIf { it.isNotEmpty() }
        val rawBytes = cachedRaw ?: runCatching {
            val host = runCatching { URI(cleanUrl).host.orEmpty() }.getOrDefault("")
            val client = if (AuthInterceptor.isExternalHost(host)) {
                HttpClientFactory.baseClient
            } else {
                HttpClientFactory.apiClient
            }
            client.newCall(Request.Builder().url(cleanUrl).get().build()).execute().use { res ->
                if (!res.isSuccessful) return@use null
                contentType = res.header("Content-Type").orEmpty()
                res.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull() ?: return null

        Files.createDirectories(cacheDir)
        val croppedJpeg = SquareArtworkEncoder.encodeSquareJpegFromBytes(
            bytes = rawBytes,
            contentType = contentType,
            url = cleanUrl,
            maxSidePx = maxSquareSidePx,
            quality = jpegQuality,
            fallbackDecoder = fallbackImageDecoder
        )

        val target = if (croppedJpeg != null && croppedJpeg.isNotEmpty()) {
            resolveCroppedFile(canonicalKey).also { Files.write(it, croppedJpeg) }
        } else {
            val ext = detectExtension(rawBytes, contentType)
            resolveRawFallbackFile(canonicalKey, ext).also { Files.write(it, rawBytes) }
        }

        val uri = target.toUri().toString()
        memoryCache[canonicalKey] = uri
        return uri
    }

    fun clearCache() {
        memoryCache.clear()
        runCatching {
            if (Files.exists(cacheDir)) {
                Files.list(cacheDir).use { stream ->
                    stream.filter { Files.isRegularFile(it) }.forEach { runCatching { Files.deleteIfExists(it) } }
                }
            }
        }
    }

    private fun detectExtension(bytes: ByteArray, contentType: String): String {
        val ct = contentType.lowercase()
        return when {
            ct.contains("png") -> "png"
            ct.contains("webp") -> "webp"
            ct.contains("gif") -> "gif"
            ct.contains("jpeg") || ct.contains("jpg") -> "jpg"
            bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "png"
            bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpg"
            else -> "jpg"
        }
    }

    private fun sha256Hex(url: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun resolveCroppedFile(url: String): Path =
        cacheDir.resolve("sq${maxSquareSidePx}_${sha256Hex(url)}.jpg")

    private fun resolveRawFallbackFile(url: String, ext: String): Path =
        cacheDir.resolve("raw_${sha256Hex(url)}.$ext")
}

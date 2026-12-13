package com.codershubinc.aaxion_desk.core.media.mediasession

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.network.AuthInterceptor
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import okhttp3.Request
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Downloads and persists artwork (posters / album covers) to local `file://` URIs so desktop
 * MPRIS2 widgets (KDE Plasma, GNOME Shell, Waybar, playerctl) can display artwork without auth headers.
 */
class MediaArtworkCache(
    private val cacheDir: Path = DesktopAppPaths.cacheDir.resolve("media-session-art")
) {
    private val memoryCache = ConcurrentHashMap<String, String>()

    fun getCachedFileUri(url: String): String? {
        val clean = url.trim()
        if (clean.isBlank()) return null
        if (clean.startsWith("file://", ignoreCase = true)) return clean
        memoryCache[clean]?.let { return it }

        for (ext in listOf("jpg", "png", "webp", "gif")) {
            val target = resolveCacheFile(clean, ext)
            if (Files.exists(target) && runCatching { Files.size(target) > 0L }.getOrDefault(false)) {
                val uri = target.toUri().toString()
                memoryCache[clean] = uri
                return uri
            }
        }
        return null
    }

    fun getOrFetchFileUri(url: String): String? {
        getCachedFileUri(url)?.let { return it }
        val clean = url.trim()
        if (clean.isBlank() || clean == "N/A" || clean == "NOT_FOUND") return null

        return runCatching {
            val host = runCatching { URI(clean).host.orEmpty() }.getOrDefault("")
            val client = if (AuthInterceptor.isExternalHost(host)) {
                HttpClientFactory.baseClient
            } else {
                HttpClientFactory.apiClient
            }
            client.newCall(Request.Builder().url(clean).get().build()).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val contentType = res.header("Content-Type").orEmpty()
                val bytes = res.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                Files.createDirectories(cacheDir)
                val ext = detectExtension(bytes, contentType)
                val target = resolveCacheFile(clean, ext)
                Files.write(target, bytes)
                val uri = target.toUri().toString()
                memoryCache[clean] = uri
                uri
            }
        }.getOrNull()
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

    private fun resolveCacheFile(url: String, ext: String): Path {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return cacheDir.resolve("$digest.$ext")
    }
}

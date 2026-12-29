package com.codershubinc.aaxion_desk.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.AuthInterceptor
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import java.net.URI
import java.nio.file.Path
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.Data as SkiaData
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface as SkiaSurface
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLengthContext
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt

internal object DesktopImageDecoder {

    fun normalizeDecodeBucket(requestedMaxSizePx: Int): Int = when {
        requestedMaxSizePx <= 160 -> 160
        requestedMaxSizePx <= 320 -> 320
        requestedMaxSizePx <= 512 -> 512
        else -> requestedMaxSizePx.coerceIn(513, 1600)
    }

    fun looksLikeSvg(bytes: ByteArray, url: String = "", contentType: String? = null): Boolean {
        if (contentType?.contains("svg", ignoreCase = true) == true) return true
        val pathPart = url.substringBefore('?')
        if (pathPart.endsWith(".svg", ignoreCase = true)) return true
        val sampleLen = minOf(bytes.size, 512)
        if (sampleLen == 0) return false
        val header = String(bytes, 0, sampleLen, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return header.contains("<svg", ignoreCase = true)
    }

    fun decodeBitmap(
        bytes: ByteArray,
        url: String = "",
        contentType: String? = null,
        maxSvgSizePx: Int = 512
    ): ImageBitmap? {
        if (bytes.isEmpty()) return null
        if (looksLikeSvg(bytes, url, contentType)) {
            return rasterizeSvg(bytes, maxSvgSizePx)
        }
        return decodeRasterBounded(bytes, maxSvgSizePx)
    }

    fun decodeRasterBounded(bytes: ByteArray, maxSizePx: Int): ImageBitmap? {
        if (bytes.isEmpty()) return null
        val boundedMax = maxSizePx.coerceIn(32, 2048)
        return runCatching {
            val decoded = SkiaImage.makeFromEncoded(bytes)
            try {
                val srcW = decoded.width
                val srcH = decoded.height
                if (srcW <= 0 || srcH <= 0) return@runCatching null
                if (srcW <= boundedMax && srcH <= boundedMax) {
                    return@runCatching decoded.toComposeImageBitmap()
                }
                val scale = boundedMax.toFloat() / maxOf(srcW, srcH).toFloat()
                val targetW = (srcW * scale).roundToInt().coerceIn(1, boundedMax)
                val targetH = (srcH * scale).roundToInt().coerceIn(1, boundedMax)
                val surface = SkiaSurface.makeRasterN32Premul(targetW, targetH)
                var snapshot: SkiaImage? = null
                try {
                    surface.canvas.drawImageRect(
                        decoded,
                        SkiaRect.makeWH(srcW.toFloat(), srcH.toFloat()),
                        SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat()),
                        SamplingMode.MITCHELL,
                        null,
                        true
                    )
                    snapshot = surface.makeImageSnapshot()
                    snapshot.toComposeImageBitmap()
                } finally {
                    snapshot?.close()
                    surface.close()
                }
            } finally {
                decoded.close()
            }
        }.getOrNull()
    }

    fun rasterizeSvg(bytes: ByteArray, maxSizePx: Int): ImageBitmap? {
        if (bytes.isEmpty()) return null
        val boundedMax = maxSizePx.coerceIn(16, 2048)
        return runCatching {
            val data = SkiaData.makeFromBytes(bytes)
            val dom = SVGDOM(data)
            var surface: SkiaSurface? = null
            var snapshot: SkiaImage? = null
            try {
                val root = dom.root
                val intrinsic = root?.getIntrinsicSize(SVGLengthContext(boundedMax.toFloat(), boundedMax.toFloat()))
                val viewBox = root?.viewBox
                val rawW = when {
                    intrinsic != null && intrinsic.x > 0f && intrinsic.y > 0f -> intrinsic.x
                    viewBox != null && viewBox.width > 0f && viewBox.height > 0f -> viewBox.width
                    else -> boundedMax.toFloat()
                }
                val rawH = when {
                    intrinsic != null && intrinsic.x > 0f && intrinsic.y > 0f -> intrinsic.y
                    viewBox != null && viewBox.width > 0f && viewBox.height > 0f -> viewBox.height
                    else -> boundedMax.toFloat()
                }
                val scale = boundedMax.toFloat() / maxOf(rawW, rawH)
                val targetW = (rawW * scale).roundToInt().coerceIn(1, 2048)
                val targetH = (rawH * scale).roundToInt().coerceIn(1, 2048)

                dom.setContainerSize(targetW.toFloat(), targetH.toFloat())
                surface = SkiaSurface.makeRasterN32Premul(targetW, targetH)
                dom.render(surface.canvas)
                snapshot = surface.makeImageSnapshot()
                snapshot.toComposeImageBitmap()
            } finally {
                snapshot?.close()
                surface?.close()
                dom.close()
                data.close()
            }
        }.getOrNull()
    }
}

/**
 * Skia-backed fallback decoder for WebP and SVG artwork that [javax.imageio.ImageIO] cannot decode
 * directly. Center-crops to a square *before* scaling to [targetSquareMaxPx] so wide/tall images
 * preserve full crop resolution (e.g., 1280x720 -> 512x512).
 */
internal fun decodeSquareArtworkFallbackWithSkia(
    bytes: ByteArray,
    contentType: String = "",
    url: String = "",
    targetSquareMaxPx: Int = 512
): BufferedImage? {
    if (bytes.isEmpty()) return null
    val boundedMax = targetSquareMaxPx.coerceIn(32, 2048)
    if (DesktopImageDecoder.looksLikeSvg(bytes, url, contentType)) {
        return runCatching {
            val data = SkiaData.makeFromBytes(bytes)
            val dom = SVGDOM(data)
            var surface: SkiaSurface? = null
            var snapshot: SkiaImage? = null
            try {
                val root = dom.root
                val intrinsic = root?.getIntrinsicSize(SVGLengthContext(boundedMax.toFloat(), boundedMax.toFloat()))
                val viewBox = root?.viewBox
                val rawW = when {
                    intrinsic != null && intrinsic.x > 0f && intrinsic.y > 0f -> intrinsic.x
                    viewBox != null && viewBox.width > 0f && viewBox.height > 0f -> viewBox.width
                    else -> boundedMax.toFloat()
                }
                val rawH = when {
                    intrinsic != null && intrinsic.x > 0f && intrinsic.y > 0f -> intrinsic.y
                    viewBox != null && viewBox.width > 0f && viewBox.height > 0f -> viewBox.height
                    else -> boundedMax.toFloat()
                }
                val minRaw = minOf(rawW, rawH).coerceAtLeast(1f)
                val maxRaw = maxOf(rawW, rawH).coerceAtLeast(1f)
                val desiredScale = (boundedMax.toFloat() / minRaw).coerceAtMost(2048f / maxRaw)
                val renderW = (rawW * desiredScale).roundToInt().coerceIn(1, 2048)
                val renderH = (rawH * desiredScale).roundToInt().coerceIn(1, 2048)
                dom.setContainerSize(renderW.toFloat(), renderH.toFloat())
                surface = SkiaSurface.makeRasterN32Premul(renderW, renderH)
                dom.render(surface.canvas)
                snapshot = surface.makeImageSnapshot()
                snapshot.toComposeImageBitmap().toAwtImage()
            } finally {
                snapshot?.close()
                surface?.close()
                dom.close()
                data.close()
            }
        }.getOrNull()
    }

    return runCatching {
        val decoded = SkiaImage.makeFromEncoded(bytes)
        var surface: SkiaSurface? = null
        var snapshot: SkiaImage? = null
        try {
            val srcW = decoded.width
            val srcH = decoded.height
            if (srcW <= 0 || srcH <= 0) return@runCatching null
            val cropSide = min(srcW, srcH)
            val cropX = ((srcW - cropSide) / 2f)
            val cropY = ((srcH - cropSide) / 2f)
            val targetSide = min(cropSide, boundedMax)
            surface = SkiaSurface.makeRasterN32Premul(targetSide, targetSide)
            surface.canvas.drawImageRect(
                decoded,
                SkiaRect.makeXYWH(cropX, cropY, cropSide.toFloat(), cropSide.toFloat()),
                SkiaRect.makeWH(targetSide.toFloat(), targetSide.toFloat()),
                SamplingMode.MITCHELL,
                null,
                true
            )
            snapshot = surface.makeImageSnapshot()
            snapshot.toComposeImageBitmap().toAwtImage()
        } finally {
            snapshot?.close()
            surface?.close()
            decoded.close()
        }
    }.getOrNull()
}

internal object ImageBitmapMemoryCache {
    private const val MAX_ENTRIES = 80
    private const val MAX_BYTES = 40L * 1024L * 1024L // 40 MiB hard ceiling across decoded UI bitmaps

    private data class CachedEntry(
        val bitmap: ImageBitmap,
        val byteCount: Long
    )

    private val lock = Any()
    private val map = LinkedHashMap<String, CachedEntry>(64, 0.75f, true)
    private var totalBytes: Long = 0L

    fun getBestAvailable(cleanUrl: String, requestedBucket: Int): ImageBitmap? = synchronized(lock) {
        val stableKey = AaxionUrlBuilder.canonicalImageCacheKey(cleanUrl).ifBlank { cleanUrl }
        map["$stableKey#$requestedBucket"]?.bitmap?.let { return@synchronized it }
        if (requestedBucket <= 160) {
            map["$stableKey#320"]?.bitmap?.let { return@synchronized it }
        }
        if (requestedBucket <= 320) {
            map["$stableKey#512"]?.bitmap?.let { return@synchronized it }
        }
        null
    }

    fun put(cleanUrl: String, bucket: Int, bitmap: ImageBitmap) {
        val bytes = bitmap.width.toLong().coerceAtLeast(1L) * bitmap.height.toLong().coerceAtLeast(1L) * 4L
        if (bytes > MAX_BYTES / 2) {
            // Do not cache giant single images that would evict the entire LRU working set.
            return
        }
        val stableKey = AaxionUrlBuilder.canonicalImageCacheKey(cleanUrl).ifBlank { cleanUrl }
        val key = "$stableKey#$bucket"
        synchronized(lock) {
            map.remove(key)?.let { prev -> totalBytes -= prev.byteCount }
            map[key] = CachedEntry(bitmap = bitmap, byteCount = bytes)
            totalBytes += bytes
            val iter = map.entries.iterator()
            while (iter.hasNext() && (totalBytes > MAX_BYTES || map.size > MAX_ENTRIES)) {
                val eldest = iter.next()
                totalBytes -= eldest.value.byteCount
                iter.remove()
            }
            if (totalBytes < 0L) totalBytes = 0L
        }
    }

    internal fun currentBytes(): Long = synchronized(lock) { totalBytes }
    internal fun currentSize(): Int = synchronized(lock) { map.size }
    internal fun clear() = synchronized(lock) {
        map.clear()
        totalBytes = 0L
    }
}

private val inFlightBitmapLoads = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

internal suspend fun loadRemoteImageBitmap(
    url: String?,
    posterCache: PosterCacheManager? = PosterCacheManager.shared,
    svgMaxSizePx: Int = 320
): ImageBitmap? {
    val cleanUrl = url?.trim().orEmpty()
    if (cleanUrl.isBlank() || cleanUrl.equals("N/A", ignoreCase = true) || cleanUrl == "NOT_FOUND") {
        return null
    }
    val bucket = DesktopImageDecoder.normalizeDecodeBucket(svgMaxSizePx)
    ImageBitmapMemoryCache.getBestAvailable(cleanUrl, bucket)?.let { return it }

    val stableKey = AaxionUrlBuilder.canonicalImageCacheKey(cleanUrl).ifBlank { cleanUrl }
    val cacheKey = "$stableKey#$bucket"
    inFlightBitmapLoads[cacheKey]?.let { existing ->
        return existing.await()
    }
    val deferred = CompletableDeferred<ImageBitmap?>()
    val race = inFlightBitmapLoads.putIfAbsent(cacheKey, deferred)
    if (race != null) {
        return race.await()
    }

    return try {
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                var contentType: String? = null
                val bytes = when {
                    cleanUrl.startsWith("file://", ignoreCase = true) -> {
                        val filePath = runCatching { Path.of(URI(cleanUrl)) }.getOrNull()
                        if (filePath != null && Files.exists(filePath)) Files.readAllBytes(filePath) else null
                    }
                    !cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true) -> {
                        val local = runCatching { Path.of(cleanUrl) }.getOrNull()
                        if (local != null && Files.exists(local)) Files.readAllBytes(local) else null
                    }
                    posterCache != null -> posterCache.fetchOrGetPosterBytes(cleanUrl)
                    else -> {
                        val host = runCatching { URI(cleanUrl).host.orEmpty() }.getOrDefault("")
                        val client = if (AuthInterceptor.isExternalHost(host)) {
                            HttpClientFactory.baseClient
                        } else {
                            HttpClientFactory.apiClient
                        }
                        client.newCall(Request.Builder().url(cleanUrl).get().build()).execute().use { res ->
                            if (res.isSuccessful) {
                                contentType = res.header("Content-Type")
                                res.body?.bytes()
                            } else {
                                null
                            }
                        }
                    }
                }
                bytes?.let {
                    DesktopImageDecoder.decodeBitmap(
                        bytes = it,
                        url = cleanUrl,
                        contentType = contentType,
                        maxSvgSizePx = bucket
                    )
                }
            }.getOrNull()
        }
        if (decoded != null) {
            ImageBitmapMemoryCache.put(cleanUrl, bucket, decoded)
        }
        deferred.complete(decoded)
        decoded
    } catch (t: Throwable) {
        deferred.complete(null)
        throw t
    } finally {
        inFlightBitmapLoads.remove(cacheKey, deferred)
    }
}

/**
 * Shared Compose Desktop async image loader using Skia + [HttpClientFactory].
 * Decodes raster & SVG assets bounded to [svgMaxSizePx] buckets, disk-caches via [PosterCacheManager.shared],
 * supports `file://` local offline artwork, and deduplicates across token refreshes.
 */
@Composable
fun RemoteImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    posterCache: PosterCacheManager? = PosterCacheManager.shared,
    svgMaxSizePx: Int = 320,
    onError: () -> Unit = {},
    onSuccess: () -> Unit = {},
    placeholder: @Composable () -> Unit = {}
) {
    val cleanUrl = url?.trim().orEmpty()
    if (cleanUrl.isBlank() || cleanUrl.equals("N/A", ignoreCase = true) || cleanUrl == "NOT_FOUND") {
        LaunchedEffect(cleanUrl) { onError() }
        placeholder()
        return
    }

    val bucket = DesktopImageDecoder.normalizeDecodeBucket(svgMaxSizePx)
    val stableKey = AaxionUrlBuilder.canonicalImageCacheKey(cleanUrl).ifBlank { cleanUrl }
    val cacheKey = "$stableKey#$bucket"
    var bitmap by remember(cacheKey) { mutableStateOf(ImageBitmapMemoryCache.getBestAvailable(cleanUrl, bucket)) }
    var failed by remember(cacheKey) { mutableStateOf(false) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) {
            onSuccess()
            return@LaunchedEffect
        }
        val decoded = loadRemoteImageBitmap(
            url = cleanUrl,
            posterCache = posterCache,
            svgMaxSizePx = bucket
        )
        if (decoded != null) {
            bitmap = decoded
            failed = false
            onSuccess()
        } else {
            failed = true
            onError()
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null && !failed) {
        Image(
            bitmap = currentBitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        placeholder()
    }
}

private object SvgDiskAndMemoryCache {
    private const val MAX_MEM = 64
    private val cacheDir by lazy { DesktopAppPaths.cacheDir.resolve("devicons").also { Files.createDirectories(it) } }
    private val memory = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_MEM, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                size > MAX_MEM
        }
    )

    fun getMemory(key: String): ImageBitmap? = memory[key]
    fun putMemory(key: String, bmp: ImageBitmap) {
        memory[key] = bmp
    }

    fun getOrFetchSvgBytes(url: String): ByteArray? {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = cacheDir.resolve("$hash.svg")
        if (Files.exists(file)) {
            val existing = runCatching { Files.readAllBytes(file) }.getOrNull()
            if (existing != null && existing.isNotEmpty()) return existing
        }
        val fetched = runCatching {
            HttpClientFactory.baseClient.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                if (res.isSuccessful) res.body?.bytes() else null
            }
        }.getOrNull() ?: return null
        if (fetched.isNotEmpty()) {
            runCatching { Files.write(file, fetched) }
        }
        return fetched
    }

    fun rasterizeSvg(bytes: ByteArray, sizePx: Int): ImageBitmap? =
        DesktopImageDecoder.rasterizeSvg(bytes, sizePx)
}

/**
 * Renders a remote SVG icon (e.g. Devicon CDN) with persistent disk caching and Skia rasterization,
 * falling back cleanly to [fallback] while loading or on failure.
 */
@Composable
fun RemoteSvgIcon(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    sizePx: Int = 96,
    fallback: @Composable () -> Unit
) {
    val cleanUrl = url.trim()
    val boundedSize = sizePx.coerceIn(16, 128)
    val cacheKey = "$cleanUrl@$boundedSize"
    var bitmap by remember(cacheKey) { mutableStateOf(SvgDiskAndMemoryCache.getMemory(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            val bytes = SvgDiskAndMemoryCache.getOrFetchSvgBytes(cleanUrl) ?: return@withContext null
            SvgDiskAndMemoryCache.rasterizeSvg(bytes, boundedSize)
        }
        if (rendered != null) {
            SvgDiskAndMemoryCache.putMemory(cacheKey, rendered)
            bitmap = rendered
        }
    }

    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
    } else {
        fallback()
    }
}

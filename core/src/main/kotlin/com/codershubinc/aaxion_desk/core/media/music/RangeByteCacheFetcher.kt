package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min
import okhttp3.OkHttpClient
import okhttp3.Request

/** Result of warming chunk 0 before handing a stream URL to the native audio engine. */
sealed interface RangeWarmResult {
    data class Ready(
        val totalLength: Long,
        val contentType: String?
    ) : RangeWarmResult

    data class HttpError(
        val code: Int,
        val message: String
    ) : RangeWarmResult

    data class Failure(
        val throwable: Throwable
    ) : RangeWarmResult
}

/** Parsed HTTP `Content-Range: bytes <start>-<end>/<total>` header. */
data class ContentRangeHeader(
    val start: Long,
    val endInclusive: Long,
    val totalLength: Long
) {
    companion object {
        private val PATTERN = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)

        fun parse(raw: String?): ContentRangeHeader? {
            val match = raw?.trim()?.let { PATTERN.find(it) } ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            val total = match.groupValues[3].toLongOrNull() ?: return null
            if (start < 0L || end < start || total <= end) return null
            return ContentRangeHeader(start = start, endInclusive = end, totalLength = total)
        }
    }
}

/**
 * Pure-JVM LRU HTTP Byte-Range cache + 4-worker lookahead prefetcher matching AaxionMob's
 * buffering strategy:
 * - Immediate 128 KB chunk-0 warm-up for instant playback start
 * - Up to 512 cached chunks (~64 MB) in an LRU in-memory cache
 * - Tracks <= 8 min buffer 100%; longer tracks buffer at least 6 min ahead and up to 85%
 * - Transient chunk retry with backoff (`400ms`, `1200ms`)
 */
class RangeByteCacheFetcher(
    initialStreamUrl: String,
    private val client: OkHttpClient = HttpClientFactory.apiClient,
    private val durationHintMs: Long = 0L,
    private val endpointResolver: ((String) -> String)? = null,
    private val chunkSize: Int = DEFAULT_CHUNK_SIZE,
    private val maxCachedChunks: Int = DEFAULT_MAX_CACHED_CHUNKS,
    private val prefetchConcurrency: Int = PREFETCH_CONCURRENCY,
    private val retryDelaysMs: LongArray = DEFAULT_CHUNK_RETRY_DELAYS_MS
) : Closeable {

    companion object {
        const val DEFAULT_CHUNK_SIZE = 128 * 1024
        const val DEFAULT_MAX_CACHED_CHUNKS = 512
        const val SHORT_TRACK_FULL_BUFFER_MS = 8 * 60_000L
        const val MIN_AHEAD_BUFFER_MS = 6 * 60_000L
        const val TARGET_TRACK_PREFETCH_RATIO = 0.85
        const val PREFETCH_CONCURRENCY = 4
        val DEFAULT_CHUNK_RETRY_DELAYS_MS = longArrayOf(400L, 1200L)

        private val prefetchThreadCounter = AtomicInteger(0)
    }

    @Volatile
    private var currentStreamUrl: String = initialStreamUrl

    @Volatile
    var totalLength: Long = -1L
        private set

    @Volatile
    var contentType: String? = null
        private set

    private val closed = AtomicBoolean(false)
    private val prefetchStarted = AtomicBoolean(false)
    private val highestRequestedByte = AtomicLong(0L)
    private val cacheLock = Any()

    private val chunkCache = object : LinkedHashMap<Int, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?): Boolean {
            return size > maxCachedChunks
        }
    }

    private val inFlight = ConcurrentHashMap<Int, CompletableFuture<ByteArray?>>()

    private val prefetchExecutor: ExecutorService = Executors.newFixedThreadPool(prefetchConcurrency) { runnable ->
        Thread(runnable, "AaxionRangePrefetch-${prefetchThreadCounter.incrementAndGet()}").apply {
            isDaemon = true
        }
    }

    /** Updates the underlying remote URL (e.g., after an HTTP 401 token refresh or route switch). */
    fun updateStreamUrl(newUrl: String) {
        if (newUrl.isNotBlank()) {
            currentStreamUrl = newUrl
        }
    }

    fun isClosed(): Boolean = closed.get()

    /**
     * Synchronously warms chunk 0 before engine playback starts so initial headers and first
     * audio frames are already in memory, and auth failures (`401`) are detected immediately.
     */
    fun warmUpInitialChunk(): RangeWarmResult {
        if (closed.get()) return RangeWarmResult.Failure(IllegalStateException("Fetcher closed"))
        synchronized(cacheLock) {
            if (totalLength > 0L && chunkCache.containsKey(0)) {
                startPrefetchWorkersIfNeeded()
                return RangeWarmResult.Ready(totalLength = totalLength, contentType = contentType)
            }
        }
        return when (val outcome = fetchChunkFromNetwork(0)) {
            is FetchOutcome.Success -> {
                val len = totalLength
                if (len <= 0L) {
                    RangeWarmResult.Failure(IOException("Stream reported empty or unknown content length"))
                } else {
                    startPrefetchWorkersIfNeeded()
                    RangeWarmResult.Ready(totalLength = len, contentType = contentType)
                }
            }
            is FetchOutcome.HttpError -> RangeWarmResult.HttpError(outcome.code, outcome.message)
            is FetchOutcome.Failure -> RangeWarmResult.Failure(outcome.throwable)
        }
    }

    /**
     * Reads up to [size] bytes starting at [position] into [buffer] at [offset].
     * Returns bytes read, or `-1` on EOF or close.
     */
    fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed.get() || size <= 0) return -1
        if (position < 0L) return -1

        var knownTotal = totalLength
        if (knownTotal <= 0L) {
            if (warmUpInitialChunk() !is RangeWarmResult.Ready) return -1
            knownTotal = totalLength
        }
        if (position >= knownTotal) return -1

        highestRequestedByte.updateAndGet { prev -> max(prev, position) }
        val chunkIndex = (position / chunkSize).toInt()
        val offsetInChunk = (position % chunkSize).toInt()
        val chunkData = getOrFetchChunk(chunkIndex) ?: return -1
        if (offsetInChunk >= chunkData.size) return -1

        val available = chunkData.size - offsetInChunk
        val remainingInFile = (knownTotal - position).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val toCopy = minOf(size, available, remainingInFile)
        if (toCopy <= 0) return -1

        System.arraycopy(chunkData, offsetInChunk, buffer, offset, toCopy)
        startPrefetchWorkersIfNeeded()
        return toCopy
    }

    /**
     * Contiguous cached frontier fraction `[0f..1f]` relative to [totalLength], measured forward
     * from the current playback byte (or byte 0 when starting).
     */
    fun bufferedFraction(playbackPositionBytes: Long = highestRequestedByte.get()): Float {
        val len = totalLength
        if (len <= 0L) return 0f
        val safePos = playbackPositionBytes.coerceIn(0L, len)
        val totalChunks = ((len + chunkSize - 1) / chunkSize).toInt()
        val startChunk = (safePos / chunkSize).toInt().coerceIn(0, (totalChunks - 1).coerceAtLeast(0))

        var contiguousEndByte = safePos
        synchronized(cacheLock) {
            var idx = startChunk
            while (idx < totalChunks && chunkCache.containsKey(idx)) {
                val chunkEnd = min(len, (idx.toLong() + 1L) * chunkSize)
                if (chunkEnd > contiguousEndByte) {
                    contiguousEndByte = chunkEnd
                }
                idx++
            }
        }
        return (contiguousEndByte.toDouble() / len.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    private fun getOrFetchChunk(chunkIndex: Int): ByteArray? {
        if (closed.get()) return null
        synchronized(cacheLock) {
            chunkCache[chunkIndex]?.let { return it }
        }

        val createdFuture = CompletableFuture<ByteArray?>()
        val activeFuture = inFlight.putIfAbsent(chunkIndex, createdFuture) ?: createdFuture
        if (activeFuture === createdFuture) {
            try {
                val data = fetchChunkWithRetries(chunkIndex)
                createdFuture.complete(data)
            } catch (t: Throwable) {
                createdFuture.complete(null)
            } finally {
                inFlight.remove(chunkIndex, createdFuture)
            }
        }
        return runCatching { activeFuture.get() }.getOrNull()
    }

    private fun fetchChunkWithRetries(chunkIndex: Int): ByteArray? {
        for (attempt in 0..retryDelaysMs.size) {
            if (closed.get()) return null
            when (val outcome = fetchChunkFromNetwork(chunkIndex)) {
                is FetchOutcome.Success -> return outcome.data
                is FetchOutcome.HttpError -> {
                    if (outcome.code in listOf(401, 403, 404, 416)) return null
                }
                is FetchOutcome.Failure -> Unit
            }
            if (attempt < retryDelaysMs.size && !closed.get()) {
                try {
                    Thread.sleep(retryDelaysMs[attempt])
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                }
            }
        }
        return null
    }

    private sealed interface FetchOutcome {
        data class Success(val data: ByteArray) : FetchOutcome
        data class HttpError(val code: Int, val message: String) : FetchOutcome
        data class Failure(val throwable: Throwable) : FetchOutcome
    }

    private fun fetchChunkFromNetwork(chunkIndex: Int): FetchOutcome {
        if (closed.get()) return FetchOutcome.Failure(IllegalStateException("Fetcher closed"))
        val knownTotal = totalLength
        val rangeStart = chunkIndex.toLong() * chunkSize
        if (knownTotal > 0L && rangeStart >= knownTotal) {
            return FetchOutcome.HttpError(416, "Range past EOF")
        }
        val rangeEnd = if (knownTotal > 0L) {
            min(knownTotal - 1L, rangeStart + chunkSize - 1L)
        } else {
            rangeStart + chunkSize - 1L
        }

        val rawUrl = currentStreamUrl
        val resolvedUrl = runCatching { endpointResolver?.invoke(rawUrl) ?: rawUrl }.getOrDefault(rawUrl)
        val request = Request.Builder()
            .url(resolvedUrl)
            .header("Range", "bytes=$rangeStart-$rangeEnd")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val code = response.code
                if (code != 206 && code != 200) {
                    return FetchOutcome.HttpError(code, response.message)
                }

                val mime = response.header("Content-Type")
                if (!mime.isNullOrBlank()) {
                    contentType = mime
                }

                val body = response.body ?: return FetchOutcome.Failure(IOException("Empty response body"))
                if (code == 206) {
                    val contentRange = ContentRangeHeader.parse(response.header("Content-Range"))
                    if (contentRange != null && totalLength <= 0L) {
                        totalLength = contentRange.totalLength
                    }
                    val bytes = body.bytes()
                    if (totalLength <= 0L && bytes.size < chunkSize && rangeStart == 0L) {
                        totalLength = bytes.size.toLong()
                    }
                    synchronized(cacheLock) {
                        chunkCache[chunkIndex] = bytes
                    }
                    FetchOutcome.Success(bytes)
                } else {
                    // Server ignored Range header and sent HTTP 200 full body.
                    val declaredLen = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    val bytes = body.bytes()
                    val fullLen = if (declaredLen > 0L) declaredLen else bytes.size.toLong()
                    if (totalLength <= 0L && fullLen > 0L) {
                        totalLength = fullLen
                    }
                    cacheWholeResponse(bytes)
                    val slice = synchronized(cacheLock) { chunkCache[chunkIndex] }
                    if (slice != null) {
                        FetchOutcome.Success(slice)
                    } else {
                        FetchOutcome.Failure(IOException("Chunk $chunkIndex missing from 200 response"))
                    }
                }
            }
        } catch (t: Throwable) {
            FetchOutcome.Failure(t)
        }
    }

    private fun cacheWholeResponse(bytes: ByteArray) {
        synchronized(cacheLock) {
            var offset = 0
            var idx = 0
            while (offset < bytes.size && idx < maxCachedChunks) {
                val end = min(bytes.size, offset + chunkSize)
                chunkCache[idx] = bytes.copyOfRange(offset, end)
                offset = end
                idx++
            }
        }
    }

    private fun startPrefetchWorkersIfNeeded() {
        if (closed.get() || totalLength <= 0L) return
        if (!prefetchStarted.compareAndSet(false, true)) return

        repeat(prefetchConcurrency) {
            prefetchExecutor.execute { runPrefetchLoop() }
        }
    }

    private fun runPrefetchLoop() {
        while (!closed.get()) {
            val len = totalLength
            if (len <= 0L) return

            val totalChunks = ((len + chunkSize - 1) / chunkSize).toInt()
            val currentByte = highestRequestedByte.get().coerceIn(0L, len)
            val currentChunk = (currentByte / chunkSize).toInt().coerceIn(0, (totalChunks - 1).coerceAtLeast(0))
            val targetByte = computePrefetchTargetByte(len, currentByte)
            val targetChunk = ((targetByte - 1).coerceAtLeast(0L) / chunkSize).toInt()
                .coerceIn(0, (totalChunks - 1).coerceAtLeast(0))

            var nextChunkToFetch = -1
            synchronized(cacheLock) {
                for (idx in currentChunk..targetChunk) {
                    if (!chunkCache.containsKey(idx) && !inFlight.containsKey(idx)) {
                        nextChunkToFetch = idx
                        break
                    }
                }
            }

            if (nextChunkToFetch < 0) {
                // Target reached (or remaining chunks already in-flight); idle briefly and recheck on seek/advance.
                try {
                    Thread.sleep(250L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
                if (computePrefetchTargetByte(len, highestRequestedByte.get()) >= len &&
                    isRangeFullyCached(currentChunk, totalChunks - 1)
                ) {
                    return
                }
                continue
            }

            getOrFetchChunk(nextChunkToFetch)
        }
    }

    private fun isRangeFullyCached(startChunk: Int, endChunk: Int): Boolean {
        synchronized(cacheLock) {
            for (idx in startChunk..endChunk) {
                if (!chunkCache.containsKey(idx)) return false
            }
            return true
        }
    }

    internal fun computePrefetchTargetByte(totalLen: Long, currentByte: Long): Long {
        if (totalLen <= 0L) return 0L
        if (durationHintMs in 1L..SHORT_TRACK_FULL_BUFFER_MS) {
            return totalLen
        }
        val ratioTarget = (totalLen.toDouble() * TARGET_TRACK_PREFETCH_RATIO).toLong()
        val aheadTarget = if (durationHintMs > 0L) {
            val bytesPerMs = totalLen.toDouble() / durationHintMs.toDouble()
            currentByte + (MIN_AHEAD_BUFFER_MS.toDouble() * bytesPerMs).toLong()
        } else {
            currentByte + (maxCachedChunks.toLong() * chunkSize / 2L)
        }
        val maxWindowBytes = maxCachedChunks.toLong() * chunkSize - chunkSize
        val cappedAhead = min(totalLen, currentByte + maxWindowBytes)
        return min(cappedAhead, max(ratioTarget, aheadTarget)).coerceAtMost(totalLen)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        inFlight.values.forEach { it.cancel(true) }
        inFlight.clear()
        prefetchExecutor.shutdownNow()
        synchronized(cacheLock) {
            chunkCache.clear()
        }
    }
}

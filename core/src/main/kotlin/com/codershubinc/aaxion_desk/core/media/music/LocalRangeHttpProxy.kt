package com.codershubinc.aaxion_desk.core.media.music

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

/**
 * Lightweight localhost HTTP/1.1 Byte-Range proxy backed by [RangeByteCacheFetcher].
 * Gives LibVLC instantaneous localhost chunk reads (`~0.1ms`) with HTTP `206 Partial Content`
 * seeking while OkHttp handles connection pooling, `401` token refresh, and 4-worker lookahead
 * buffering in the background.
 */
class LocalRangeHttpProxy : Closeable {

    companion object {
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private val workerCounter = AtomicInteger(0)

        val shared: LocalRangeHttpProxy by lazy { LocalRangeHttpProxy() }
    }

    private data class SessionEntry(
        val fetcher: RangeByteCacheFetcher
    )

    private val closed = AtomicBoolean(false)
    private val sessions = ConcurrentHashMap<String, SessionEntry>()
    private val serverSocket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
    private val clientPool: ExecutorService = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "AaxionLocalProxyWorker-${workerCounter.incrementAndGet()}").apply {
            isDaemon = true
        }
    }

    val port: Int get() = serverSocket.localPort

    init {
        Thread({ acceptLoop() }, "AaxionLocalProxyAccept-$port").apply {
            isDaemon = true
            start()
        }
    }

    /** Registers [fetcher] under a unique session ID and returns its localhost HTTP stream URL. */
    fun register(fetcher: RangeByteCacheFetcher, fileName: String = "audio"): Pair<String, String> {
        val sessionId = UUID.randomUUID().toString()
        sessions[sessionId] = SessionEntry(fetcher = fetcher)
        val safeName = URLEncoder.encode(fileName.ifBlank { "audio" }, StandardCharsets.UTF_8)
            .replace("+", "%20")
        return sessionId to "http://127.0.0.1:$port/stream/$sessionId/$safeName"
    }

    fun unregister(sessionId: String?) {
        if (!sessionId.isNullOrBlank()) {
            sessions.remove(sessionId)
        }
    }

    private fun acceptLoop() {
        while (!closed.get() && !serverSocket.isClosed) {
            try {
                val socket = serverSocket.accept()
                clientPool.execute { handleClient(socket) }
            } catch (_: IOException) {
                if (closed.get()) return
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                client.tcpNoDelay = true
                val input = BufferedInputStream(client.getInputStream())
                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val path = parts[1].substringBefore('?')

                var rangeHeader: String? = null
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0 && line.substring(0, colon).equals("Range", ignoreCase = true)) {
                        rangeHeader = line.substring(colon + 1).trim()
                    }
                }

                val out = client.getOutputStream()
                if (method != "GET" && method != "HEAD") {
                    writeSimpleResponse(out, 405, "Method Not Allowed")
                    return
                }

                val sessionId = extractSessionId(path)
                val entry = sessionId?.let { sessions[it] }
                if (entry == null || entry.fetcher.isClosed()) {
                    writeSimpleResponse(out, 404, "Not Found")
                    return
                }

                val fetcher = entry.fetcher
                var totalLength = fetcher.totalLength
                if (totalLength <= 0L) {
                    if (fetcher.warmUpInitialChunk() !is RangeWarmResult.Ready) {
                        writeSimpleResponse(out, 502, "Bad Gateway")
                        return
                    }
                    totalLength = fetcher.totalLength
                }
                if (totalLength <= 0L) {
                    writeSimpleResponse(out, 502, "Bad Gateway")
                    return
                }

                val contentType = fetcher.contentType ?: "application/octet-stream"
                val parsedRange = parseHttpRange(rangeHeader, totalLength)
                if (rangeHeader != null && parsedRange == null) {
                    val headers = buildString {
                        append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                        append("Content-Range: bytes */$totalLength\r\n")
                        append("Content-Length: 0\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                    out.flush()
                    return
                }

                val start = parsedRange?.first ?: 0L
                val endInclusive = parsedRange?.second ?: (totalLength - 1L)
                val contentLength = (endInclusive - start + 1L).coerceAtLeast(0L)
                val statusLine = if (parsedRange != null) {
                    "HTTP/1.1 206 Partial Content\r\n"
                } else {
                    "HTTP/1.1 200 OK\r\n"
                }

                val headerBlock = buildString {
                    append(statusLine)
                    append("Content-Type: $contentType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $contentLength\r\n")
                    if (parsedRange != null) {
                        append("Content-Range: bytes $start-$endInclusive/$totalLength\r\n")
                    }
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(headerBlock.toByteArray(StandardCharsets.US_ASCII))

                if (method == "HEAD") {
                    out.flush()
                    return
                }

                val copyBuffer = ByteArray(STREAM_BUFFER_BYTES)
                var pos = start
                var remaining = contentLength
                while (remaining > 0L && !closed.get() && !fetcher.isClosed()) {
                    val toRead = min(remaining, copyBuffer.size.toLong()).toInt()
                    val read = fetcher.readAt(pos, copyBuffer, 0, toRead)
                    if (read <= 0) break
                    out.write(copyBuffer, 0, read)
                    pos += read
                    remaining -= read
                }
                out.flush()
            } catch (_: IOException) {
                // Normal when player seeks or stops mid-stream and drops socket.
            } catch (_: EOFException) {
                // Client disconnected early.
            }
        }
    }

    private fun extractSessionId(path: String): String? {
        if (!path.startsWith("/stream/")) return null
        val rest = path.removePrefix("/stream/")
        return rest.substringBefore('/').takeIf { it.isNotBlank() }
    }

    private fun parseHttpRange(header: String?, totalLength: Long): Pair<Long, Long>? {
        if (header.isNullOrBlank()) return null
        val trimmed = header.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
        val spec = trimmed.substring(6).substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startPart = spec.substring(0, dash).trim()
        val endPart = spec.substring(dash + 1).trim()

        return if (startPart.isEmpty()) {
            val suffix = endPart.toLongOrNull() ?: return null
            if (suffix <= 0L) return null
            val start = (totalLength - suffix).coerceAtLeast(0L)
            start to (totalLength - 1L)
        } else {
            val start = startPart.toLongOrNull() ?: return null
            if (start < 0L || start >= totalLength) return null
            val rawEnd = if (endPart.isEmpty()) totalLength - 1L else (endPart.toLongOrNull() ?: return null)
            val end = rawEnd.coerceAtMost(totalLength - 1L)
            if (end < start) return null
            start to end
        }
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sawAny) sb.toString() else null
            sawAny = true
            if (b == '\n'.code) {
                val len = sb.length
                if (len > 0 && sb[len - 1] == '\r') sb.setLength(len - 1)
                return sb.toString()
            }
            sb.append(b.toChar())
        }
    }

    private fun writeSimpleResponse(out: OutputStream, code: Int, message: String) {
        val response = "HTTP/1.1 $code $message\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        runCatching {
            out.write(response.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        sessions.clear()
        runCatching { serverSocket.close() }
        clientPool.shutdownNow()
    }
}

package com.codershubinc.aaxion_desk.core.media.music

import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeByteCacheFetcherTest {

    @Test
    fun parsesContentRangeHeaders() {
        val parsed = ContentRangeHeader.parse("bytes 0-131071/5242880")
        assertEquals(0L, parsed?.start)
        assertEquals(131071L, parsed?.endInclusive)
        assertEquals(5242880L, parsed?.totalLength)

        assertNull(ContentRangeHeader.parse("bytes 100-50/1000"))
        assertNull(ContentRangeHeader.parse("invalid"))
        assertNull(ContentRangeHeader.parse(null))
    }

    @Test
    fun warmUpAuthFailureAndUrlRefreshSucceeds() {
        val payload = ByteArray(300_000) { idx -> (idx % 251).toByte() }
        val requireNewToken = AtomicBoolean(true)

        withFakeRangeServer(payload = payload, rejectPredicate = { path ->
            requireNewToken.get() && path.contains("token=expired")
        }) { baseUrl ->
            val fetcher = RangeByteCacheFetcher(
                initialStreamUrl = "$baseUrl/stream?token=expired",
                client = OkHttpClient(),
                durationHintMs = 240_000L
            )
            fetcher.use {
                val first = it.warmUpInitialChunk()
                assertTrue(first is RangeWarmResult.HttpError)
                assertEquals(401, (first as RangeWarmResult.HttpError).code)

                requireNewToken.set(false)
                it.updateStreamUrl("$baseUrl/stream?token=fresh")
                val second = it.warmUpInitialChunk()
                assertTrue(second is RangeWarmResult.Ready)
                val ready = second as RangeWarmResult.Ready
                assertEquals(payload.size.toLong(), ready.totalLength)
                assertEquals("audio/mpeg", ready.contentType)
            }
        }
    }

    @Test
    fun proxyServesExactRangeAndFullStreamFromRangeFetcher() {
        val payload = ByteArray(320_000) { idx -> ((idx * 31) % 256).toByte() }
        val networkCalls = AtomicInteger(0)

        withFakeRangeServer(payload = payload, requestCounter = networkCalls) { baseUrl ->
            val fetcher = RangeByteCacheFetcher(
                initialStreamUrl = "$baseUrl/audio.mp3",
                client = OkHttpClient(),
                durationHintMs = 180_000L
            )
            val proxy = LocalRangeHttpProxy()
            try {
                assertTrue(fetcher.warmUpInitialChunk() is RangeWarmResult.Ready)
                val (sessionId, proxyUrl) = proxy.register(fetcher, "test-song.mp3")

                // Poll briefly until 100% of short track is prefetched into memory
                val deadline = System.currentTimeMillis() + 5_000L
                while (fetcher.bufferedFraction(0L) < 0.999f && System.currentTimeMillis() < deadline) {
                    Thread.sleep(25L)
                }
                assertTrue(fetcher.bufferedFraction(0L) >= 0.999f)

                val conn206 = (URI(proxyUrl).toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Range", "bytes=150000-209999")
                }
                assertEquals(206, conn206.responseCode)
                assertEquals("bytes 150000-209999/${payload.size}", conn206.getHeaderField("Content-Range"))
                val slice = conn206.inputStream.readAllBytes()
                conn206.disconnect()
                assertArrayEquals(payload.copyOfRange(150_000, 210_000), slice)

                val callsAfterRange = networkCalls.get()
                val conn200 = (URI(proxyUrl).toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                }
                assertEquals(200, conn200.responseCode)
                val full = conn200.inputStream.readAllBytes()
                conn200.disconnect()
                assertArrayEquals(payload, full)
                assertEquals("Full proxy read should hit cached chunks without re-fetching", callsAfterRange, networkCalls.get())

                proxy.unregister(sessionId)
            } finally {
                fetcher.close()
                proxy.close()
            }
        }
    }

    @Test
    fun prefetchPolicyMatchesShortAndLongTrackRules() {
        val shortFetcher = RangeByteCacheFetcher(
            initialStreamUrl = "http://127.0.0.1:1/short.mp3",
            durationHintMs = 5 * 60_000L
        )
        assertEquals(20_000_000L, shortFetcher.computePrefetchTargetByte(20_000_000L, 0L))
        shortFetcher.close()

        val longFetcher = RangeByteCacheFetcher(
            initialStreamUrl = "http://127.0.0.1:1/long.mp3",
            durationHintMs = 15 * 60_000L
        )
        // 85% of 60 MB is 51 MB, capped by 511 * 128 KB window (~65.4 MB)
        val target = longFetcher.computePrefetchTargetByte(60_000_000L, 0L)
        assertEquals((60_000_000L * 0.85).toLong(), target)
        longFetcher.close()
    }

    private fun withFakeRangeServer(
        payload: ByteArray,
        rejectPredicate: (String) -> Boolean = { false },
        requestCounter: AtomicInteger = AtomicInteger(0),
        block: (String) -> Unit
    ) {
        ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).use { server ->
            val running = AtomicBoolean(true)
            val thread = Thread {
                while (running.get() && !server.isClosed) {
                    val sock = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    Thread {
                        sock.use { client ->
                            val input = BufferedInputStream(client.getInputStream())
                            val line = readLine(input) ?: return@use
                            val path = line.split(' ').getOrNull(1).orEmpty()
                            var rangeHeader: String? = null
                            while (true) {
                                val h = readLine(input) ?: break
                                if (h.isEmpty()) break
                                if (h.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = h.substringAfter(':').trim()
                                }
                            }
                            requestCounter.incrementAndGet()
                            val out = client.getOutputStream()
                            if (rejectPredicate(path)) {
                                out.write("HTTP/1.1 401 Unauthorized\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                                out.flush()
                                return@use
                            }
                            val rangeSpec = rangeHeader?.removePrefix("bytes=")?.split('-')
                            val start = rangeSpec?.getOrNull(0)?.toIntOrNull() ?: 0
                            val end = rangeSpec?.getOrNull(1)?.toIntOrNull()?.coerceAtMost(payload.lastIndex) ?: payload.lastIndex
                            val len = end - start + 1
                            val headers = buildString {
                                append("HTTP/1.1 206 Partial Content\r\n")
                                append("Content-Type: audio/mpeg\r\n")
                                append("Content-Length: $len\r\n")
                                append("Content-Range: bytes $start-$end/${payload.size}\r\n")
                                append("Connection: close\r\n\r\n")
                            }
                            out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                            out.write(payload, start, len)
                            out.flush()
                        }
                    }.start()
                }
            }.apply { isDaemon = true; start() }
            try {
                block("http://127.0.0.1:${server.localPort}")
            } finally {
                running.set(false)
                server.close()
                thread.join(500L)
            }
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) {
                if (sb.isNotEmpty() && sb.last() == '\r') sb.setLength(sb.length - 1)
                return sb.toString()
            }
            sb.append(b.toChar())
        }
    }
}

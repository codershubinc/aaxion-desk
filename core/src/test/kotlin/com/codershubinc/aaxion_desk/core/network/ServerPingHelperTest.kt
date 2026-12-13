package com.codershubinc.aaxion_desk.core.network

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class ServerPingHelperTest {

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
    }

    @Test
    fun pingReturnsLatencyWhenReachableAndFailureOnHttpError() = runBlocking {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext("/api/v1/ping") { exchange ->
                val body = """{"status":"ok","message":"pong","timestamp":1700000000}"""
                    .toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.start()
        }
        server = httpServer

        val helper = ServerPingHelper()
        val okStatus = helper.ping("127.0.0.1:${httpServer.address.port}")
        assertTrue(okStatus.isReachable)
        assertEquals("ok", okStatus.serverStatus)
        assertEquals("pong", okStatus.serverMessage)
        assertNotNull(okStatus.latencyMs)

        httpServer.stop(0)
        server = null

        val downStatus = helper.ping("http://127.0.0.1:${httpServer.address.port}")
        assertFalse(downStatus.isReachable)
    }

    @Test
    fun pingFallsBackToAuthenticatedRootPathWhenPingReturns404() = runBlocking {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext("/api/v1/ping") { exchange ->
                exchange.sendResponseHeaders(404, -1)
            }
            srv.createContext("/api/v1/system/root-path") { exchange ->
                val auth = exchange.requestHeaders.getFirst("Authorization")
                if (auth == "Bearer test-token") {
                    val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                } else {
                    exchange.sendResponseHeaders(401, -1)
                }
            }
            srv.start()
        }
        server = httpServer

        val helper = ServerPingHelper(tokenProvider = { "test-token" })
        val status = helper.ping("http://127.0.0.1:${httpServer.address.port}")
        assertTrue(status.isReachable)
        assertNotNull(status.latencyMs)
    }
}

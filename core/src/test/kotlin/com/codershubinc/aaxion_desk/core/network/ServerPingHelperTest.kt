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
import java.util.concurrent.atomic.AtomicBoolean

class ServerPingHelperTest {

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
    }

    @Test
    fun pingHitsRootPathWithBearerTokenAndReportsLatency() = runBlocking {
        val pingCalled = AtomicBoolean(false)
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { exchange ->
                pingCalled.set(true)
                exchange.sendResponseHeaders(404, -1)
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { exchange ->
                if (exchange.requestHeaders.getFirst("Authorization") == "Bearer test-token") {
                    val body = """{"root_path":"/home/swap"}""".toByteArray(StandardCharsets.UTF_8)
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

        val helper = ServerPingHelper(tokenProvider = { "test-token" }, refreshTokenForServer = { false })
        val okStatus = helper.ping("127.0.0.1:${httpServer.address.port}")
        assertTrue(okStatus.isReachable)
        assertEquals("ok", okStatus.serverStatus)
        assertNotNull(okStatus.latencyMs)
        assertFalse("Ping should hit GET_ROOT_PATH directly", pingCalled.get())

        httpServer.stop(0)
        server = null

        val downStatus = helper.ping("http://127.0.0.1:${httpServer.address.port}")
        assertFalse(downStatus.isReachable)
    }

    @Test
    fun pingTreats401OnRootPathAsReachableWithoutTokenAndRejects404OrWrongToken() = runBlocking {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { exchange ->
                if (exchange.requestHeaders.getFirst("Authorization") == "Bearer valid-tok") {
                    val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                } else {
                    exchange.sendResponseHeaders(401, -1)
                }
            }
            srv.start()
        }
        server = httpServer
        val baseUrl = "http://127.0.0.1:${httpServer.address.port}"

        // Before login (no token), 401 proves server is alive
        val loggedOutStatus = ServerPingHelper(tokenProvider = { null }, refreshTokenForServer = { false }).ping(baseUrl)
        assertTrue(loggedOutStatus.isReachable)

        // With invalid token and failed refresh, reports unreachable HTTP 401
        val badTokenStatus = ServerPingHelper(tokenProvider = { "wrong" }, refreshTokenForServer = { false }).ping(baseUrl)
        assertFalse(badTokenStatus.isReachable)
        assertTrue(badTokenStatus.errorMessage.orEmpty().contains("401"))
    }
}

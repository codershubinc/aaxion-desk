package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class AuthRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
        HttpClientFactory.currentTokenProvider = null
        HttpClientFactory.currentRefreshAction = null
        AaxionRetrofitFactory.clearCache()
    }

    @Test
    fun loginPersistsTokensAnd401AuthenticatorRefreshesAndRetries() = runBlocking {
        val refreshCalls = AtomicInteger(0)
        val rootPathCalls = AtomicInteger(0)

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.AUTH.LOGIN) { exchange ->
                val payload = """
                    {
                      "token": "master-secret",
                      "access_token": "expired-access",
                      "device_info": { "id": "d1", "name": "Arch Box" }
                    }
                """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }

            srv.createContext(ApiEndpoints.AUTH.TOKEN_GENERATE) { exchange ->
                refreshCalls.incrementAndGet()
                val auth = exchange.requestHeaders.getFirst("Authorization")
                if (auth == "Bearer master-secret") {
                    val payload = """{"token":"fresh-access"}""".toByteArray(StandardCharsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, payload.size.toLong())
                    exchange.responseBody.use { it.write(payload) }
                } else {
                    exchange.sendResponseHeaders(401, -1)
                }
            }

            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { exchange ->
                rootPathCalls.incrementAndGet()
                val auth = exchange.requestHeaders.getFirst("Authorization")
                if (auth == "Bearer fresh-access") {
                    val payload = """{"root_path":"/home/swap"}""".toByteArray(StandardCharsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, payload.size.toLong())
                    exchange.responseBody.use { it.write(payload) }
                } else {
                    exchange.sendResponseHeaders(401, -1)
                }
            }

            srv.createContext(ApiEndpoints.AUTH.LOGOUT) { exchange ->
                exchange.sendResponseHeaders(200, -1)
            }

            srv.start()
        }
        server = httpServer

        val baseUrl = "http://127.0.0.1:${httpServer.address.port}"
        val dir = tempFolder.newFolder("auth").toPath()
        val tokenManager = TokenManager(dir)
        val prefsStore = PreferencesStore(dir)
        val repo = AuthRepository(tokenManager, prefsStore)
        repo.installHttpAuthHooks()

        val loginResult = repo.login(baseUrl, "swap", "pw123")
        assertTrue(loginResult is AuthResult.Success)
        assertEquals("expired-access", tokenManager.getAccessToken())

        // Calling a protected endpoint with the expired token should trigger 401 -> refresh -> retry
        val api = AaxionRetrofitFactory.getApiService(baseUrl)
        val rootResp = api.getRootPath("Bearer expired-access")
        assertTrue(rootResp.isSuccessful)
        assertEquals("/home/swap", rootResp.body()?.rootPath)
        assertEquals(1, refreshCalls.get())
        assertEquals(2, rootPathCalls.get())
        assertEquals("fresh-access", tokenManager.getAccessToken())

        repo.logout()
        assertEquals(null, tokenManager.currentSession)
    }
}

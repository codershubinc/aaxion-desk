package com.codershubinc.aaxion_desk.feature.auth

import com.codershubinc.aaxion_desk.core.data.AuthRepository
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.DiscoveredServer
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.codershubinc.aaxion_desk.core.network.JmDnsServerDiscovery
import com.codershubinc.aaxion_desk.core.network.LanServerDiscovery
import com.codershubinc.aaxion_desk.core.network.ServerPingHelper
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class AuthViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null
    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        server?.stop(0)
        HttpClientFactory.currentTokenProvider = null
        HttpClientFactory.currentRefreshAction = null
        AaxionRetrofitFactory.clearCache()
    }

    @Test
    fun selectServerPingsAndLoginUpdatesSession() = runBlocking {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { exchange ->
                val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.AUTH.LOGIN) { exchange ->
                val body = """
                    {
                      "token": "master-tok",
                      "access_token": "access-tok",
                      "device_info": { "id": "desk-1", "name": "DeskNode" }
                    }
                """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.start()
        }
        server = httpServer

        val dir = tempFolder.newFolder("vm-auth").toPath()
        val prefs = PreferencesStore(dir)
        val tokens = TokenManager(dir)
        val repo = AuthRepository(tokens, prefs)
        val pingHelper = ServerPingHelper()
        val vmScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = vmScope

        // Seed tokenManager as logged-in temporarily or just let scanLan run with discovery
        val vm = AuthViewModel(
            scope = vmScope,
            authRepository = repo,
            preferencesStore = prefs,
            tokenManager = tokens,
            pingHelper = pingHelper,
            serverDiscovery = JmDnsServerDiscovery()
        )

        val uri = "http://127.0.0.1:${httpServer.address.port}"
        vm.selectServer(uri)
        vm.updateUsername("swap")
        vm.updatePassword("secret")

        // Wait briefly for ping coroutine
        var pinged = false
        repeat(20) {
            if (vm.uiState.value.pingStatus?.isReachable == true) {
                pinged = true
                return@repeat
            }
            delay(50)
        }
        assertTrue("Expected pingStatus to become reachable", pinged)

        vm.submitLogin()
        repeat(30) {
            if (tokens.isLoggedIn() && !vm.uiState.value.isLoggingIn) return@repeat
            delay(50)
        }

        assertTrue(tokens.isLoggedIn())
        assertEquals("access-tok", tokens.getAccessToken())
        assertEquals("", vm.uiState.value.password)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoggingIn)
        assertNotNull(prefs.current.savedServers.firstOrNull { it.uri == uri })
    }

    @Test
    fun scanLanReplacesUnreachableSavedLanUriWithDiscoveredServer() = runBlocking {
        val liveServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { exchange ->
                exchange.sendResponseHeaders(401, -1)
            }
            srv.start()
        }
        server = liveServer
        val discoveredUri = "http://127.0.0.1:${liveServer.address.port}"

        val dir = tempFolder.newFolder("vm-lan-replace").toPath()
        val prefs = PreferencesStore(dir).apply {
            setServerUri("http://127.0.0.1:1")
        }
        val tokens = TokenManager(dir)
        val repo = AuthRepository(tokens, prefs)
        val pingHelper = ServerPingHelper()
        val fakeDiscovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flowOf(
                listOf(
                    DiscoveredServer(
                        name = "AaxionNode",
                        host = "127.0.0.1",
                        port = liveServer.address.port,
                        uri = discoveredUri
                    )
                )
            )

            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
        }

        val vmScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = vmScope
        val vm = AuthViewModel(
            scope = vmScope,
            authRepository = repo,
            preferencesStore = prefs,
            tokenManager = tokens,
            pingHelper = pingHelper,
            serverDiscovery = fakeDiscovery
        )

        var switched = false
        repeat(40) {
            if (vm.uiState.value.serverUri == discoveredUri && vm.uiState.value.pingStatus?.isReachable == true) {
                switched = true
                return@repeat
            }
            delay(50)
        }
        assertTrue("Expected unreachable LAN URI to update to discovered _aaxion._tcp server", switched)
    }
}

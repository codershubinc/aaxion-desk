package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class AaxionNetworkManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val servers = mutableListOf<HttpServer>()
    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        servers.forEach { it.stop(0) }
        servers.clear()
        HttpClientFactory.currentTokenProvider = null
        HttpClientFactory.currentRefreshAction = null
    }

    @Test
    fun maintainsGlobalIpLatencyStateAndAutoSwitchesWhenWorkingIpFound() = runBlocking {
        val working = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":1}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                if (ex.requestHeaders.getFirst("Authorization") == "Bearer tok-global") {
                    val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } else {
                    ex.sendResponseHeaders(401, -1)
                    ex.close()
                }
            }
            srv.start()
        }
        servers.add(working)

        val dir = tempFolder.newFolder("net-mgr").toPath()
        val tokenManager = TokenManager(dir).apply {
            saveSession(
                serverUri = "http://127.0.0.1:1",
                masterToken = "m-global",
                accessToken = "tok-global",
                username = "swap"
            )
        }
        val prefs = PreferencesStore(dir)
        val workingUri = "http://127.0.0.1:${working.address.port}"
        val discoveryFeed = MutableStateFlow(
            listOf(
                DiscoveredServer(name = "Stale", host = "127.0.0.1", port = 1, uri = "http://127.0.0.1:1"),
                DiscoveredServer(name = "Live", host = "127.0.0.1", port = working.address.port, uri = workingUri)
            )
        )
        val fakeDiscovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = discoveryFeed
            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = discoveryFeed.value
        }
        val pingHelper = ServerPingHelper()
        val resolver = LanServerResolver(
            serverDiscovery = fakeDiscovery,
            pingHelper = pingHelper,
            tokenProvider = { "tok-global" },
            refreshTokenForServer = { false }
        )
        val manager = AaxionNetworkManager(
            tokenManager = tokenManager,
            preferencesStore = prefs,
            pingHelper = pingHelper,
            serverDiscovery = fakeDiscovery,
            lanServerResolver = resolver
        )

        val mgrScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = mgrScope
        manager.start(mgrScope)

        var switched = false
        repeat(40) {
            val st = manager.state.value
            if (st.serverUri == workingUri && st.isReachable == true && st.latencyMs != null && st.checkedEndpoints.isNotEmpty()) {
                switched = true
                return@repeat
            }
            delay(50)
        }
        assertTrue("Expected global network state to auto-switch to working IP", switched)
        assertEquals(workingUri, tokenManager.getServerUri())
        assertNotNull(manager.state.value.latencyMs)
        assertTrue(manager.state.value.checkedEndpoints.any { it.uri == workingUri && it.isReachable })
        manager.stop()
    }

    @Test
    fun backgroundServiceAutomaticallySwitchesFromTunnelToHighestPriorityLanIp() = runBlocking {
        val ethernetSrv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":10}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                if (ex.requestHeaders.getFirst("Authorization") == "Bearer tok-tunnel-up") {
                    val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } else {
                    ex.sendResponseHeaders(401, -1)
                    ex.close()
                }
            }
            srv.start()
        }
        servers.add(ethernetSrv)

        val wifiSrv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":11}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                if (ex.requestHeaders.getFirst("Authorization") == "Bearer tok-tunnel-up") {
                    val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } else {
                    ex.sendResponseHeaders(401, -1)
                    ex.close()
                }
            }
            srv.start()
        }
        servers.add(wifiSrv)

        val tunnelUri = "https://aaxioncdn.codershubinc.com"
        val ethernetUri = "http://127.0.0.1:${ethernetSrv.address.port}"
        val wifiUri = "http://127.0.0.1:${wifiSrv.address.port}"

        val dir = tempFolder.newFolder("net-mgr-tunnel").toPath()
        val tokenManager = TokenManager(dir).apply {
            saveSession(
                serverUri = tunnelUri,
                masterToken = "m-tunnel",
                accessToken = "tok-tunnel-up",
                username = "swap"
            )
        }
        val prefs = PreferencesStore(dir).apply {
            setTunnelServerUri(tunnelUri)
        }
        val discoveryFeed = MutableStateFlow(
            listOf(
                DiscoveredServer(
                    name = "Wifi5",
                    host = "127.0.0.1",
                    port = wifiSrv.address.port,
                    uri = wifiUri,
                    deviceId = "dev-x",
                    interfaceName = "wlp4s0",
                    interfacePriority = 2,
                    interfaceType = "wifi:5ghz"
                ),
                DiscoveredServer(
                    name = "Ethernet",
                    host = "127.0.0.1",
                    port = ethernetSrv.address.port,
                    uri = ethernetUri,
                    deviceId = "dev-x",
                    interfaceName = "eno1",
                    interfacePriority = 0,
                    interfaceType = "ethernet"
                )
            )
        )
        val fakeDiscovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = discoveryFeed
            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = discoveryFeed.value
        }
        val pingHelper = ServerPingHelper()
        val resolver = LanServerResolver(
            serverDiscovery = fakeDiscovery,
            pingHelper = pingHelper,
            tokenProvider = { "tok-tunnel-up" },
            refreshTokenForServer = { false }
        )
        val manager = AaxionNetworkManager(
            tokenManager = tokenManager,
            preferencesStore = prefs,
            pingHelper = pingHelper,
            serverDiscovery = fakeDiscovery,
            lanServerResolver = resolver
        )

        val mgrScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = mgrScope
        manager.start(mgrScope)

        var upgradedToEthernet = false
        repeat(50) {
            if (tokenManager.getServerUri() == ethernetUri && manager.state.value.isLan) {
                upgradedToEthernet = true
                return@repeat
            }
            delay(50)
        }
        assertTrue("Expected background service to switch from tunnel URI to Ethernet LAN IP", upgradedToEthernet)
        assertEquals(ethernetUri, manager.state.value.serverUri)
        manager.stop()
    }
}

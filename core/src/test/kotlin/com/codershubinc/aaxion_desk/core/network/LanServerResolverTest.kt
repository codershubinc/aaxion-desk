package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class LanServerResolverTest {

    private val servers = mutableListOf<HttpServer>()

    @After
    fun tearDown() {
        servers.forEach { it.stop(0) }
        servers.clear()
        HttpClientFactory.currentTokenProvider = null
        HttpClientFactory.currentRefreshAction = null
    }

    @Test
    fun resolvesMatchingAuthenticatedLanServerViaDiscovery() = runBlocking {
        // Unauthorized / wrong server on the same LAN
        val wrongServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":1}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                ex.sendResponseHeaders(401, -1)
                ex.close()
            }
            srv.start()
        }
        servers.add(wrongServer)

        // Matching authenticated server at new LAN IP/port
        val matchingServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":2}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                val auth = ex.requestHeaders.getFirst("Authorization")
                if (auth == "Bearer valid-token") {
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
        servers.add(matchingServer)

        val discovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flowOf(
                listOf(
                    DiscoveredServer(
                        name = "WrongNode",
                        host = "127.0.0.1",
                        port = wrongServer.address.port,
                        uri = "http://127.0.0.1:${wrongServer.address.port}"
                    ),
                    DiscoveredServer(
                        name = "MyAaxionNode",
                        host = "127.0.0.1",
                        port = matchingServer.address.port,
                        uri = "http://127.0.0.1:${matchingServer.address.port}"
                    )
                )
            )

            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
        }

        val resolver = LanServerResolver(
            serverDiscovery = discovery,
            pingHelper = ServerPingHelper(),
            tokenProvider = { "valid-token" },
            refreshTokenForServer = { false }
        )

        val resolved = resolver.resolveAvailableServer(
            currentServerUri = "http://192.168.1.99:${matchingServer.address.port}",
            requireAuthVerification = true,
            scanTimeoutMs = 2_000L
        )
        assertNotNull(resolved)
        assertEquals("http://127.0.0.1:${matchingServer.address.port}", resolved?.server?.uri)
        assertEquals(true, resolved?.pingStatus?.isReachable)

        val rejected = LanServerResolver(
            serverDiscovery = discovery,
            pingHelper = ServerPingHelper(),
            tokenProvider = { "invalid-token" },
            refreshTokenForServer = { false }
        ).resolveAvailableServer(
            currentServerUri = "http://192.168.1.99:${matchingServer.address.port}",
            requireAuthVerification = true,
            scanTimeoutMs = 1_500L
        )
        assertNull(rejected)
    }

    @Test
    fun watchLanIpChangesAutoSwitchesWhenServerIpMoves() = runBlocking {
        val newServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":3}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                if (ex.requestHeaders.getFirst("Authorization") == "Bearer tok-1") {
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
        servers.add(newServer)
        val newUri = "http://127.0.0.1:${newServer.address.port}"

        val discoveryFeed = MutableStateFlow<List<DiscoveredServer>>(emptyList())
        val discovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = discoveryFeed
            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = discoveryFeed.value
        }
        val resolver = LanServerResolver(
            serverDiscovery = discovery,
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-1" },
            refreshTokenForServer = { false }
        )

        val sessionFlow = MutableStateFlow<AuthSession?>(
            AuthSession(
                serverUri = "http://127.0.0.1:1", // unreachable old IP
                masterToken = "m1",
                accessToken = "tok-1",
                username = "swap",
                deviceId = "dev-123"
            )
        )
        val reachableFlow = MutableStateFlow<Boolean?>(true)

        // Simulate `_aaxion._tcp` broadcasting the server at its new IP while ping hadn't failed yet
        discoveryFeed.value = listOf(
            DiscoveredServer(
                name = "Aaxion Server",
                host = "127.0.0.1",
                port = newServer.address.port,
                uri = newUri,
                deviceId = "dev-123",
                deviceName = "swap-arch"
            )
        )

        val resolved = withTimeout(3_000L) {
            resolver.watchLanIpChanges(sessionFlow, reachableFlow).first()
        }
        assertEquals(newUri, resolved.server.uri)
        assertTrue(resolved.pingStatus.isReachable)
    }

    @Test
    fun checkAndRankServersTestsEveryIpAndRanksWorkingFirst() = runBlocking {
        val workingServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":4}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                if (ex.requestHeaders.getFirst("Authorization") == "Bearer tok-check") {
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
        servers.add(workingServer)

        val resolver = LanServerResolver(
            serverDiscovery = object : LanServerDiscovery {
                override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flowOf(emptyList())
                override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
            },
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-check" },
            refreshTokenForServer = { false }
        )

        val deadUri = "http://127.0.0.1:1"
        val workingUri = "http://127.0.0.1:${workingServer.address.port}"
        val report = resolver.checkAndRankServers(
            servers = listOf(
                DiscoveredServer(name = "StaleIP", host = "127.0.0.1", port = 1, uri = deadUri, deviceId = "dev-1"),
                DiscoveredServer(name = "WorkingIP", host = "127.0.0.1", port = workingServer.address.port, uri = workingUri, deviceId = "dev-1")
            ),
            currentServerUri = deadUri,
            expectedDeviceId = "dev-1",
            requireAuthVerification = true
        )

        assertEquals(2, report.checked.size)
        assertNotNull(report.bestWorking)
        assertEquals(workingUri, report.bestWorking?.uri)
        assertEquals(workingUri, report.checked.first().uri)
        assertTrue(report.checked.first().authVerified)
        assertEquals(deadUri, report.checked.last().uri)
    }

    @Test
    fun resolveAvailableServerDoesNotCancelInFlightProbesAcrossRapidSnapshots() = runBlocking {
        val liveServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":5}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.start()
        }
        servers.add(liveServer)
        val liveUri = "http://127.0.0.1:${liveServer.address.port}"
        val deadUri = "http://127.0.0.1:1"

        val multiSnapshotDiscovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flow {
                emit(listOf(DiscoveredServer("Node", "127.0.0.1", 1, deadUri, deviceId = "dev-1")))
                delay(10)
                emit(
                    listOf(
                        DiscoveredServer("Node", "127.0.0.1", 1, deadUri, deviceId = "dev-1"),
                        DiscoveredServer("Node", "127.0.0.1", liveServer.address.port, liveUri, deviceId = "dev-1")
                    )
                )
                delay(20)
                // Extra rapid churn emission that previously cancelled mapLatest
                emit(
                    listOf(
                        DiscoveredServer("Node", "127.0.0.1", 1, deadUri, deviceId = "dev-1"),
                        DiscoveredServer("Node", "127.0.0.1", liveServer.address.port, liveUri, deviceId = "dev-1"),
                        DiscoveredServer("Node", "127.0.0.1", 2, "http://127.0.0.1:2", deviceId = "dev-1")
                    )
                )
            }

            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
        }

        val resolved = LanServerResolver(
            serverDiscovery = multiSnapshotDiscovery,
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-rapid" },
            refreshTokenForServer = { false }
        ).resolveAvailableServer(
            currentServerUri = deadUri,
            expectedDeviceId = "dev-1",
            requireAuthVerification = true,
            scanTimeoutMs = 3_000L
        )
        assertNotNull(resolved)
        assertEquals(liveUri, resolved?.server?.uri)
    }

    private fun startMockAuthServer(token: String): HttpServer {
        return HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PING) { ex ->
                val body = """{"status":"ok","message":"pong","timestamp":1}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { ex ->
                if (ex.requestHeaders.getFirst("Authorization") == "Bearer $token") {
                    val body = """{"root_path":"/"}""".toByteArray(StandardCharsets.UTF_8)
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } else {
                    ex.sendResponseHeaders(401, -1)
                    ex.close()
                }
            }
            srv.start()
        }.also { servers.add(it) }
    }

    @Test
    fun checkAndRankServersOrdersEthernetBeforeWifiBandsAndExcludesNegativePriorities() = runBlocking {
        val ethernetSrv = startMockAuthServer("tok-prio")
        val wifi5Srv = startMockAuthServer("tok-prio")
        val wifi24Srv = startMockAuthServer("tok-prio")

        val ethernetUri = "http://127.0.0.1:${ethernetSrv.address.port}"
        val wifi5Uri = "http://127.0.0.1:${wifi5Srv.address.port}"
        val wifi24Uri = "http://127.0.0.1:${wifi24Srv.address.port}"

        val resolver = LanServerResolver(
            serverDiscovery = object : LanServerDiscovery {
                override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flowOf(emptyList())
                override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
            },
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-prio" },
            refreshTokenForServer = { false }
        )

        val report = resolver.checkAndRankServers(
            servers = listOf(
                DiscoveredServer(
                    name = "DockerBridge",
                    host = "172.17.0.1",
                    port = 8080,
                    uri = "http://172.17.0.1:8080",
                    deviceId = "dev-prio",
                    interfaceName = "docker0",
                    interfacePriority = -1,
                    interfaceType = "docker"
                ),
                DiscoveredServer(
                    name = "Wifi24",
                    host = "127.0.0.1",
                    port = wifi24Srv.address.port,
                    uri = wifi24Uri,
                    deviceId = "dev-prio",
                    interfaceName = "wlp5s0",
                    interfacePriority = 3,
                    interfaceType = "wifi:2.4ghz"
                ),
                DiscoveredServer(
                    name = "Wifi5",
                    host = "127.0.0.1",
                    port = wifi5Srv.address.port,
                    uri = wifi5Uri,
                    deviceId = "dev-prio",
                    interfaceName = "wlp4s0",
                    interfacePriority = 2,
                    interfaceType = "wifi:5ghz"
                ),
                DiscoveredServer(
                    name = "Ethernet",
                    host = "127.0.0.1",
                    port = ethernetSrv.address.port,
                    uri = ethernetUri,
                    deviceId = "dev-prio",
                    interfaceName = "eno1",
                    interfacePriority = 0,
                    interfaceType = "ethernet"
                )
            ),
            expectedDeviceId = "dev-prio",
            requireAuthVerification = true
        )

        assertEquals(3, report.checked.size)
        assertEquals(listOf(ethernetUri, wifi5Uri, wifi24Uri), report.checked.map { it.uri })
        assertEquals(ethernetUri, report.bestWorking?.uri)
        assertEquals(0, report.bestWorking?.interfacePriority)
        assertEquals("ethernet", report.bestWorking?.interfaceType)
    }

    @Test
    fun watchLanIpChangesUpgradesFromWifiToEthernetEvenWhenWifiIsReachable() = runBlocking {
        val ethernetSrv = startMockAuthServer("tok-upgrade")
        val wifi5Srv = startMockAuthServer("tok-upgrade")

        val ethernetUri = "http://127.0.0.1:${ethernetSrv.address.port}"
        val wifi5Uri = "http://127.0.0.1:${wifi5Srv.address.port}"

        val discoveryFeed = MutableStateFlow(
            listOf(
                DiscoveredServer(
                    name = "Wifi5",
                    host = "127.0.0.1",
                    port = wifi5Srv.address.port,
                    uri = wifi5Uri,
                    deviceId = "dev-up",
                    interfaceName = "wlp4s0",
                    interfacePriority = 2,
                    interfaceType = "wifi:5ghz"
                ),
                DiscoveredServer(
                    name = "Ethernet",
                    host = "127.0.0.1",
                    port = ethernetSrv.address.port,
                    uri = ethernetUri,
                    deviceId = "dev-up",
                    interfaceName = "eno1",
                    interfacePriority = 0,
                    interfaceType = "ethernet"
                )
            )
        )

        val resolver = LanServerResolver(
            serverDiscovery = object : LanServerDiscovery {
                override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = discoveryFeed
                override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = discoveryFeed.value
            },
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-upgrade" },
            refreshTokenForServer = { false }
        )

        val sessionFlow = MutableStateFlow<AuthSession?>(
            AuthSession(
                serverUri = wifi5Uri,
                masterToken = "m1",
                accessToken = "tok-upgrade",
                username = "swap",
                deviceId = "dev-up"
            )
        )
        val reachableFlow = MutableStateFlow<Boolean?>(true)

        val upgraded = withTimeout(3_000L) {
            resolver.watchLanIpChanges(sessionFlow, reachableFlow).first()
        }
        assertEquals(ethernetUri, upgraded.server.uri)
        assertEquals(0, upgraded.server.interfacePriority)
        assertEquals("ethernet", upgraded.server.interfaceType)
    }

    @Test
    fun resolveAvailableServerReturnsWinnerEvenIfDiscoveryStreamCloseExceedsTimeout() = runBlocking {
        val srv = startMockAuthServer("tok-slow-close")
        val srvUri = "http://127.0.0.1:${srv.address.port}"

        val slowCloseDiscovery = object : LanServerDiscovery {
            override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flow {
                try {
                    emit(listOf(DiscoveredServer("FastNode", "127.0.0.1", srv.address.port, srvUri, deviceId = "dev-slow")))
                    delay(10_000L)
                } finally {
                    // Simulate slow JmDNS.close() exceeding scanTimeoutMs during cancellation
                    Thread.sleep(1_300L)
                }
            }

            override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
        }

        val resolved = LanServerResolver(
            serverDiscovery = slowCloseDiscovery,
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-slow-close" },
            refreshTokenForServer = { false }
        ).resolveAvailableServer(
            currentServerUri = "https://aaxioncdn.codershubinc.com",
            expectedDeviceId = "dev-slow",
            requireAuthVerification = true,
            scanTimeoutMs = 800L
        )

        assertNotNull("Expected already-probed winner not to be lost when stream cleanup stalls", resolved)
        assertEquals(srvUri, resolved?.server?.uri)
    }

    @Test
    fun checkAndRankServersRejectsMismatchedDeviceIdEvenWhenTokenValid() = runBlocking {
        val otherSrv = startMockAuthServer("tok-match")
        val otherUri = "http://127.0.0.1:${otherSrv.address.port}"

        val resolver = LanServerResolver(
            serverDiscovery = object : LanServerDiscovery {
                override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = flowOf(emptyList())
                override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> = emptyList()
            },
            pingHelper = ServerPingHelper(),
            tokenProvider = { "tok-match" },
            refreshTokenForServer = { false }
        )

        val report = resolver.checkAndRankServers(
            servers = listOf(
                DiscoveredServer(
                    name = "DifferentNode",
                    host = "127.0.0.1",
                    port = otherSrv.address.port,
                    uri = otherUri,
                    deviceId = "DIFFERENT_SERVER_ID"
                )
            ),
            expectedDeviceId = "AUTHENTICATED_SERVER_ID",
            requireAuthVerification = true
        )
        assertNull(report.bestWorking)
    }
}

package com.codershubinc.aaxion_desk.feature.network

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.model.ServerInfoResponse
import com.codershubinc.aaxion_desk.core.network.CheckedServerEndpoint
import com.codershubinc.aaxion_desk.core.network.DiscoveredServer
import com.codershubinc.aaxion_desk.core.network.NetworkGlobalState
import com.codershubinc.aaxion_desk.core.network.ServerPingStatus
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NetworkManagerScreenTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun rendersSimplifiedNetworkManagerLayoutCleanly() {
        val prefs = PreferencesStore(tempFolder.newFolder("net-prefs").toPath()).apply {
            saveServerProfile("http://192.168.1.104:8080", "swap-arch")
            setTunnelServerUri("https://nas.trycloudflare.com")
        }
        val state = NetworkGlobalState(
            serverUri = "http://192.168.1.104:8080",
            tunnelUri = "https://nas.trycloudflare.com",
            username = "swap",
            deviceId = "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
            deviceName = "swap-arch",
            isLan = true,
            isReachable = true,
            latencyMs = 3L,
            pingStatus = ServerPingStatus(
                serverUri = "http://192.168.1.104:8080",
                isReachable = true,
                latencyMs = 3L
            ),
            discoveredServers = listOf(
                DiscoveredServer(
                    name = "Aaxion Server + swap-arch",
                    host = "192.168.1.104",
                    port = 8080,
                    uri = "http://192.168.1.104:8080",
                    deviceId = "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
                    deviceName = "swap-arch",
                    interfaceName = "wlp4s0"
                ),
                DiscoveredServer(
                    name = "Backup LAN",
                    host = "192.168.1.180",
                    port = 8080,
                    uri = "http://192.168.1.180:8080",
                    interfaceName = "eth0"
                )
            ),
            checkedEndpoints = listOf(
                CheckedServerEndpoint(
                    uri = "http://192.168.1.104:8080",
                    name = "Aaxion Server + swap-arch",
                    host = "192.168.1.104",
                    port = 8080,
                    interfaceName = "wlp4s0",
                    deviceId = "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
                    isReachable = true,
                    latencyMs = 3L,
                    authVerified = true
                ),
                CheckedServerEndpoint(
                    uri = "http://192.168.1.150:8080",
                    name = "Aaxion Server + swap-arch",
                    host = "192.168.1.150",
                    port = 8080,
                    interfaceName = "wlp4s0",
                    deviceId = "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
                    isReachable = false,
                    errorMessage = "No route to host"
                )
            ),
            serverInfo = ServerInfoResponse(
                version = "v0.1.0",
                codename = "Grey Matter",
                channel = "unreleased",
                buildNumber = "3",
                os = "linux",
                arch = "amd64"
            ),
            serverTxtMetadata = mapOf(
                "description" to "Aaxion File Server",
                "device_id" to "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
                "device_name" to "swap-arch"
            )
        )

        val scene = ImageComposeScene(
            width = 1120,
            height = 760,
            density = Density(1f)
        ) {
            AaxionDeskTheme {
                NetworkManagerScreen(
                    session = AuthSession(
                        serverUri = "http://192.168.1.104:8080",
                        masterToken = "m1",
                        accessToken = "a1",
                        username = "swap",
                        deviceId = "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
                        deviceName = "swap-arch"
                    ),
                    networkState = state,
                    preferencesStore = prefs,
                    onRefreshPing = {},
                    onDiscoverLanServer = {},
                    onCheckAllIps = {},
                    onSwitchServerUri = { _, _ -> },
                    onTypingFocusChanged = {}
                )
            }
        }
        try {
            val image = scene.render(1_000_000_000L)
            assertTrue(image.width == 1120)
        } finally {
            scene.close()
        }
    }
}

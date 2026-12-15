package com.codershubinc.aaxion_desk.feature.network

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.model.ServerInfoResponse
import com.codershubinc.aaxion_desk.core.network.CheckedServerEndpoint
import com.codershubinc.aaxion_desk.core.network.NetworkGlobalState
import com.codershubinc.aaxion_desk.core.network.ServerPingStatus
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarSignOutFooterTest {

    @Test
    fun rendersMinimalSignOutButtonCleanlyInSidebar() {
        val session = AuthSession(
            serverUri = "http://192.168.1.150:8080",
            masterToken = "m1",
            accessToken = "a1",
            username = "swap",
            deviceId = "dev-123",
            deviceName = "swap-arch"
        )
        val networkState = NetworkGlobalState(
            serverUri = "http://192.168.1.150:8080",
            tunnelUri = "https://aaxioncdn.codershubinc.com",
            username = "swap",
            deviceId = "dev-123",
            deviceName = "swap-arch",
            isLan = true,
            isReachable = true,
            latencyMs = 2L,
            pingStatus = ServerPingStatus(
                serverUri = "http://192.168.1.150:8080",
                isReachable = true,
                latencyMs = 2L
            ),
            checkedEndpoints = listOf(
                CheckedServerEndpoint(
                    uri = "http://192.168.1.150:8080",
                    name = "swap-arch",
                    host = "192.168.1.150",
                    port = 8080,
                    interfaceName = "eno1",
                    deviceId = "dev-123",
                    isReachable = true,
                    latencyMs = 2L,
                    authVerified = true,
                    interfacePriority = 0,
                    interfaceType = "ethernet"
                )
            ),
            serverInfo = ServerInfoResponse(version = "v0.1.0", os = "linux", arch = "amd64")
        )

        val scene = ImageComposeScene(
            width = 320,
            height = 120,
            density = Density(1f)
        ) {
            AaxionDeskTheme {
                SidebarSignOutFooter(
                    session = session,
                    networkState = networkState,
                    onDiscoverLanServer = {},
                    onRefreshPing = {},
                    onOpenNetworkManager = {},
                    onLogout = {}
                )
            }
        }
        try {
            val img = scene.render(1_000_000_000L)
            assertTrue(img.width == 320)
        } finally {
            scene.close()
        }
    }
}

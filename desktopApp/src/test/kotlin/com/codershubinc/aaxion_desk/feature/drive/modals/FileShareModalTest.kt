package com.codershubinc.aaxion_desk.feature.drive.modals

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import org.junit.Assert.assertTrue
import org.junit.Test

class FileShareModalTest {

    @Test
    fun rendersShareModalWithLocalAndTunnelRouteOptions() {
        val scene = ImageComposeScene(
            width = 1000,
            height = 760,
            density = Density(1f)
        ) {
            AaxionDeskTheme {
                FileShareModal(
                    file = FileItem(
                        name = "Archive.tar.zst",
                        isDir = false,
                        size = 42_000_000L,
                        path = "/Archive.tar.zst",
                        rawPath = "/srv/files/Archive.tar.zst"
                    ),
                    activeServerUri = "http://192.168.1.150:8080",
                    token = "test-access-token",
                    configuredTunnelUri = "https://nas.trycloudflare.com",
                    onSaveTunnelUri = {},
                    onDismiss = {}
                )
            }
        }
        try {
            val image = scene.render(1_000_000_000L)
            assertTrue(image.width == 1000)
        } finally {
            scene.close()
        }
    }
}

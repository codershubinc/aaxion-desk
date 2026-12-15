package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.SavedServerProfile
import com.codershubinc.aaxion_desk.core.util.QrCodeMatrixEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AaxionUrlBuilderAndQrTest {

    @Test
    fun buildTempShareUrlPrefersShareTokenAndFormatsDownloadEndpoint() {
        val url = AaxionUrlBuilder.buildTempShareUrl(
            baseUrl = "https://files.example.com/",
            shareToken = "abc123token",
            shareLink = "/files/d/t/abc123token"
        )
        assertEquals("https://files.example.com/api/v1/share/temp/abc123token", url)

        val fallbackUrl = AaxionUrlBuilder.buildTempShareUrl(
            baseUrl = "http://192.168.1.150:8080",
            shareToken = "",
            shareLink = "/api/v1/share/temp/legacy123"
        )
        assertEquals("http://192.168.1.150:8080/api/v1/share/temp/legacy123", fallbackUrl)
    }

    @Test
    fun resolveShareBaseUrlsSeparatesLocalAndTunnelCandidates() {
        val resolvedFromLan = AaxionUrlBuilder.resolveShareBaseUrls(
            activeServerUri = "http://192.168.1.150:8080",
            configuredTunnelUri = "https://nas.trycloudflare.com/"
        )
        assertEquals("http://192.168.1.150:8080", resolvedFromLan.localBaseUrl)
        assertEquals("https://nas.trycloudflare.com", resolvedFromLan.tunnelBaseUrl)

        val resolvedFromTunnel = AaxionUrlBuilder.resolveShareBaseUrls(
            activeServerUri = "https://nas.trycloudflare.com",
            configuredTunnelUri = "",
            checkedEndpoints = listOf(
                CheckedServerEndpoint(
                    uri = "http://192.168.1.104:8080",
                    name = "swap-arch",
                    host = "192.168.1.104",
                    port = 8080,
                    isReachable = true
                )
            ),
            savedServers = listOf(SavedServerProfile("http://192.168.1.99:8080", "Old"))
        )
        assertEquals("http://192.168.1.104:8080", resolvedFromTunnel.localBaseUrl)
        assertEquals("https://nas.trycloudflare.com", resolvedFromTunnel.tunnelBaseUrl)
    }

    @Test
    fun qrCodeMatrixEncoderProducesValidDarkAndLightModules() {
        assertNull(QrCodeMatrixEncoder.encode("   "))

        val matrix = QrCodeMatrixEncoder.encode("https://nas.trycloudflare.com/api/v1/share/temp/xyz987")
        assertNotNull(matrix)
        val nonNull = matrix!!
        assertTrue(nonNull.size >= 21)
        assertEquals(nonNull.size * nonNull.size, nonNull.modules.size)
        assertTrue(nonNull.modules.any { it })
        assertTrue(nonNull.modules.any { !it })
    }
}

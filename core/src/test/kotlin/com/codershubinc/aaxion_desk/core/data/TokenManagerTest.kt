package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.model.DeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TokenManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsSessionAndClearsOnLogout() {
        val dir = tempFolder.newFolder("tokens").toPath()
        val manager1 = TokenManager(dir)
        assertFalse(manager1.isLoggedIn())

        manager1.saveSession(
            serverUri = "http://192.168.1.15:8080/",
            masterToken = "master-123",
            accessToken = "access-abc",
            username = "swap",
            deviceInfo = DeviceInfo(id = "dev-1", name = "Linux Desktop"),
            nowMs = 5_000L
        )

        val manager2 = TokenManager(dir)
        assertTrue(manager2.isLoggedIn())
        assertEquals("http://192.168.1.15:8080", manager2.getServerUri())
        assertEquals("master-123", manager2.getMasterToken())
        assertEquals("access-abc", manager2.getAccessToken())
        assertEquals("swap", manager2.currentSession?.username)
        assertEquals("Linux Desktop", manager2.currentSession?.deviceName)

        assertTrue(manager2.updateAccessToken("access-refreshed", nowMs = 9_000L))
        assertEquals("access-refreshed", TokenManager(dir).getAccessToken())

        assertTrue(manager2.updateServerUri("http://192.168.1.99:8080/"))
        assertFalse(manager2.updateServerUri("http://192.168.1.99:8080"))
        assertEquals("http://192.168.1.99:8080", TokenManager(dir).getServerUri())

        manager2.clearSession()
        assertFalse(manager2.isLoggedIn())
        assertNull(TokenManager(dir).currentSession)
    }

    @Test
    fun proactiveRefreshTriggersAfterFourHours() {
        val dir = tempFolder.newFolder("proactive").toPath()
        val manager = TokenManager(dir)
        val t0 = 1_000_000L
        manager.saveSession(
            serverUri = "http://localhost:8080",
            masterToken = "master",
            accessToken = "access",
            nowMs = t0
        )

        assertFalse(manager.needsProactiveRefresh(t0 + AppConstants.TOKEN_REFRESH_INTERVAL_MS - 1_000L))
        assertTrue(manager.needsProactiveRefresh(t0 + AppConstants.TOKEN_REFRESH_INTERVAL_MS))
    }
}

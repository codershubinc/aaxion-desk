package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.model.AccentTheme
import com.codershubinc.aaxion_desk.core.model.IconPackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreferencesStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsAndReloadsPreferencesAcrossInstances() {
        val dir = tempFolder.newFolder("config").toPath()
        val store1 = PreferencesStore(dir)

        store1.setAccentTheme(AccentTheme.CYBER_PURPLE)
        store1.setIconPackTheme(IconPackTheme.CYBER_NEON)
        store1.setOmdbApiKey("custom-omdb-key")
        store1.setWatchLibraryConfig("http://localhost:3001/", "wl-secret")
        store1.saveServerProfile("http://192.168.1.50:8080/", "Home NAS", connectedAtMs = 1000L)

        val store2 = PreferencesStore(dir)
        val loaded = store2.current

        assertEquals(AccentTheme.CYBER_PURPLE, loaded.accentTheme)
        assertEquals(IconPackTheme.CYBER_NEON, loaded.iconPackTheme)
        assertEquals("custom-omdb-key", loaded.omdbApiKey)
        assertEquals("http://localhost:3001", loaded.watchLibraryBaseUrl)
        assertEquals("wl-secret", loaded.watchLibraryApiKey)
        assertEquals("http://192.168.1.50:8080", loaded.serverUri)
        assertEquals(1, loaded.savedServers.size)
        assertEquals("Home NAS", loaded.savedServers.first().name)
    }

    @Test
    fun deduplicatesSavedServersIgnoringCaseAndTrailingSlash() {
        val dir = tempFolder.newFolder("config-dedup").toPath()
        val store = PreferencesStore(dir)

        store.saveServerProfile("http://192.168.1.10:8080", "Old Name", connectedAtMs = 100L)
        store.saveServerProfile("http://192.168.1.20:8080", "Backup", connectedAtMs = 200L)
        store.saveServerProfile("http://192.168.1.10:8080/", "Updated Name", connectedAtMs = 300L)

        assertEquals(2, store.current.savedServers.size)
        assertEquals("Updated Name", store.current.savedServers.first().name)

        store.removeServerProfile("http://192.168.1.20:8080")
        assertEquals(1, store.current.savedServers.size)
        assertTrue(store.current.savedServers.none { it.uri.contains("1.20") })
    }

    @Test
    fun defaultsToDoubleClickToOpenAndPersistsSingleClickToggle() {
        val dir = tempFolder.newFolder("config-click-mode").toPath()
        java.nio.file.Files.writeString(
            dir.resolve("preferences.json"),
            """{"server_uri":"http://127.0.0.1:8080","drive_view_mode":"LIST"}"""
        )

        val store = PreferencesStore(dir)
        assertTrue(store.current.doubleClickToOpen)
        assertEquals("LIST", store.current.driveViewMode)

        store.setDoubleClickToOpen(false)
        assertFalse(PreferencesStore(dir).current.doubleClickToOpen)

        store.setDoubleClickToOpen(true)
        assertTrue(PreferencesStore(dir).current.doubleClickToOpen)
    }

    @Test
    fun persistsAndNormalizesFallbackTunnelUri() {
        val dir = tempFolder.newFolder("config-tunnel").toPath()
        val store = PreferencesStore(dir)

        val remoteSaved = store.setTunnelServerUri("aaxion-demo.trycloudflare.com/")
        assertEquals("https://aaxion-demo.trycloudflare.com", remoteSaved)
        assertEquals("https://aaxion-demo.trycloudflare.com", PreferencesStore(dir).current.tunnelServerUri)

        val localSaved = store.setTunnelServerUri("192.168.1.150:8080/")
        assertEquals("http://192.168.1.150:8080", localSaved)

        store.setTunnelServerUri("   ")
        assertEquals("", PreferencesStore(dir).current.tunnelServerUri)
    }
}

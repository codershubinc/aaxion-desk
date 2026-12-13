package com.codershubinc.aaxion_desk.core.media.mediasession

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Paths

class DesktopMediaSessionManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
    }

    @Test
    fun updatesSessionTracksPositionCachesArtworkLocallyAndClears() = runBlocking {
        val artBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext("/art.png") { exchange ->
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, artBytes.size.toLong())
                exchange.responseBody.use { it.write(artBytes) }
            }
            srv.start()
        }
        server = httpServer
        val artUrl = "http://127.0.0.1:${httpServer.address.port}/art.png"

        val artDir = tempFolder.newFolder("art-cache").toPath()
        val artCache = MediaArtworkCache(artDir)
        val manager = DesktopMediaSessionManager(
            artworkCache = artCache,
            enableOsSession = false
        )

        manager.update(
            MediaSessionMetadata(
                title = "Interstellar (2014)",
                subtitle = "2014 • ★ 8.7",
                album = "Adventure, Drama, Sci-Fi",
                durationMs = 10_140_000L,
                positionMs = 45_000L,
                artworkUrl = artUrl,
                isPlaying = true,
                trackId = "/Movies/Interstellar.mkv"
            )
        )

        assertNotNull(manager.currentSession.value)
        assertEquals("Interstellar (2014)", manager.currentSession.value?.title)

        // Wait briefly for async artwork caching
        repeat(30) {
            if (artCache.getCachedFileUri(artUrl) != null) return@repeat
            delay(40)
        }
        val cachedUri = artCache.getCachedFileUri(artUrl)
        assertNotNull(cachedUri)
        assertTrue(cachedUri!!.startsWith("file://"))
        assertTrue(Files.exists(Paths.get(URI(cachedUri))))

        manager.notifySeeked(120_000L)
        assertEquals(120_000L, manager.currentSession.value?.positionMs)

        manager.clear()
        assertNull(manager.currentSession.value)
        manager.release()
    }

    @Test
    fun publishesMprisMetadataAndControlsOverLiveSessionBusWhenAvailable() = runBlocking {
        val busAddr = System.getenv("DBUS_SESSION_BUS_ADDRESS")
        if (busAddr.isNullOrBlank()) return@runBlocking

        val artBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext("/poster.png") { exchange ->
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, artBytes.size.toLong())
                exchange.responseBody.use { it.write(artBytes) }
            }
            srv.start()
        }
        server = httpServer
        val artUrl = "http://127.0.0.1:${httpServer.address.port}/poster.png"
        val artDir = tempFolder.newFolder("mpris-art").toPath()
        val testBusName = "org.mpris.MediaPlayer2.AaxionDesk.test${ProcessHandle.current().pid()}"
        val manager = DesktopMediaSessionManager(
            artworkCache = MediaArtworkCache(artDir),
            enableOsSession = true,
            preferredBusName = testBusName
        )
        try {
            manager.update(
                MediaSessionMetadata(
                    title = "Dune: Part Two (2024)",
                    subtitle = "2024 • ★ 8.5",
                    album = "Sci-Fi",
                    durationMs = 9_960_000L,
                    positionMs = 30_000L,
                    artworkUrl = artUrl,
                    isPlaying = true,
                    trackId = "/Movies/Dune.mkv",
                    canGoNext = true,
                    canGoPrevious = true
                )
            )
            delay(700)

            val gdbusGetAll = ProcessBuilder(
                "gdbus", "call", "--session",
                "--dest", testBusName,
                "--object-path", "/org/mpris/MediaPlayer2",
                "--method", "org.freedesktop.DBus.Properties.GetAll",
                "org.mpris.MediaPlayer2.Player"
            ).redirectErrorStream(true).start()
            val outGetAll = gdbusGetAll.inputStream.bufferedReader().readText()
            val exitGetAll = gdbusGetAll.waitFor()
            println("GDBUS GetAll (exit=$exitGetAll): $outGetAll")

            val gdbusGet = ProcessBuilder(
                "gdbus", "call", "--session",
                "--dest", testBusName,
                "--object-path", "/org/mpris/MediaPlayer2",
                "--method", "org.freedesktop.DBus.Properties.Get",
                "org.mpris.MediaPlayer2.Player", "Metadata"
            ).redirectErrorStream(true).start()
            val outGet = gdbusGet.inputStream.bufferedReader().readText()
            val exitGet = gdbusGet.waitFor()
            println("GDBUS Get Metadata (exit=$exitGet): $outGet")

            val playerctlInstance = testBusName.removePrefix("org.mpris.MediaPlayer2.")
            val playerctlProc = ProcessBuilder("playerctl", "-p", playerctlInstance, "metadata")
                .redirectErrorStream(true).start()
            val outPlayerctl = playerctlProc.inputStream.bufferedReader().readText()
            val exitPlayerctl = playerctlProc.waitFor()
            println("PLAYERCTL (exit=$exitPlayerctl): $outPlayerctl")

            assertEquals("GetAll failed: $outGetAll", 0, exitGetAll)
            assertTrue("Missing title in GetAll: $outGetAll", outGetAll.contains("Dune: Part Two (2024)"))
            assertTrue("Missing artUrl in GetAll: $outGetAll", outGetAll.contains("file://") && outGetAll.contains(".png"))
            assertEquals("Get Metadata failed: $outGet", 0, exitGet)
            assertTrue("Get Metadata missing title: $outGet", outGet.contains("Dune: Part Two (2024)"))
            assertEquals("playerctl failed: $outPlayerctl", 0, exitPlayerctl)
            assertTrue("playerctl missing xesam:title: $outPlayerctl", outPlayerctl.contains("xesam:title"))
            assertTrue("playerctl missing mpris:artUrl: $outPlayerctl", outPlayerctl.contains("mpris:artUrl"))
        } finally {
            manager.release()
        }
    }

    @Test
    fun buildsValidDbusTrackObjectPathForArbitraryFilePaths() {
        val path = LinuxMprisMediaSessionBackend.toSafeTrackObjectPath("/run/media/swap/Movies/Some File (2025) [4K].mkv")
        assertTrue(path.path.startsWith("/org/aaxion_desk/track/"))
        assertTrue(path.path.matches(Regex("^/[A-Za-z0-9_/]+$")))
    }
}

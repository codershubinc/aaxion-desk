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
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Paths
import javax.imageio.ImageIO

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
                    aaxionTrackId = 1042L,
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
            assertTrue("playerctl missing numeric mpris:trackid: $outPlayerctl", outPlayerctl.contains("/org/aaxion_desk/track/1042"))
            assertTrue("playerctl missing aaxion:trackId: $outPlayerctl", outPlayerctl.contains("aaxion:trackId") && outPlayerctl.contains("1042"))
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

    @Test
    fun cropsWidescreenArtworkTo512SquareJpegAndReusesExactSameBytesForMediaSessionAndStats() = runBlocking {
        // 1280x720 artwork: red/blue 16:9 side wings with pure emerald square in the 720x720 center
        val src = BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB).apply {
            val g = createGraphics()
            g.color = Color(0xDC, 0x26, 0x26) // left/right letterbox wing
            g.fillRect(0, 0, 1280, 720)
            g.color = Color(0x10, 0xB9, 0x81) // center 720x720 crop region
            g.fillRect(280, 0, 720, 720)
            g.dispose()
        }
        val widePng = ByteArrayOutputStream().apply { ImageIO.write(src, "png", this) }.toByteArray()

        // 400x300 smaller image: center crop is 300x300 and should not be upscaled to 512
        val smallSrc = BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB).apply {
            val g = createGraphics()
            g.color = Color(0x3B, 0x82, 0xF6)
            g.fillRect(0, 0, 400, 300)
            g.dispose()
        }
        val smallPng = ByteArrayOutputStream().apply { ImageIO.write(smallSrc, "png", this) }.toByteArray()

        var fetchCount = 0
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext("/wide.png") { exchange ->
                fetchCount++
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, widePng.size.toLong())
                exchange.responseBody.use { it.write(widePng) }
            }
            srv.createContext("/small.png") { exchange ->
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, smallPng.size.toLong())
                exchange.responseBody.use { it.write(smallPng) }
            }
            srv.start()
        }
        server = httpServer
        val wideUrl = "http://127.0.0.1:${httpServer.address.port}/wide.png"
        val smallUrl = "http://127.0.0.1:${httpServer.address.port}/small.png"

        val artDir = tempFolder.newFolder("cropped-art").toPath()
        val artCache = MediaArtworkCache(artDir)
        val manager = DesktopMediaSessionManager(
            artworkCache = artCache,
            enableOsSession = false
        )

        manager.update(
            MediaSessionMetadata(
                title = "Wide Cover Track",
                subtitle = "Artist",
                album = "Album",
                durationMs = 180_000L,
                positionMs = 0L,
                artworkUrl = wideUrl,
                isPlaying = true,
                trackId = "/Music/wide.mp3"
            )
        )

        repeat(30) {
            if (artCache.getCachedFileUri(wideUrl) != null) return@repeat
            delay(40)
        }
        val cachedUri = artCache.getCachedFileUri(wideUrl)
        assertNotNull(cachedUri)
        assertTrue("Expected cropped JPEG file URI, got $cachedUri", cachedUri!!.endsWith(".jpg"))

        val fileBytes = Files.readAllBytes(Paths.get(URI(cachedUri)))
        val statsBytes = artCache.getOrFetchCroppedJpegBytes(wideUrl)
        assertNotNull(statsBytes)
        assertEquals(fileBytes.toList(), statsBytes!!.toList())
        assertEquals("Should only download artwork once across MediaSession and stats", 1, fetchCount)

        val decoded = ImageIO.read(ByteArrayInputStream(fileBytes))
        assertNotNull(decoded)
        assertEquals(512, decoded.width)
        assertEquals(512, decoded.height)

        // Edges of the 512x512 crop must be green from center 720x720, not red 16:9 side wings
        val edgeColor = Color(decoded.getRGB(4, 256))
        assertTrue("Expected green > red in cropped center art, got $edgeColor", edgeColor.green > edgeColor.red + 50)

        // Smaller source keeps 300x300 crop without upscaling
        val smallUri = artCache.getOrFetchFileUri(smallUrl)
        assertNotNull(smallUri)
        val smallDecoded = ImageIO.read(Files.newInputStream(Paths.get(URI(smallUri!!))))
        assertEquals(300, smallDecoded.width)
        assertEquals(300, smallDecoded.height)

        manager.release()
    }
}

package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AuthRepository
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.core.model.RemotePlaybackCommand
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class StatsSyncManagerAndWsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var httpServer: HttpServer? = null

    @After
    fun tearDown() {
        httpServer?.stop(0)
    }

    @Test
    fun handlesPreUpgrade404GracefullyAndPreservesDirtyRowsThenClearsOnlySafeAckedRowsOn200() = runBlocking {
        val return404 = AtomicInteger(1)
        val syncHits = AtomicInteger(0)
        val artworkHits = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.MUSIC_STATS.SYNC) { exchange ->
                syncHits.incrementAndGet()
                val reqText = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                if (return404.get() == 1) {
                    val body = """{"error":"not found"}""".toByteArray(StandardCharsets.UTF_8)
                    exchange.sendResponseHeaders(404, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                } else {
                    // Simulate client advancing "s-inflight" locally while POST is running ->
                    // even though server acks BOTH s-1 and s-inflight, only s-1 stays dirty=0 if mutated!
                    assertTrue(reqText.contains("s-1"))
                    val body = """
                        {
                          "ackedIds": ["s-1", "s-2"],
                          "missingArtworkSongIds": ["art-song-1"],
                          "serverTimeMs": 1766100000500
                        }
                    """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            }
            srv.createContext(ApiEndpoints.MUSIC_STATS.ARTWORK) { exchange ->
                artworkHits.incrementAndGet()
                val bytes = exchange.requestBody.readBytes()
                assertTrue(bytes.isNotEmpty())
                val resp = """{"ok":true}""".toByteArray(StandardCharsets.UTF_8)
                exchange.sendResponseHeaders(200, resp.size.toLong())
                exchange.responseBody.use { it.write(resp) }
            }
            srv.createContext(ApiEndpoints.PLAYBACK.SYNC) { exchange ->
                if (return404.get() == 1) {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                } else {
                    val body = """{"ackedPaths":["/Movies/One.mkv"],"serverTimeMs":1766100000500}""".toByteArray(StandardCharsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            }
            srv.start()
        }
        httpServer = server

        val dataDir = tempFolder.newFolder("sync-data").toPath()
        val configDir = tempFolder.newFolder("sync-cfg").toPath()
        val prefs = PreferencesStore(configDir)
        val tokenManager = TokenManager(configDir)
        tokenManager.saveSession(
            serverUri = "http://127.0.0.1:${server.address.port}",
            masterToken = "m1",
            accessToken = "a1",
            username = "swap"
        )
        val statsDb = MusicStatsDb(dataDir, todayDateProvider = { "2026-12-19" })
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)

        val key = SongKeyHelper.buildSongKey("Track", "Artist")
        statsDb.recordOrUpdateSession(
            LocalPlaySessionRecord(
                sessionId = "s-1",
                songKey = key,
                trackId = 1L,
                title = "Track",
                artists = listOf("Artist"),
                startedAtMs = 1000L,
                dateLocal = "2026-12-19",
                tzOffsetMin = 0,
                listenedMs = 40_000L,
                durationMs = 180_000L,
                countedPlay = true
            )
        )
        videoDb.saveProgress("/Movies/One.mkv", positionMs = 50_000L, durationMs = 200_000L)

        val syncManager = StatsSyncManager(
            statsDb = statsDb,
            videoDb = videoDb,
            preferencesStore = prefs,
            tokenManager = tokenManager,
            recentPlaybackManager = recent
        )
        syncManager.artworkBytesProvider = { _ -> byteArrayOf(1, 2, 3, 4) }

        // 1. Pre-upgrade server returns 404 -> backs off cleanly & keeps dirty=1 intact!
        assertFalse(syncManager.syncAll())
        assertEquals(ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE, syncManager.status.value.serverSupport)
        assertEquals(1, statsDb.getDirtySessions().size)
        assertEquals(1, videoDb.getDirtyItems().size)

        // Subsequent non-forced call backs off without hitting network
        val hitsBefore = syncHits.get()
        assertFalse(syncManager.syncAll(force = false))
        assertEquals(hitsBefore, syncHits.get())

        // 2. Server upgraded to 200 OK -> forced sync clears dirty=0 and uploads artwork
        return404.set(0)
        assertTrue(syncManager.syncAll(force = true))
        assertEquals(ServerSyncSupport.SUPPORTED, syncManager.status.value.serverSupport)
        assertTrue(statsDb.getDirtySessions().isEmpty())
        assertTrue(videoDb.getDirtyItems().isEmpty())
        assertEquals(1, artworkHits.get())

        // 3. Test in-flight listening guard directly on markSessionsAcked:
        statsDb.recordOrUpdateSession(
            LocalPlaySessionRecord(
                sessionId = "s-inflight",
                songKey = key,
                title = "Track",
                artists = listOf("Artist"),
                startedAtMs = 2000L,
                dateLocal = "2026-12-19",
                tzOffsetMin = 0,
                listenedMs = 45_000L,
                durationMs = 180_000L,
                countedPlay = true
            )
        )
        // Server acks snapshot of 35_000ms while local is already at 45_000ms -> MUST stay dirty!
        statsDb.markSessionsAcked(listOf(com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot("s-inflight", 35_000L, true)))
        assertTrue(statsDb.getSessionById("s-inflight")!!.dirty)

        // Server acks snapshot of 45_000ms -> NOW clears dirty = false
        statsDb.markSessionsAcked(listOf(com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot("s-inflight", 45_000L, true)))
        assertFalse(statsDb.getSessionById("s-inflight")!!.dirty)

        // 4. Logout preserves statsDeviceId and local stats DB by default!
        val deviceIdBeforeLogout = prefs.getOrCreateStatsDeviceId()
        val authRepo = AuthRepository(tokenManager, prefs)
        authRepo.logout()
        assertFalse(tokenManager.isLoggedIn())
        assertEquals(deviceIdBeforeLogout, prefs.getOrCreateStatsDeviceId())
        assertTrue(statsDb.summary.value.totalPlays >= 2L)
    }

    @Test
    fun wsMessageHandlerDispatchesRemoteCommandsAndBuildsValidWsUrls() {
        assertEquals(
            "wss://cdn.example.com/api/v1/music/stats/ws?deviceId=d1&deviceName=my+pc",
            LiveStatsWsClient.buildWsUrl("https://cdn.example.com/", "d1", "my pc")
        )
        assertEquals(
            "ws://192.168.1.5:8080/api/v1/music/stats/ws?deviceId=d1&deviceName=desk",
            LiveStatsWsClient.buildWsUrl("http://192.168.1.5:8080", "d1", "desk")
        )

        val dataDir = tempFolder.newFolder("ws-data").toPath()
        val configDir = tempFolder.newFolder("ws-cfg").toPath()
        val prefs = PreferencesStore(configDir)
        val tokenManager = TokenManager(configDir)
        val statsDb = MusicStatsDb(dataDir)
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)
        val syncMgr = StatsSyncManager(statsDb, videoDb, prefs, tokenManager, recent)
        val wsClient = LiveStatsWsClient(statsDb, videoDb, prefs, tokenManager, syncMgr, recent)

        val commands = mutableListOf<RemotePlaybackCommand>()
        wsClient.onRemoteCommand = { commands.add(it) }

        wsClient.handleIncomingMessage("""{"type":"COMMAND","command":"PlayPause"}""")
        wsClient.handleIncomingMessage("""{"type":"COMMAND","command":"Seek","positionMs":42000}""")
        wsClient.handleIncomingMessage("""{"type":"RESUME_UPDATED","item":{"rawPath":"/Series/Dark.mkv","mediaType":"series","title":"Dark S01E01","positionMs":310000,"durationMs":3000000,"updatedAtMs":9999999999}}""")
        wsClient.handleIncomingMessage("""{"type":"NOW_PLAYING","data":{"deviceId":"phone1","title":"Video Games","playbackStatus":"Playing"}}""")

        assertEquals(listOf(RemotePlaybackCommand.PlayPause, RemotePlaybackCommand.Seek(42000L)), commands)
        assertEquals(310_000L, videoDb.get("/Series/Dark.mkv")?.positionMs)
        assertEquals("Dark S01E01", recent.recentItems.value.firstOrNull { it.rawPath == "/Series/Dark.mkv" }?.title)
        assertEquals("Video Games", wsClient.remoteNowPlaying.value?.title)
    }
}

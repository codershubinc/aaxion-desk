package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AckedSessionSnapshot
import com.codershubinc.aaxion_desk.core.data.AuthRepository
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.core.model.RemotePlaybackCommand
import com.google.gson.JsonParser
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Collections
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

        // 2. Server upgraded to 200 OK -> forced sync clears dirty=0 and uploads artwork once
        return404.set(0)
        assertTrue(syncManager.syncAll(force = true))
        assertEquals(ServerSyncSupport.SUPPORTED, syncManager.status.value.serverSupport)
        assertTrue(statsDb.getDirtySessions().isEmpty())
        assertTrue(videoDb.getDirtyItems().isEmpty())
        assertEquals(1, artworkHits.get())
        assertTrue(statsDb.isArtworkUploaded("art-song-1"))

        // Persisted uploadedArtworkKeys prevents redundant upload across a fresh StatsSyncManager instance!
        val restartedSyncManager = StatsSyncManager(statsDb, videoDb, prefs, tokenManager, recent).apply {
            artworkBytesProvider = { _ -> byteArrayOf(5, 6, 7, 8) }
        }
        restartedSyncManager.uploadArtworkIfNeeded("art-song-1")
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
        statsDb.markSessionsAcked(listOf(AckedSessionSnapshot("s-inflight", 35_000L, true)))
        assertTrue(statsDb.getSessionById("s-inflight")!!.dirty)

        statsDb.markSessionsAcked(listOf(AckedSessionSnapshot("s-inflight", 45_000L, true)))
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
    fun chunks220DirtyMusicSessionsIntoSmallBatchesAndSyncsPrefsOnlyUpdates() = runBlocking {
        val batchSizes = Collections.synchronizedList(mutableListOf<Int>())
        val playbackPayloads = Collections.synchronizedList(mutableListOf<String>())
        val synkerHits = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.MUSIC_STATS.SYNC) { exchange ->
                val raw = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                val obj = JsonParser.parseString(raw).asJsonObject
                val events = obj.getAsJsonArray("events")
                batchSizes.add(events.size())
                val acked = events.map { "\"${it.asJsonObject.get("eventId").asString}\"" }
                val firstWeight = events[0].asJsonObject.get("playCountWeight").asInt
                assertEquals(1, firstWeight)
                val body = """{"ackedIds":[${acked.joinToString(",")}],"serverTimeMs":1766160000120}"""
                    .toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.PLAYBACK.SYNC) { exchange ->
                val raw = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                playbackPayloads.add(raw)
                val body = """{"ackedPaths":[],"serverTimeMs":1766160000200}""".toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.MUSIC_STATS.BACKUP) { exchange ->
                val bytes = byteArrayOf(0x1f.toByte(), 0x8b.toByte(), 0x08, 0x00, 0x01, 0x02)
                exchange.responseHeaders.add("Content-Type", "application/gzip")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            srv.createContext(ApiEndpoints.MUSIC_STATS.IMPORT_SYNKER) { exchange ->
                synkerHits.incrementAndGet()
                val reqBytes = exchange.requestBody.readBytes()
                assertTrue(reqBytes.isNotEmpty())
                val body = """{"format":"synker_klient","dryRun":true,"playsImported":12,"warnings":[]}"""
                    .toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.start()
        }
        httpServer = server

        val dataDir = tempFolder.newFolder("chunk-data").toPath()
        val configDir = tempFolder.newFolder("chunk-cfg").toPath()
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
        val syncManager = StatsSyncManager(statsDb, videoDb, prefs, tokenManager)

        // Seed 220 dirty music sessions -> must chunk as [75, 75, 70]
        val key = SongKeyHelper.buildSongKey("ChunkSong", "Artist")
        for (i in 1..220) {
            statsDb.recordOrUpdateSession(
                LocalPlaySessionRecord(
                    sessionId = "chunk-$i",
                    songKey = key,
                    title = "ChunkSong",
                    artists = listOf("Artist"),
                    startedAtMs = 1_000L + i,
                    dateLocal = "2026-12-19",
                    tzOffsetMin = 330,
                    listenedMs = 40_000L,
                    durationMs = 180_000L,
                    countedPlay = true
                )
            )
        }
        assertTrue(syncManager.syncMusicStats(force = true))
        assertEquals(listOf(75, 75, 70), batchSizes)
        assertTrue(batchSizes.all { it <= 75 })
        assertTrue(statsDb.getDirtySessions().isEmpty())

        // Prefs-only sync (0 dirty videos) MUST send prefs and clear trackPrefsDirty after 200 OK
        assertTrue(videoDb.getDirtyItems().isEmpty())
        prefs.setPreferredAudioTrack("ja", "Japanese")
        assertTrue(prefs.current.trackPrefsDirty)
        assertTrue(syncManager.syncPlaybackProgress(force = true))
        assertEquals(1, playbackPayloads.size)
        assertTrue(playbackPayloads[0].contains("\"preferredAudioLang\":\"ja\""))
        assertFalse(playbackPayloads[0].contains("tkn="))
        assertFalse(prefs.current.trackPrefsDirty)

        // Streaming backup download writes exact bytes straight to disk
        val backupDest = tempFolder.newFolder("bk-out").toPath().resolve("server_backup.json.gz")
        val bkRes = syncManager.exportServerBackupToFile(backupDest)
        assertTrue(bkRes.isSuccess)
        assertEquals(6L, Files.size(backupDest))

        // Streaming multipart Synker import returns ImportReport
        val synkerFile = tempFolder.newFolder("synker-in").toPath().resolve("quazaar_data_backup.json")
        Files.writeString(synkerFile, """{"plays":[]}""")
        val importRes = syncManager.uploadSynkerImportFile(synkerFile, dryRun = true)
        assertTrue(importRes.isSuccess)
        assertEquals("synker_klient", importRes.getOrNull()?.format)
        assertEquals(12, importRes.getOrNull()?.playsImported)
        assertEquals(1, synkerHits.get())
    }

    @Test
    fun wsHelloSnapshotHydratesSummaryWithoutRestCallAndResumeUpdatedSkipsActiveLocalVideo() {
        assertEquals(
            "wss://cdn.example.com/api/v1/music/stats/ws?deviceId=d1&deviceName=my+pc",
            LiveStatsWsClient.buildWsUrl("https://cdn.example.com/", "d1", "my pc")
        )
        assertEquals(
            "ws://192.168.1.5:8080/api/v1/music/stats/ws?deviceId=d1&deviceName=desk",
            LiveStatsWsClient.buildWsUrl("http://192.168.1.5:8080", "d1", "desk")
        )

        val summaryRestCalls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.MUSIC_STATS.SUMMARY) { exchange ->
                summaryRestCalls.incrementAndGet()
                exchange.sendResponseHeaders(200, 2)
                exchange.responseBody.use { it.write("{}".toByteArray()) }
            }
            srv.start()
        }
        httpServer = server

        val dataDir = tempFolder.newFolder("ws-data").toPath()
        val configDir = tempFolder.newFolder("ws-cfg").toPath()
        val prefs = PreferencesStore(configDir)
        val tokenManager = TokenManager(configDir)
        tokenManager.saveSession(
            serverUri = "http://127.0.0.1:${server.address.port}",
            masterToken = "m1",
            accessToken = "a1",
            username = "swap"
        )
        val statsDb = MusicStatsDb(dataDir)
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)
        val syncMgr = StatsSyncManager(statsDb, videoDb, prefs, tokenManager, recent)
        val wsClient = LiveStatsWsClient(statsDb, videoDb, prefs, tokenManager, syncMgr, recent)

        // Seed an actively playing local video
        videoDb.saveProgress("/Movies/ActiveLocal.mkv", positionMs = 120_000L, durationMs = 600_000L, title = "Active Local")
        wsClient.isLocalPathPlayingProvider = { path -> path == "/Movies/ActiveLocal.mkv" }

        val commands = mutableListOf<RemotePlaybackCommand>()
        wsClient.onRemoteCommand = { commands.add(it) }

        wsClient.handleIncomingMessage(
            """
            {
              "type": "HELLO_SNAPSHOT",
              "serverTimeMs": 1766160000000,
              "summary": {
                "totalPlayCount": 88,
                "totalListenMs": 999000,
                "today": { "dateLocal": "2026-12-19", "playCount": 4, "totalListenMs": 55000 }
              },
              "activeNowPlaying": { "deviceId": "phone1", "title": "Blue Jeans", "playbackStatus": "Playing" }
            }
            """.trimIndent()
        )
        assertNotNull(syncMgr.serverSummary.value)
        assertEquals(88L, syncMgr.serverSummary.value?.totalPlayCount)
        assertEquals(4L, syncMgr.todaySummary.value?.playCount)
        assertEquals("Blue Jeans", wsClient.activeNowPlaying.value?.title)
        assertEquals("HELLO_SNAPSHOT must not fire a redundant GET /summary", 0, summaryRestCalls.get())

        wsClient.handleIncomingMessage("""{"type":"COMMAND","command":"PlayPause"}""")
        wsClient.handleIncomingMessage("""{"type":"COMMAND","command":"Seek","positionMs":42000}""")
        // Remote update for actively playing local file MUST be ignored
        wsClient.handleIncomingMessage("""{"type":"RESUME_UPDATED","item":{"rawPath":"/Movies/ActiveLocal.mkv","positionMs":500000,"durationMs":600000,"updatedAtMs":9999999999999}}""")
        // Remote update for non-playing series file merges cleanly
        wsClient.handleIncomingMessage("""{"type":"RESUME_UPDATED","item":{"rawPath":"/Series/Dark.mkv","mediaType":"series","title":"Dark S01E01","positionMs":310000,"durationMs":3000000,"artworkHint":"http://host/api/v1/images/view?tkn=secret","updatedAtMs":9999999999}}""")
        wsClient.handleIncomingMessage("""{"type":"ERROR","code":"forbidden_read_only","message":"Read-only token"}""")

        assertEquals(listOf(RemotePlaybackCommand.PlayPause, RemotePlaybackCommand.Seek(42000L)), commands)
        assertEquals(120_000L, videoDb.get("/Movies/ActiveLocal.mkv")?.positionMs)
        assertEquals(310_000L, videoDb.get("/Series/Dark.mkv")?.positionMs)
        assertEquals("", videoDb.get("/Series/Dark.mkv")?.artworkHint)
        assertEquals("Dark S01E01", recent.recentItems.value.firstOrNull { it.rawPath == "/Series/Dark.mkv" }?.title)
        assertEquals("forbidden_read_only: Read-only token", wsClient.lastWsError.value)

        // Volume Sync, Queue Cursor, Queue Action & self-sender filtering
        val volSyncs = mutableListOf<com.codershubinc.aaxion_desk.core.model.RemoteVolumeSync>()
        val queueActions = mutableListOf<com.codershubinc.aaxion_desk.core.model.RemoteQueueAction>()
        val queueCursors = mutableListOf<com.codershubinc.aaxion_desk.core.model.RemoteQueueCursor>()
        wsClient.onVolumeSync = { volSyncs.add(it) }
        wsClient.onQueueAction = { queueActions.add(it) }
        wsClient.onQueueCursor = { queueCursors.add(it) }

        val localId = prefs.getOrCreateStatsDeviceId()
        wsClient.handleIncomingMessage("""{"type":"VOLUME_SYNC","senderId":"$localId","action":"vol_set","volume":0.5}""")
        wsClient.handleIncomingMessage("""{"type":"VOLUME_SYNC","senderId":"other-device","action":"vol_set","volume":0.75}""")
        wsClient.handleIncomingMessage("""{"type":"QUEUE_CURSOR","senderId":"other-device","revision":3,"currentIndex":2,"positionMs":15000}""")
        wsClient.handleIncomingMessage("""{"type":"COMMAND","senderId":"other-device","action":"queue_move","payload":{"fromIndex":1,"toIndex":0}}""")

        assertEquals(1, volSyncs.size)
        assertEquals("vol_set", volSyncs[0].action)
        assertEquals(0.75f, volSyncs[0].volume)
        assertEquals(1, queueCursors.size)
        assertEquals(2, queueCursors[0].currentIndex)
        assertEquals(1, queueActions.size)
        assertEquals("queue_move", queueActions[0].action)
    }

    @Test
    fun selectiveHttpLoggingInterceptorSkipsBinaryAndLargeStatsBodies() {
        val loggedLines = Collections.synchronizedList(mutableListOf<String>())
        val interceptor = SelectiveHttpLoggingInterceptor(
            logger = HttpLoggingInterceptor.Logger { message -> loggedLines.add(message) }
        )
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext("/") { exchange ->
                exchange.requestBody.readBytes()
                val resp = "RESPONSE_SECRET_BODY".toByteArray(StandardCharsets.UTF_8)
                exchange.sendResponseHeaders(200, resp.size.toLong())
                exchange.responseBody.use { it.write(resp) }
            }
            srv.start()
        }
        httpServer = server

        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val base = "http://127.0.0.1:${server.address.port}"
        val excludedPaths = listOf(
            "/api/v1/music/stats/import/synker",
            "/api/v1/music/stats/backup",
            "/api/v1/music/stats/restore",
            "/api/v1/music/stats/artwork/abc123"
        )
        excludedPaths.forEach { path ->
            loggedLines.clear()
            val req = Request.Builder()
                .url("$base$path")
                .post("REQUEST_SECRET_BODY".toRequestBody("application/octet-stream".toMediaType()))
                .build()
            client.newCall(req).execute().use { it.body?.string() }
            assertFalse("Request body leaked in logs for $path", loggedLines.any { it.contains("REQUEST_SECRET_BODY") })
            assertFalse("Response body leaked in logs for $path", loggedLines.any { it.contains("RESPONSE_SECRET_BODY") })
        }

        // Normal JSON endpoint logs concise method/status summary without leaking request or response bodies
        loggedLines.clear()
        val normalReq = Request.Builder()
            .url("$base/api/v1/music/stats/sync")
            .post("""{"ok":true}""".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(normalReq).execute().use { it.body?.string() }
        assertTrue(loggedLines.any { it.contains("--> POST") && it.contains("/api/v1/music/stats/sync") })
        assertTrue(loggedLines.any { it.contains("<-- 200") })
        assertFalse("Request body leaked in logs for JSON endpoint", loggedLines.any { it.contains("ok") && it.contains("{") })
        assertFalse("Response body leaked in logs for JSON endpoint", loggedLines.any { it.contains("RESPONSE_SECRET_BODY") })
    }

    @Test
    fun audioQueueSyncStripsTokensHonorsUnchangedAndDefersToActiveLocalMusic() = runBlocking {
        val postedPayloads = Collections.synchronizedList(mutableListOf<String>())
        val getHits = AtomicInteger(0)
        val returnUnchanged = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.PLAYBACK.QUEUE) { exchange ->
                when (exchange.requestMethod) {
                    "POST" -> {
                        val body = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                        postedPayloads.add(body)
                        val resp = """{"saved":true,"revision":5,"updatedAtMs":1766160005000}""".toByteArray()
                        exchange.sendResponseHeaders(200, resp.size.toLong())
                        exchange.responseBody.use { it.write(resp) }
                    }
                    "GET" -> {
                        getHits.incrementAndGet()
                        val resp = if (returnUnchanged.get() == 1) {
                            """{"unchanged":true,"revision":5}"""
                        } else {
                            """
                            {
                              "unchanged": false,
                              "revision": 7,
                              "queue": {
                                "revision": 7,
                                "queueLabel": "Phone Queue",
                                "currentIndex": 1,
                                "positionMs": 45000,
                                "durationMs": 210000,
                                "isShuffled": true,
                                "updatedAtMs": 1766160007000,
                                "lastDeviceId": "phone-1",
                                "lastDeviceName": "Pixel 8",
                                "items": [
                                  {"id": 10, "title": "Song A", "artist": "Artist A", "rawPath": "/Music/A.mp3", "durationMs": 180000},
                                  {"id": 11, "title": "Song B", "artist": "Artist B", "rawPath": "/Music/B.mp3", "durationMs": 210000}
                                ]
                              }
                            }
                            """.trimIndent()
                        }.toByteArray(StandardCharsets.UTF_8)
                        exchange.sendResponseHeaders(200, resp.size.toLong())
                        exchange.responseBody.use { it.write(resp) }
                    }
                    else -> exchange.sendResponseHeaders(405, -1)
                }
            }
            srv.start()
        }
        httpServer = server

        val dataDir = tempFolder.newFolder("q-data").toPath()
        val configDir = tempFolder.newFolder("q-cfg").toPath()
        val prefs = PreferencesStore(configDir)
        val tokenManager = TokenManager(configDir)
        tokenManager.saveSession(
            serverUri = "http://127.0.0.1:${server.address.port}",
            masterToken = "m1",
            accessToken = "a1",
            username = "swap"
        )
        val statsDb = MusicStatsDb(dataDir)
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)
        val syncMgr = StatsSyncManager(statsDb, videoDb, prefs, tokenManager, recent)
        val wsClient = LiveStatsWsClient(statsDb, videoDb, prefs, tokenManager, syncMgr, recent)

        val localSession = SavedAudioQueueSession(
            queueLabel = "Desk Queue",
            currentIndex = 0,
            positionMs = 12_000L,
            durationMs = 180_000L,
            isShuffled = false,
            updatedAtTs = 1766160001000L,
            items = listOf(
                SavedAudioQueueTrack(
                    id = 10L,
                    title = "Song A",
                    artist = "Artist A",
                    rawPath = "/Music/A.mp3",
                    artworkUrl = "http://host/api/v1/music/artwork?id=10&tkn=leaked",
                    durationMs = 180_000L
                )
            )
        )
        assertTrue(syncMgr.syncQueueStructure(localSession))
        assertEquals(1, postedPayloads.size)
        assertFalse("tkn= must be stripped before POST /playback/queue", postedPayloads[0].contains("tkn="))
        assertEquals(5L, syncMgr.getLocalQueueRevision())

        // unchanged: true must return null and skip overwriting local savedAudioQueue
        recent.saveAudioQueueSession(localSession)
        returnUnchanged.set(1)
        assertNull(syncMgr.pullSyncedQueueIfNeeded())
        assertEquals("Desk Queue", recent.savedAudioQueue.value?.queueLabel)

        // When local music is actively playing, QUEUE_UPDATED from another device must surface prompt instead of hijacking
        var localPlaying = true
        syncMgr.isLocalMusicPlayingProvider = { localPlaying }
        returnUnchanged.set(0)
        wsClient.handleIncomingMessage(
            """
            {
              "type": "QUEUE_UPDATED",
              "queueMeta": {
                "revision": 7,
                "currentIndex": 1,
                "positionMs": 45000,
                "durationMs": 210000,
                "isShuffled": true,
                "updatedAtMs": 1766160007000,
                "lastDeviceId": "phone-1",
                "lastDeviceName": "Pixel 8",
                "trackCount": 2
              }
            }
            """.trimIndent()
        )
        assertEquals("Pixel 8", syncMgr.remoteQueuePrompt.value?.lastDeviceName)
        assertEquals("Desk Queue", recent.savedAudioQueue.value?.queueLabel)

        // QUEUE_ACK updates local revision
        wsClient.handleIncomingMessage("""{"type":"QUEUE_ACK","revision":6,"updatedAtMs":1766160006000}""")
        assertEquals(6L, syncMgr.getLocalQueueRevision())

        // When idle, pullSyncedQueueIfNeeded pulls revision 7, strips ?tkn=, and updates savedAudioQueue
        localPlaying = false
        syncMgr.dismissRemoteQueuePrompt()
        val pulled = syncMgr.pullSyncedQueueIfNeeded()
        assertNotNull(pulled)
        assertEquals("Phone Queue", pulled?.queueLabel)
        assertEquals(7L, syncMgr.getLocalQueueRevision())
        assertFalse(pulled?.items?.any { it.artworkUrl?.contains("tkn=") == true } == true)
        assertEquals("Phone Queue", recent.savedAudioQueue.value?.queueLabel)
        assertNull(syncMgr.remoteQueuePrompt.value)
    }
}

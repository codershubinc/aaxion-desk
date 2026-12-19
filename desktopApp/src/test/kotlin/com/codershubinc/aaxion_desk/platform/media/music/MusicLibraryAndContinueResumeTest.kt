package com.codershubinc.aaxion_desk.platform.media.music

import com.codershubinc.aaxion_desk.core.media.music.*
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.ApiService
import com.codershubinc.aaxion_desk.feature.music.buildContinueMusicStats
import com.codershubinc.aaxion_desk.feature.music.cleanMusicTitle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class MusicLibraryAndContinueResumeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var httpServer: HttpServer? = null

    @After
    fun tearDown() {
        httpServer?.stop(0)
    }

    @Test
    fun musicLibraryRepositoryRespectsTtlCacheServerSwitchAndSubsPathUpdates() = runBlocking {
        val hitCounter = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.MUSIC.LIST) { exchange ->
                hitCounter.incrementAndGet()
                val json = """
                    [
                      {
                        "id": 1,
                        "title": "Blue Jeans",
                        "artist": "Lana Del Rey",
                        "album": "Born To Die",
                        "duration": 217.0,
                        "releaseYear": 2012,
                        "filePath": "/music/blue.flac",
                        "ytUri": "https://youtu.be/JRWox-i6aAk",
                        "imagePath": "/art/1.jpg",
                        "subsPath": "",
                        "size": 1024,
                        "createdAt": ""
                      }
                    ]
                """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            srv.start()
        }
        httpServer = server

        val uriA = "http://127.0.0.1:${server.address.port}"
        val uriB = "http://localhost:${server.address.port}"
        val fakeClock = AtomicLong(10_000L)

        val repo = MusicLibraryRepository(
            staleTtlMs = 120_000L,
            clockMs = { fakeClock.get() },
            serviceProvider = { baseUrl ->
                Retrofit.Builder()
                    .baseUrl("$baseUrl/")
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(ApiService::class.java)
            }
        )

        assertFalse(repo.isCacheFreshFor(uriA))
        repo.ensureTracksLoaded(uriA, token = "tok")
        assertEquals(1, hitCounter.get())
        assertTrue(repo.isCacheFreshFor(uriA))
        assertFalse(repo.isCacheFreshFor(uriB))

        // Within TTL, ensureTracksLoaded reuses cache without hitting network
        fakeClock.set(70_000L)
        repo.ensureTracksLoaded(uriA, token = "tok")
        assertEquals(1, hitCounter.get())

        // Beyond TTL -> cache invalidates and reloads
        fakeClock.set(135_000L)
        assertFalse(repo.isCacheFreshFor(uriA))
        repo.ensureTracksLoaded(uriA, token = "tok")
        assertEquals(2, hitCounter.get())

        // Different server URI invalidates cache immediately
        repo.ensureTracksLoaded(uriB, token = "tok")
        assertEquals(3, hitCounter.get())

        // In-place subsPath update reflects immediately in snapshot & findTrackById
        repo.updateTrackSubsPath(1L, "/subs/1.vtt")
        assertEquals("/subs/1.vtt", repo.findTrackById(1L)?.subsPath)
        assertEquals("/subs/1.vtt", repo.snapshot.value.tracks.first().subsPath)
    }

    @Test
    fun buildContinueMusicStatsComputesPercentagesQueueMinutesBadgesAndFallbacks() {
        val emptyStats = buildContinueMusicStats(session = null)
        assertEquals("Ready to resume", emptyStats.songTitle)
        assertEquals("IDLE", emptyStats.queueBadgeText)
        assertEquals(0f, emptyStats.progressFraction)

        assertEquals("Pyaar Tune Kya Kiya", cleanMusicTitle("Pyaar Tune Kya Kiya | Official Theme Song | Zee Music"))
        assertEquals("Blue Jeans", cleanMusicTitle("Lana Del Rey - Blue Jeans (Official Video).flac"))

        val session = SavedAudioQueueSession(
            queueLabel = "Music Library",
            currentIndex = 1,
            positionMs = 102_000L, // 1:42
            durationMs = 234_000L, // 3:54
            isShuffled = true,
            items = listOf(
                SavedAudioQueueTrack(id = 1L, title = "Intro", artist = "A", album = "LP", durationMs = 180_000L, rawPath = "/1.flac"),
                SavedAudioQueueTrack(id = 2L, title = "Lana Del Rey - Video Games (Remastered)", artist = "Lana Del Rey", album = "Born To Die", durationMs = 234_000L, rawPath = "/2.flac"),
                SavedAudioQueueTrack(id = 3L, title = "Outro", artist = "A", album = "LP", durationMs = 306_000L, rawPath = "/3.flac")
            )
        )

        val pausedShuffled = buildContinueMusicStats(session)
        assertEquals("Video Games", pausedShuffled.songTitle)
        assertEquals("Lana Del Rey • Born To Die", pausedShuffled.subtitleLine)
        assertEquals("SHUFFLE • 2/3", pausedShuffled.queueBadgeText)
        // Total queue duration = (180 + 234 + 306)s = 720s = 12 min; 102/234 = 44%
        assertEquals("1:42 / 3:54 • 44% • 12m queue", pausedShuffled.statsLine)
        assertEquals(102_000f / 234_000f, pausedShuffled.progressFraction, 0.001f)

        val livePlaying = buildContinueMusicStats(
            session = session,
            activeMusicState = MusicPlayerState(
                isActive = true,
                isPlaying = true,
                isShuffle = false,
                title = "Blue Jeans.flac",
                artist = "Lana Del Rey",
                album = "Single",
                currentPositionMs = 108_500L,
                durationMs = 217_000L,
                queue = listOf(
                    AudioQueueItem(id = 10L, title = "Blue Jeans", streamUrl = "u", rawPath = "/b.flac", durationMs = 217_000L),
                    AudioQueueItem(id = 11L, title = "Next", streamUrl = "u2", rawPath = "/n.flac", durationMs = 203_000L)
                ),
                queueIndex = 0
            )
        )
        assertEquals("PLAYING • 1/2", livePlaying.queueBadgeText)
        assertEquals("Blue Jeans", livePlaying.songTitle)
        assertEquals("Lana Del Rey", livePlaying.subtitleLine) // Single omitted cleanly
        assertTrue(livePlaying.statsLine.contains("50%"))
        assertTrue(livePlaying.statsLine.contains("7m queue"))
    }

    @Test
    fun musicControllerPersistsQueueWithoutPollutingVideoHistorySupportsSeekGuardAndResume() {
        val dir = tempFolder.newFolder("ctrl-queue-test").toPath()
        val recentManager = RecentPlaybackManager(dataDir = dir)
        val engine = AaxionMediaEngine()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val clock = AtomicLong(50_000L)
        val controller = MusicPlayerController(
            mediaEngine = engine,
            recentPlaybackManager = recentManager,
            scope = scope,
            nowMsProvider = { clock.get() }
        )

        try {
            val queue = listOf(
                AudioQueueItem(
                    id = 1L,
                    title = "Blue Jeans",
                    artist = "Lana Del Rey",
                    album = "Born To Die",
                    streamUrl = "http://192.168.1.10:8080/api/v1/music/stream?id=1&tkn=old",
                    rawPath = "/music/blue.flac",
                    imagePath = "/art/blue.jpg",
                    artworkUrl = "http://192.168.1.10:8080/api/v1/images/view?path=/art/blue.jpg&tkn=old",
                    durationMs = 217_000L,
                    subsPath = "/subs/1.vtt",
                    ytUri = "https://youtu.be/JRWox-i6aAk",
                    isLibraryTrack = true
                ),
                AudioQueueItem(
                    id = 2L,
                    title = "Video Games",
                    artist = "Lana Del Rey",
                    album = "Born To Die",
                    streamUrl = "http://192.168.1.10:8080/api/v1/music/stream?id=2&tkn=old",
                    rawPath = "/music/vg.flac",
                    imagePath = "/art/vg.jpg",
                    artworkUrl = "http://192.168.1.10:8080/api/v1/images/view?path=/art/vg.jpg&tkn=old",
                    durationMs = 282_000L,
                    isLibraryTrack = true
                )
            )

            controller.playQueue(queue, startIndex = 0, shuffle = false, queueLabel = "Music Library")
            // Recent video history MUST stay completely empty when playing music!
            assertTrue(recentManager.recentItems.value.isEmpty())

            // Saved audio queue session is populated immediately
            val savedInitial = recentManager.savedAudioQueue.value
            assertNotNull(savedInitial)
            assertEquals(2, savedInitial!!.items.size)
            assertEquals("Blue Jeans", savedInitial.activeTrack?.title)

            // Seek to 90s -> seek guard protects position from stale pre-seek frames during 800ms window
            controller.seekTo(90_000L)
            assertEquals(90_000L, controller.resolvePolledPositionMs(nativePosMs = 5_000L, nowMs = 50_300L))
            // Once native position catches up near target, return native position directly
            assertEquals(90_400L, controller.resolvePolledPositionMs(nativePosMs = 90_400L, nowMs = 50_400L))

            // Stopping playback preserves SavedAudioQueueSession with final position!
            controller.stop()
            assertFalse(controller.uiState.value.isActive)
            val persistedAfterStop = recentManager.savedAudioQueue.value
            assertNotNull(persistedAfterStop)
            assertEquals(90_000L, persistedAfterStop!!.positionMs)
            assertEquals(0, persistedAfterStop.currentIndex)

            // Resume queue after switching LAN IP / token rebuilds URLs cleanly and seeks to saved position
            controller.resumeSavedQueue(
                session = persistedAfterStop,
                serverUri = "http://192.168.1.25:8080",
                token = "freshTok"
            )
            val resumedState = controller.uiState.value
            assertTrue(resumedState.isActive)
            assertEquals(90_000L, resumedState.currentPositionMs)
            assertEquals(0, resumedState.queueIndex)
            assertEquals("http://192.168.1.25:8080/api/v1/music/stream?id=1&tkn=freshTok", resumedState.streamUrl)
            assertTrue(resumedState.artworkUrl!!.startsWith("http://192.168.1.25:8080/api/v1/images/view"))
            assertTrue(resumedState.artworkUrl!!.endsWith("tkn=freshTok"))
        } finally {
            scope.cancel()
        }
    }
}

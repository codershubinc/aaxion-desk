package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.ApiService
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response

class MusicCachingAndPlaylistTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testTrack(
        id: Long,
        title: String,
        artist: String = "Artist",
        duration: Double = 200.0,
        filePath: String,
        createdAt: String = "2026-01-01",
        size: Long = 1024L
    ) = MusicTrack(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        duration = duration,
        releaseYear = 2024,
        filePath = filePath,
        ytUri = "",
        imagePath = "",
        subsPath = "",
        size = size,
        createdAt = createdAt
    )

    @Test
    fun canonicalImageCacheKeySurvivesTokenAndRouteChanges() {
        val lanArt = "http://192.168.1.150:8080/api/v1/images/view?path=%2FMusic%2Fart.jpg&tkn=old_secret"
        val tunnelArt = "https://aaxioncdn.example.com/api/v1/images/view?tkn=new_secret&path=%2FMusic%2Fart.jpg"
        val otherArt = "http://192.168.1.150:8080/api/v1/images/view?path=%2FMusic%2Fother.jpg&tkn=new_secret"

        assertEquals(
            AaxionUrlBuilder.canonicalImageCacheKey(lanArt),
            AaxionUrlBuilder.canonicalImageCacheKey(tunnelArt)
        )
        assertNotEquals(
            AaxionUrlBuilder.canonicalImageCacheKey(lanArt),
            AaxionUrlBuilder.canonicalImageCacheKey(otherArt)
        )
    }

    @Test
    fun posterCacheDeduplicatesConcurrentFetchesAndPersistsAcrossTokens() = runBlocking {
        val imageBytes = ByteArray(128) { idx -> (idx + 7).toByte() }
        val hits = AtomicInteger(0)

        withFakeFileServer(imageBytes, hits) { baseUrl ->
            runBlocking {
                val cacheDir = tempFolder.newFolder("posters-cache").toPath()
                val cache = PosterCacheManager(cacheDir)

                val urlOld = "$baseUrl/api/v1/images/view?path=%2Fcover.jpg&tkn=tok1"
                val results = (1..4).map {
                    async { cache.fetchOrGetPosterBytes(urlOld) }
                }.awaitAll()

                results.forEach { res ->
                    assertNotNull(res)
                    assertArrayEquals(imageBytes, res)
                }
                assertEquals("Concurrent requests for same canonical URL should deduplicate to 1 network fetch", 1, hits.get())

                val urlRotated = "https://tunnel.example.com/api/v1/images/view?path=%2Fcover.jpg&tkn=tok2"
                val cachedFile = cache.getCachedFile(urlRotated)
                assertNotNull("Token-rotated URL should hit disk cache", cachedFile)
                assertTrue(cache.getCacheSizeBytes() >= imageBytes.size.toLong())
                assertTrue(cache.clearCache())
                assertEquals(0L, cache.getCacheSizeBytes())
            }
        }
    }

    @Test
    fun offlineCacheManagerDownloadsResolvesLocalPathAndFallsBack() = runBlocking {
        val audioBytes = ByteArray(2048) { idx -> (idx % 199).toByte() }
        withFakeFileServer(audioBytes, AtomicInteger(0)) { baseUrl ->
            runBlocking {
                val configDir = tempFolder.newFolder("offline-config").toPath()
                val cacheDir = tempFolder.newFolder("offline-cache").toPath()
                val mgr = MusicOfflineCacheManager(
                    configRoot = configDir,
                    cacheRoot = cacheDir,
                    client = OkHttpClient()
                )
                val track = testTrack(
                    id = 42L,
                    title = "Time",
                    artist = "Hans Zimmer",
                    duration = 275.0,
                    filePath = "/Music/Time.flac",
                    size = audioBytes.size.toLong()
                )

                assertFalse(mgr.isDownloaded(track.filePath))
                assertTrue(mgr.downloadTrackOffline(track, baseUrl, "tok"))
                assertTrue(mgr.isDownloaded(track.filePath))
                val localPath = mgr.resolvePlayablePath(track.filePath)
                assertNotNull(localPath)

                // Re-hydrate from persisted index
                val reloaded = MusicOfflineCacheManager(
                    configRoot = configDir,
                    cacheRoot = cacheDir,
                    client = OkHttpClient()
                )
                assertTrue(reloaded.isDownloaded(track.filePath))
                assertEquals(1, reloaded.getOfflineMusicTracks().size)
                assertTrue(reloaded.getCacheSizeBytes() >= audioBytes.size.toLong())

                reloaded.removeTrackOffline(track.filePath)
                assertNull(reloaded.resolvePlayablePath(track.filePath))
            }
        }
    }

    @Test
    fun favoritesAndPlaylistsPersistAndFilterAccurately() {
        val dir = tempFolder.newFolder("music-prefs").toPath()
        val favs = MusicFavoritesStore(dir)
        assertTrue(favs.toggleFavorite(10L))
        assertTrue(MusicFavoritesStore(dir).isFavorite(10L))
        assertFalse(favs.toggleFavorite(10L))
        assertFalse(MusicFavoritesStore(dir).isFavorite(10L))

        val repo = MusicPlaylistRepository(dir)
        val created = repo.createPlaylist(
            name = "Late Drive",
            initialItems = listOf(SavedAudioQueueTrack(id = 1L, title = "Nightcall", artist = "Kavinsky", rawPath = "/m/night.flac"))
        )
        assertNotNull(created)
        repo.renamePlaylist(created!!.id, "Night Drive")
        val reloaded = MusicPlaylistRepository(dir)
        assertEquals("Night Drive", reloaded.playlists.value.first().name)
        assertEquals(1, reloaded.playlists.value.first().items.size)

        val tracks = listOf(
            testTrack(id = 1L, title = "Nightcall", artist = "Kavinsky", duration = 258.0, filePath = "/m/night.flac", createdAt = "2026-01-01"),
            testTrack(id = 2L, title = "Instant Crush", artist = "Daft Punk", duration = 337.0, filePath = "/m/crush.mp3", createdAt = "2026-02-01")
        )
        assertEquals(1, filterMusicTracks(tracks, "", MusicFilterTab.LOSSLESS, emptySet()).size)
        assertEquals(1, filterMusicTracks(tracks, "", MusicFilterTab.MP3, emptySet()).size)
        assertEquals(1, filterMusicTracks(tracks, "", MusicFilterTab.FAVORITES, setOf(1L)).size)
        assertEquals(1, filterMusicTracks(tracks, "", MusicFilterTab.OFFLINE, emptySet(), setOf("/m/crush.mp3")).size)
        assertEquals("https://music.youtube.com/watch?v=abc", extractSharedMusicUrl("Listen now: https://music.youtube.com/watch?v=abc."))
    }

    @Test
    fun musicLibraryRepositoryHydratesDiskCacheOnColdStart() = runBlocking {
        val dir = tempFolder.newFolder("lib-cache").toPath()
        val sample = listOf(
            testTrack(id = 99L, title = "Nuvole Bianche", artist = "Einaudi", duration = 357.0, filePath = "/m/nuvole.flac")
        )
        val fakeApi = java.lang.reflect.Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, _ ->
            if (method.name == "getMusicTracks") Response.success(sample) else error("Unexpected $method")
        } as ApiService

        val repo1 = MusicLibraryRepository(
            staleTtlMs = 60_000L,
            serviceProvider = { fakeApi },
            cacheDir = dir
        )
        repo1.ensureTracksLoaded("http://192.168.1.150:8080", "tok", forceRefresh = true)
        assertEquals(1, repo1.snapshot.value.tracks.size)

        val repo2 = MusicLibraryRepository(
            staleTtlMs = 60_000L,
            serviceProvider = { fakeApi },
            cacheDir = dir
        )
        assertEquals(1, repo2.snapshot.value.tracks.size)
        assertEquals("Nuvole Bianche", repo2.snapshot.value.tracks.first().title)
    }

    private fun withFakeFileServer(
        payload: ByteArray,
        hitCounter: AtomicInteger,
        block: (String) -> Unit
    ) {
        ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).use { server ->
            val thread = Thread {
                while (!server.isClosed) {
                    val sock = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    Thread {
                        sock.use { client ->
                            val input = BufferedInputStream(client.getInputStream())
                            while (true) {
                                val sb = StringBuilder()
                                while (true) {
                                    val b = input.read()
                                    if (b == -1 || b == '\n'.code) break
                                    if (b != '\r'.code) sb.append(b.toChar())
                                }
                                if (sb.isEmpty()) break
                            }
                            hitCounter.incrementAndGet()
                            val headers = buildString {
                                append("HTTP/1.1 200 OK\r\n")
                                append("Content-Type: application/octet-stream\r\n")
                                append("Content-Length: ${payload.size}\r\n")
                                append("Connection: close\r\n\r\n")
                            }
                            val out = client.getOutputStream()
                            out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                            out.write(payload)
                            out.flush()
                        }
                    }.start()
                }
            }.apply { isDaemon = true; start() }
            try {
                block("http://127.0.0.1:${server.localPort}")
            } finally {
                server.close()
                thread.join(300L)
            }
        }
    }
}

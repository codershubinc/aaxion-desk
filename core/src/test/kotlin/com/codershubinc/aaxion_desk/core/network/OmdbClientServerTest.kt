package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.model.IMDbCacheEntryDto
import com.codershubinc.aaxion_desk.core.model.IMDbCacheResponseDto
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference

class OmdbClientServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
    }

    @Test
    fun extractsImdbIdsAndNormalizesTypes() {
        assertEquals("tt1877830", OmdbClient.extractImdbId("tt1877830"))
        assertEquals("tt0372784", OmdbClient.extractImdbId("https://www.imdb.com/title/tt0372784/"))
        assertEquals("tt123456789012", OmdbClient.extractImdbId("tt123456789012"))
        assertEquals("tt1877830", OmdbClient.extractImdbId("1877830"))
        assertNull(OmdbClient.extractImdbId("Inception"))
        assertEquals("movie", OmdbClient.normalizeServerType("Movie"))
        assertEquals("series", OmdbClient.normalizeServerType("SERIES"))
        assertEquals("episode", OmdbClient.normalizeServerType("Episode"))
        assertNull(OmdbClient.normalizeServerType("all"))
    }

    @Test
    fun fetchesAndSavesCustomOverrideViaServerEndpoints() = runBlocking {
        val lastQuery = AtomicReference("")
        val lastAuth = AtomicReference("")
        val lastCustomBody = AtomicReference("")

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/v1/imdb/cache") { exchange ->
                lastAuth.set(exchange.requestHeaders.getFirst("Authorization").orEmpty())
                val path = exchange.requestURI.rawPath
                if (path == "/api/v1/imdb/cache/custom") {
                    lastCustomBody.set(exchange.requestBody.bufferedReader().readText())
                    val json = """
                        {
                          "cached": false,
                          "data": {
                            "id": 2,
                            "filename": "Custom.Rip.mkv",
                            "searchTitle": "Custom Rip",
                            "title": "Inception",
                            "imdbId": "tt1375666",
                            "year": "2010",
                            "type": "movie",
                            "rated": "PG-13",
                            "runtime": "148 min",
                            "director": "Christopher Nolan",
                            "poster": "https://example.com/inception.jpg",
                            "imdbRating": "8.8",
                            "isCustom": true
                          }
                        }
                    """.trimIndent().toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, json.size.toLong())
                    exchange.responseBody.use { it.write(json) }
                } else {
                    lastQuery.set(exchange.requestURI.rawQuery.orEmpty())
                    val json = """
                        {
                          "cached": true,
                          "data": {
                            "id": 1,
                            "filename": "Interstellar.2014.1080p.mkv",
                            "searchTitle": "Interstellar",
                            "title": "Interstellar",
                            "imdbId": "tt0816692",
                            "year": "2014",
                            "type": "movie",
                            "rated": "PG-13",
                            "runtime": "169 min",
                            "director": "Christopher Nolan",
                            "poster": "https://example.com/interstellar.jpg",
                            "imdbRating": "8.7",
                            "isCustom": false
                          }
                        }
                    """.trimIndent().toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, json.size.toLong())
                    exchange.responseBody.use { it.write(json) }
                }
            }
            start()
        }
        server = httpServer
        val serverUri = "http://127.0.0.1:${httpServer.address.port}"

        val dir = tempFolder.newFolder("imdb-client").toPath()
        val prefs = PreferencesStore(dir)
        val tokenManager = TokenManager(dir).apply {
            saveSession(serverUri, "master-123", "access-xyz")
        }
        val db = OmdbMetadataCacheDb(dir)
        val client = OmdbClient(prefs, db, tokenManager)

        val autoResult = client.fetchMovieMetadataResult(
            fileName = "Interstellar.2014.1080p.mkv",
            rawPath = "/Movies/Interstellar.2014.1080p.mkv"
        )
        assertTrue(autoResult is ServerImdbResult.Success)
        val autoSuccess = autoResult as ServerImdbResult.Success
        assertTrue(autoSuccess.cachedOnServer)
        assertEquals("tt0816692", autoSuccess.item.imdbId)
        assertEquals("Bearer access-xyz", lastAuth.get())
        assertTrue(lastQuery.get().contains("filename=Interstellar.2014.1080p.mkv"))
        assertTrue(lastQuery.get().contains("title=Interstellar"))

        val customRes = client.lookupByImdbIdResult(
            imdbId = "TT1375666",
            rawPath = "/Movies/Custom.Rip.mkv",
            fileName = "Custom.Rip.mkv",
            titleHint = "Custom Rip"
        )
        assertTrue(customRes is ServerImdbResult.Success)
        val customItem = (customRes as ServerImdbResult.Success).item
        assertTrue(customItem.isCustom)
        assertEquals("tt1375666", customItem.imdbId)
        assertTrue(lastCustomBody.get().contains("\"filename\":\"Custom.Rip.mkv\""))
        assertTrue(lastCustomBody.get().contains("\"imdbId\":\"tt1375666\""))

        // Reload SQLite from disk and confirm custom entry survives and does not leak by title
        val reloaded = OmdbMetadataCacheDb(dir)
        assertEquals("tt1375666", reloaded.getByPath("/Movies/Custom.Rip.mkv")?.imdbId)
        assertTrue(reloaded.getByPath("/Movies/Custom.Rip.mkv")?.isCustom == true)
    }

    @Test
    fun mapsServerErrorStatusesCleanly() {
        val dir = tempFolder.newFolder("imdb-err").toPath()
        val client = OmdbClient(PreferencesStore(dir), OmdbMetadataCacheDb(dir))

        val err503 = Response.error<IMDbCacheResponseDto>(
            503,
            """{"error":"OMDB_API_KEY is not configured on the server"}""".toResponseBody("application/json".toMediaType())
        )
        val res503 = client.mapServerResponse(err503, "q", "/x.mkv")
        assertTrue(res503 is ServerImdbResult.NotConfigured)
        assertEquals(ServerImdbStatus.KEY_NOT_CONFIGURED, client.serverStatus.value)

        val err404 = Response.error<IMDbCacheResponseDto>(
            404,
            """{"error":"Movie not found!"}""".toResponseBody("application/json".toMediaType())
        )
        val res404 = client.mapServerResponse(err404, "q", "/x.mkv")
        assertTrue(res404 is ServerImdbResult.NotFound)
        assertFalse(res404 is ServerImdbResult.Failure)

        val err401 = Response.error<IMDbCacheResponseDto>(
            401,
            """{"error":"Unauthorized"}""".toResponseBody("application/json".toMediaType())
        )
        val res401 = client.mapServerResponse(err401, "q", "/x.mkv")
        assertTrue(res401 is ServerImdbResult.AuthError)
        assertEquals(ServerImdbStatus.AUTH_REQUIRED, client.serverStatus.value)
    }

    @Test
    fun savesManualCustomInfoWithPosterUrlAndPersistsToCache() = runBlocking {
        val lastCustomBody = AtomicReference("")
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/v1/imdb/cache") { exchange ->
                lastCustomBody.set(exchange.requestBody.bufferedReader().readText())
                val json = """
                    {
                      "cached": false,
                      "data": {
                        "id": 9,
                        "filename": "Custom.Doc.mkv",
                        "searchTitle": "Custom Documentary",
                        "title": "Custom Documentary",
                        "imdbId": "",
                        "year": "2025",
                        "type": "movie",
                        "poster": "https://example.com/custom.jpg",
                        "imdbRating": "8.9",
                        "plot": "Handcrafted notes",
                        "isCustom": true
                      }
                    }
                """.trimIndent().toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            start()
        }
        server = httpServer

        val dir = tempFolder.newFolder("imdb-manual").toPath()
        val baseUrl = "http://127.0.0.1:${httpServer.address.port}"
        val prefs = PreferencesStore(dir).apply { setServerUri(baseUrl) }
        val tokenManager = TokenManager(dir).apply {
            saveSession(baseUrl, masterToken = "m1", accessToken = "tok1", username = "swap")
        }
        val db = OmdbMetadataCacheDb(dir)
        val client = OmdbClient(prefs, db, tokenManager)

        val badPoster = client.saveCustomManualMetadataResult(
            fileName = "Custom.Doc.mkv",
            rawPath = "/Movies/Custom.Doc.mkv",
            title = "Custom Documentary",
            posterUrl = "ftp://bad.example/p.jpg"
        )
        assertTrue(badPoster is ServerImdbResult.Failure)

        val res = client.saveCustomManualMetadataResult(
            fileName = "Custom.Doc.mkv",
            rawPath = "/Movies/Custom.Doc.mkv",
            title = "Custom Documentary",
            year = "2025",
            posterUrl = "https://example.com/custom.jpg",
            rating = "8.9",
            plot = "Handcrafted notes"
        )
        assertTrue(res is ServerImdbResult.Success)
        val item = (res as ServerImdbResult.Success).item
        assertTrue(item.isCustom)
        assertEquals("https://example.com/custom.jpg", item.posterUrl)
        assertEquals("8.9", item.rating)
        assertTrue(lastCustomBody.get().contains("\"manual\":true"))
        assertTrue(lastCustomBody.get().contains("\"poster\":\"https://example.com/custom.jpg\""))
        assertEquals("https://example.com/custom.jpg", db.getByPath("/Movies/Custom.Doc.mkv")?.posterUrl)
    }
}

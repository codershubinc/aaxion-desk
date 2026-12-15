package com.codershubinc.aaxion_desk.feature.mediahub

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MediaHubScreenTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun rendersSkeletalGridAndRefreshingStateWhileLoadingAndLoadedGridAfterResponse() {
        val requestReceived = CountDownLatch(1)
        val allowResponse = CountDownLatch(1)
        val serverSocket = ServerSocket(0)
        val serverThread = Thread {
            try {
                serverSocket.accept().use { socket ->
                    requestReceived.countDown()
                    allowResponse.await(3, TimeUnit.SECONDS)
                    val body = """
                        {
                          "items": [
                            {
                              "id": 1,
                              "imdbId": "tt1375666",
                              "title": "Inception",
                              "type": "movie",
                              "status": "completed",
                              "year": "2010",
                              "rating": 8.8
                            }
                          ],
                          "total": 1
                        }
                    """.trimIndent()
                    val response = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/json\r\n")
                        append("Content-Length: ${body.toByteArray().size}\r\n")
                        append("Connection: close\r\n\r\n")
                        append(body)
                    }
                    socket.getOutputStream().write(response.toByteArray())
                    socket.getOutputStream().flush()
                }
            } catch (_: Exception) {
            }
        }.apply {
            isDaemon = true
            start()
        }

        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val prefs = PreferencesStore(tempFolder.newFolder("mh-prefs").toPath()).apply {
            setWatchLibraryConfig("http://127.0.0.1:${serverSocket.localPort}", "test-key")
        }
        val watchLib = WatchLibraryManager(prefs)
        val posterCache = PosterCacheManager(tempFolder.newFolder("mh-posters").toPath())
        val viewModel = MediaHubViewModel(scope = scope, watchLibraryManager = watchLib)

        val scene = ImageComposeScene(
            width = 1080,
            height = 740,
            density = Density(1f)
        ) {
            AaxionDeskTheme {
                MediaHubScreen(
                    viewModel = viewModel,
                    posterCache = posterCache
                )
            }
        }

        try {
            // Initial render triggers ensureLoaded() -> refresh() -> isLoading = true
            scene.render(0L)
            assertTrue(requestReceived.await(3, TimeUnit.SECONDS))
            assertTrue(viewModel.uiState.value.isLoading)

            // Render skeletal grid & spinning Refresh button cleanly
            val loadingImg = scene.render(350_000_000L)
            assertEquals(1080, loadingImg.width)

            // Release HTTP response and wait briefly for state update
            allowResponse.countDown()
            val deadline = System.currentTimeMillis() + 3_000L
            while (viewModel.uiState.value.isLoading && System.currentTimeMillis() < deadline) {
                Thread.sleep(20L)
            }
            assertEquals(false, viewModel.uiState.value.isLoading)
            assertEquals(1, viewModel.uiState.value.entries.size)

            val loadedImg = scene.render(700_000_000L)
            assertEquals(1080, loadedImg.width)
        } finally {
            allowResponse.countDown()
            runCatching { serverSocket.close() }
            runCatching { serverThread.interrupt() }
            scene.close()
            scope.cancel()
        }
    }
}

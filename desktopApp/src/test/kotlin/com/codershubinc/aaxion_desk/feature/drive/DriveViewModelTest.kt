package com.codershubinc.aaxion_desk.feature.drive

import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.media.MediaDirectoryManager
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.upload.UploadManager
import com.codershubinc.aaxion_desk.feature.drive.state.FileCategory
import com.codershubinc.aaxion_desk.feature.drive.state.SortField
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class DriveViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null
    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        server?.stop(0)
        HttpClientFactory.currentTokenProvider = null
        HttpClientFactory.currentRefreshAction = null
        AaxionRetrofitFactory.clearCache()
    }

    @Test
    fun loadsRootFilesNavigatesFiltersSortsAndResetsOnLogout() = runBlocking {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.SYSTEM.GET_ROOT_PATH) { exchange ->
                val body = """{"root_path":"/home/swap"}""".toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.SYSTEM.STORAGE) { exchange ->
                val body = """
                    {
                      "total": 1000000000,
                      "used": 400000000,
                      "available": 600000000,
                      "usage_percentage": 40.0,
                      "external_devices": []
                    }
                """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.createContext(ApiEndpoints.FILES.VIEW) { exchange ->
                val rawQuery = exchange.requestURI.rawQuery.orEmpty()
                val dirParam = rawQuery.split('&')
                    .firstOrNull { it.startsWith("dir=") }
                    ?.substringAfter("dir=")
                    ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
                    .orEmpty()

                val json = when (dirParam) {
                    "/home/swap/Movies" -> """
                    [
                      {"name":"Sci-Fi","is_dir":true,"size":0,"path":"/home/swap/Movies/Sci-Fi","raw_path":"/home/swap/Movies/Sci-Fi"},
                      {"name":"Dune.2021.mkv","is_dir":false,"size":2400,"path":"/home/swap/Movies/Dune.2021.mkv","raw_path":"/home/swap/Movies/Dune.2021.mkv"}
                    ]
                    """.trimIndent()
                    "/home/swap/Movies/Sci-Fi" -> """
                    [
                      {"name":"Arrival.2016.mkv","is_dir":false,"size":3200,"path":"/home/swap/Movies/Sci-Fi/Arrival.2016.mkv","raw_path":"/home/swap/Movies/Sci-Fi/Arrival.2016.mkv"}
                    ]
                    """.trimIndent()
                    "/home/swap/Music" -> """
                    [
                      {"name":"Ambient.flac","is_dir":false,"size":1500,"path":"/home/swap/Music/Ambient.flac","raw_path":"/home/swap/Music/Ambient.flac"}
                    ]
                    """.trimIndent()
                    "/home" -> """
                    [
                      {"name":"swap","is_dir":true,"size":0,"path":"/home/swap","raw_path":"/home/swap"}
                    ]
                    """.trimIndent()
                    else -> """
                    [
                      {"name":"Movies","is_dir":true,"size":0,"path":"/home/swap/Movies","raw_path":"/home/swap/Movies"},
                      {"name":"notes.txt","is_dir":false,"size":120,"path":"/home/swap/notes.txt","raw_path":"/home/swap/notes.txt"},
                      {"name":"song.mp3","is_dir":false,"size":900,"path":"/home/swap/song.mp3","raw_path":"/home/swap/song.mp3"},
                      {"name":"clip.mp4","is_dir":false,"size":500,"path":"/home/swap/clip.mp4","raw_path":"/home/swap/clip.mp4"}
                    ]
                    """.trimIndent()
                }
                val body = json.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            srv.start()
        }
        server = httpServer
        val serverUri = "http://127.0.0.1:${httpServer.address.port}"

        val dir = tempFolder.newFolder("vm-drive").toPath()
        val prefs = PreferencesStore(dir)
        val tokenManager = TokenManager(dir).apply {
            saveSession(
                serverUri = serverUri,
                masterToken = "master-tok",
                accessToken = "access-tok",
                role = "admin",
                scopes = listOf("*")
            )
        }
        val mediaDirs = MediaDirectoryManager(prefs)
        val omdbDb = OmdbMetadataCacheDb(dir)
        val omdbClient = OmdbClient(prefs, omdbDb)
        val vmScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = vmScope
        val uploadManager = UploadManager(tokenManager = tokenManager, scope = vmScope)

        val vm = DriveViewModel(
            scope = vmScope,
            tokenManager = tokenManager,
            preferencesStore = prefs,
            mediaDirectoryManager = mediaDirs,
            omdbCacheDb = omdbDb,
            omdbClient = omdbClient,
            uploadManager = uploadManager
        )

        vm.ensureInitialized(serverUri)
        repeat(40) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.files.isNotEmpty() && vm.storageInfo.value != null) {
                return@repeat
            }
            delay(50)
        }

        assertEquals("/home/swap", vm.uiState.value.currentPath)
        assertEquals(4, vm.uiState.value.files.size)
        assertNotNull(vm.storageInfo.value)

        // Category filter keeps dirs + matching category files
        vm.setCategory(FileCategory.AUDIO)
        assertEquals(listOf("Movies", "song.mp3"), vm.uiState.value.filteredFiles.map { it.name })

        // Reset filter and sort by size descending
        vm.setCategory(FileCategory.ALL)
        vm.setSort(SortField.SIZE, ascending = false)
        assertEquals(listOf("Movies", "song.mp3", "clip.mp4", "notes.txt"), vm.uiState.value.filteredFiles.map { it.name })

        // Navigate into Movies subfolder, then navigateUp back to /home/swap
        vm.navigateTo("/home/swap/Movies")
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies") return@repeat
            delay(50)
        }
        assertEquals("/home/swap/Movies", vm.uiState.value.currentPath)
        assertEquals(listOf("Sci-Fi", "Dune.2021.mkv"), vm.uiState.value.files.map { it.name })

        assertTrue(vm.navigateUp())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap") return@repeat
            delay(50)
        }
        assertEquals("/home/swap", vm.uiState.value.currentPath)

        // Back/Forward history navigation
        vm.navigateTo("/home/swap/Movies")
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies") return@repeat
            delay(50)
        }
        vm.navigateTo("/home/swap/Movies/Sci-Fi")
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies/Sci-Fi") return@repeat
            delay(50)
        }
        assertTrue(vm.uiState.value.canGoBack)
        assertFalse(vm.uiState.value.canGoForward)

        // Go back twice: Sci-Fi -> Movies -> /home/swap
        assertTrue(vm.navigateBack())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies") return@repeat
            delay(50)
        }
        assertTrue(vm.uiState.value.canGoForward)
        assertTrue(vm.navigateBack())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap") return@repeat
            delay(50)
        }
        assertTrue(vm.uiState.value.canGoForward)

        // Go forward twice: /home/swap -> Movies -> Sci-Fi
        assertTrue(vm.navigateForward())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies") return@repeat
            delay(50)
        }
        assertTrue(vm.navigateForward())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies/Sci-Fi") return@repeat
            delay(50)
        }
        assertFalse(vm.uiState.value.canGoForward)

        // Going back then navigating to a new folder clears forward history
        assertTrue(vm.navigateBack())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies") return@repeat
            delay(50)
        }
        assertTrue(vm.uiState.value.canGoForward)
        vm.navigateTo("/home/swap/Music")
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Music") return@repeat
            delay(50)
        }
        assertFalse(vm.uiState.value.canGoForward)

        // Reset, re-init at /home/swap (empty backStack), navigateBack falls back to parent /home
        vm.reset()
        vm.ensureInitialized(serverUri)
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap") return@repeat
            delay(50)
        }
        assertTrue(vm.navigateBack())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home") return@repeat
            delay(50)
        }
        assertEquals("/home", vm.uiState.value.currentPath)
        assertTrue(vm.navigateForward())
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap") return@repeat
            delay(50)
        }
        assertEquals("/home/swap", vm.uiState.value.currentPath)

        // Selection: single select, range select, toggle, select all, and clear-on-navigate
        assertTrue(vm.uiState.value.doubleClickToOpen)
        prefs.setDoubleClickToOpen(false)
        repeat(20) {
            if (!vm.uiState.value.doubleClickToOpen) return@repeat
            delay(25)
        }
        assertFalse(vm.uiState.value.doubleClickToOpen)

        val paths = vm.uiState.value.filteredFiles.map { it.rawPath }
        assertTrue(paths.size >= 4)
        vm.selectSingle(paths[0])
        assertEquals(setOf(paths[0]), vm.uiState.value.selectedPaths)
        assertFalse(vm.uiState.value.isMultiSelectActive)

        vm.selectRangeTo(paths[2])
        assertTrue(vm.uiState.value.isMultiSelectActive)
        assertEquals(setOf(paths[0], paths[1], paths[2]), vm.uiState.value.selectedPaths)

        vm.toggleItemSelection(paths[1])
        assertEquals(setOf(paths[0], paths[2]), vm.uiState.value.selectedPaths)

        vm.selectAllFiltered()
        assertEquals(paths.toSet(), vm.uiState.value.selectedPaths)

        vm.setMultiSelection(setOf(paths[1], paths[3]))
        assertEquals(setOf(paths[1], paths[3]), vm.uiState.value.selectedPaths)
        assertTrue(vm.uiState.value.isMultiSelectActive)

        // Arrow + Shift+Arrow range selection (2-column grid)
        vm.setGridColumnCount(2)
        vm.clearSelection()
        assertTrue(vm.moveSelectionByArrow(deltaX = 1, deltaY = 0, extendSelection = false))
        assertEquals(setOf(paths[0]), vm.uiState.value.selectedPaths)
        assertFalse(vm.uiState.value.isMultiSelectActive)

        assertTrue(vm.moveSelectionByArrow(deltaX = 0, deltaY = 1, extendSelection = true))
        assertEquals(setOf(paths[0], paths[1], paths[2]), vm.uiState.value.selectedPaths)
        assertTrue(vm.uiState.value.isMultiSelectActive)

        assertTrue(vm.moveSelectionByArrow(deltaX = 1, deltaY = 0, extendSelection = true))
        assertEquals(setOf(paths[0], paths[1], paths[2], paths[3]), vm.uiState.value.selectedPaths)

        // Reversing Shift+Arrow shrinks selection back cleanly
        assertTrue(vm.moveSelectionByArrow(deltaX = -1, deltaY = 0, extendSelection = true))
        assertEquals(setOf(paths[0], paths[1], paths[2]), vm.uiState.value.selectedPaths)

        // Plain arrow clears multi-select to single item focus
        assertTrue(vm.moveSelectionByArrow(deltaX = 1, deltaY = 0, extendSelection = false))
        assertEquals(setOf(paths[3]), vm.uiState.value.selectedPaths)
        assertFalse(vm.uiState.value.isMultiSelectActive)

        // Navigating clears active selection
        vm.navigateTo("/home/swap/Movies")
        repeat(30) {
            if (!vm.uiState.value.isLoading && vm.uiState.value.currentPath == "/home/swap/Movies") return@repeat
            delay(50)
        }
        assertFalse(vm.uiState.value.isMultiSelectActive)
        assertTrue(vm.uiState.value.selectedPaths.isEmpty())

        // Reset clears loaded state on logout
        vm.reset()
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.files.isEmpty())
    }
}

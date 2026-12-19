package com.codershubinc.aaxion_desk.core.update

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
import java.nio.file.Files

class AppUpdateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
    }

    @Test
    fun comparesSemverVersionsAndSelectsOsPreferredAssets() {
        assertTrue(AppUpdateManager.isNewerVersion("v0.2.0", "0.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("0.1.1", "0.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.0", "0.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("v0.1.0", "0.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("0.0.9", "0.1.0"))

        val assets = listOf(
            GitHubReleaseAssetDto("AaxionDesk.msi", "https://example.com/a.msi", 100L),
            GitHubReleaseAssetDto("AaxionDesk.dmg", "https://example.com/a.dmg", 100L),
            GitHubReleaseAssetDto("AaxionDesk.AppImage", "https://example.com/a.AppImage", 100L),
            GitHubReleaseAssetDto("aaxion-desk.deb", "https://example.com/a.deb", 100L)
        )

        assertEquals(
            "aaxion-desk.deb",
            AppUpdateManager.selectPreferredAsset(assets, osName = "Linux", preferDebOnLinux = true)?.name
        )
        assertEquals(
            "AaxionDesk.AppImage",
            AppUpdateManager.selectPreferredAsset(assets, osName = "Linux", preferDebOnLinux = false)?.name
        )
        assertEquals(
            "AaxionDesk.msi",
            AppUpdateManager.selectPreferredAsset(assets, osName = "Windows 11")?.name
        )
        assertEquals(
            "AaxionDesk.dmg",
            AppUpdateManager.selectPreferredAsset(assets, osName = "Mac OS X")?.name
        )
    }

    @Test
    fun checksGitHubReleaseJsonAndDownloadsUpdateInstallerToCache() = runBlocking {
        val updatesDir = tempFolder.newFolder("updates").toPath()
        val payloadBytes = "mock-appimage-binary-content".toByteArray(StandardCharsets.UTF_8)

        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${srv.address.port}"
        srv.createContext("/releases/latest") { exchange ->
            val json = """
                {
                  "tag_name": "v0.2.5",
                  "name": "AaxionDesk v0.2.5",
                  "body": "- Synced lyrics & Continue Your Music",
                  "html_url": "$baseUrl/releases/tag/v0.2.5",
                  "published_at": "2026-12-16T12:00:00Z",
                  "draft": false,
                  "assets": [
                    {
                      "name": "AaxionDesk-0.2.5.AppImage",
                      "browser_download_url": "$baseUrl/download/AaxionDesk-0.2.5.AppImage",
                      "size": ${payloadBytes.size}
                    }
                  ]
                }
            """.trimIndent().toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, json.size.toLong())
            exchange.responseBody.use { it.write(json) }
        }
        srv.createContext("/download/AaxionDesk-0.2.5.AppImage") { exchange ->
            exchange.sendResponseHeaders(200, payloadBytes.size.toLong())
            exchange.responseBody.use { it.write(payloadBytes) }
        }
        srv.start()
        server = srv

        val manager = AppUpdateManager(
            latestReleaseUrl = "$baseUrl/releases/latest",
            releasesPageUrl = "$baseUrl/releases",
            updatesDir = updatesDir,
            osNameProvider = { "Linux" },
            hasDpkgDebProvider = { false }
        )

        val checkStatus = manager.checkForUpdates(currentVersion = "0.1.0")
        assertTrue(checkStatus is AppUpdateStatus.UpdateAvailable)
        val available = checkStatus as AppUpdateStatus.UpdateAvailable
        assertEquals("0.2.5", available.latestVersion)
        assertEquals("AaxionDesk-0.2.5.AppImage", available.assetName)

        val dlStatus = manager.downloadUpdate(available)
        assertTrue(dlStatus is AppUpdateStatus.ReadyToInstall)
        val ready = dlStatus as AppUpdateStatus.ReadyToInstall
        assertTrue(Files.exists(ready.downloadedFile))
        assertEquals("mock-appimage-binary-content", Files.readString(ready.downloadedFile))

        val upToDateStatus = manager.checkForUpdates(currentVersion = "0.2.5")
        assertTrue(upToDateStatus is AppUpdateStatus.UpToDate)
    }
}

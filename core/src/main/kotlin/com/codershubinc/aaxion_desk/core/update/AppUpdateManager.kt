package com.codershubinc.aaxion_desk.core.update

import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale

data class GitHubReleaseAssetDto(
    @SerializedName("name") val name: String = "",
    @SerializedName("browser_download_url") val browserDownloadUrl: String = "",
    @SerializedName("size") val size: Long = 0L,
    @SerializedName("content_type") val contentType: String = ""
)

data class GitHubReleaseDto(
    @SerializedName("tag_name") val tagName: String = "",
    @SerializedName("name") val name: String = "",
    @SerializedName("body") val body: String = "",
    @SerializedName("html_url") val htmlUrl: String = "",
    @SerializedName("published_at") val publishedAt: String = "",
    @SerializedName("draft") val draft: Boolean = false,
    @SerializedName("prerelease") val prerelease: Boolean = false,
    @SerializedName("assets") val assets: List<GitHubReleaseAssetDto> = emptyList()
)

sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus
    data object Checking : AppUpdateStatus

    data class UpToDate(
        val currentVersion: String,
        val latestTag: String
    ) : AppUpdateStatus

    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val tagName: String,
        val releaseName: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val assetName: String,
        val assetSizeBytes: Long,
        val releasePageUrl: String,
        val publishedAt: String
    ) : AppUpdateStatus

    data class Downloading(
        val progressFraction: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val assetName: String
    ) : AppUpdateStatus

    data class ReadyToInstall(
        val downloadedFile: Path,
        val version: String,
        val releasePageUrl: String
    ) : AppUpdateStatus

    data class Error(
        val message: String,
        val releasePageUrl: String = ApiEndpoints.GITHUB.RELEASES_PAGE_URL
    ) : AppUpdateStatus
}

/**
 * Checks GitHub Releases for newer desktop versions of AaxionDesk, selects the appropriate
 * OS installer/bundle asset, and downloads updates with byte progress into the local cache.
 */
class AppUpdateManager(
    private val latestReleaseUrl: String = ApiEndpoints.GITHUB.LATEST_RELEASE_URL,
    private val releasesPageUrl: String = ApiEndpoints.GITHUB.RELEASES_PAGE_URL,
    private val updatesDir: Path = DesktopAppPaths.cacheDir.resolve("updates"),
    private val client: OkHttpClient = HttpClientFactory.apiClient,
    private val osNameProvider: () -> String = { System.getProperty("os.name").orEmpty() },
    private val hasDpkgDebProvider: () -> Boolean = {
        System.getenv("PATH")
            ?.split(java.io.File.pathSeparator)
            ?.any { dir -> java.io.File(dir, "dpkg-deb").canExecute() } == true
    }
) {
    private val gson = Gson()
    private val _status = MutableStateFlow<AppUpdateStatus>(AppUpdateStatus.Idle)
    val status: StateFlow<AppUpdateStatus> = _status.asStateFlow()

    suspend fun checkForUpdates(
        currentVersion: String = AppConstants.VERSION_NAME
    ): AppUpdateStatus {
        _status.value = AppUpdateStatus.Checking
        val result = withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(latestReleaseUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "${AppConstants.APP_NAME}/${currentVersion}")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        return@withContext AppUpdateStatus.UpToDate(
                            currentVersion = currentVersion,
                            latestTag = "v$currentVersion"
                        )
                    }
                    if (!response.isSuccessful) {
                        return@withContext AppUpdateStatus.Error(
                            message = "Update check failed (HTTP ${response.code})",
                            releasePageUrl = releasesPageUrl
                        )
                    }
                    val rawJson = response.body?.string().orEmpty()
                    if (rawJson.isBlank()) {
                        return@withContext AppUpdateStatus.Error(
                            message = "Empty release metadata from GitHub",
                            releasePageUrl = releasesPageUrl
                        )
                    }
                    val dto = gson.fromJson(rawJson, GitHubReleaseDto::class.java)
                    if (dto.draft || dto.tagName.isBlank()) {
                        return@withContext AppUpdateStatus.UpToDate(
                            currentVersion = currentVersion,
                            latestTag = "v$currentVersion"
                        )
                    }

                    val normalizedLatest = normalizeVersion(dto.tagName)
                    if (!isNewerVersion(dto.tagName, currentVersion)) {
                        return@withContext AppUpdateStatus.UpToDate(
                            currentVersion = currentVersion,
                            latestTag = dto.tagName
                        )
                    }

                    val preferredAsset = selectPreferredAsset(
                        assets = dto.assets,
                        osName = osNameProvider(),
                        preferDebOnLinux = hasDpkgDebProvider()
                    )
                    val releaseUrl = dto.htmlUrl.ifBlank { releasesPageUrl }
                    AppUpdateStatus.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = normalizedLatest,
                        tagName = dto.tagName,
                        releaseName = dto.name.ifBlank { dto.tagName },
                        releaseNotes = dto.body.trim(),
                        downloadUrl = preferredAsset?.browserDownloadUrl.orEmpty(),
                        assetName = preferredAsset?.name.orEmpty(),
                        assetSizeBytes = preferredAsset?.size ?: 0L,
                        releasePageUrl = releaseUrl,
                        publishedAt = dto.publishedAt
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                AppUpdateStatus.Error(
                    message = e.localizedMessage ?: "Unable to check for updates",
                    releasePageUrl = releasesPageUrl
                )
            }
        }
        _status.value = result
        return result
    }

    suspend fun downloadUpdate(update: AppUpdateStatus.UpdateAvailable): AppUpdateStatus {
        val downloadUrl = update.downloadUrl.trim()
        if (downloadUrl.isBlank()) {
            val err = AppUpdateStatus.Error(
                message = "No direct binary asset attached; use Releases Page.",
                releasePageUrl = update.releasePageUrl
            )
            _status.value = err
            return err
        }

        val fallbackName = "AaxionDesk-${update.latestVersion}.bin"
        val safeName = update.assetName
            .ifBlank { downloadUrl.substringAfterLast('/').substringBefore('?') }
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .ifBlank { fallbackName }

        _status.value = AppUpdateStatus.Downloading(
            progressFraction = 0f,
            bytesDownloaded = 0L,
            totalBytes = update.assetSizeBytes,
            assetName = safeName
        )

        val result = withContext(Dispatchers.IO) {
            try {
                Files.createDirectories(updatesDir)
                val targetFile = updatesDir.resolve(safeName)
                val partFile = updatesDir.resolve("$safeName.part")

                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "${AppConstants.APP_NAME}/${update.currentVersion}")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext AppUpdateStatus.Error(
                            message = "Download failed (HTTP ${response.code})",
                            releasePageUrl = update.releasePageUrl
                        )
                    }
                    val body = response.body ?: return@withContext AppUpdateStatus.Error(
                        message = "Empty update payload",
                        releasePageUrl = update.releasePageUrl
                    )
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: update.assetSizeBytes
                    var downloaded = 0L
                    var lastEmitAt = 0L
                    val buffer = ByteArray(16 * 1024)

                    body.byteStream().use { input ->
                        Files.newOutputStream(partFile).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitAt >= 80L) {
                                    lastEmitAt = now
                                    val frac = if (totalBytes > 0L) {
                                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    _status.value = AppUpdateStatus.Downloading(
                                        progressFraction = frac,
                                        bytesDownloaded = downloaded,
                                        totalBytes = totalBytes,
                                        assetName = safeName
                                    )
                                }
                            }
                        }
                    }

                    Files.move(partFile, targetFile, StandardCopyOption.REPLACE_EXISTING)
                    if (safeName.endsWith(".AppImage", ignoreCase = true) ||
                        safeName.endsWith(".sh", ignoreCase = true)
                    ) {
                        runCatching { targetFile.toFile().setExecutable(true, false) }
                    }
                    AppUpdateStatus.ReadyToInstall(
                        downloadedFile = targetFile,
                        version = update.latestVersion,
                        releasePageUrl = update.releasePageUrl
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                AppUpdateStatus.Error(
                    message = e.localizedMessage ?: "Failed to download update",
                    releasePageUrl = update.releasePageUrl
                )
            }
        }
        _status.value = result
        return result
    }

    fun resetStatus() {
        _status.value = AppUpdateStatus.Idle
    }

    companion object {
        fun normalizeVersion(rawVersion: String): String {
            return rawVersion
                .trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('+')
                .substringBefore('-')
                .trim()
        }

        fun isNewerVersion(candidateTag: String, currentVersion: String): Boolean {
            val candParts = parseVersionParts(candidateTag)
            val currParts = parseVersionParts(currentVersion)
            if (candParts.isEmpty()) return false
            val maxLen = maxOf(candParts.size, currParts.size)
            for (i in 0 until maxLen) {
                val c = candParts.getOrElse(i) { 0 }
                val cur = currParts.getOrElse(i) { 0 }
                if (c > cur) return true
                if (c < cur) return false
            }
            return false
        }

        private fun parseVersionParts(version: String): List<Int> {
            val clean = normalizeVersion(version)
            if (clean.isBlank()) return emptyList()
            return clean.split('.').mapNotNull { token ->
                token.takeWhile { it.isDigit() }.toIntOrNull()
            }
        }

        fun selectPreferredAsset(
            assets: List<GitHubReleaseAssetDto>,
            osName: String = System.getProperty("os.name").orEmpty(),
            preferDebOnLinux: Boolean = false
        ): GitHubReleaseAssetDto? {
            if (assets.isEmpty()) return null
            val lowerOs = osName.lowercase(Locale.US)
            val priorityExtensions = when {
                lowerOs.contains("win") -> listOf(".msi", ".exe", ".zip", ".jar")
                lowerOs.contains("mac") || lowerOs.contains("darwin") -> listOf(".dmg", ".pkg", ".zip", ".jar")
                else -> if (preferDebOnLinux) {
                    listOf(".deb", ".appimage", ".tar.gz", ".zip", ".jar")
                } else {
                    listOf(".appimage", ".deb", ".tar.gz", ".zip", ".jar")
                }
            }

            for (ext in priorityExtensions) {
                val match = assets.firstOrNull { asset ->
                    asset.browserDownloadUrl.isNotBlank() &&
                        asset.name.lowercase(Locale.US).endsWith(ext)
                }
                if (match != null) return match
            }
            return assets.firstOrNull { it.browserDownloadUrl.isNotBlank() }
        }
    }
}

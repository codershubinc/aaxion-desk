package com.codershubinc.aaxion_desk.core.download

import com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

sealed class DownloadResult {
    data class Success(val savedPath: Path, val bytes: Long) : DownloadResult()
    data class Error(val message: String) : DownloadResult()
}

/**
 * Streams a file from Aaxion Server directly to a destination path on disk.
 */
object DesktopDownloadManager {

    suspend fun downloadToFile(
        downloadUrl: String,
        destination: Path,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): DownloadResult = withContext(Dispatchers.IO) {
        try {
            destination.parent?.let { Files.createDirectories(it) }
            val tempFile = destination.resolveSibling("${destination.fileName}.part")

            val req = Request.Builder().url(downloadUrl).get().build()
            HttpClientFactory.uploadClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext DownloadResult.Error(
                        ApiErrorFormatter.formatOkHttpError(
                            response = res,
                            fallbackAction = "download",
                            fallbackMessage = "Download failed. Please try again."
                        )
                    )
                }
                val body = res.body ?: return@withContext DownloadResult.Error("Empty response body")
                val total = body.contentLength()
                var totalRead = 0L

                body.byteStream().use { input ->
                    Files.newOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            totalRead += read
                            onProgress(totalRead, total)
                        }
                    }
                }
                Files.move(tempFile, destination, StandardCopyOption.REPLACE_EXISTING)
                DownloadResult.Success(destination, totalRead)
            }
        } catch (e: Exception) {
            DownloadResult.Error(e.localizedMessage ?: "Download failed")
        }
    }
}

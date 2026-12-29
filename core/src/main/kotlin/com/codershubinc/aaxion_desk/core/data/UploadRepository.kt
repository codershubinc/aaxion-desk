package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.CountingRequestBody
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.upload.UploadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.net.URLConnection
import java.nio.file.Files
import java.nio.file.Paths

sealed class UploadStepResult {
    object Success : UploadStepResult()
    data class Failure(val httpCode: Int? = null, val message: String) : UploadStepResult()
}

/**
 * Desktop transfer repository: direct streaming multipart upload on LAN / loopback
 * and 3-step 50 MB chunked upload on remote tunnel endpoints.
 */
class UploadRepository {

    fun isLocalServerUri(uriStr: String): Boolean = NetworkRouting.isLocalConnection(uriStr)

    suspend fun uploadWithRouting(
        task: UploadTask,
        token: String,
        isCancelled: () -> Boolean,
        onProgress: (bytesUploaded: Long, speedBytesPerSec: Long) -> Unit,
        onSuccess: (effectiveSize: Long) -> Unit,
        onFailure: (httpCode: Int?, errorMessage: String) -> Unit
    ): UploadStepResult {
        val isLocal = isLocalServerUri(task.serverUri)
        return if (isLocal || task.sizeBytes <= 0L) {
            uploadDirect(task, token, isCancelled, onProgress, onSuccess, onFailure)
        } else {
            uploadChunked(task, token, isCancelled, onProgress, onSuccess, onFailure)
        }
    }

    suspend fun uploadDirect(
        task: UploadTask,
        token: String,
        isCancelled: () -> Boolean,
        onProgress: (bytesUploaded: Long, speedBytesPerSec: Long) -> Unit,
        onSuccess: (effectiveSize: Long) -> Unit,
        onFailure: (httpCode: Int?, errorMessage: String) -> Unit
    ): UploadStepResult = withContext(Dispatchers.IO) {
        var bytesStreamed = 0L
        try {
            val filePath = task.localPath?.let { Paths.get(it) }
                ?: throw IOException("Local path is null for: ${task.name}")
            if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
                throw IOException("File does not exist: $filePath")
            }

            val actualSize = Files.size(filePath)
            val mimeType = runCatching { Files.probeContentType(filePath) }.getOrNull()
                ?: URLConnection.guessContentTypeFromName(task.name)
                ?: "application/octet-stream"

            val streamBody = object : RequestBody() {
                override fun contentType() = mimeType.toMediaTypeOrNull()
                override fun contentLength(): Long = actualSize.takeIf { it > 0L } ?: -1L
                override fun writeTo(sink: BufferedSink) {
                    Files.newInputStream(filePath).use { input ->
                        input.source().use { source ->
                            sink.writeAll(source)
                        }
                    }
                }
            }

            val countingBody = CountingRequestBody(
                delegate = streamBody,
                onProgress = { bytesWritten, _, speed ->
                    bytesStreamed = bytesWritten
                    onProgress(bytesWritten, speed)
                },
                isCancelled = isCancelled,
                knownTotalBytes = actualSize
            )

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", task.name, countingBody)
                .build()

            val encodedDir = AaxionUrlBuilder.encodePath(task.targetDir)
            val uploadUrl = "${ApiEndpoints.url(task.serverUri, ApiEndpoints.FILES.UPLOAD)}?dir=$encodedDir"

            val request = Request.Builder()
                .url(uploadUrl)
                .header("Authorization", "Bearer $token")
                .post(multipartBody)
                .build()

            HttpClientFactory.uploadClient.newCall(request).execute().use { response ->
                if (isCancelled()) {
                    return@withContext UploadStepResult.Failure(null, "Upload cancelled by user")
                }
                if (response.isSuccessful || response.code in 200..201) {
                    onSuccess(if (actualSize > 0L) actualSize else bytesStreamed)
                    UploadStepResult.Success
                } else {
                    val err = ApiErrorFormatter.formatOkHttpError(
                        response = response,
                        fallbackAction = "upload",
                        fallbackMessage = response.message.ifBlank { "Upload failed" }
                    )
                    onFailure(response.code, err)
                    UploadStepResult.Failure(response.code, err)
                }
            }
        } catch (e: Exception) {
            val err = if (isCancelled()) "Upload cancelled by user" else (e.localizedMessage ?: "Upload error")
            onFailure(null, err)
            UploadStepResult.Failure(null, err)
        }
    }

    suspend fun uploadChunked(
        task: UploadTask,
        token: String,
        isCancelled: () -> Boolean,
        onProgress: (bytesUploaded: Long, speedBytesPerSec: Long) -> Unit,
        onSuccess: (effectiveSize: Long) -> Unit,
        onFailure: (httpCode: Int?, errorMessage: String) -> Unit
    ): UploadStepResult = withContext(Dispatchers.IO) {
        val client = HttpClientFactory.uploadClient
        val chunkSize = CHUNK_SIZE_BYTES
        val encodedFilename = AaxionUrlBuilder.encodePath(task.name)

        try {
            val startUrl = "${ApiEndpoints.url(task.serverUri, ApiEndpoints.CHUNKS.START)}?filename=$encodedFilename"
            val startRequest = Request.Builder()
                .url(startUrl)
                .header("Authorization", "Bearer $token")
                .post(ByteArray(0).toRequestBody(null))
                .build()

            client.newCall(startRequest).execute().use { res ->
                if (!res.isSuccessful && res.code !in 200..201) {
                    val err = ApiErrorFormatter.formatOkHttpError(
                        response = res,
                        fallbackAction = "upload",
                        fallbackMessage = "Could not start upload"
                    )
                    onFailure(res.code, err)
                    return@withContext UploadStepResult.Failure(res.code, err)
                }
            }

            if (isCancelled()) return@withContext UploadStepResult.Failure(null, "Upload cancelled by user")

            val filePath = task.localPath?.let { Paths.get(it) }
                ?: throw IOException("Local path is null for: ${task.name}")
            var chunkIndex = 0
            var totalBytesUploaded = 0L
            val buffer = ByteArray(chunkSize.toInt())

            Files.newInputStream(filePath).use { stream ->
                while (true) {
                    if (isCancelled()) return@withContext UploadStepResult.Failure(null, "Upload cancelled by user")

                    var bytesReadThisChunk = 0
                    while (bytesReadThisChunk < chunkSize) {
                        val read = stream.read(buffer, bytesReadThisChunk, (chunkSize - bytesReadThisChunk).toInt())
                        if (read == -1) break
                        bytesReadThisChunk += read
                    }

                    if (bytesReadThisChunk == 0) {
                        if (chunkIndex == 0) {
                            val uploadChunkUrl = "${ApiEndpoints.url(task.serverUri, ApiEndpoints.CHUNKS.UPLOAD)}?filename=$encodedFilename&chunk_index=0"
                            val emptyBody = ByteArray(0).toRequestBody("application/octet-stream".toMediaTypeOrNull())
                            client.newCall(
                                Request.Builder()
                                    .url(uploadChunkUrl)
                                    .header("Authorization", "Bearer $token")
                                    .post(emptyBody)
                                    .build()
                            ).execute().close()
                        }
                        break
                    }

                    val chunkBytes = if (bytesReadThisChunk == buffer.size) buffer else buffer.copyOf(bytesReadThisChunk)
                    val countingBody = CountingRequestBody(
                        delegate = chunkBytes.toRequestBody("application/octet-stream".toMediaTypeOrNull()),
                        onProgress = { written, _, speed -> onProgress(totalBytesUploaded + written, speed) },
                        isCancelled = isCancelled,
                        knownTotalBytes = chunkBytes.size.toLong()
                    )

                    val chunkUrl = "${ApiEndpoints.url(task.serverUri, ApiEndpoints.CHUNKS.UPLOAD)}?filename=$encodedFilename&chunk_index=$chunkIndex"
                    client.newCall(
                        Request.Builder()
                            .url(chunkUrl)
                            .header("Authorization", "Bearer $token")
                            .post(countingBody)
                            .build()
                    ).execute().use { res ->
                        if (!res.isSuccessful && res.code !in 200..201) {
                            val err = ApiErrorFormatter.formatOkHttpError(
                                response = res,
                                fallbackAction = "upload",
                                fallbackMessage = "Upload chunk failed"
                            )
                            onFailure(res.code, err)
                            return@withContext UploadStepResult.Failure(res.code, err)
                        }
                    }

                    totalBytesUploaded += bytesReadThisChunk
                    chunkIndex++
                }
            }

            val encodedDir = AaxionUrlBuilder.encodePath(task.targetDir)
            val completeUrl = "${ApiEndpoints.url(task.serverUri, ApiEndpoints.CHUNKS.COMPLETE)}?filename=$encodedFilename&dir=$encodedDir"
            client.newCall(
                Request.Builder()
                    .url(completeUrl)
                    .header("Authorization", "Bearer $token")
                    .post(ByteArray(0).toRequestBody(null))
                    .build()
            ).execute().use { res ->
                if (res.isSuccessful || res.code in 200..201) {
                    val effective = if (task.sizeBytes > 0L) task.sizeBytes else totalBytesUploaded
                    onSuccess(effective)
                    UploadStepResult.Success
                } else {
                    val err = ApiErrorFormatter.formatOkHttpError(
                        response = res,
                        fallbackAction = "upload",
                        fallbackMessage = "Could not finish upload"
                    )
                    onFailure(res.code, err)
                    UploadStepResult.Failure(res.code, err)
                }
            }
        } catch (e: Exception) {
            val err = if (isCancelled()) "Upload cancelled by user" else (e.localizedMessage ?: "Chunked upload error")
            onFailure(null, err)
            UploadStepResult.Failure(null, err)
        }
    }

    companion object {
        const val CHUNK_SIZE_BYTES = 50 * 1024 * 1024L // 50 MB for remote/tunnel uploads
    }
}

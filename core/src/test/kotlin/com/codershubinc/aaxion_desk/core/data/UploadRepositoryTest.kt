package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.upload.UploadTask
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

class UploadRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
    }

    @Test
    fun detectsLanVsRemoteAndUploadsDirectMultipartOnLoopback() = runBlocking {
        val repo = UploadRepository()
        assertTrue(repo.isLocalServerUri("http://192.168.1.40:8080"))
        assertTrue(repo.isLocalServerUri("http://127.0.0.1:8080"))
        assertFalse(repo.isLocalServerUri("https://drive.aaxion.example.com"))

        var receivedPath = ""
        var receivedQuery = ""
        var receivedAuth = ""
        var receivedBytes = 0

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { srv ->
            srv.createContext(ApiEndpoints.FILES.UPLOAD) { exchange ->
                receivedPath = exchange.requestURI.path
                receivedQuery = exchange.requestURI.rawQuery.orEmpty()
                receivedAuth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
                val reqBytes = exchange.requestBody.readBytes()
                receivedBytes = reqBytes.size
                val resBody = """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, resBody.size.toLong())
                exchange.responseBody.use { it.write(resBody) }
            }
            srv.start()
        }
        server = httpServer

        val localFile = tempFolder.newFile("sample-upload.txt").toPath()
        val content = "Hello AaxionDesk Upload Pipeline!\n".repeat(32)
        Files.writeString(localFile, content)

        var callbackSuccessSize = -1L
        var progressMax = 0L
        val task = UploadTask(
            name = "sample-upload.txt",
            localPath = localFile.toAbsolutePath().toString(),
            sizeBytes = Files.size(localFile),
            targetDir = "/uploads",
            serverUri = "http://127.0.0.1:${httpServer.address.port}",
            token = "tok-upload"
        )

        val result = repo.uploadWithRouting(
            task = task,
            token = "tok-upload",
            isCancelled = { false },
            onProgress = { uploaded, _ -> if (uploaded > progressMax) progressMax = uploaded },
            onSuccess = { size -> callbackSuccessSize = size },
            onFailure = { _, _ -> }
        )

        assertTrue(result is UploadStepResult.Success)
        assertEquals(Files.size(localFile), callbackSuccessSize)
        assertTrue(progressMax > 0L)
        assertEquals(ApiEndpoints.FILES.UPLOAD, receivedPath)
        assertTrue(receivedQuery.contains("dir=%2Fuploads") || receivedQuery.contains("dir=/uploads"))
        assertEquals("Bearer tok-upload", receivedAuth)
        assertTrue(receivedBytes >= content.length)
    }
}

package com.codershubinc.aaxion_desk.core.network

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor

/**
 * Backward-compatible facade delegating to [HttpClientFactory] and [RequestManager].
 * Preserved for seamless integration across existing ViewModels and components.
 */
class Fetcher private constructor() {

    companion object {
        @Volatile
        private var instance: Fetcher? = null

        fun getInstance(): Fetcher {
            return instance ?: synchronized(this) {
                instance ?: Fetcher().also { instance = it }
            }
        }
    }

    /**
     * Standard API OkHttpClient managed and pooled by [HttpClientFactory].
     */
    fun getClient(): OkHttpClient = HttpClientFactory.apiClient

    /**
     * Streaming upload OkHttpClient managed and pooled by [HttpClientFactory].
     */
    fun getUploadClient(): OkHttpClient = HttpClientFactory.uploadClient

    /**
     * Retrieves or instantiates the cached Retrofit [ApiService] for [baseUrl] via [RequestManager].
     */
    fun getService(baseUrl: String): ApiService = RequestManager.getApiService(baseUrl)
}

/**
 * Selective HTTP logging interceptor that logs full bodies for JSON API requests/responses,
 * but omits file binary bodies for uploads, chunk streaming, and file downloads.
 */
class SelectiveHttpLoggingInterceptor(
    logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT
) : Interceptor {
    private val bodyLogger = HttpLoggingInterceptor(logger).apply {
        level = HttpLoggingInterceptor.Level.BODY
    }
    private val headersLogger = HttpLoggingInterceptor(logger).apply {
        level = HttpLoggingInterceptor.Level.HEADERS
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath.lowercase()
        val contentType = request.body?.contentType()?.toString()?.lowercase() ?: ""

        val isFileUpload = path.contains("/upload") ||
            path.contains("/chunk") ||
            path.contains("/artwork") ||
            path.contains("/restore") ||
            path.contains("/import/synker") ||
            contentType.contains("multipart") ||
            contentType.contains("octet-stream") ||
            contentType.startsWith("image/")

        val isBinaryDownload = path.contains("/download") ||
            path.contains("/stream") ||
            path.contains("/thumb") ||
            path.contains("/images/") ||
            path.contains("/backup")

        val logger = if (isFileUpload || isBinaryDownload) {
            headersLogger
        } else {
            bodyLogger
        }
        return logger.intercept(chain)
    }
}

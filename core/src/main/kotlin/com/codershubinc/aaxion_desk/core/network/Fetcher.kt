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
 * Selective HTTP logging interceptor that logs only concise request/status summaries
 * ([HttpLoggingInterceptor.Level.BASIC], with Authorization headers redacted) for REST endpoints,
 * never printing response/request body payloads, and silences noisy binary/chunk/artwork transfers.
 */
class SelectiveHttpLoggingInterceptor(
    logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT
) : Interceptor {
    private val basicLogger = HttpLoggingInterceptor(logger).apply {
        level = HttpLoggingInterceptor.Level.BASIC
        redactHeader("Authorization")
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

        return if (isFileUpload || isBinaryDownload) {
            chain.proceed(request)
        } else {
            basicLogger.intercept(chain)
        }
    }
}

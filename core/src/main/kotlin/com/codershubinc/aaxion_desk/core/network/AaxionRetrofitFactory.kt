package com.codershubinc.aaxion_desk.core.network

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Provides cached [Retrofit] and [ApiService] instances per normalized server base URL.
 */
object AaxionRetrofitFactory {

    private val gson: Gson by lazy {
        GsonBuilder().create()
    }

    private val apiServices = ConcurrentHashMap<String, ApiService>()

    fun normalizeBaseUrl(serverUri: String): String {
        val trimmed = serverUri.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun getApiService(
        serverUri: String,
        client: OkHttpClient = HttpClientFactory.apiClient
    ): ApiService {
        val normalized = normalizeBaseUrl(serverUri)
        require(normalized.isNotBlank()) { "Server URI must not be blank" }
        return if (client === HttpClientFactory.apiClient) {
            apiServices.getOrPut(normalized) {
                createApiService(normalized, client)
            }
        } else {
            createApiService(normalized, client)
        }
    }

    fun createApiService(baseUrl: String, client: OkHttpClient): ApiService {
        val clean = normalizeBaseUrl(baseUrl)
        return Retrofit.Builder()
            .baseUrl("$clean/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ApiService::class.java)
    }

    fun clearCache() {
        apiServices.clear()
    }
}

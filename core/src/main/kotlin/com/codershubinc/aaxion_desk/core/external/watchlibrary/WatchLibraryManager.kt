package com.codershubinc.aaxion_desk.core.external.watchlibrary

import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Pure JVM Watch Library controller: manages settings/blocklist, checks existing entries,
 * and dispatches manual or automated scrobbles.
 */
class WatchLibraryManager(
    private val preferencesStore: PreferencesStore
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun getBaseUrl(): String =
        preferencesStore.current.watchLibraryBaseUrl.trim().ifBlank { ApiEndpoints.WATCH_LIBRARY.DEFAULT_BASE_URL }

    fun getApiKey(): String = preferencesStore.current.watchLibraryApiKey.trim()

    fun isConfigured(): Boolean = preferencesStore.isWatchLibraryConfigured()

    fun isNeverAdd(imdbId: String?, title: String?): Boolean =
        preferencesStore.isNeverAddToWatchLibrary(imdbId, title)

    fun setNeverAdd(imdbId: String?, title: String?, neverAdd: Boolean) {
        preferencesStore.setNeverAddToWatchLibrary(imdbId, title, neverAdd)
    }

    suspend fun checkMediaExists(identifier: String): WatchLibraryResult<WatchLibraryItem?> = withContext(Dispatchers.IO) {
        val cleanIdentifier = identifier.trim()
        if (cleanIdentifier.isBlank()) return@withContext WatchLibraryResult.Success(null)

        val baseUrl = getBaseUrl()
        val apiKey = getApiKey()
        val encoded = URLEncoder.encode(cleanIdentifier, StandardCharsets.UTF_8.toString()).replace("+", "%20")
        val fullUrl = ApiEndpoints.url(baseUrl, "${ApiEndpoints.WATCH_LIBRARY.IMDB_CHECK}$encoded")
        val cleanKey = if (apiKey.startsWith("Bearer ", ignoreCase = true)) apiKey.substring(7).trim() else apiKey

        val builder = Request.Builder().url(fullUrl).get()
        if (cleanKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $cleanKey")
            builder.header("x-api-key", cleanKey)
        }

        try {
            httpClient.newCall(builder.build()).execute().use { response ->
                if (response.code == 404) return@withContext WatchLibraryResult.Success(null)
                if (!response.isSuccessful) {
                    return@withContext WatchLibraryResult.Error("HTTP ${response.code}: ${response.message}")
                }
                val bodyStr = response.body?.string() ?: return@withContext WatchLibraryResult.Success(null)
                val json = JsonParser.parseString(bodyStr).asJsonObject
                if (json.get("success")?.asBoolean == true) {
                    val itemObj = json.getAsJsonObject("item")
                    if (itemObj != null) {
                        val progressObj = itemObj.getAsJsonObject("progress")
                        return@withContext WatchLibraryResult.Success(
                            WatchLibraryItem(
                                id = itemObj.optStr("id"),
                                title = itemObj.optStr("title"),
                                imdbId = itemObj.optStr("imdbId").ifBlank { null },
                                tmdbId = itemObj.optStr("tmdbId").ifBlank { null },
                                type = itemObj.optStr("type", "movie"),
                                status = itemObj.optStr("status", "completed"),
                                season = progressObj?.optInt("season") ?: itemObj.optInt("season"),
                                episode = progressObj?.optInt("episode") ?: itemObj.optInt("episode"),
                                rating = itemObj.optDouble("rating"),
                                totalSeasons = itemObj.optInt("totalSeasons"),
                                totalEpisodes = itemObj.optInt("totalEpisodes")
                            )
                        )
                    }
                }
                WatchLibraryResult.Success(null)
            }
        } catch (e: Exception) {
            WatchLibraryResult.Error(e.message ?: "Watch Library connection failed")
        }
    }

    suspend fun scrobble(
        imdbId: String,
        type: String,
        title: String? = null,
        season: Int? = null,
        episode: Int? = null,
        tmdbId: String? = null,
        rating: Double? = null,
        status: String? = null
    ): WatchLibraryResult<WatchLibraryItem> = withContext(Dispatchers.IO) {
        val baseUrl = getBaseUrl()
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return@withContext WatchLibraryResult.Error("Watch Library API key is not configured in Settings")
        }
        val cleanKey = if (apiKey.startsWith("Bearer ", ignoreCase = true)) apiKey.substring(7).trim() else apiKey
        val isSeries = type.equals("series", ignoreCase = true)
        val effectiveStatus = status ?: if (isSeries) "watching" else "completed"

        val payload = JsonObject().apply {
            addProperty("imdbId", imdbId)
            if (!tmdbId.isNullOrBlank()) addProperty("tmdbId", tmdbId)
            if (!title.isNullOrBlank()) addProperty("title", title)
            if (isSeries) {
                addProperty("season", season ?: 1)
                addProperty("episode", episode ?: 1)
                addProperty("status", effectiveStatus)
            } else {
                addProperty("status", effectiveStatus)
                if (rating != null && rating > 0.0) addProperty("rating", rating)
            }
        }

        val req = Request.Builder()
            .url(ApiEndpoints.url(baseUrl, ApiEndpoints.WATCH_LIBRARY.SCROBBLE))
            .header("Authorization", "Bearer $cleanKey")
            .header("x-api-key", cleanKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    val obj = if (body.isNotBlank()) JsonParser.parseString(body).asJsonObject else JsonObject()
                    val itemObj = obj.getAsJsonObject("item")
                    val progressObj = itemObj?.getAsJsonObject("progress")
                    WatchLibraryResult.Success(
                        WatchLibraryItem(
                            id = itemObj?.optStr("id").orEmpty(),
                            title = itemObj?.optStr("title")?.ifBlank { title ?: "" } ?: (title ?: ""),
                            imdbId = itemObj?.optStr("imdbId")?.ifBlank { imdbId } ?: imdbId,
                            tmdbId = itemObj?.optStr("tmdbId")?.ifBlank { tmdbId } ?: tmdbId,
                            type = itemObj?.optStr("type", if (isSeries) "series" else "movie")
                                ?: if (isSeries) "series" else "movie",
                            status = itemObj?.optStr("status", effectiveStatus) ?: effectiveStatus,
                            season = progressObj?.optInt("season") ?: season,
                            episode = progressObj?.optInt("episode") ?: episode,
                            rating = rating
                        )
                    )
                } else {
                    val errMsg = runCatching {
                        val obj = JsonParser.parseString(body).asJsonObject
                        obj.optStr("message").ifBlank { obj.optStr("error", "HTTP ${res.code}") }
                    }.getOrDefault("HTTP ${res.code}: ${res.message}")
                    WatchLibraryResult.Error(errMsg)
                }
            }
        } catch (e: Exception) {
            WatchLibraryResult.Error(e.message ?: "Scrobble connection failed")
        }
    }

    private fun JsonObject.optStr(key: String, default: String = ""): String =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString ?: default

    private fun JsonObject.optInt(key: String): Int? =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() }?.takeIf { it > 0 }

    private fun JsonObject.optDouble(key: String): Double? =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.let { runCatching { it.asDouble }.getOrNull() }
}

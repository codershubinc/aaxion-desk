package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.ParsedMediaInfo
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.util.Collections

data class OmdbSearchResult(
    val imdbId: String,
    val title: String,
    val year: String,
    val type: String,
    val posterUrl: String
) {
    val hasPoster: Boolean
        get() = posterUrl.isNotBlank() && posterUrl != "N/A"
}

/**
 * Pure JVM OMDB API client backed by [OmdbMetadataCacheDb] and [PreferencesStore].
 */
class OmdbClient(
    private val preferencesStore: PreferencesStore,
    private val cacheDb: OmdbMetadataCacheDb
) {
    companion object {
        const val DEFAULT_OMDB_KEY = "f6251cd"
        private val IMDB_ID_REGEX = Regex("""(tt\d{7,9})""", RegexOption.IGNORE_CASE)

        fun extractImdbId(input: String): String? =
            IMDB_ID_REGEX.find(input.trim())?.groupValues?.getOrNull(1)?.lowercase()
    }

    private val attemptedPaths = Collections.synchronizedSet(mutableSetOf<String>())

    fun getCachedForMedia(info: ParsedMediaInfo, rawPath: String): OmdbMediaItem? =
        cacheDb.getForMedia(info, rawPath)

    fun getApiKey(): String {
        val key = preferencesStore.current.omdbApiKey.trim()
        return if (key.isBlank() || key == "b9a5e69d") DEFAULT_OMDB_KEY else key
    }

    suspend fun fetchMovieMetadata(
        fileName: String,
        rawPath: String,
        isSeries: Boolean = false,
        forceRefresh: Boolean = false
    ): OmdbMediaItem? = fetchMetadata(
        info = MediaTitleParser.parse(fileName, isSeriesHint = isSeries),
        rawPath = rawPath,
        forceRefresh = forceRefresh
    )

    suspend fun fetchMetadata(
        info: ParsedMediaInfo,
        rawPath: String,
        forceRefresh: Boolean = false
    ): OmdbMediaItem? = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cacheDb.getForMedia(info, rawPath)?.let { existing ->
                return@withContext if (existing.isNotFound) null else existing
            }
            if (attemptedPaths.contains(rawPath)) return@withContext null
        }

        val apiKey = getApiKey()
        if (apiKey.isBlank()) return@withContext null

        attemptedPaths.add(rawPath)
        val item = resolveMetadata(apiKey, info, rawPath)
        if (item != null) {
            cacheDb.put(item)
            if (info.isSeries && info.seriesKey != item.queryKey) {
                cacheDb.put(item.copy(queryKey = info.seriesKey))
            }
            info.seasonKey?.takeIf { it != item.queryKey }?.let { sk ->
                cacheDb.put(item.copy(queryKey = sk))
            }
            item
        } else {
            cacheDb.put(
                OmdbMediaItem(
                    queryKey = info.queryKey,
                    rawPath = rawPath,
                    imdbId = "NOT_FOUND",
                    title = info.cleanTitle,
                    year = info.year ?: "",
                    type = if (info.isSeries) "series" else "movie",
                    posterUrl = "NOT_FOUND"
                )
            )
            null
        }
    }

    suspend fun syncDirectory(files: List<FileItem>, dirType: DirectoryMediaType) = withContext(Dispatchers.IO) {
        if (dirType == DirectoryMediaType.NONE || files.isEmpty()) return@withContext
        val isSeries = dirType == DirectoryMediaType.SERIES
        val eligible = files.filter { file ->
            file.isVideo || (file.isDir && isSeries && MediaTitleParser.parse(file.name, isSeriesHint = true).isSeries)
        }
        val semaphore = Semaphore(4)
        eligible.map { file ->
            async {
                semaphore.withPermit {
                    fetchMovieMetadata(file.name, file.rawPath, isSeries = isSeries)
                }
            }
        }.awaitAll()
    }

    suspend fun searchMovies(
        query: String,
        year: String? = null,
        type: String? = null
    ): List<OmdbSearchResult> = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        val urlBuilder = "https://www.omdbapi.com/".toHttpUrlOrNull()?.newBuilder() ?: return@withContext emptyList()
        urlBuilder.addQueryParameter("apikey", apiKey)
        urlBuilder.addQueryParameter("s", query.trim())
        if (!year.isNullOrBlank()) urlBuilder.addQueryParameter("y", year.trim())
        if (!type.isNullOrBlank()) urlBuilder.addQueryParameter("type", type.trim())

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        runCatching {
            HttpClientFactory.baseClient.newCall(req).execute().use { res ->
                val body = res.body?.string() ?: return@use emptyList()
                val obj = JsonParser.parseString(body).asJsonObject
                if (!obj.get("Response")?.asString.equals("True", ignoreCase = true)) return@use emptyList()
                val arr = obj.getAsJsonArray("Search") ?: return@use emptyList()
                arr.mapNotNull { el ->
                    val o = el.asJsonObject
                    val imdbId = o.get("imdbID")?.asString.orEmpty()
                    val title = o.get("Title")?.asString.orEmpty()
                    if (imdbId.isBlank() || title.isBlank()) null
                    else OmdbSearchResult(
                        imdbId = imdbId,
                        title = title,
                        year = o.get("Year")?.asString.orEmpty(),
                        type = o.get("Type")?.asString.orEmpty(),
                        posterUrl = o.get("Poster")?.asString.orEmpty()
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun lookupByImdbId(
        imdbId: String,
        rawPath: String,
        fallbackQueryKey: String? = null
    ): OmdbMediaItem? = withContext(Dispatchers.IO) {
        val cleanId = extractImdbId(imdbId) ?: return@withContext null
        val apiKey = getApiKey()
        val url = "https://www.omdbapi.com/".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("apikey", apiKey)
            ?.addQueryParameter("i", cleanId)
            ?.build() ?: return@withContext null
        val req = Request.Builder().url(url).get().build()
        runCatching {
            HttpClientFactory.baseClient.newCall(req).execute().use { res ->
                val body = res.body?.string() ?: return@use null
                parseOmdbObject(body, fallbackQueryKey ?: rawPath, rawPath)
            }
        }.getOrNull()?.also { item ->
            cacheDb.put(item)
        }
    }

    private fun resolveMetadata(apiKey: String, info: ParsedMediaInfo, rawPath: String): OmdbMediaItem? {
        val candidates = info.getCandidateTitles()
        var bestWithoutPoster: OmdbMediaItem? = null
        for (cand in candidates) {
            val item = executeQuery(apiKey, cand, null, info.isSeries, info.queryKey, rawPath)
            if (item != null) {
                if (item.hasPoster) return item
                if (bestWithoutPoster == null) bestWithoutPoster = item
            }
        }
        if (!info.year.isNullOrBlank() && !info.isSeries) {
            val primaryCand = candidates.firstOrNull() ?: info.cleanTitle
            val item = executeQuery(apiKey, primaryCand, info.year, false, info.queryKey, rawPath)
            if (item != null && item.hasPoster) return item
        }
        return bestWithoutPoster
    }

    private fun executeQuery(
        apiKey: String,
        title: String,
        year: String?,
        isSeries: Boolean,
        queryKey: String,
        rawPath: String
    ): OmdbMediaItem? {
        val urlBuilder = "https://www.omdbapi.com/".toHttpUrlOrNull()?.newBuilder() ?: return null
        urlBuilder.addQueryParameter("apikey", apiKey)
        urlBuilder.addQueryParameter("t", title)
        if (!year.isNullOrBlank()) urlBuilder.addQueryParameter("y", year)
        if (isSeries) urlBuilder.addQueryParameter("type", "series")

        val request = Request.Builder().url(urlBuilder.build()).get().build()
        return try {
            HttpClientFactory.baseClient.newCall(request).execute().use { res ->
                val body = res.body?.string() ?: return null
                parseOmdbObject(body, queryKey, rawPath)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseOmdbObject(body: String, queryKey: String, rawPath: String): OmdbMediaItem? {
        val json = JsonParser.parseString(body).asJsonObject
        if (!json.get("Response")?.asString.equals("True", ignoreCase = true)) return null
        return OmdbMediaItem(
            queryKey = queryKey,
            rawPath = rawPath,
            imdbId = json.get("imdbID")?.asString.orEmpty(),
            title = json.get("Title")?.asString.orEmpty(),
            year = json.get("Year")?.asString.orEmpty(),
            type = json.get("Type")?.asString ?: "movie",
            posterUrl = json.get("Poster")?.asString.orEmpty(),
            plot = json.get("Plot")?.asString.orEmpty(),
            genre = json.get("Genre")?.asString.orEmpty(),
            rating = json.get("imdbRating")?.asString.orEmpty(),
            runtime = json.get("Runtime")?.asString.orEmpty(),
            director = json.get("Director")?.asString.orEmpty(),
            actors = json.get("Actors")?.asString.orEmpty(),
            lastUpdatedTs = System.currentTimeMillis()
        )
    }
}

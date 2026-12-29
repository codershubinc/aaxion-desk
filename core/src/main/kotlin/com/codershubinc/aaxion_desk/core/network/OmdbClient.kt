package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.ParsedMediaInfo
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.IMDbCacheResponseDto
import com.codershubinc.aaxion_desk.core.model.IMDbCustomCacheRequestDto
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import retrofit2.Response
import java.util.Collections
import java.util.Locale

enum class ServerImdbStatus {
    UNKNOWN,
    ACTIVE,
    KEY_NOT_CONFIGURED,
    AUTH_REQUIRED,
    ERROR
}

sealed class ServerImdbResult {
    data class Success(val item: OmdbMediaItem, val cachedOnServer: Boolean) : ServerImdbResult()
    data class NotFound(val message: String) : ServerImdbResult()
    data class NotConfigured(val message: String) : ServerImdbResult()
    data class AuthError(val message: String) : ServerImdbResult()
    data class Failure(val message: String) : ServerImdbResult()

    val itemOrNull: OmdbMediaItem?
        get() = (this as? Success)?.item

    val errorMessageOrNull: String?
        get() = when (this) {
            is Success -> null
            is NotFound -> message
            is NotConfigured -> message
            is AuthError -> message
            is Failure -> message
        }
}

/**
 * Pure JVM IMDb / OMDb cache client backed by Aaxion Server's `/api/v1/imdb/cache` and
 * `/api/v1/imdb/cache/custom` endpoints, with local SQLite persistence in [OmdbMetadataCacheDb].
 */
class OmdbClient(
    private val preferencesStore: PreferencesStore,
    private val cacheDb: OmdbMetadataCacheDb,
    private val tokenManager: TokenManager? = null
) {
    companion object {
        private val IMDB_ID_REGEX = Regex("""(tt\d{5,12})""", RegexOption.IGNORE_CASE)

        fun extractImdbId(input: String): String? {
            val trimmed = input.trim()
            val match = IMDB_ID_REGEX.find(trimmed)
            if (match != null) {
                return match.value.lowercase(Locale.US)
            }
            if (trimmed.all { it.isDigit() } && trimmed.length in 6..9) {
                return "tt$trimmed"
            }
            return null
        }

        internal fun resolveCacheFilename(
            fileName: String?,
            rawPath: String,
            fallbackTitle: String
        ): String {
            return fileName?.trim()?.takeIf { it.isNotBlank() }
                ?: rawPath.substringAfterLast('/').trim().takeIf { it.isNotBlank() }
                ?: fallbackTitle.trim().ifBlank { "unknown_media" }
        }

        internal fun customCacheKey(rawPath: String, fallbackFilename: String = ""): String {
            val identity = rawPath.trim().ifBlank { fallbackFilename.trim() }.lowercase(Locale.US)
            return "custom:$identity"
        }

        fun normalizeServerType(type: String?): String? =
            when (type?.trim()?.lowercase(Locale.US)) {
                "movie", "series", "episode" -> type.trim().lowercase(Locale.US)
                else -> null
            }

        fun isValidPosterUrlInput(url: String): Boolean {
            val trimmed = url.trim()
            if (trimmed.isEmpty() || trimmed.equals("N/A", ignoreCase = true)) return true
            val lower = trimmed.lowercase(Locale.US)
            return lower.startsWith("http://") || lower.startsWith("https://")
        }

        internal fun extractErrorMessage(response: Response<*>): String {
            val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty().trim()
            if (raw.isNotBlank()) {
                runCatching {
                    val elem = JsonParser.parseString(raw)
                    if (elem.isJsonObject) {
                        val msg = elem.asJsonObject.get("error")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                        if (msg.isNotBlank()) return msg
                    }
                }
                return raw.take(180)
            }
            return response.message().orEmpty()
        }
    }

    private val attemptedPaths = Collections.synchronizedSet(mutableSetOf<String>())
    private val _serverStatus = MutableStateFlow(ServerImdbStatus.UNKNOWN)
    val serverStatus: StateFlow<ServerImdbStatus> = _serverStatus.asStateFlow()

    fun clearLocalAttemptTracking() {
        attemptedPaths.clear()
    }

    fun getCachedForMedia(info: ParsedMediaInfo, rawPath: String): OmdbMediaItem? =
        cacheDb.getForMedia(info, rawPath)

    suspend fun fetchMovieMetadata(
        fileName: String,
        rawPath: String,
        isSeries: Boolean = false,
        forceRefresh: Boolean = false
    ): OmdbMediaItem? = fetchMovieMetadataResult(
        fileName = fileName,
        rawPath = rawPath,
        isSeries = isSeries,
        forceRefresh = forceRefresh
    ).itemOrNull

    suspend fun fetchMovieMetadataResult(
        fileName: String,
        rawPath: String,
        isSeries: Boolean = false,
        forceRefresh: Boolean = false
    ): ServerImdbResult = fetchMetadataResult(
        info = MediaTitleParser.parse(fileName, isSeriesHint = isSeries),
        rawPath = rawPath,
        fileName = fileName,
        forceRefresh = forceRefresh
    )

    suspend fun fetchMetadata(
        info: ParsedMediaInfo,
        rawPath: String,
        forceRefresh: Boolean = false,
        fileName: String? = null
    ): OmdbMediaItem? = fetchMetadataResult(
        info = info,
        rawPath = rawPath,
        fileName = fileName,
        forceRefresh = forceRefresh
    ).itemOrNull

    suspend fun fetchMetadataResult(
        info: ParsedMediaInfo,
        rawPath: String,
        fileName: String? = null,
        forceRefresh: Boolean = false
    ): ServerImdbResult = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cacheDb.getForMedia(info, rawPath)?.let { existing ->
                return@withContext if (existing.isNotFound) {
                    ServerImdbResult.NotFound("No match cached locally")
                } else {
                    ServerImdbResult.Success(existing, cachedOnServer = true)
                }
            }
            if (attemptedPaths.contains(rawPath)) {
                return@withContext ServerImdbResult.NotFound("Already attempted")
            }
        }

        val exactFilename = resolveCacheFilename(fileName ?: info.rawName, rawPath, info.cleanTitle)
        attemptedPaths.add(rawPath)

        val result = resolveFromServerCandidates(
            info = info,
            rawPath = rawPath,
            exactFilename = exactFilename,
            refresh = forceRefresh
        )

        persistFetchOutcome(info = info, rawPath = rawPath, result = result, cacheNotFoundSentinel = true)
        result
    }

    suspend fun syncDirectory(files: List<FileItem>, dirType: DirectoryMediaType) = withContext(Dispatchers.IO) {
        if (dirType == DirectoryMediaType.NONE || files.isEmpty()) return@withContext
        val isSeries = dirType == DirectoryMediaType.SERIES
        val eligible = files.filter { file ->
            file.isVideo || (file.isDir && isSeries && MediaTitleParser.parse(file.name, isSeriesHint = true).isSeries)
        }
        for (file in eligible) {
            val info = MediaTitleParser.parse(file.name, isSeriesHint = isSeries)
            if (cacheDb.getForMedia(info, file.rawPath) == null) {
                val res = fetchMetadataResult(info = info, rawPath = file.rawPath, fileName = file.name)
                if (res is ServerImdbResult.NotConfigured || res is ServerImdbResult.AuthError) {
                    break
                }
            }
        }
    }

    suspend fun lookupByImdbId(
        imdbId: String,
        rawPath: String,
        fallbackQueryKey: String? = null,
        fileName: String? = null,
        titleHint: String? = null
    ): OmdbMediaItem? = lookupByImdbIdResult(
        imdbId = imdbId,
        rawPath = rawPath,
        fileName = fileName,
        titleHint = titleHint
    ).itemOrNull

    suspend fun lookupByImdbIdResult(
        imdbId: String,
        rawPath: String,
        fileName: String? = null,
        titleHint: String? = null
    ): ServerImdbResult = withContext(Dispatchers.IO) {
        val cleanId = extractImdbId(imdbId)
            ?: return@withContext ServerImdbResult.Failure("Invalid IMDb ID format (expected tt followed by 5–12 digits)")

        val exactFilename = resolveCacheFilename(fileName, rawPath, cleanId)
        val result = executeCustomImdbSave(
            filename = exactFilename,
            imdbId = cleanId,
            title = titleHint?.trim()?.takeIf { it.isNotBlank() },
            rawPath = rawPath
        )

        if (result is ServerImdbResult.Success) {
            val customItem = result.item.copy(
                queryKey = customCacheKey(rawPath, exactFilename),
                rawPath = rawPath,
                isCustom = true
            )
            cacheDb.delete(rawPath)
            cacheDb.put(customItem)
            attemptedPaths.add(rawPath)
            return@withContext ServerImdbResult.Success(customItem, result.cachedOnServer)
        }
        result
    }

    suspend fun fetchByCustomQueryResult(
        query: String,
        year: String? = null,
        isSeries: Boolean = false,
        rawPath: String,
        queryKey: String = "",
        fileName: String? = null,
        explicitType: String? = null
    ): ServerImdbResult = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        val possibleId = extractImdbId(trimmedQuery)
        if (possibleId != null) {
            return@withContext lookupByImdbIdResult(
                imdbId = possibleId,
                rawPath = rawPath,
                fileName = fileName
            )
        }

        val exactFilename = resolveCacheFilename(fileName, rawPath, trimmedQuery)
        val effectiveType = normalizeServerType(explicitType) ?: if (isSeries) "series" else null
        val targetKey = queryKey.ifBlank { trimmedQuery.lowercase(Locale.US) }

        val result = executeServerCacheLookup(
            title = trimmedQuery,
            filename = exactFilename,
            year = year?.trim()?.takeIf { it.isNotBlank() },
            type = effectiveType,
            refresh = true,
            queryKey = targetKey,
            rawPath = rawPath
        )

        if (result is ServerImdbResult.Success) {
            val savedItem = result.item.copy(
                queryKey = targetKey,
                rawPath = rawPath
            )
            cacheDb.delete(rawPath)
            cacheDb.put(savedItem)
            attemptedPaths.add(rawPath)
            return@withContext ServerImdbResult.Success(savedItem, result.cachedOnServer)
        }
        result
    }

    suspend fun saveCustomManualMetadataResult(
        fileName: String?,
        rawPath: String,
        title: String,
        year: String = "",
        type: String = "movie",
        posterUrl: String = "",
        imdbId: String = "",
        rating: String = "",
        runtime: String = "",
        genre: String = "",
        director: String = "",
        actors: String = "",
        plot: String = "",
        rated: String = ""
    ): ServerImdbResult = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            return@withContext ServerImdbResult.Failure("Title is required for custom IMDb metadata")
        }
        val cleanPoster = posterUrl.trim()
        if (!isValidPosterUrlInput(cleanPoster)) {
            return@withContext ServerImdbResult.Failure("Poster URL must start with http:// or https://")
        }
        val rawImdb = imdbId.trim()
        val normalizedImdb = if (rawImdb.isBlank()) {
            ""
        } else {
            extractImdbId(rawImdb)
                ?: return@withContext ServerImdbResult.Failure("Invalid IMDb ID format (expected tt followed by 5–12 digits)")
        }
        val normalizedType = normalizeServerType(type) ?: "movie"
        val exactFilename = resolveCacheFilename(fileName, rawPath, cleanTitle)

        val serverUri = resolveActiveServerUri()
        if (serverUri.isBlank()) {
            return@withContext ServerImdbResult.Failure("No active Aaxion server connected")
        }

        val reqBody = IMDbCustomCacheRequestDto(
            filename = exactFilename,
            title = cleanTitle,
            imdbId = normalizedImdb.ifBlank { null },
            year = year.trim().ifBlank { null },
            type = normalizedType,
            poster = cleanPoster.ifBlank { null },
            plot = plot.trim().ifBlank { null },
            genre = genre.trim().ifBlank { null },
            director = director.trim().ifBlank { null },
            actors = actors.trim().ifBlank { null },
            runtime = runtime.trim().ifBlank { null },
            imdbRating = rating.trim().ifBlank { null },
            rated = rated.trim().ifBlank { null },
            manual = true
        )

        val result = try {
            val response = executeWithAuthRetry(serverUri) { service, authToken ->
                service.saveCustomImdbCache(
                    body = reqBody,
                    token = if (authToken.isNotBlank()) "Bearer $authToken" else ""
                )
            }
            mapServerResponse(
                response = response,
                queryKey = customCacheKey(rawPath, exactFilename),
                rawPath = rawPath,
                serverBaseUrl = serverUri
            )
        } catch (e: Exception) {
            ServerImdbResult.Failure(e.localizedMessage ?: "Failed to save custom IMDb info")
        }

        if (result is ServerImdbResult.Success) {
            val customItem = result.item.copy(
                queryKey = customCacheKey(rawPath, exactFilename),
                rawPath = rawPath,
                isCustom = true
            )
            cacheDb.delete(rawPath)
            cacheDb.put(customItem)
            attemptedPaths.add(rawPath)
            return@withContext ServerImdbResult.Success(customItem, result.cachedOnServer)
        }
        result
    }

    suspend fun unlinkMetadata(
        rawPath: String,
        queryKey: String? = null
    ) = withContext(Dispatchers.IO) {
        attemptedPaths.remove(rawPath)
        cacheDb.delete(rawPath, customCacheKey(rawPath))
        if (!queryKey.isNullOrBlank()) {
            cacheDb.delete(rawPath, queryKey)
        }
    }

    private suspend fun resolveFromServerCandidates(
        info: ParsedMediaInfo,
        rawPath: String,
        exactFilename: String,
        refresh: Boolean
    ): ServerImdbResult {
        val candidates = info.getCandidateTitles().distinct().ifEmpty { listOf(info.cleanTitle) }
        val mediaType = if (info.isSeries) "series" else null
        var bestWithoutPoster: ServerImdbResult.Success? = null

        if (!info.year.isNullOrBlank() && !info.isSeries) {
            val res = executeServerCacheLookup(
                title = candidates.first(),
                filename = exactFilename,
                year = info.year,
                type = mediaType,
                refresh = refresh,
                queryKey = info.queryKey,
                rawPath = rawPath
            )
            when (res) {
                is ServerImdbResult.Success -> if (res.item.hasPoster) return res else bestWithoutPoster = res
                is ServerImdbResult.NotConfigured,
                is ServerImdbResult.AuthError,
                is ServerImdbResult.Failure -> return res
                is ServerImdbResult.NotFound -> Unit
            }
        }

        var lastNotFound = ServerImdbResult.NotFound("No match found")
        for ((index, cand) in candidates.withIndex()) {
            val res = executeServerCacheLookup(
                title = cand,
                filename = exactFilename,
                year = null,
                type = mediaType,
                refresh = refresh && index == 0,
                queryKey = info.queryKey,
                rawPath = rawPath
            )
            when (res) {
                is ServerImdbResult.Success -> {
                    if (res.item.hasPoster) return res
                    if (bestWithoutPoster == null) bestWithoutPoster = res
                }
                is ServerImdbResult.NotConfigured,
                is ServerImdbResult.AuthError,
                is ServerImdbResult.Failure -> return res
                is ServerImdbResult.NotFound -> lastNotFound = res
            }
        }

        return bestWithoutPoster ?: lastNotFound
    }

    private fun persistFetchOutcome(
        info: ParsedMediaInfo,
        rawPath: String,
        result: ServerImdbResult,
        cacheNotFoundSentinel: Boolean
    ) {
        when (result) {
            is ServerImdbResult.Success -> {
                val item = result.item
                if (item.isCustom) {
                    val customItem = item.copy(
                        queryKey = customCacheKey(rawPath, item.title),
                        rawPath = rawPath
                    )
                    cacheDb.delete(rawPath)
                    cacheDb.put(customItem)
                } else {
                    cacheDb.delete(rawPath, customCacheKey(rawPath))
                    cacheDb.put(item)
                    if (info.isSeries && info.seriesKey != item.queryKey) {
                        cacheDb.put(item.copy(queryKey = info.seriesKey))
                    }
                    val seasonKey = info.seasonKey
                    if (seasonKey != null && seasonKey != item.queryKey) {
                        cacheDb.put(item.copy(queryKey = seasonKey))
                    }
                }
            }
            is ServerImdbResult.NotFound -> {
                if (cacheNotFoundSentinel) {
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
                }
            }
            else -> Unit
        }
    }

    private fun resolveActiveServerUri(): String =
        tokenManager?.getServerUri()?.takeIf { it.isNotBlank() }
            ?: preferencesStore.current.serverUri.trim().trimEnd('/')

    private fun resolveActiveAccessToken(): String =
        tokenManager?.getAccessToken()?.takeIf { it.isNotBlank() }
            ?: HttpClientFactory.currentTokenProvider?.invoke()?.trim().orEmpty()

    private suspend fun executeWithAuthRetry(
        serverUri: String,
        block: suspend (ApiService, String) -> Response<IMDbCacheResponseDto>
    ): Response<IMDbCacheResponseDto> {
        val service = Fetcher.getInstance().getService(serverUri)
        val token = resolveActiveAccessToken()
        var response = block(service, token)
        if (response.code() == 401) {
            val refreshed = HttpClientFactory.currentRefreshAction?.invoke(serverUri) == true
            if (refreshed) {
                val nextToken = resolveActiveAccessToken()
                if (nextToken.isNotBlank()) {
                    response = block(service, nextToken)
                }
            }
        }
        return response
    }

    private suspend fun executeServerCacheLookup(
        title: String,
        filename: String,
        year: String?,
        type: String?,
        refresh: Boolean,
        queryKey: String,
        rawPath: String
    ): ServerImdbResult {
        val serverUri = resolveActiveServerUri()
        if (serverUri.isBlank()) {
            return ServerImdbResult.Failure("No active Aaxion server connected")
        }

        return try {
            val response = executeWithAuthRetry(serverUri) { service, authToken ->
                service.getImdbCache(
                    title = title,
                    filename = filename,
                    year = year?.takeIf { it.isNotBlank() },
                    type = normalizeServerType(type),
                    refresh = if (refresh) true else null,
                    token = if (authToken.isNotBlank()) "Bearer $authToken" else ""
                )
            }
            mapServerResponse(
                response = response,
                queryKey = queryKey,
                rawPath = rawPath,
                serverBaseUrl = serverUri
            )
        } catch (e: Exception) {
            ServerImdbResult.Failure(e.localizedMessage ?: "Failed to reach server IMDb cache")
        }
    }

    private suspend fun executeCustomImdbSave(
        filename: String,
        imdbId: String,
        title: String?,
        rawPath: String
    ): ServerImdbResult {
        val serverUri = resolveActiveServerUri()
        if (serverUri.isBlank()) {
            return ServerImdbResult.Failure("No active Aaxion server connected")
        }

        return try {
            val reqBody = IMDbCustomCacheRequestDto(
                filename = filename,
                title = title,
                imdbId = imdbId
            )
            val response = executeWithAuthRetry(serverUri) { service, authToken ->
                service.saveCustomImdbCache(
                    body = reqBody,
                    token = if (authToken.isNotBlank()) "Bearer $authToken" else ""
                )
            }
            mapServerResponse(
                response = response,
                queryKey = customCacheKey(rawPath, filename),
                rawPath = rawPath,
                serverBaseUrl = serverUri
            )
        } catch (e: Exception) {
            ServerImdbResult.Failure(e.localizedMessage ?: "Failed to save custom IMDb override")
        }
    }

    internal fun mapServerResponse(
        response: Response<IMDbCacheResponseDto>,
        queryKey: String,
        rawPath: String,
        serverBaseUrl: String = ""
    ): ServerImdbResult {
        if (response.isSuccessful) {
            val body = response.body()
            val entry = body?.data
            if (entry != null && (entry.title.isNotBlank() || entry.imdbId.isNotBlank())) {
                _serverStatus.value = ServerImdbStatus.ACTIVE
                val effectiveKey = if (entry.isCustom) customCacheKey(rawPath, entry.filename) else queryKey
                return ServerImdbResult.Success(
                    item = entry.toOmdbMediaItem(
                        queryKey = effectiveKey,
                        rawPath = rawPath,
                        serverBaseUrl = serverBaseUrl
                    ),
                    cachedOnServer = body.cached
                )
            }
            return ServerImdbResult.NotFound("Empty metadata payload returned by server")
        }

        val errMsg = extractErrorMessage(response)
        return when (response.code()) {
            404 -> {
                _serverStatus.value = ServerImdbStatus.ACTIVE
                ServerImdbResult.NotFound(errMsg.ifBlank { "No match found" })
            }
            503 -> {
                _serverStatus.value = ServerImdbStatus.KEY_NOT_CONFIGURED
                ServerImdbResult.NotConfigured(errMsg.ifBlank { "OMDB_API_KEY is not configured on the server" })
            }
            401, 403 -> {
                _serverStatus.value = ServerImdbStatus.AUTH_REQUIRED
                ServerImdbResult.AuthError(
                    ApiErrorFormatter.formatRetrofitError(
                        response = response,
                        fallbackMessage = "You don't have permission to access media metadata."
                    )
                )
            }
            else -> {
                _serverStatus.value = ServerImdbStatus.ERROR
                ServerImdbResult.Failure(
                    errMsg.ifBlank {
                        ApiErrorFormatter.formatHttpError(
                            code = response.code(),
                            rawBody = null,
                            fallbackMessage = "Failed to load media metadata."
                        )
                    }
                )
            }
        }
    }
}

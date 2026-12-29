package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.SavedServerProfile
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.model.ResolvedShareBaseUrls
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Centralized URL builder for file streaming, downloads, thumbnails, and preview endpoints.
 */
object AaxionUrlBuilder {
    fun cleanBaseUrl(baseUrl: String): String = baseUrl.trimEnd('/')

    fun encodePath(rawPath: String): String =
        try {
            URLEncoder.encode(rawPath, StandardCharsets.UTF_8.toString())
        } catch (_: Exception) {
            rawPath
        }

    /**
     * Produces a stable cache key for artwork/poster/image URLs that survives access-token
     * rotations (`?tkn=...` / `?token=...`) and LAN <-> Tunnel host failovers on `/api/v1/` paths.
     */
    fun canonicalImageCacheKey(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return ""
        if (clean.startsWith("file://", ignoreCase = true)) return clean
        val parsed = runCatching { URI(clean) }.getOrNull() ?: return clean
        val path = parsed.rawPath.orEmpty()
        val filteredQuery = parsed.rawQuery
            ?.split('&')
            ?.filter { param ->
                val name = param.substringBefore('=')
                name.isNotBlank() &&
                    !name.equals("tkn", ignoreCase = true) &&
                    !name.equals("token", ignoreCase = true) &&
                    !name.equals("auth", ignoreCase = true)
            }
            ?.sorted()
            ?.joinToString("&")
            .orEmpty()

        val prefix = if (path.startsWith("/api/v1/", ignoreCase = true)) {
            path
        } else {
            val scheme = parsed.scheme.orEmpty()
            val authority = parsed.rawAuthority.orEmpty()
            if (scheme.isNotBlank() && authority.isNotBlank()) "$scheme://$authority$path" else path
        }
        return if (filteredQuery.isNotEmpty()) "$prefix?$filteredQuery" else prefix
    }

    fun buildStreamUrl(baseUrl: String, rawPath: String, token: String): String {
        val base = ApiEndpoints.url(baseUrl, ApiEndpoints.FILES.STREAM)
        return "$base?path=${encodePath(rawPath)}&tkn=$token"
    }

    fun buildDownloadUrl(baseUrl: String, rawPath: String, token: String): String {
        val base = ApiEndpoints.url(baseUrl, ApiEndpoints.FILES.DOWNLOAD)
        return "$base?path=${encodePath(rawPath)}&tkn=$token"
    }

    fun buildThumbUrl(baseUrl: String, rawPath: String, token: String = ""): String {
        val base = ApiEndpoints.url(baseUrl, ApiEndpoints.IMAGES.THUMB)
        val encoded = encodePath(rawPath)
        return if (token.isNotEmpty()) "$base?path=$encoded&tkn=$token" else "$base?path=$encoded"
    }

    fun buildImageViewUrl(baseUrl: String, rawPath: String, token: String = ""): String {
        val base = ApiEndpoints.url(baseUrl, ApiEndpoints.IMAGES.VIEW)
        val encoded = encodePath(rawPath)
        return if (token.isNotEmpty()) "$base?path=$encoded&tkn=$token" else "$base?path=$encoded"
    }

    fun buildMusicStreamUrl(baseUrl: String, trackId: Long, token: String): String {
        val base = ApiEndpoints.url(baseUrl, ApiEndpoints.MUSIC.STREAM)
        return "$base?id=$trackId&tkn=$token"
    }

    fun buildMusicArtworkUrl(baseUrl: String, imagePath: String, token: String = ""): String {
        if (imagePath.isBlank()) return ""
        return buildImageViewUrl(baseUrl, imagePath, token)
    }

    fun buildMusicStatsArtworkUrl(baseUrl: String, songKey: String, token: String = ""): String {
        val cleanBase = cleanBaseUrl(baseUrl)
        val cleanKey = songKey.trim()
        if (cleanBase.isBlank() || cleanKey.isBlank()) return ""
        val endpoint = ApiEndpoints.url(cleanBase, "${ApiEndpoints.MUSIC_STATS.ARTWORK}/${encodePath(cleanKey)}")
        return if (token.isNotBlank()) "$endpoint?tkn=${encodePath(token)}" else endpoint
    }

    /**
     * Resolves the server's cached or YTM-fetched portrait URL for an artist from `/api/v1/music/stats/artist-image/{artistKey}`.
     */
    fun buildArtistImageUrl(
        baseUrl: String,
        artistName: String,
        artistKey: String = "",
        imageUrl: String = ""
    ): String {
        val cleanBase = cleanBaseUrl(baseUrl)
        val cleanImg = imageUrl.trim()
        if (cleanImg.startsWith("http://", ignoreCase = true) || cleanImg.startsWith("https://", ignoreCase = true)) {
            return cleanImg
        }
        if (cleanBase.isBlank()) return ""
        if (cleanImg.isNotBlank()) {
            val rel = if (cleanImg.startsWith("/")) cleanImg else "/$cleanImg"
            return "$cleanBase$rel"
        }
        val cleanArtist = artistName.trim()
        val resolvedKey = artistKey.trim().ifBlank { SongKeyHelper.canonicalArtistKey(cleanArtist) }
        if (resolvedKey.isBlank()) return ""
        val endpoint = "${ApiEndpoints.url(cleanBase, ApiEndpoints.MUSIC_STATS.ARTIST_IMAGE)}/${encodePath(resolvedKey)}"
        return if (cleanArtist.isNotBlank()) "$endpoint?name=${encodePath(cleanArtist)}" else endpoint
    }

    /**
     * Builds the public one-time share download URL from a `/api/v1/share/temp/request` response.
     */
    fun buildTempShareUrl(baseUrl: String, shareToken: String, shareLink: String = ""): String {
        val cleanBase = AaxionRetrofitFactory.normalizeBaseUrl(baseUrl)
        if (cleanBase.isBlank()) return ""
        val cleanToken = shareToken.trim()
        if (cleanToken.isNotBlank()) {
            return ApiEndpoints.url(cleanBase, "${ApiEndpoints.FILES.SHARE_DOWNLOAD}/$cleanToken")
        }
        val cleanLink = shareLink.trim()
        if (cleanLink.isNotBlank()) {
            return ApiEndpoints.url(cleanBase, cleanLink)
        }
        return ""
    }

    /**
     * Resolves the best Local (LAN) and Tunnel (Remote) base URLs for sharing files.
     */
    fun resolveShareBaseUrls(
        activeServerUri: String,
        configuredTunnelUri: String,
        checkedEndpoints: List<CheckedServerEndpoint> = emptyList(),
        discoveredServers: List<DiscoveredServer> = emptyList(),
        savedServers: List<SavedServerProfile> = emptyList()
    ): ResolvedShareBaseUrls {
        val normalizedActive = AaxionRetrofitFactory.normalizeBaseUrl(activeServerUri)
        val normalizedConfiguredTunnel = AaxionRetrofitFactory.normalizeBaseUrl(configuredTunnelUri)

        val localBase = when {
            normalizedActive.isNotBlank() && NetworkRouting.isLocalConnection(normalizedActive) -> normalizedActive
            else -> {
                checkedEndpoints
                    .firstOrNull { it.isReachable && NetworkRouting.isLocalConnection(it.uri) }
                    ?.uri
                    ?.let(AaxionRetrofitFactory::normalizeBaseUrl)
                    ?: discoveredServers
                        .firstOrNull { NetworkRouting.isLocalConnection(it.uri) }
                        ?.uri
                        ?.let(AaxionRetrofitFactory::normalizeBaseUrl)
                    ?: savedServers
                        .firstOrNull { NetworkRouting.isLocalConnection(it.uri) }
                        ?.uri
                        ?.let(AaxionRetrofitFactory::normalizeBaseUrl)
            }
        }?.takeIf { it.isNotBlank() }

        val tunnelBase = when {
            normalizedConfiguredTunnel.isNotBlank() -> normalizedConfiguredTunnel
            normalizedActive.isNotBlank() && !NetworkRouting.isLocalConnection(normalizedActive) -> normalizedActive
            else -> savedServers
                .firstOrNull { !NetworkRouting.isLocalConnection(it.uri) }
                ?.uri
                ?.let(AaxionRetrofitFactory::normalizeBaseUrl)
        }?.takeIf { it.isNotBlank() }

        return ResolvedShareBaseUrls(
            localBaseUrl = localBase,
            tunnelBaseUrl = tunnelBase
        )
    }
}

fun FileItem.buildStreamUrl(baseUrl: String, token: String): String =
    AaxionUrlBuilder.buildStreamUrl(baseUrl, rawPath, token)

fun FileItem.buildDownloadUrl(baseUrl: String, token: String): String =
    AaxionUrlBuilder.buildDownloadUrl(baseUrl, rawPath, token)

fun FileItem.buildThumbUrl(baseUrl: String, token: String = ""): String =
    AaxionUrlBuilder.buildThumbUrl(baseUrl, rawPath, token)

fun FileItem.buildImageViewUrl(baseUrl: String, token: String = ""): String =
    AaxionUrlBuilder.buildImageViewUrl(baseUrl, rawPath, token)

fun MusicTrack.buildStreamUrl(baseUrl: String, token: String): String =
    AaxionUrlBuilder.buildMusicStreamUrl(baseUrl, id, token)

fun MusicTrack.buildArtworkUrl(baseUrl: String, token: String = ""): String =
    AaxionUrlBuilder.buildMusicArtworkUrl(baseUrl, imagePath, token)

package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.MusicTrack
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

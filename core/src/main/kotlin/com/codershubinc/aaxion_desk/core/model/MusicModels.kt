package com.codershubinc.aaxion_desk.core.model

import com.google.gson.annotations.SerializedName

data class MusicTrack(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("artist") val artist: String,
    @SerializedName("album") val album: String,
    @SerializedName("duration") val duration: Double,
    @SerializedName("releaseYear") val releaseYear: Int,
    @SerializedName("filePath") val filePath: String,
    @SerializedName("ytUri") val ytUri: String,
    @SerializedName("imagePath") val imagePath: String,
    @SerializedName("subsPath") val subsPath: String = "",
    @SerializedName("size") val size: Long,
    @SerializedName("createdAt") val createdAt: String
) {
    fun toFileItem(): FileItem {
        val ext = filePath.substringAfterLast('.', "mp3")
        val cleanName = if (title.isNotBlank()) {
            if (artist.isNotBlank()) "$artist - $title.$ext" else "$title.$ext"
        } else {
            filePath.substringAfterLast('/').ifEmpty { "track_$id.$ext" }
        }
        return FileItem(
            name = cleanName,
            isDir = false,
            size = size,
            path = filePath,
            rawPath = filePath
        )
    }

    val displayTitle: String
        get() = title.ifBlank { filePath.substringAfterLast('/').substringBeforeLast('.') }

    val displayArtist: String
        get() = artist.ifBlank { "Unknown Artist" }
}

data class MusicSubsResponse(
    @SerializedName("trackId") val trackId: Long? = null,
    @SerializedName("videoId") val videoId: String? = null,
    @SerializedName("language") val language: String = "",
    @SerializedName("format") val format: String = "vtt",
    @SerializedName("subsPath") val subsPath: String = "",
    @SerializedName("streamUrl") val streamUrl: String = "",
    @SerializedName("downloadUrl") val downloadUrl: String = "",
    @SerializedName("cached") val cached: Boolean = false
)

data class AddTrackResponse(
    @SerializedName("status") val status: String,
    @SerializedName("message") val message: String,
    @SerializedName("total") val total: Int,
    @SerializedName("downloaded") val downloaded: Int,
    @SerializedName("failed") val failed: Int,
    @SerializedName("tracks") val tracks: List<MusicTrack> = emptyList(),
    @SerializedName("errors") val errors: List<String>? = null
)

data class UpdateTrackRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("artist") val artist: String,
    @SerializedName("album") val album: String,
    @SerializedName("releaseYear") val releaseYear: Int
)

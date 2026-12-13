package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters

data class RecentMediaItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val rawPath: String,
    val isVideo: Boolean,
    val isAudio: Boolean,
    val durationMs: Long = 0L,
    val progressMs: Long = 0L,
    val artworkUrl: String? = null,
    val size: Long = 0L,
    val lastPlayedTs: Long = System.currentTimeMillis()
) {
    val formattedProgress: String
        get() = if (progressMs > 0) StringFormatters.formatDurationMs(progressMs) else ""

    val formattedDuration: String
        get() = if (durationMs > 0) StringFormatters.formatDurationMs(durationMs) else ""

    fun toFileItem(): FileItem = FileItem(
        name = title,
        isDir = false,
        size = size,
        path = rawPath,
        rawPath = rawPath
    )
}

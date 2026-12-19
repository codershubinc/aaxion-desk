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

data class SavedAudioQueueTrack(
    val id: Long? = null,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val imagePath: String = "",
    val artworkUrl: String? = null,
    val rawPath: String,
    val size: Long = 0L,
    val ytUri: String = "",
    val subsPath: String = "",
    val isLibraryTrack: Boolean = true
)

data class SavedAudioQueueSession(
    val queueLabel: String = "Music Queue",
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffled: Boolean = false,
    val items: List<SavedAudioQueueTrack> = emptyList(),
    val updatedAtTs: Long = System.currentTimeMillis()
) {
    val activeTrack: SavedAudioQueueTrack?
        get() = items.getOrNull(currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
}

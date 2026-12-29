package com.codershubinc.aaxion_desk.core.media.music

/**
 * Item in a desktop audio/music playback queue.
 */
data class AudioQueueItem(
    val id: Long? = null,
    val title: String,
    val subtitle: String = "Audio Track",
    val streamUrl: String,
    val rawPath: String,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val artist: String = "",
    val album: String = "",
    val fileSize: Long = 0L,
    val imagePath: String = "",
    val subsPath: String = "",
    val ytUri: String = "",
    val isLibraryTrack: Boolean = true
)

/**
 * Dedicated state snapshot for the desktop Music Player & Immersive Stage,
 * isolated from video/Drive/Watch Library state.
 */
data class MusicPlayerState(
    val isActive: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val subtitle: String = "",
    val rawPath: String = "",
    val streamUrl: String = "",
    val artworkUrl: String? = null,
    val fileSize: Long = 0L,
    val imagePath: String = "",
    val subsPath: String = "",
    val ytUri: String = "",
    val trackId: Long? = null,
    val isLibraryTrack: Boolean = true,
    val queueLabel: String = "Music Queue",
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedFraction: Float = 0f,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val volumePercent: Int = 100,
    val isMuted: Boolean = false,
    val queue: List<AudioQueueItem> = emptyList(),
    val queueIndex: Int = -1,
    val isShuffle: Boolean = false,
    val isRepeat: Boolean = false,
    val codecLabel: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channels: Int = 0,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val activeTrack: AudioQueueItem?
        get() = queue.getOrNull(queueIndex)

    val hasNext: Boolean
        get() = queue.isNotEmpty() && (isShuffle || isRepeat || queueIndex + 1 < queue.size)

    val hasPrevious: Boolean
        get() = queue.isNotEmpty() && (isShuffle || isRepeat || queueIndex > 0)
}

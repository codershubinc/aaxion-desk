package com.codershubinc.aaxion_desk.core.media.mediasession

/**
 * Universal media metadata payload passed to MediaSession across all players.
 */
data class MediaSessionMetadata(
    val title: String,
    val subtitle: String,
    val album: String,
    val durationMs: Long,
    val positionMs: Long,
    val artworkUrl: String? = null,
    val isPlaying: Boolean = false,
    val speed: Float = 1.0f,
    val trackId: String = "",
    val aaxionTrackId: Long? = null,
    val isActive: Boolean = true,
    val volumeFraction: Double = 1.0,
    val canGoNext: Boolean = false,
    val canGoPrevious: Boolean = false,
    val shuffle: Boolean = false,
    val repeatOne: Boolean = false
)

/**
 * Callbacks invoked when the desktop OS Media Session / MPRIS2 controller sends transport commands.
 */
interface MediaSessionCallbacks {
    fun onPlay()
    fun onPause()
    fun onPlayPause()
    fun onStop()
    fun onNext()
    fun onPrevious()
    fun onSeekTo(positionMs: Long)
    fun onSeekBy(deltaMs: Long)
    fun onSetVolume(volumeFraction: Double)
    fun onSetRate(rate: Float)
    fun onSetShuffle(shuffle: Boolean)
    fun onSetRepeat(repeat: Boolean)
    fun onRaiseWindow()
}

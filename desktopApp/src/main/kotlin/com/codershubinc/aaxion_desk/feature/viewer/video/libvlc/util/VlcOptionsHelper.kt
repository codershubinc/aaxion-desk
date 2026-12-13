package com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.util

/**
 * Helper to construct optimized LibVLC / vlcj command-line arguments for desktop playback.
 */
object VlcOptionsHelper {

    fun buildOptions(
        networkCachingMs: Int = 3000,
        enableHardwareAcceleration: Boolean = true,
        isDebug: Boolean = false
    ): ArrayList<String> {
        return ArrayList<String>().apply {
            add("--network-caching=$networkCachingMs")
            add("--file-caching=1500")
            add("--live-caching=1500")
            add("--drop-late-frames")
            add("--skip-frames")

            if (enableHardwareAcceleration) {
                add("--avcodec-hw=any")
            }

            add("--subsdec-encoding=UTF-8")
            add("--freetype-rel-fontsize=16")
            add("--sub-autodetect-file")
            add("--audio-resampler=soxr")

            if (isDebug) {
                add("-vvv")
            } else {
                add("-v")
            }
        }
    }
}

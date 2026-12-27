package com.codershubinc.aaxion_desk.platform.media.video

import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.buildMediaTechnicalDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerControllerTest {

    @Test
    fun findsAndPrioritizesMatchingSidecarSubtitles() {
        val video = FileItem(
            name = "Inception.2010.1080p.mkv",
            isDir = false,
            size = 2_000_000L,
            path = "/Movies/Inception.2010.1080p.mkv",
            rawPath = "/Movies/Inception.2010.1080p.mkv"
        )
        val siblings = listOf(
            FileItem("OtherMovie.srt", false, 1200L, "/Movies/OtherMovie.srt", "/Movies/OtherMovie.srt"),
            FileItem("Inception.2010.1080p.en.ass", false, 3400L, "/Movies/Inception.2010.1080p.en.ass", "/Movies/Inception.2010.1080p.en.ass"),
            FileItem("Inception.2010.1080p.srt", false, 3100L, "/Movies/Inception.2010.1080p.srt", "/Movies/Inception.2010.1080p.srt"),
            FileItem("Poster.jpg", false, 500L, "/Movies/Poster.jpg", "/Movies/Poster.jpg")
        )

        val matched = VideoPlayerController.findMatchingSubtitles(video, siblings)
        assertEquals(
            listOf("Inception.2010.1080p.srt", "Inception.2010.1080p.en.ass"),
            matched.map { it.name }
        )
    }

    @Test
    fun midVideoDropIsNeverTreatedAsCompletionAndTechSpecsFormatAccurately() {
        val twoHoursMs = 7_200_000L
        assertFalse(isGenuineCompletionPosition(0L, 0L))
        assertFalse(isGenuineCompletionPosition(1_200_000L, twoHoursMs))
        assertTrue(isGenuineCompletionPosition(twoHoursMs - 5_000L, twoHoursMs))

        val details = buildMediaTechnicalDetails(
            rawPath = "/Movies/Sample.2025.2160p.HEVC.mkv",
            fileSize = 4_800_000_000L,
            durationMs = 4_000_000L,
            width = 3840,
            height = 2160,
            videoCodecRaw = "hevc",
            frameRateNum = 24000,
            frameRateDen = 1001,
            videoBitrateBps = 8_500_000,
            audioCodecRaw = "eac3",
            audioChannels = 6,
            audioSampleRateHz = 48_000,
            audioBitrateBps = 640_000,
            droppedFrames = 1
        )
        assertEquals("MKV", details.container)
        assertEquals("4K UHD", details.qualityLabel)
        assertEquals("3840×2160", details.resolutionText)
        assertEquals("HEVC", details.videoCodec)
        assertEquals("23.98 fps", details.fpsText)
        assertEquals("8.5 Mbps", details.videoBitrateText)
        assertEquals("9.6 Mbps", details.avgBitrateText)
        assertEquals("5.1", details.audioChannelsText)
        assertEquals("48 kHz", details.audioSampleRateText)
        assertEquals("640 kbps", details.audioBitrateText)
        assertEquals(1, details.droppedFrames)

        val movieState = com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.VlcPlayerState(
            episodes = listOf(
                com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.EpisodeItem(
                    file = FileItem("A.mkv", false, 100L, "/Movies/A.mkv", "/Movies/A.mkv"),
                    parsed = com.codershubinc.aaxion_desk.core.media.MediaTitleParser.parse("A.mkv"),
                    isCurrent = true
                ),
                com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.EpisodeItem(
                    file = FileItem("B.mkv", false, 100L, "/Movies/B.mkv", "/Movies/B.mkv"),
                    parsed = com.codershubinc.aaxion_desk.core.media.MediaTitleParser.parse("B.mkv"),
                    isCurrent = false
                )
            ),
            isSeriesContext = false,
            durationMs = 7_200_000L,
            currentPositionMs = 7_190_000L
        )
        assertFalse(movieState.hasNextEpisode)
        assertFalse(movieState.showUpNextOverlay)
        assertTrue(movieState.copy(isSeriesContext = true).showUpNextOverlay)
    }
}

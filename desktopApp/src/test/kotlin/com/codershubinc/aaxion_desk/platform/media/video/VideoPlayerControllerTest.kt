package com.codershubinc.aaxion_desk.platform.media.video

import com.codershubinc.aaxion_desk.core.model.FileItem
import org.junit.Assert.assertEquals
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
}

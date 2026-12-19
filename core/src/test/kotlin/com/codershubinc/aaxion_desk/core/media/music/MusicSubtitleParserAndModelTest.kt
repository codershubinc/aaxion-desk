package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.model.MusicSubsResponse
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSubtitleParserAndModelTest {

    @Test
    fun parsesMusicModelsAndApiEndpointsCleanly() {
        assertEquals("/api/v1/music/subs", ApiEndpoints.MUSIC.SUBS)
        assertEquals("/api/v1/music/subs/stream", ApiEndpoints.MUSIC.SUBS_STREAM)
        assertEquals("/api/v1/music/subs/download", ApiEndpoints.MUSIC.SUBS_DOWNLOAD)

        val gson = Gson()
        val trackJson = """
            {
              "id": 42,
              "title": "Blue Jeans",
              "artist": "Lana Del Rey",
              "album": "Born To Die",
              "duration": 217.5,
              "releaseYear": 2012,
              "filePath": "/music/blue_jeans.flac",
              "ytUri": "https://www.youtube.com/watch?v=JRWox-i6aAk",
              "imagePath": "/art/blue.jpg",
              "subsPath": "/subs/42.en.vtt",
              "size": 12345678,
              "createdAt": "2026-01-01T00:00:00Z"
            }
        """.trimIndent()
        val track = gson.fromJson(trackJson, MusicTrack::class.java)
        assertEquals(42L, track.id)
        assertEquals("/subs/42.en.vtt", track.subsPath)

        val subsJson = """
            {
              "trackId": 42,
              "videoId": "JRWox-i6aAk",
              "language": "en",
              "format": "vtt",
              "subsPath": "/subs/42.en.vtt",
              "streamUrl": "/api/v1/music/subs/stream?id=42",
              "downloadUrl": "/api/v1/music/subs/download?id=42",
              "cached": true
            }
        """.trimIndent()
        val resp = gson.fromJson(subsJson, MusicSubsResponse::class.java)
        assertEquals(42L, resp.trackId)
        assertEquals("JRWox-i6aAk", resp.videoId)
        assertEquals("en", resp.language)
        assertEquals("vtt", resp.format)
        assertEquals("/api/v1/music/subs/stream?id=42", resp.streamUrl)
        assertTrue(resp.cached)
    }

    @Test
    fun parsesVttAndDeduplicatesRollingYouTubeCaptionsWithoutDroppingChorusRepeats() {
        val vtt = """
            WEBVTT
            Kind: captions
            Language: en

            NOTE This comment block should be ignored

            STYLE
            ::cue { color: white; }

            00:01.000 --> 00:03.000 align:start position:0%
            <c>Blue jeans &amp; white shirt</c>

            00:03.000 --> 00:03.010
            Blue jeans &amp; white shirt

            00:03.010 --> 00:05.500
            Blue jeans &amp; white shirt
            Walked into the room<00:04.200> you know you made my eyes burn

            00:05.500 --> 00:05.510
            Walked into the room you know you made my eyes burn

            00:10.000 --> 00:12.000
            <i>I will love you till the end of time</i>

            00:12.500 --> 00:14.500
            I will love you till the end of time
        """.trimIndent()

        val cues = MusicSubtitleParser.parse(vtt, formatHint = "vtt")
        assertEquals(4, cues.size)

        assertEquals(1000L, cues[0].startMs)
        assertEquals(3010L, cues[0].endMs)
        assertEquals("Blue jeans & white shirt", cues[0].text)

        assertEquals(3010L, cues[1].startMs)
        assertEquals(5510L, cues[1].endMs)
        assertEquals("Walked into the room you know you made my eyes burn", cues[1].text)

        // Normal repeated chorus cues (separate > 160ms cues) must NOT be deleted.
        assertEquals("I will love you till the end of time", cues[2].text)
        assertEquals("I will love you till the end of time", cues[3].text)
    }

    @Test
    fun parsesSrtLrcAndAssFormatsCorrectly() {
        val srt = """
            1
            00:00:01,250 --> 00:00:03,750
            {\an8}First &quot;SRT&quot; line

            2
            00:00:04,000 --> 00:00:06,500
            Second&#39;s line
        """.trimIndent()
        val srtCues = MusicSubtitleParser.parse(srt, formatHint = "srt")
        assertEquals(2, srtCues.size)
        assertEquals(1250L, srtCues[0].startMs)
        assertEquals(3750L, srtCues[0].endMs)
        assertEquals("First \"SRT\" line", srtCues[0].text)
        assertEquals("Second's line", srtCues[1].text)

        val lrc = """
            [offset:+500]
            [00:10.50][00:40.000]Chorus line
            [00:15.00]
            [00:20.00]Second verse
        """.trimIndent()
        val lrcCues = MusicSubtitleParser.parse(lrc, formatHint = "lrc")
        assertEquals(3, lrcCues.size)
        assertEquals(10_000L, lrcCues[0].startMs)
        assertEquals(14_500L, lrcCues[0].endMs) // blank terminator tag [00:15.00] minus +500 offset
        assertEquals("Chorus line", lrcCues[0].text)
        assertEquals(19_500L, lrcCues[1].startMs)
        assertEquals(39_500L, lrcCues[1].endMs)
        assertEquals("Second verse", lrcCues[1].text)
        assertEquals(39_500L, lrcCues[2].startMs)
        assertEquals("Chorus line", lrcCues[2].text)

        val ass = """
            [Script Info]
            Title: Test

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.10,0:00:05.40,Default,,0,0,0,,{\fade(100,100)}Hello, world\NNext line
        """.trimIndent()
        val assCues = MusicSubtitleParser.parse(ass, formatHint = "ass")
        assertEquals(1, assCues.size)
        assertEquals(2100L, assCues[0].startMs)
        assertEquals(5400L, assCues[0].endMs)
        assertEquals("Hello, world\nNext line", assCues[0].text)
    }

    @Test
    fun extractsYouTubeIdsAndComputesThreeLineWindowsWithGapHysteresis() {
        assertEquals(
            "JRWox-i6aAk",
            MusicSubtitleParser.extractYouTubeVideoId("https://www.youtube.com/watch?v=JRWox-i6aAk&list=RD123")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            MusicSubtitleParser.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?t=12")
        )
        assertEquals(
            "AbCdEf12345",
            MusicSubtitleParser.extractYouTubeVideoId("", "/srv/music/Song Title [AbCdEf12345].opus")
        )

        val cues = listOf(
            SubtitleCue(startMs = 2_000L, endMs = 4_000L, text = "Line one"),
            // Brief 900ms pause (< 1800ms) between cue 0 and cue 1
            SubtitleCue(startMs = 4_900L, endMs = 7_000L, text = "Line two"),
            // Long 3000ms instrumental break (>= 1800ms) between cue 1 and cue 2
            SubtitleCue(startMs = 10_000L, endMs = 13_000L, text = "Line three")
        )

        val beforeStart = MusicSubtitleParser.computeLyricsWindow(cues, 500L)
        assertTrue(beforeStart.isInstrumentalBreak)
        assertNull(beforeStart.currentCue)
        assertEquals("Line one", beforeStart.nextCue?.text)

        val duringFirst = MusicSubtitleParser.computeLyricsWindow(cues, 2_500L)
        assertFalse(duringFirst.isInstrumentalBreak)
        assertNull(duringFirst.previousCue)
        assertEquals("Line one", duringFirst.currentCue?.text)
        assertEquals("Line two", duringFirst.nextCue?.text)

        val shortGapHold = MusicSubtitleParser.computeLyricsWindow(cues, 4_400L)
        assertFalse(shortGapHold.isInstrumentalBreak)
        assertEquals("Line one", shortGapHold.currentCue?.text)
        assertEquals("Line two", shortGapHold.nextCue?.text)

        val longBreak = MusicSubtitleParser.computeLyricsWindow(cues, 8_200L)
        assertTrue(longBreak.isInstrumentalBreak)
        assertEquals("Line two", longBreak.previousCue?.text)
        assertNull(longBreak.currentCue)
        assertEquals("Line three", longBreak.nextCue?.text)
    }
}

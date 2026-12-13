package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.StageDeepBlueFallback
import com.codershubinc.aaxion_desk.ui.theme.StageTealFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkColorExtractorTest {

    @Test
    fun `extracts dominant and vibrant colors from saturated album art pixels`() {
        val magenta = Color(0xFFD946EF).toArgb()
        val cyan = Color(0xFF06B6D4).toArgb()
        val black = Color(0xFF020202).toArgb()

        val pixels = IntArray(400) { idx ->
            when {
                idx < 250 -> magenta
                idx < 350 -> cyan
                else -> black
            }
        }

        val palette = ArtworkColorExtractor.extractFromArgbPixels(pixels)
        // Dominant cluster is magenta -> red & blue dominate green
        val domArgb = palette.dominantColor.toArgb()
        val domR = (domArgb ushr 16) and 0xFF
        val domG = (domArgb ushr 8) and 0xFF
        val domB = domArgb and 0xFF
        assertTrue("Expected magenta-dominant red/blue > green", domR > domG && domB > domG)

        // Vibrant picks the secondary distinct cyan hue -> blue & green dominate red
        val vibArgb = palette.vibrantColor.toArgb()
        val vibR = (vibArgb ushr 16) and 0xFF
        val vibG = (vibArgb ushr 8) and 0xFF
        val vibB = vibArgb and 0xFF
        assertTrue("Expected distinct cyan vibrant hue", vibB > vibR && vibG > vibR)
    }

    @Test
    fun `falls back cleanly when artwork pixels are empty or near-black`() {
        val empty = ArtworkColorExtractor.extractFromArgbPixels(IntArray(0))
        assertEquals(AccentEmerald, empty.dominantColor)
        assertEquals(StageTealFallback, empty.vibrantColor)
        assertEquals(StageDeepBlueFallback, empty.darkMutedColor)

        val allBlack = ArtworkColorExtractor.extractFromArgbPixels(IntArray(64) { 0xFF030303.toInt() })
        assertEquals(AccentEmerald, allBlack.dominantColor)
    }

    @Test
    fun `waveform profile generator is deterministic and bounded`() {
        val a = WaveformProfileGenerator.generateBars("/music/blue-jeans.flac|Blue Jeans", 96)
        val b = WaveformProfileGenerator.generateBars("/music/blue-jeans.flac|Blue Jeans", 96)
        val c = WaveformProfileGenerator.generateBars("/music/other-song.mp3|Other", 96)

        assertEquals(96, a.size)
        assertEquals(a, b)
        assertTrue(a != c)
        assertTrue(a.all { it in 0.14f..1.0f })
    }

    @Test
    fun `formats hi-res audio specs and micro metadata cleanly`() {
        val flacState = MusicPlayerState(
            codecLabel = "FLAC",
            sampleRateHz = 48000,
            bitrateKbps = 1042,
            channels = 2,
            queue = listOf(AudioQueueItem(title = "Track", streamUrl = "http://x", rawPath = "/music/a.flac")),
            queueIndex = 0
        )
        assertEquals(
            "FLAC • 24-bit / 48kHz • 1042 kbps • Stereo • Hi-Res Audio",
            formatAudioSpecsLine(flacState)
        )
        assertEquals(
            "Track 1 of 1  •  Midnight Album  •  Server Library",
            formatMicroMetadataLine(queueIndex = 0, queueSize = 1, album = "Midnight Album", rawPath = "/music/a.flac")
        )

        val editorial = formatEditorialTrackParts(
            title = "lana del rey - blue jeans (cover)",
            artist = "nursena yener",
            album = "Unknown Album",
            subtitle = "nursena yener"
        )
        assertEquals("LANA DEL REY", editorial.artistHeader)
        assertEquals("BLUE JEANS", editorial.titleHeadline)
        assertEquals("(cover) • nursena yener", editorial.subtitleLine)

        val tagged = formatEditorialTrackParts(
            title = "Summertime Sadness (Acoustic)",
            artist = "Lana Del Rey",
            album = "Born To Die",
            subtitle = "Lana Del Rey"
        )
        assertEquals("LANA DEL REY", tagged.artistHeader)
        assertEquals("SUMMERTIME SADNESS", tagged.titleHeadline)
        assertEquals("(Acoustic) • Born To Die", tagged.subtitleLine)

        val youtubePipe = formatEditorialTrackParts(
            title = "Pyaar Tune Kya Kiya | Official Theme Song | Jubin Nautiyal, Amjad Nadeem | Zee Music Company",
            artist = "Unknown Artist",
            album = "",
            subtitle = "",
            codecLabel = "MP3",
            rawPath = "/music/pyaar.mp3"
        )
        assertEquals("PYAAR TUNE KYA KIYA", youtubePipe.titleHeadline)
        assertEquals("Official Theme Song • Jubin Nautiyal, Amjad Nadeem", youtubePipe.subtitleLine)
        assertEquals("Zee Music Company • Server MP3", youtubePipe.secondaryLine)

        assertTrue(formatVerticalSpecRailLine(flacState).startsWith("TRACK 01 / 01"))
    }
}

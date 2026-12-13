package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MusicScreenTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testTrack(
        id: Long,
        title: String,
        duration: Double = 180.0,
        filePath: String
    ) = MusicTrack(
        id = id,
        title = title,
        artist = "Artist $id",
        album = "Album",
        duration = duration,
        releaseYear = 2024,
        filePath = filePath,
        ytUri = "",
        imagePath = "",
        size = 1024L,
        createdAt = ""
    )

    @Test
    fun trackFormatLabelExtractsUpperCaseExtensionIgnoringQuery() {
        assertEquals("FLAC", trackFormatLabel("/music/blue.flac?token=abc"))
        assertEquals("MP3", trackFormatLabel("/music/song.MP3"))
        assertEquals("AUDIO", trackFormatLabel("/music/stream_without_ext"))
    }

    @Test
    fun buildLibrarySummarySubtitleReportsCountMinutesAndLosslessTag() {
        assertEquals("0 tracks", buildLibrarySummarySubtitle(emptyList()))

        val lossless = listOf(
            testTrack(id = 1, title = "Blue Jeans", duration = 217.0, filePath = "/music/blue.flac"),
            testTrack(id = 2, title = "Video Games", duration = 282.0, filePath = "/music/vg.mp3")
        )
        assertEquals("2 tracks • 8 min • High-Res Lossless", buildLibrarySummarySubtitle(lossless))

        val lossy = listOf(
            testTrack(id = 1, title = "Track", duration = 120.0, filePath = "/music/track.mp3")
        )
        assertEquals("1 track • 2 min • Audio Library", buildLibrarySummarySubtitle(lossy))
    }

    @Test
    fun buildUpNextQueueEntriesUsesActiveQueueWhenPlayingAndFallsBackToLibraryWhenIdle() {
        val library = (1L..3L).map { idx ->
            testTrack(id = idx, title = "Lib $idx", duration = 200.0, filePath = "/music/lib$idx.flac")
        }

        val idleEntries = buildUpNextQueueEntries(
            musicState = MusicPlayerState(),
            libraryTracks = library,
            activeRawPath = "",
            serverUri = "",
            token = ""
        )
        assertEquals(listOf("Lib 1", "Lib 2", "Lib 3"), idleEntries.map { it.title })
        assertTrue(idleEntries.none { it.fromActiveQueue })

        val activeQueue = listOf(
            AudioQueueItem(id = 10L, title = "Queued A", artist = "A", streamUrl = "u1", rawPath = "/q/a.flac", durationMs = 150_000L),
            AudioQueueItem(id = 11L, title = "Queued B", artist = "B", streamUrl = "u2", rawPath = "/q/b.flac", durationMs = 210_000L)
        )
        val activeEntries = buildUpNextQueueEntries(
            musicState = MusicPlayerState(
                isActive = true,
                queue = activeQueue,
                queueIndex = 1,
                rawPath = "/q/b.flac"
            ),
            libraryTracks = library,
            activeRawPath = "/q/b.flac",
            serverUri = "",
            token = ""
        )
        assertEquals(listOf("Queued A", "Queued B"), activeEntries.map { it.title })
        assertTrue(activeEntries.all { it.fromActiveQueue })
        assertFalse(activeEntries[0].isCurrent)
        assertTrue(activeEntries[1].isCurrent)
    }

    @Test
    fun musicScreenRendersTwoColumnGridAndQueueAndSupportsGridPlayQueueClickAndListToggle() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val viewModel = MusicViewModel(
            scope = scope,
            tokenManager = TokenManager(configDir = tempFolder.newFolder("cfg").toPath())
        )
        val tracks = (1L..6L).map { idx ->
            testTrack(id = idx, title = "Track $idx", duration = 210.0, filePath = "/music/track$idx.flac")
        }
        val field = MusicViewModel::class.java.getDeclaredField("_uiState")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = field.get(viewModel) as MutableStateFlow<MusicUiState>
        stateFlow.value = MusicUiState(tracks = tracks)

        val activeQueue = tracks.map { t ->
            AudioQueueItem(
                id = t.id,
                title = t.displayTitle,
                artist = t.displayArtist,
                streamUrl = "http://localhost/${t.id}.flac",
                rawPath = t.filePath,
                durationMs = (t.duration * 1000).toLong()
            )
        }
        val activeState = MusicPlayerState(
            isActive = true,
            title = tracks[0].displayTitle,
            artist = tracks[0].displayArtist,
            rawPath = tracks[0].filePath,
            isPlaying = true,
            queue = activeQueue,
            queueIndex = 0
        )

        var playedStartIndex = -1
        var selectedQueueIndex = -1
        var exitedMusicMode = false
        var toggledShuffle = false
        var toggledRepeat = false
        var openedImmersive = false
        val scene = ImageComposeScene(
            width = 1220,
            height = 760,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                MusicScreen(
                    viewModel = viewModel,
                    serverUri = "",
                    token = "",
                    activeRawPath = tracks[0].filePath,
                    isPlaying = true,
                    musicState = activeState,
                    onPlayQueue = { _, startIndex, _ -> playedStartIndex = startIndex },
                    onSelectQueueIndex = { idx -> selectedQueueIndex = idx },
                    onExitMusicMode = { exitedMusicMode = true },
                    onToggleShuffle = { toggledShuffle = true },
                    onToggleRepeat = { toggledRepeat = true },
                    onOpenImmersive = { openedImmersive = true }
                )
            }
        }

        try {
            scene.render()

            fun clickAt(x: Float, y: Float) {
                val p = Offset(x, y)
                scene.sendPointerEvent(PointerEventType.Move, p)
                scene.render()
                scene.sendPointerEvent(PointerEventType.Press, p, button = PointerButton.Primary)
                scene.render()
                scene.sendPointerEvent(PointerEventType.Release, p, button = PointerButton.Primary)
                scene.render()
            }

            // Click top-left Exit Music Mode pill (~68, 21)
            clickAt(68f, 21f)
            assertTrue("Expected Exit Music Mode pill click to invoke callback", exitedMusicMode)

            // Click first cover card in the left ALL TRACKS grid (~100, 180)
            clickAt(100f, 180f)
            assertEquals(0, playedStartIndex)

            // Click Shuffle & Repeat & Stage pills in UP NEXT / QUEUE mode bar
            clickAt(928f, 108f)
            assertTrue("Expected Shuffle pill click to toggle shuffle", toggledShuffle)
            clickAt(1005f, 108f)
            assertTrue("Expected Repeat pill click to toggle repeat", toggledRepeat)
            clickAt(1175f, 108f)
            assertTrue("Expected Stage pill click to open immersive mode", openedImmersive)

            // Click second row in the right UP NEXT / QUEUE column (~1040, 220)
            clickAt(1040f, 220f)
            assertEquals(1, selectedQueueIndex)

            // Toggle to List view in header segmented control (rightmost button ~1200, 22)
            clickAt(1200f, 22f)
        } finally {
            scene.close()
            scope.cancel()
        }
    }
}

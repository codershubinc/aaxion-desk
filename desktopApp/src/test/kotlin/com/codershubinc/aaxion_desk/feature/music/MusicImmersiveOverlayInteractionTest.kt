package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import java.awt.Component
import java.awt.event.KeyEvent as AwtKeyEvent
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(InternalComposeUiApi::class)
class MusicImmersiveOverlayInteractionTest {

    @Test
    fun allImmersiveButtonsRespondAndBlankSpaceBlocksUnderlyingClicks() {
        val mediaEngine = AaxionMediaEngine()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val controller = MusicPlayerController(
            mediaEngine = mediaEngine,
            scope = scope
        )
        val tracks = listOf(
            AudioQueueItem(
                id = 1L,
                title = "Blue Jeans",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/audio1.flac",
                rawPath = "/music/blue.flac",
                durationMs = 217_000L
            ),
            AudioQueueItem(
                id = 2L,
                title = "Video Games",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/audio2.flac",
                rawPath = "/music/vg.flac",
                durationMs = 282_000L
            )
        )
        val field = MusicPlayerController::class.java.getDeclaredField("_uiState")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = field.get(controller) as MutableStateFlow<MusicPlayerState>
        stateFlow.value = MusicPlayerState(
            isActive = true,
            title = tracks[0].title,
            artist = tracks[0].artist,
            album = tracks[0].album,
            subtitle = tracks[0].artist,
            rawPath = tracks[0].rawPath,
            streamUrl = tracks[0].streamUrl,
            isPlaying = false,
            isBuffering = false,
            durationMs = tracks[0].durationMs,
            queue = tracks,
            queueIndex = 0
        )

        var underlyingClicked by mutableStateOf(false)
        var collapsed by mutableStateOf(false)
        var stopped by mutableStateOf(false)
        var fullscreenToggled by mutableStateOf(false)
        var queueToggled by mutableStateOf(false)

        val scene = ImageComposeScene(
            width = 1280,
            height = 800,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().clickable { underlyingClicked = true }) {
                        Text("Underlying item")
                    }
                    MusicImmersiveOverlay(
                        controller = controller,
                        isFullscreen = false,
                        showQueue = true,
                        onToggleQueue = { queueToggled = true },
                        onToggleFullscreen = { fullscreenToggled = true },
                        onCollapse = { collapsed = true },
                        onStop = { stopped = true }
                    )
                }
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
                // Simulate 1px mouse jitter during a real click
                scene.sendPointerEvent(PointerEventType.Move, Offset(x + 1f, y + 1f))
                scene.render()
                scene.sendPointerEvent(PointerEventType.Release, Offset(x + 1f, y + 1f), button = PointerButton.Primary)
                scene.render()
            }

            // 1. Blank space in upper stage -> must NOT click through to underlying Box
            clickAt(500f, 120f)
            assertFalse("Blank space click leaked underneath overlay", underlyingClicked)

            // 2. Top bar icon buttons (954w stage column beside 310+16 floating queue, 28dp right pad -> right=926, centerY=31)
            clickAt(911f, 31f) // Close
            clickAt(873f, 31f) // Maximize/Fullscreen
            clickAt(835f, 31f) // Minimize
            assertTrue("Close button did not trigger", stopped)
            assertTrue("Fullscreen button did not trigger", fullscreenToggled)
            assertTrue("Minimize button did not trigger", collapsed)

            // Queue pill & Speed pill (positioned to the left of Search icon at x=797)
            clickAt(735f, 31f) // Queue (2)
            assertTrue("Queue toggle pill did not trigger", queueToggled)

            clickAt(662f, 31f) // 1.0x Speed pill
            assertEquals(1.25f, controller.uiState.value.playbackSpeed, 0.01f)

            // 3. Lower transport controls (954w stage -> center X=477, bottom pad=28, 52dp FAB -> centerY=746)
            clickAt(323f, 746f) // Shuffle
            assertTrue("Shuffle button did not trigger", controller.uiState.value.isShuffle)

            clickAt(631f, 746f) // Repeat
            assertTrue("Repeat button did not trigger", controller.uiState.value.isRepeat)

            clickAt(534f, 746f) // Forward 10s
            assertEquals(10_000L, controller.uiState.value.currentPositionMs)

            clickAt(420f, 746f) // Rewind 10s
            assertEquals(0L, controller.uiState.value.currentPositionMs)

            // 4. Keyboard shortcuts directly inside Immersive Stage (after button clicks)
            fun pressKey(key: Key, awtCode: Int) {
                val dummy = object : Component() {}
                val awt = AwtKeyEvent(dummy, AwtKeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, awtCode, AwtKeyEvent.CHAR_UNDEFINED)
                scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown, codePoint = 0, nativeEvent = awt))
                scene.render()
            }

            val wasShuffle = controller.uiState.value.isShuffle
            pressKey(Key.S, AwtKeyEvent.VK_S)
            assertEquals(!wasShuffle, controller.uiState.value.isShuffle)

            val wasRepeat = controller.uiState.value.isRepeat
            pressKey(Key.R, AwtKeyEvent.VK_R)
            assertEquals(!wasRepeat, controller.uiState.value.isRepeat)

            pressKey(Key.M, AwtKeyEvent.VK_M)
            assertTrue("Expected M key to mute", controller.uiState.value.isMuted)

            pressKey(Key.DirectionRight, AwtKeyEvent.VK_RIGHT)
            assertEquals(10_000L, controller.uiState.value.currentPositionMs)

            pressKey(Key.DirectionLeft, AwtKeyEvent.VK_LEFT)
            assertEquals(0L, controller.uiState.value.currentPositionMs)

            pressKey(Key.DirectionUp, AwtKeyEvent.VK_UP)
            assertEquals(5, controller.uiState.value.volumePercent)
        } finally {
            scene.close()
        }
    }

    @Test
    fun musicMiniPlayerIslandHandlesTransportButtonsAndTimelineSeek() {
        val controller = MusicPlayerController(
            mediaEngine = AaxionMediaEngine(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        val tracks = listOf(
            AudioQueueItem(
                id = 1L,
                title = "Very Long Track Title To Verify Left Ellipsis Weight Behavior",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/audio1.flac",
                rawPath = "/music/blue.flac",
                durationMs = 200_000L
            ),
            AudioQueueItem(
                id = 2L,
                title = "Second Track",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/audio2.flac",
                rawPath = "/music/2.flac",
                durationMs = 180_000L
            )
        )
        val field = MusicPlayerController::class.java.getDeclaredField("_uiState")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = field.get(controller) as MutableStateFlow<MusicPlayerState>
        stateFlow.value = MusicPlayerState(
            isActive = true,
            title = tracks[0].title,
            artist = tracks[0].artist,
            rawPath = tracks[0].rawPath,
            streamUrl = tracks[0].streamUrl,
            isPlaying = false,
            durationMs = tracks[0].durationMs,
            queue = tracks,
            queueIndex = 0
        )

        var openedImmersive by mutableStateOf(false)
        val scene = ImageComposeScene(
            width = 900,
            height = 110,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                val state by controller.uiState.collectAsState()
                MusicMiniPlayerIsland(
                    musicState = state,
                    controller = controller,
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

            // Click left track info area -> opens Immersive mode
            clickAt(120f, 32f)
            assertTrue("Clicking mini island track area should open Immersive mode", openedImmersive)

            // Click bottom seek bar midpoint (~450, ~57) -> seeks near 100s
            clickAt(450f, 57f)
            assertTrue(
                "Expected timeline tap to seek near midpoint (got ${controller.uiState.value.currentPositionMs})",
                controller.uiState.value.currentPositionMs in 85_000L..115_000L
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun immersiveQueueRightClickOpensContextMenuWithoutSelectingTrackAndInvokesActions() {
        val tracks = listOf(
            AudioQueueItem(
                id = 1L,
                title = "Blue Jeans",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/1.flac",
                rawPath = "/music/1.flac",
                durationMs = 200_000L
            ),
            AudioQueueItem(
                id = 2L,
                title = "Video Games",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/2.flac",
                rawPath = "/music/2.flac",
                durationMs = 220_000L
            ),
            AudioQueueItem(
                id = 3L,
                title = "Summertime Sadness",
                artist = "Lana Del Rey",
                album = "Born To Die",
                streamUrl = "http://localhost/3.flac",
                rawPath = "/music/3.flac",
                durationMs = 240_000L
            )
        )

        var selectedIdx: Int? = null
        var playNextIdx: Int? = null
        var movedPair: Pair<Int, Int>? = null
        var removedIdx: Int? = null

        val scene = ImageComposeScene(
            width = 500,
            height = 700,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    TranslucentQueuePanel(
                        queue = tracks,
                        currentIndex = 0,
                        isPlaying = true,
                        isShuffled = false,
                        primaryAccent = androidx.compose.ui.graphics.Color(0xFF10B981),
                        isSearchOpen = false,
                        searchQuery = "",
                        onSearchQueryChange = {},
                        onSearchFocusChanged = {},
                        onCloseSearch = {},
                        onSelectTrack = { selectedIdx = it },
                        onPlayNext = { playNextIdx = it },
                        onMoveTrack = { from, to -> movedPair = from to to },
                        onRemoveTrack = { removedIdx = it }
                    )
                }
            }
        }

        try {
            scene.render()

            fun clickAt(x: Float, y: Float, button: PointerButton) {
                val p = Offset(x, y)
                scene.sendPointerEvent(PointerEventType.Move, p)
                scene.render()
                scene.sendPointerEvent(PointerEventType.Press, p, button = button)
                scene.render()
                scene.sendPointerEvent(PointerEventType.Release, p, button = button)
                scene.render()
            }

            // Right-click 3rd track row (idx = 2, y ~ 178)
            clickAt(140f, 178f, PointerButton.Secondary)
            assertEquals("Right-click must not trigger normal track selection", null, selectedIdx)

            // Click "Play Next in Queue" (2nd menu item below header)
            clickAt(100f, 343f, PointerButton.Primary)
            assertEquals(2, playNextIdx)

            // Re-open menu on 3rd track row -> click "Move Up"
            clickAt(140f, 178f, PointerButton.Secondary)
            clickAt(100f, 391f, PointerButton.Primary)
            assertEquals(2 to 1, movedPair)

            // Re-open menu on 3rd track row -> click "Remove from Queue"
            clickAt(140f, 178f, PointerButton.Secondary)
            clickAt(100f, 488f, PointerButton.Primary)
            assertEquals(2, removedIdx)
        } finally {
            scene.close()
        }
    }
}

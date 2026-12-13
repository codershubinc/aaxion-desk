package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.feature.drive.state.DriveUiState
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Component
import java.awt.event.KeyEvent as AwtKeyEvent

@OptIn(InternalComposeUiApi::class)
class DriveTopBarPathEditorTest {

    private fun keyEvent(key: Key, type: KeyEventType, keyCode: Int, ch: Char? = null): KeyEvent {
        val dummy = object : Component() {}
        val awtId = if (type == KeyEventType.KeyDown) AwtKeyEvent.KEY_PRESSED else AwtKeyEvent.KEY_RELEASED
        val awtChar = ch ?: AwtKeyEvent.CHAR_UNDEFINED
        val awt = AwtKeyEvent(dummy, awtId, System.currentTimeMillis(), 0, keyCode, awtChar)
        return KeyEvent(
            key = key,
            type = type,
            codePoint = ch?.code ?: 0,
            nativeEvent = awt
        )
    }

    private fun typeChar(scene: ImageComposeScene, key: Key, keyCode: Int, ch: Char) {
        val dummy = object : Component() {}
        scene.sendKeyEvent(keyEvent(key, KeyEventType.KeyDown, keyCode, ch))
        val typedAwt = AwtKeyEvent(dummy, AwtKeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, AwtKeyEvent.VK_UNDEFINED, ch)
        scene.sendKeyEvent(KeyEvent(key = Key.Unknown, type = KeyEventType.KeyDown, codePoint = ch.code, nativeEvent = typedAwt))
        scene.sendKeyEvent(keyEvent(key, KeyEventType.KeyUp, keyCode, ch))
    }

    @Test
    fun pathEditorKeepsFullPathSelectedSupportsArrowDeselectAndSingleBackspaceClear() {
        var trigger by mutableStateOf(0)
        var focused by mutableStateOf(false)
        var navigatedTo by mutableStateOf<String?>(null)

        val scene = ImageComposeScene(
            width = 1000,
            height = 200,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                DriveTopBar(
                    uiState = DriveUiState(currentPath = "/home/swap/Movies"),
                    onNavigate = { navigatedTo = it },
                    onNavigateUp = {},
                    onRefresh = {},
                    onToggleViewMode = {},
                    onSearchQueryChange = {},
                    onSelectCategory = {},
                    onSelectSortField = {},
                    onToggleSortDirection = {},
                    onNewFolder = {},
                    onUploadFiles = {},
                    editPathTrigger = trigger,
                    onPathEditFocusChanged = { focused = it }
                )
            }
        }
        try {
            scene.render(0L)

            // 1. Trigger edit mode -> full path selected -> Right arrow deselects without erasing -> append "/A"
            trigger = 1
            scene.render(16_000_000L)
            scene.render(32_000_000L)
            assertTrue("Expected path field focused after trigger", focused)

            scene.sendKeyEvent(keyEvent(Key.DirectionRight, KeyEventType.KeyDown, AwtKeyEvent.VK_RIGHT))
            scene.sendKeyEvent(keyEvent(Key.DirectionRight, KeyEventType.KeyUp, AwtKeyEvent.VK_RIGHT))
            scene.render(40_000_000L)
            typeChar(scene, Key.Slash, AwtKeyEvent.VK_SLASH, '/')
            typeChar(scene, Key.A, AwtKeyEvent.VK_A, 'A')
            scene.render(48_000_000L)
            scene.sendKeyEvent(keyEvent(Key.Enter, KeyEventType.KeyDown, AwtKeyEvent.VK_ENTER))
            scene.render(64_000_000L)
            assertEquals("/home/swap/Movies/A", navigatedTo)

            // 2. Trigger edit mode again -> single Backspace erases entire selected path -> type "/B"
            navigatedTo = null
            trigger = 2
            scene.render(80_000_000L)
            scene.render(96_000_000L)
            assertTrue(focused)

            scene.sendKeyEvent(keyEvent(Key.Backspace, KeyEventType.KeyDown, AwtKeyEvent.VK_BACK_SPACE))
            scene.sendKeyEvent(keyEvent(Key.Backspace, KeyEventType.KeyUp, AwtKeyEvent.VK_BACK_SPACE))
            scene.render(104_000_000L)
            typeChar(scene, Key.Slash, AwtKeyEvent.VK_SLASH, '/')
            typeChar(scene, Key.B, AwtKeyEvent.VK_B, 'B')
            scene.render(112_000_000L)
            scene.sendKeyEvent(keyEvent(Key.Enter, KeyEventType.KeyDown, AwtKeyEvent.VK_ENTER))
            scene.render(128_000_000L)
            assertEquals("/B", navigatedTo)
        } finally {
            scene.close()
        }
    }
}

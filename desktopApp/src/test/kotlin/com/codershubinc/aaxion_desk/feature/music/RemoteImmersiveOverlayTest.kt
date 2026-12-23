package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.model.RemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Component
import java.awt.event.KeyEvent as AwtKeyEvent

@OptIn(InternalComposeUiApi::class)
class RemoteImmersiveOverlayTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildWsClient(): Pair<PreferencesStore, LiveStatsWsClient> {
        val dataDir = tempFolder.newFolder("remote-data").toPath()
        val cfgDir = tempFolder.newFolder("remote-cfg").toPath()
        val prefs = PreferencesStore(cfgDir)
        val tokenMgr = TokenManager(cfgDir)
        val statsDb = MusicStatsDb(dataDir, todayDateProvider = { "2026-12-23" })
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)
        val syncMgr = StatsSyncManager(statsDb, videoDb, prefs, tokenMgr, recent)
        val wsClient = LiveStatsWsClient(statsDb, videoDb, prefs, tokenMgr, syncMgr, recent)
        return prefs to wsClient
    }

    @Suppress("UNCHECKED_CAST")
    private fun setRemoteDevices(wsClient: LiveStatsWsClient, states: List<RemoteNowPlayingState>) {
        val activeField = LiveStatsWsClient::class.java.getDeclaredField("_activeNowPlaying")
        activeField.isAccessible = true
        (activeField.get(wsClient) as MutableStateFlow<RemoteNowPlayingState?>).value = states.firstOrNull()

        val devicesField = LiveStatsWsClient::class.java.getDeclaredField("_deviceStates")
        devicesField.isAccessible = true
        (devicesField.get(wsClient) as MutableStateFlow<List<RemoteNowPlayingState>>).value = states
    }

    private fun syntheticKeyEvent(key: Key, awtCode: Int = AwtKeyEvent.VK_UNDEFINED): KeyEvent {
        val awtEvent = AwtKeyEvent(
            object : Component() {},
            AwtKeyEvent.KEY_PRESSED,
            System.currentTimeMillis(),
            0,
            awtCode,
            AwtKeyEvent.CHAR_UNDEFINED
        )
        return KeyEvent(
            key = key,
            type = KeyEventType.KeyDown,
            codePoint = 0,
            nativeEvent = awtEvent
        )
    }

    @Test
    fun remoteImmersiveRendersWideAndNarrowAndRespondsToShortcuts() {
        val (prefs, wsClient) = buildWsClient()
        val statsDb = MusicStatsDb(tempFolder.newFolder("stats2").toPath())
        val videoDb = VideoMetadataCacheDb(tempFolder.newFolder("video2").toPath())
        val syncMgr = StatsSyncManager(statsDb, videoDb, prefs, TokenManager(tempFolder.newFolder("tok2").toPath()))
        val remote = RemoteNowPlayingState(
            deviceId = "android-tab-1",
            deviceName = "TB132FU",
            platform = "android",
            sessionId = "sess-1",
            songKey = "songkey1",
            playbackStatus = "Playing",
            title = "Awari",
            artists = listOf("Adnan Dhool"),
            album = "Ek Villain",
            trackId = 12L,
            positionMs = 45_000L,
            durationMs = 240_000L,
            sourceApp = "aaxion_mob",
            updatedAtMs = 1_000L
        )
        setRemoteDevices(wsClient, listOf(remote))

        var underlyingClicked by mutableStateOf(false)
        var collapsed by mutableStateOf(false)
        var queueToggled by mutableStateOf(false)
        var fullscreenToggled by mutableStateOf(false)

        val scene = ImageComposeScene(
            width = 1280,
            height = 800,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().clickable { underlyingClicked = true }) {
                        Text("Background")
                    }
                    RemoteImmersiveOverlay(
                        initialDeviceId = remote.deviceId,
                        serverUri = "http://127.0.0.1:8080",
                        token = "",
                        preferencesStore = prefs,
                        liveStatsWsClient = wsClient,
                        statsSyncManager = syncMgr,
                        isFullscreen = false,
                        showQueue = false,
                        onToggleQueue = { queueToggled = true },
                        onToggleFullscreen = { fullscreenToggled = true },
                        onCollapse = { collapsed = true }
                    )
                }
            }
        }

        try {
            scene.render()
            // Clicking blank backdrop must not leak through to underlying layer
            scene.sendPointerEvent(PointerEventType.Press, Offset(640f, 360f))
            scene.sendPointerEvent(PointerEventType.Release, Offset(640f, 360f))
            scene.render()
            assertFalse(underlyingClicked)

            // Minimize button click in top bar collapses overlay
            scene.sendPointerEvent(PointerEventType.Press, Offset(1202f, 31f))
            scene.sendPointerEvent(PointerEventType.Release, Offset(1202f, 31f))
            scene.render()
            assertTrue(collapsed)

            // Fullscreen key shortcut F
            scene.sendKeyEvent(syntheticKeyEvent(Key.F))
            scene.render()
            assertTrue(fullscreenToggled)

            // Queue shortcut Q
            scene.sendKeyEvent(syntheticKeyEvent(Key.Q))
            scene.render()
            assertTrue(queueToggled)
        } finally {
            scene.close()
            wsClient.stop()
        }
    }

    @Test
    fun remoteCardAndMiniIslandRenderAndDispatchOpenCallbacks() {
        val (_, wsClient) = buildWsClient()
        val remote = RemoteNowPlayingState(
            deviceId = "android-phone",
            deviceName = "Pixel 8",
            platform = "android",
            sessionId = "sess-2",
            songKey = "k2",
            playbackStatus = "Playing",
            title = "Kun Faya Kun",
            artists = listOf("A.R. Rahman"),
            album = "Rockstar",
            positionMs = 30_000L,
            durationMs = 300_000L,
            updatedAtMs = 2_000L
        )
        setRemoteDevices(wsClient, listOf(remote))

        var openedFromCard = false
        var openedFromIsland = false
        var dismissedIsland = false

        val cardScene = ImageComposeScene(
            width = 760,
            height = 240,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                RemoteNowPlayingCard(
                    remoteState = remote,
                    serverUri = "http://127.0.0.1:8080",
                    token = "",
                    liveStatsWsClient = wsClient,
                    onOpenRemoteImmersive = { openedFromCard = true }
                )
            }
        }
        try {
            cardScene.render()
            cardScene.sendPointerEvent(PointerEventType.Press, Offset(200f, 110f))
            cardScene.sendPointerEvent(PointerEventType.Release, Offset(200f, 110f))
            cardScene.render()
            assertTrue(openedFromCard)
        } finally {
            cardScene.close()
        }

        val islandScene = ImageComposeScene(
            width = 1100,
            height = 100,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                RemoteMiniPlayerIsland(
                    remoteState = remote,
                    serverUri = "http://127.0.0.1:8080",
                    token = "",
                    liveStatsWsClient = wsClient,
                    onOpenRemoteImmersive = { openedFromIsland = true },
                    onDismiss = { dismissedIsland = true }
                )
            }
        }
        try {
            islandScene.render()
            islandScene.sendPointerEvent(PointerEventType.Press, Offset(150f, 50f))
            islandScene.sendPointerEvent(PointerEventType.Release, Offset(150f, 50f))
            islandScene.render()
            assertTrue(openedFromIsland)
            assertFalse(dismissedIsland)
        } finally {
            islandScene.close()
            wsClient.stop()
        }
    }
}

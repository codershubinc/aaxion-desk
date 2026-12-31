package com.codershubinc.aaxion_desk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import java.awt.event.MouseEvent
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import javax.swing.SwingUtilities
import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.data.AuthRepository
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.StatsBackupManager
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.UploadRepository
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.core.media.MediaDirectoryManager
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.core.media.mediasession.DesktopMediaSessionManager
import com.codershubinc.aaxion_desk.core.media.mediasession.MediaArtworkCache
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.core.media.music.MusicSessionTracker
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitlesRepository
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.model.AccentTheme
import com.codershubinc.aaxion_desk.core.model.RemotePlaybackCommand
import com.codershubinc.aaxion_desk.core.model.selectRemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.network.AaxionNetworkManager
import com.codershubinc.aaxion_desk.core.network.DiscoveryLog
import com.codershubinc.aaxion_desk.core.network.JmDnsServerDiscovery
import com.codershubinc.aaxion_desk.core.network.LanServerResolver
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.NetworkGlobalState
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.ServerPingHelper
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.network.buildArtworkUrl
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.core.upload.UploadManager
import com.codershubinc.aaxion_desk.core.update.AppUpdateManager
import com.codershubinc.aaxion_desk.platform.SingleInstanceGuard
import com.codershubinc.aaxion_desk.feature.account.AccountScreen
import com.codershubinc.aaxion_desk.feature.account.resolveUserMediaUrl
import com.codershubinc.aaxion_desk.feature.auth.AuthViewModel
import com.codershubinc.aaxion_desk.feature.auth.LoginScreen
import com.codershubinc.aaxion_desk.feature.drive.DriveViewModel
import com.codershubinc.aaxion_desk.feature.drive.components.DriveFilesView
import com.codershubinc.aaxion_desk.feature.drive.components.SidebarUploadTile
import com.codershubinc.aaxion_desk.feature.home.HomeScreen
import com.codershubinc.aaxion_desk.feature.mediahub.MediaHubScreen
import com.codershubinc.aaxion_desk.feature.mediahub.MediaHubViewModel
import com.codershubinc.aaxion_desk.feature.music.MusicImmersiveOverlay
import com.codershubinc.aaxion_desk.feature.music.MusicMiniPlayerIsland
import com.codershubinc.aaxion_desk.feature.music.MusicScreen
import com.codershubinc.aaxion_desk.feature.music.MusicViewModel
import com.codershubinc.aaxion_desk.feature.music.RemoteImmersiveOverlay
import com.codershubinc.aaxion_desk.feature.music.RemoteMiniPlayerIsland
import com.codershubinc.aaxion_desk.feature.network.NetworkManagerScreen
import com.codershubinc.aaxion_desk.feature.network.SidebarSignOutFooter
import com.codershubinc.aaxion_desk.feature.settings.SettingsScreen
import com.codershubinc.aaxion_desk.feature.storage.SidebarDriveMountPopup
import com.codershubinc.aaxion_desk.feature.storage.SidebarStorageDevices
import com.codershubinc.aaxion_desk.feature.storage.StorageScreen
import com.codershubinc.aaxion_desk.feature.viewer.DesktopVideoPlayerOverlay
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandResourceCache
import com.codershubinc.aaxion_desk.ui.components.AaxionCard
import com.codershubinc.aaxion_desk.ui.components.AaxionDynamicBrandWordmark
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.ToastKind
import com.codershubinc.aaxion_desk.ui.components.decodeSquareArtworkFallbackWithSkia
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.components.resolveAaxionPageBranding
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Files
import kotlin.math.roundToInt

private enum class DesktopNavTab(
    val label: String,
    val icon: ImageVector,
    val shortcutHint: String,
    val isSystemGroup: Boolean = false,
    val brandIndex: Int = 0
) {
    HOME("Home", Icons.Default.Home, "Ctrl+1", brandIndex = 0),
    DRIVE("My Drive", Icons.Default.Folder, "Ctrl+2", brandIndex = 1),
    MUSIC("Music", Icons.Default.LibraryMusic, "Ctrl+3", brandIndex = 2),
    MEDIA_HUB("Watch Library", Icons.Default.Movie, "Ctrl+4", brandIndex = 5),
    STORAGE("Storage & Hub", Icons.Default.Storage, "Ctrl+5", isSystemGroup = true, brandIndex = 3),
    SETTINGS("Settings", Icons.Default.Settings, "Ctrl+6", isSystemGroup = true, brandIndex = 4),
    NETWORK("Network Manager", Icons.Default.Hub, "Ctrl+7", isSystemGroup = true, brandIndex = 7),
    ACCOUNT("Account", Icons.Default.Person, "Ctrl+8", isSystemGroup = true, brandIndex = 8)
}

private fun loadAppWindowIcon(): Painter? =
    AaxionBrandResourceCache.loadBitmap(AaxionBrandIconAsset.LOGO)?.let(::BitmapPainter)

fun main() {
    val singleInstanceGuard = when (val result = SingleInstanceGuard.acquireOrFocusExisting()) {
        is SingleInstanceGuard.AcquisitionResult.Primary -> result.guard
        is SingleInstanceGuard.AcquisitionResult.Secondary -> return
    }
    Runtime.getRuntime().addShutdownHook(
        Thread(
            {
                runCatching { singleInstanceGuard.close() }
                runCatching { JmDnsServerDiscovery.terminateActiveSubprocesses() }
            },
            "aaxion-desk-shutdown-hook"
        )
    )

    try {
        application {
            val windowState = rememberWindowState(
                size = DpSize(1280.dp, 820.dp),
                position = WindowPosition(Alignment.Center)
            )

    val appScope = rememberCoroutineScope()
    val preferencesStore = remember { PreferencesStore() }
    val tokenManager = remember { TokenManager() }
    val authRepository = remember {
        AuthRepository(tokenManager = tokenManager, preferencesStore = preferencesStore).apply {
            installHttpAuthHooks()
        }
    }
    val serverPingHelper = remember { ServerPingHelper() }
    val serverDiscovery = remember { JmDnsServerDiscovery() }
    val lanServerResolver = remember {
        LanServerResolver(
            serverDiscovery = serverDiscovery,
            pingHelper = serverPingHelper
        )
    }
    val networkManager = remember {
        AaxionNetworkManager(
            tokenManager = tokenManager,
            preferencesStore = preferencesStore,
            pingHelper = serverPingHelper,
            serverDiscovery = serverDiscovery,
            lanServerResolver = lanServerResolver
        )
    }
    val authViewModel = remember {
        AuthViewModel(
            scope = appScope,
            authRepository = authRepository,
            preferencesStore = preferencesStore,
            tokenManager = tokenManager,
            pingHelper = serverPingHelper,
            serverDiscovery = serverDiscovery
        )
    }

    val mediaDirectoryManager = remember { MediaDirectoryManager(preferencesStore) }
    val omdbCacheDb = remember { OmdbMetadataCacheDb() }
    val videoCacheDb = remember { VideoMetadataCacheDb() }
    val musicStatsDb = remember { MusicStatsDb() }
    val posterCache = remember { PosterCacheManager() }
    val omdbClient = remember { OmdbClient(preferencesStore, omdbCacheDb, tokenManager) }
    val watchLibraryManager = remember { WatchLibraryManager(preferencesStore) }
    val recentPlaybackManager = remember {
        RecentPlaybackManager(
            videoDb = videoCacheDb,
            omdbDb = omdbCacheDb,
            musicStatsDb = musicStatsDb
        )
    }
    val statsBackupManager = remember {
        StatsBackupManager(
            statsDb = musicStatsDb,
            videoDb = videoCacheDb,
            preferencesStore = preferencesStore,
            recentPlaybackManager = recentPlaybackManager
        )
    }
    val statsSyncManager = remember {
        StatsSyncManager(
            statsDb = musicStatsDb,
            videoDb = videoCacheDb,
            preferencesStore = preferencesStore,
            tokenManager = tokenManager,
            recentPlaybackManager = recentPlaybackManager
        )
    }
    val liveStatsWsClient = remember {
        LiveStatsWsClient(
            statsDb = musicStatsDb,
            videoDb = videoCacheDb,
            preferencesStore = preferencesStore,
            tokenManager = tokenManager,
            syncManager = statsSyncManager,
            recentPlaybackManager = recentPlaybackManager
        )
    }
    val musicSessionTracker = remember { MusicSessionTracker(musicStatsDb) }
    val uploadRepository = remember { UploadRepository() }
    val uploadManager = remember { UploadManager(tokenManager, uploadRepository, appScope) }
    val mediaArtworkCache = remember {
        MediaArtworkCache(
            rawBytesLookup = { url ->
                posterCache.getCachedFile(url)?.let { path ->
                    runCatching { Files.readAllBytes(path) }.getOrNull()
                }
            },
            fallbackImageDecoder = { bytes, contentType, url, maxSidePx ->
                decodeSquareArtworkFallbackWithSkia(
                    bytes = bytes,
                    contentType = contentType,
                    url = url,
                    targetSquareMaxPx = maxSidePx
                )
            }
        )
    }
    val mediaSessionManager = remember {
        DesktopMediaSessionManager(artworkCache = mediaArtworkCache)
    }
    val mediaEngine = remember { AaxionMediaEngine() }
    val musicController = remember {
        MusicPlayerController(
            mediaEngine = mediaEngine,
            recentPlaybackManager = recentPlaybackManager,
            mediaSessionManager = mediaSessionManager,
            sessionTracker = musicSessionTracker,
            statsSyncManager = statsSyncManager,
            liveStatsWsClient = liveStatsWsClient,
            tokenManager = tokenManager,
            scope = appScope
        )
    }
    val musicSubtitlesRepository = remember(tokenManager) {
        MusicSubtitlesRepository(tokenManager = tokenManager)
    }
    val videoController = remember {
        VideoPlayerController(
            mediaEngine = mediaEngine,
            videoDb = videoCacheDb,
            watchLibraryManager = watchLibraryManager,
            omdbClient = omdbClient,
            recentPlaybackManager = recentPlaybackManager,
            tokenManager = tokenManager,
            mediaSessionManager = mediaSessionManager,
            preferencesStore = preferencesStore,
            statsSyncManager = statsSyncManager,
            liveStatsWsClient = liveStatsWsClient,
            scope = appScope
        )
    }

    val driveViewModel = remember {
        DriveViewModel(
            scope = appScope,
            tokenManager = tokenManager,
            preferencesStore = preferencesStore,
            mediaDirectoryManager = mediaDirectoryManager,
            omdbCacheDb = omdbCacheDb,
            omdbClient = omdbClient,
            uploadManager = uploadManager
        )
    }
    val musicViewModel = remember { MusicViewModel(appScope, tokenManager) }
    val mediaHubViewModel = remember { MediaHubViewModel(appScope, watchLibraryManager) }
    val appUpdateManager = remember { AppUpdateManager() }

    DisposableEffect(authRepository, mediaEngine, mediaSessionManager, networkManager, liveStatsWsClient) {
        val refreshJob = authRepository.startProactiveRefreshLoop(appScope)
        networkManager.start(appScope)
        recentPlaybackManager.onTombstoneAdded = {
            appScope.launch(Dispatchers.IO) { statsSyncManager.syncPlaybackProgress() }
        }
        statsSyncManager.artworkBytesProvider = { songKey ->
            val currentMusic = musicController.uiState.value
            val matchedTrack = currentMusic.queue.firstOrNull { item ->
                SongKeyHelper.buildSongKey(item.title, item.artist) == songKey
            } ?: currentMusic.activeTrack
            val artUrl = matchedTrack?.artworkUrl?.takeIf { it.isNotBlank() } ?: currentMusic.artworkUrl
            artUrl?.let { url ->
                withContext(Dispatchers.IO) {
                    mediaArtworkCache.getOrFetchCroppedJpegBytes(url)
                }
            }
        }
        liveStatsWsClient.isLocalPathPlayingProvider = { path ->
            videoController.isPlayerOpen.value && videoController.uiState.value.rawPath == path
        }
        statsSyncManager.isLocalMusicPlayingProvider = {
            musicController.uiState.value.let { it.isActive && it.isPlaying }
        }
        liveStatsWsClient.onRemoteCommand = { cmd ->
            if (videoController.isPlayerOpen.value) {
                when (cmd) {
                    RemotePlaybackCommand.PlayPause -> videoController.togglePlayPause()
                    RemotePlaybackCommand.Next -> videoController.playNextEpisode()
                    RemotePlaybackCommand.Previous -> videoController.playPreviousEpisode()
                    is RemotePlaybackCommand.Seek -> videoController.seekTo(cmd.positionMs)
                }
            } else if (musicController.uiState.value.isActive) {
                when (cmd) {
                    RemotePlaybackCommand.PlayPause -> musicController.togglePlayPause()
                    RemotePlaybackCommand.Next -> musicController.playNext()
                    RemotePlaybackCommand.Previous -> musicController.playPrevious()
                    is RemotePlaybackCommand.Seek -> musicController.seekTo(cmd.positionMs)
                }
            }
        }
        liveStatsWsClient.onVolumeSync = { cmd ->
            musicController.handleRemoteVolumeSync(cmd)
        }
        liveStatsWsClient.onQueueReplace = { dto ->
            musicController.handleRemoteQueueReplace(dto)
        }
        liveStatsWsClient.onQueueCursor = { cursor ->
            musicController.handleRemoteQueueCursor(cursor)
        }
        liveStatsWsClient.onQueueAction = { action ->
            musicController.handleRemoteQueueAction(action)
        }
        liveStatsWsClient.onNotification = { _, title, msg ->
            if (title.isNotBlank() || msg.isNotBlank()) {
                AaxionToast.show(if (msg.isNotBlank()) "$title: $msg" else title)
                com.codershubinc.aaxion_desk.platform.DesktopNotificationHelper.show(title, msg)
            }
        }
        liveStatsWsClient.onPermissionsUpdated = { _, _ ->
            appScope.launch(Dispatchers.IO) {
                authRepository.refreshUserProfile()
            }
        }
        authRepository.onAccountSwitched = { prevId, nextId ->
            runCatching { statsBackupManager.ensureDailyBackupIfDue() }
            runCatching { musicStatsDb.clearAll() }
            runCatching { videoCacheDb.clearAll() }
            runCatching { recentPlaybackManager.clearAll() }
            AaxionToast.show("Switched account ($prevId -> $nextId). Reset local sync cache.")
        }
        onDispose {
            networkManager.stop()
            liveStatsWsClient.stop()
            refreshJob.cancel()
            videoController.closePlayer()
            musicController.stop()
            mediaEngine.release()
            mediaSessionManager.release()
            singleInstanceGuard.close()
            JmDnsServerDiscovery.terminateActiveSubprocesses()
        }
    }

    val prefs by preferencesStore.preferences.collectAsState()
    val session by tokenManager.session.collectAsState()
    val networkState by networkManager.state.collectAsState()

    LaunchedEffect(Unit) {
        appScope.launch(Dispatchers.IO) {
            runCatching { mediaEngine.prewarm() }
        }
        appScope.launch(Dispatchers.IO) {
            runCatching { statsBackupManager.ensureDailyBackupIfDue() }
        }
    }

    LaunchedEffect(session?.serverUri, session?.accessToken) {
        val activeSession = session
        if (activeSession != null && activeSession.serverUri.isNotBlank() && activeSession.accessToken.isNotBlank()) {
            appScope.launch(Dispatchers.IO) {
                authRepository.refreshUserProfile()
                statsSyncManager.onLoggedIn()
            }
            liveStatsWsClient.restart(appScope)
        } else {
            liveStatsWsClient.stop()
        }
    }

    var lastToastServerUri by remember { mutableStateOf(tokenManager.getServerUri().orEmpty()) }
    LaunchedEffect(networkState.serverUri) {
        val updatedUri = networkState.serverUri
        if (updatedUri.isNotBlank() && lastToastServerUri.isNotBlank() && !updatedUri.equals(lastToastServerUri, ignoreCase = true)) {
            AaxionToast.success("Connected server IP: $updatedUri")
        }
        if (updatedUri.isNotBlank()) {
            lastToastServerUri = updatedUri
        }
    }

    fun switchServerUri(targetUri: String, serverName: String = "") {
        val cleanTarget = targetUri.trim()
        if (cleanTarget.isBlank() || networkState.isSwitchingServer) return
        appScope.launch {
            val status = networkManager.switchServerUri(cleanTarget, serverName, requireAuthVerification = true)
            if (status.isReachable) {
                AaxionToast.success("Switched server to ${status.serverUri}")
            } else {
                AaxionToast.error(status.errorMessage ?: "Unable to reach or authenticate $cleanTarget")
            }
        }
    }

    fun resolveServerViaMdns(manual: Boolean) {
        if (networkState.isScanningLan) return
        appScope.launch {
            val resolved = networkManager.discoverAndSwitchBestIp(manual = manual)
            if (resolved != null && manual) {
                AaxionToast.show("Verified server via _aaxion._tcp: ${resolved.server.uri}")
            } else if (resolved == null && manual) {
                AaxionToast.warning("No matching _aaxion._tcp server found on LAN")
            }
        }
    }

    val isPlayerOpen by videoController.isPlayerOpen.collectAsState()
    val musicState by musicController.uiState.collectAsState()
    val isAudioSessionActive = !isPlayerOpen && musicState.isActive && musicState.title.isNotBlank()
    val localStatsDeviceId = remember { preferencesStore.getOrCreateStatsDeviceId() }
    val activeNowPlaying by liveStatsWsClient.activeNowPlaying.collectAsState()
    val remoteDeviceStates by liveStatsWsClient.deviceStates.collectAsState()
    val activeRemoteState = remember(activeNowPlaying, remoteDeviceStates, localStatsDeviceId) {
        selectRemoteNowPlayingState(activeNowPlaying, remoteDeviceStates, localStatsDeviceId)
    }
    var isMusicImmersiveOpen by remember { mutableStateOf(false) }
    var isMusicImmersiveQueueOpen by remember { mutableStateOf(true) }
    var musicQueueSearchFocused by remember { mutableStateOf(false) }
    var isRemoteImmersiveOpen by remember { mutableStateOf(false) }
    var remoteImmersiveDeviceId by remember { mutableStateOf<String?>(null) }
    var isRemoteImmersiveQueueOpen by remember { mutableStateOf(false) }
    var remoteQueueSearchFocused by remember { mutableStateOf(false) }
    var dismissedRemoteDockKey by remember { mutableStateOf<String?>(null) }
    val remoteDockKey = activeRemoteState?.let { "${it.deviceId}|${it.songKey}|${it.title}" }
    LaunchedEffect(remoteDockKey) {
        if (remoteDockKey != null && remoteDockKey != dismissedRemoteDockKey) {
            dismissedRemoteDockKey = null
        }
    }
    fun openRemoteImmersive(deviceId: String? = null) {
        remoteImmersiveDeviceId = deviceId ?: activeRemoteState?.deviceId
        isMusicImmersiveOpen = false
        isRemoteImmersiveOpen = true
    }
    var activeTab by remember { mutableStateOf(DesktopNavTab.HOME) }
    var lastNonMusicTab by remember { mutableStateOf(DesktopNavTab.HOME) }
    fun selectTab(tab: DesktopNavTab) {
        if (tab != DesktopNavTab.MUSIC) {
            lastNonMusicTab = tab
        }
        activeTab = tab
    }
    val driveSearchFocusRequester = remember { FocusRequester() }
    var driveSearchFocused by remember { mutableStateOf(false) }
    var drivePathFocused by remember { mutableStateOf(false) }
    var musicTypingFocused by remember { mutableStateOf(false) }
    var networkTypingFocused by remember { mutableStateOf(false) }
    var driveHasOpenOverlay by remember { mutableStateOf(false) }
    var driveOpenSelectedTrigger by remember { mutableStateOf(0) }
    var driveEditPathTrigger by remember { mutableStateOf(0) }
    var clearFocusAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var preFullscreenPlacement by remember { mutableStateOf(WindowPlacement.Floating) }
    var isAppFullscreenLocked by remember { mutableStateOf(false) }
    var restoreMaximizedPending by remember { mutableStateOf(false) }

    fun enterFullscreen(lockForApp: Boolean) {
        if (windowState.placement != WindowPlacement.Fullscreen) {
            preFullscreenPlacement = windowState.placement
            windowState.placement = WindowPlacement.Fullscreen
        }
        if (lockForApp) {
            isAppFullscreenLocked = true
        }
    }

    fun exitFullscreen() {
        isAppFullscreenLocked = false
        if (windowState.placement != WindowPlacement.Fullscreen) return
        val restoreTarget = preFullscreenPlacement
        if (restoreTarget == WindowPlacement.Maximized) {
            // ComposeWindow.setPlacement(Maximized) does not call setFullscreen(false),
            // so step through Floating first to exit native fullscreen cleanly.
            windowState.placement = WindowPlacement.Floating
            restoreMaximizedPending = true
        } else {
            windowState.placement = restoreTarget
        }
    }

    fun toggleFullscreen(fromF11: Boolean = false) {
        if (windowState.placement == WindowPlacement.Fullscreen) {
            exitFullscreen()
        } else {
            enterFullscreen(lockForApp = fromF11)
        }
    }

    LaunchedEffect(restoreMaximizedPending) {
        if (restoreMaximizedPending) {
            delay(50L)
            windowState.placement = WindowPlacement.Maximized
            restoreMaximizedPending = false
        }
    }

    LaunchedEffect(isPlayerOpen, isMusicImmersiveOpen, isRemoteImmersiveOpen, isAudioSessionActive, activeRemoteState) {
        if (!isAudioSessionActive && isMusicImmersiveOpen) {
            isMusicImmersiveOpen = false
        }
        if ((activeRemoteState == null || isPlayerOpen) && isRemoteImmersiveOpen) {
            isRemoteImmersiveOpen = false
        }
        if (!isMusicImmersiveOpen) {
            musicQueueSearchFocused = false
        }
        if (!isRemoteImmersiveOpen) {
            remoteQueueSearchFocused = false
        }
        if (!isPlayerOpen && !isMusicImmersiveOpen && !isRemoteImmersiveOpen && !isAppFullscreenLocked &&
            windowState.placement == WindowPlacement.Fullscreen
        ) {
            exitFullscreen()
        }
    }

    val appWindowIcon = remember { loadAppWindowIcon() }

    Window(
        onCloseRequest = {
            networkManager.stop()
            liveStatsWsClient.stop()
            videoController.closePlayer()
            musicController.stop()
            mediaEngine.release()
            mediaSessionManager.release()
            singleInstanceGuard.close()
            JmDnsServerDiscovery.terminateActiveSubprocesses()
            exitApplication()
        },
        state = windowState,
        icon = appWindowIcon,
        title = "${AppConstants.APP_NAME} — v${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODENAME})",
        onPreviewKeyEvent = { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown) {
                false
            } else if (keyEvent.key == Key.F11 && !keyEvent.isCtrlPressed && !keyEvent.isAltPressed && !keyEvent.isMetaPressed) {
                toggleFullscreen(fromF11 = true)
                true
            } else if (isPlayerOpen) {
                when (keyEvent.key) {
                    Key.Escape -> {
                        if (windowState.placement == WindowPlacement.Fullscreen) {
                            exitFullscreen()
                        } else {
                            videoController.closePlayer()
                        }
                        true
                    }
                    Key.Spacebar -> {
                        videoController.togglePlayPause()
                        true
                    }
                    Key.DirectionLeft -> {
                        videoController.seekBy(-10_000L)
                        true
                    }
                    Key.DirectionRight -> {
                        videoController.seekBy(10_000L)
                        true
                    }
                    Key.DirectionUp -> {
                        videoController.setVolume(videoController.uiState.value.volumePercent + 5)
                        true
                    }
                    Key.DirectionDown -> {
                        videoController.setVolume(videoController.uiState.value.volumePercent - 5)
                        true
                    }
                    Key.M -> {
                        videoController.toggleMute()
                        true
                    }
                    Key.F -> {
                        toggleFullscreen(fromF11 = false)
                        true
                    }
                    else -> false
                }
            } else if (isRemoteImmersiveOpen && !isPlayerOpen && activeRemoteState != null) {
                if (remoteQueueSearchFocused) {
                    false
                } else if (keyEvent.isCtrlPressed || keyEvent.isAltPressed || keyEvent.isMetaPressed) {
                    false
                } else {
                    when (keyEvent.key) {
                        Key.Escape -> {
                            when {
                                isRemoteImmersiveQueueOpen -> isRemoteImmersiveQueueOpen = false
                                windowState.placement == WindowPlacement.Fullscreen -> exitFullscreen()
                                else -> isRemoteImmersiveOpen = false
                            }
                            true
                        }
                        Key.I -> {
                            isRemoteImmersiveOpen = false
                            true
                        }
                        Key.Q -> {
                            isRemoteImmersiveQueueOpen = !isRemoteImmersiveQueueOpen
                            true
                        }
                        Key.F -> {
                            toggleFullscreen(fromF11 = false)
                            true
                        }
                        else -> false
                    }
                }
            } else if (isMusicImmersiveOpen && !isPlayerOpen && musicController.uiState.value.let { it.isActive && it.title.isNotBlank() }) {
                if (musicQueueSearchFocused) {
                    false
                } else if (keyEvent.isCtrlPressed || keyEvent.isAltPressed || keyEvent.isMetaPressed) {
                    false
                } else {
                    when (keyEvent.key) {
                        Key.Escape -> {
                            if (windowState.placement == WindowPlacement.Fullscreen) {
                                exitFullscreen()
                            } else {
                                isMusicImmersiveOpen = false
                            }
                            true
                        }
                        Key.I -> {
                            isMusicImmersiveOpen = false
                            true
                        }
                        Key.Spacebar -> {
                            musicController.togglePlayPause()
                            true
                        }
                        Key.DirectionLeft -> {
                            musicController.seekBy(-10_000L)
                            true
                        }
                        Key.DirectionRight -> {
                            musicController.seekBy(10_000L)
                            true
                        }
                        Key.DirectionUp -> {
                            musicController.setVolume(musicController.uiState.value.volumePercent + 5)
                            true
                        }
                        Key.DirectionDown -> {
                            musicController.setVolume(musicController.uiState.value.volumePercent - 5)
                            true
                        }
                        Key.N -> {
                            musicController.playNext()
                            true
                        }
                        Key.P -> {
                            musicController.playPrevious()
                            true
                        }
                        Key.S -> {
                            musicController.toggleShuffle()
                            true
                        }
                        Key.R -> {
                            musicController.toggleRepeat()
                            true
                        }
                        Key.Q -> {
                            isMusicImmersiveQueueOpen = !isMusicImmersiveQueueOpen
                            true
                        }
                        Key.M -> {
                            musicController.toggleMute()
                            true
                        }
                        Key.F -> {
                            toggleFullscreen(fromF11 = false)
                            true
                        }
                        else -> false
                    }
                }
            } else if (session != null && !driveHasOpenOverlay) {
                val modCtrlOrMeta = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                if (isAudioSessionActive && (
                        (modCtrlOrMeta && keyEvent.key == Key.I) ||
                            (!modCtrlOrMeta && !keyEvent.isAltPressed && keyEvent.key == Key.I &&
                                !driveSearchFocused && !drivePathFocused && !musicTypingFocused && !networkTypingFocused &&
                                activeTab != DesktopNavTab.SETTINGS && activeTab != DesktopNavTab.ACCOUNT)
                        )
                ) {
                    isMusicImmersiveOpen = true
                    return@Window true
                }
                if (!isAudioSessionActive && activeRemoteState != null && !isRemoteImmersiveOpen && (
                        (modCtrlOrMeta && keyEvent.key == Key.I) ||
                            (!modCtrlOrMeta && !keyEvent.isAltPressed && keyEvent.key == Key.I &&
                                !driveSearchFocused && !drivePathFocused && !musicTypingFocused && !networkTypingFocused &&
                                activeTab != DesktopNavTab.SETTINGS && activeTab != DesktopNavTab.ACCOUNT)
                        )
                ) {
                    openRemoteImmersive(activeRemoteState.deviceId)
                    return@Window true
                }
                if (modCtrlOrMeta) {
                    val tabTarget = when (keyEvent.key) {
                        Key.One -> DesktopNavTab.HOME
                        Key.Two -> DesktopNavTab.DRIVE
                        Key.Three -> DesktopNavTab.MUSIC
                        Key.Four -> if (watchLibraryManager.isConfigured()) DesktopNavTab.MEDIA_HUB else null
                        Key.Five -> DesktopNavTab.STORAGE
                        Key.Six -> DesktopNavTab.SETTINGS
                        Key.Seven -> DesktopNavTab.NETWORK
                        Key.Eight -> DesktopNavTab.ACCOUNT
                        else -> null
                    }
                    if (tabTarget != null) {
                        selectTab(tabTarget)
                        return@Window true
                    }
                }
                if (activeTab == DesktopNavTab.MUSIC && !musicTypingFocused && !modCtrlOrMeta && !keyEvent.isAltPressed) {
                    val handledMusicKey = when {
                        isAudioSessionActive && keyEvent.key == Key.Spacebar -> {
                            musicController.togglePlayPause()
                            true
                        }
                        isAudioSessionActive && keyEvent.key == Key.DirectionLeft -> {
                            musicController.seekBy(-10_000L)
                            true
                        }
                        isAudioSessionActive && keyEvent.key == Key.DirectionRight -> {
                            musicController.seekBy(10_000L)
                            true
                        }
                        isAudioSessionActive && keyEvent.key == Key.N -> {
                            musicController.playNext()
                            true
                        }
                        isAudioSessionActive && keyEvent.key == Key.P -> {
                            musicController.playPrevious()
                            true
                        }
                        keyEvent.key == Key.S -> {
                            musicController.toggleShuffle()
                            true
                        }
                        keyEvent.key == Key.R -> {
                            musicController.toggleRepeat()
                            true
                        }
                        isAudioSessionActive && keyEvent.key == Key.M -> {
                            musicController.toggleMute()
                            true
                        }
                        else -> false
                    }
                    if (handledMusicKey) return@Window true
                }
                if (activeTab != DesktopNavTab.DRIVE) {
                    false
                } else {
                    val driveTypingFocused = driveSearchFocused || drivePathFocused
                    when {
                        keyEvent.key == Key.Backspace && !driveTypingFocused -> {
                            driveViewModel.navigateBack()
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionLeft -> {
                            driveViewModel.navigateBack()
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionRight -> {
                            driveViewModel.navigateForward()
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionUp -> {
                            driveViewModel.navigateUp()
                        }
                        !driveTypingFocused && !keyEvent.isAltPressed && !modCtrlOrMeta &&
                            keyEvent.key in setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown) -> {
                            val extend = keyEvent.isShiftPressed
                            when (keyEvent.key) {
                                Key.DirectionLeft -> driveViewModel.moveSelectionByArrow(deltaX = -1, deltaY = 0, extendSelection = extend)
                                Key.DirectionRight -> driveViewModel.moveSelectionByArrow(deltaX = 1, deltaY = 0, extendSelection = extend)
                                Key.DirectionUp -> driveViewModel.moveSelectionByArrow(deltaX = 0, deltaY = -1, extendSelection = extend)
                                Key.DirectionDown -> driveViewModel.moveSelectionByArrow(deltaX = 0, deltaY = 1, extendSelection = extend)
                                else -> false
                            }
                        }
                        modCtrlOrMeta && keyEvent.key == Key.A && !driveTypingFocused -> {
                            driveViewModel.selectAllFiltered()
                            true
                        }
                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                            !driveTypingFocused &&
                            driveViewModel.uiState.value.selectedPaths.size == 1 &&
                            !driveViewModel.uiState.value.isMultiSelectActive -> {
                            driveOpenSelectedTrigger++
                            true
                        }
                        modCtrlOrMeta && keyEvent.key == Key.F -> {
                            runCatching { driveSearchFocusRequester.requestFocus() }
                            true
                        }
                        modCtrlOrMeta && keyEvent.key == Key.G -> {
                            driveEditPathTrigger++
                            true
                        }
                        (modCtrlOrMeta && keyEvent.key == Key.R) || keyEvent.key == Key.F5 -> {
                            driveViewModel.refresh()
                            true
                        }
                        keyEvent.key == Key.Escape && driveSearchFocused -> {
                            clearFocusAction?.invoke()
                            true
                        }
                        keyEvent.key == Key.Escape && !drivePathFocused &&
                            (driveViewModel.uiState.value.isMultiSelectActive || driveViewModel.uiState.value.selectedPaths.isNotEmpty()) -> {
                            driveViewModel.clearSelection()
                            true
                        }
                        else -> false
                    }
                }
            } else {
                false
            }
        }
    ) {
        AaxionDeskTheme(
            accentTheme = prefs.accentTheme,
            iconPackTheme = prefs.iconPackTheme
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(980, 660)
                val raiseWindow: () -> Unit = {
                    SwingUtilities.invokeLater {
                        windowState.isMinimized = false
                        if (!window.isVisible) {
                            window.isVisible = true
                        }
                        val state = window.extendedState
                        if ((state and Frame.ICONIFIED) != 0) {
                            window.extendedState = state and Frame.ICONIFIED.inv()
                        }
                        refocusComposeCanvas(window, bringToFront = true)
                    }
                }
                videoController.onRaiseWindow = raiseWindow
                musicController.onRaiseWindow = raiseWindow
                singleInstanceGuard.registerFocusHandler(raiseWindow)
            }
            LaunchedEffect(isMusicImmersiveOpen, isPlayerOpen, windowState.placement, restoreMaximizedPending) {
                if (restoreMaximizedPending) return@LaunchedEffect
                // X11 / Wayland fullscreen transitions complete asynchronously; re-anchor AWT focus onto Compose Canvas.
                for (waitMs in longArrayOf(60L, 180L, 360L)) {
                    delay(waitMs)
                    if (window.isActive && KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner !is java.awt.Canvas) {
                        refocusComposeCanvas(window, bringToFront = false)
                    }
                }
            }
            val mouseNavEnabled by rememberUpdatedState(
                session != null && activeTab == DesktopNavTab.DRIVE && !isPlayerOpen && !driveHasOpenOverlay && !isMusicImmersiveOpen
            )
            val awtFullscreenHotkeyAllowed by rememberUpdatedState(
                isPlayerOpen ||
                    (isMusicImmersiveOpen && !musicQueueSearchFocused) ||
                    (isRemoteImmersiveOpen && !remoteQueueSearchFocused)
            )
            val currentToggleFullscreen by rememberUpdatedState<(Boolean) -> Unit> { fromF11 ->
                toggleFullscreen(fromF11 = fromF11)
            }
            DisposableEffect(window) {
                val windowFocusListener = object : WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) {
                        if (KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner !is java.awt.Canvas) {
                            refocusComposeCanvas(window, bringToFront = false)
                        }
                    }

                    override fun windowLostFocus(e: WindowEvent?) = Unit
                }
                val resizeListener = object : ComponentAdapter() {
                    override fun componentResized(e: ComponentEvent?) {
                        if (window.isActive && KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner !is java.awt.Canvas) {
                            refocusComposeCanvas(window, bringToFront = false)
                        }
                    }
                }
                window.addWindowFocusListener(windowFocusListener)
                window.addComponentListener(resizeListener)

                // Capture mouse Back/Forward buttons and recover AWT key events if fullscreen temporarily steals Canvas focus.
                val listener = AWTEventListener { awtEvent ->
                    when (awtEvent) {
                        is MouseEvent -> {
                            if (awtEvent.id != MouseEvent.MOUSE_PRESSED || !mouseNavEnabled) return@AWTEventListener
                            val sourceWindow = (awtEvent.source as? java.awt.Window)
                                ?: (awtEvent.source as? Component)?.let { SwingUtilities.getWindowAncestor(it) }
                            if (sourceWindow !== window) return@AWTEventListener

                            when (awtEvent.button) {
                                4, 6, 8 -> {
                                    if (driveViewModel.navigateBack()) {
                                        awtEvent.consume()
                                    }
                                }
                                5, 7, 9 -> {
                                    if (driveViewModel.navigateForward()) {
                                        awtEvent.consume()
                                    }
                                }
                            }
                        }
                        is AwtKeyEvent -> {
                            if (awtEvent.id != AwtKeyEvent.KEY_PRESSED) return@AWTEventListener
                            if (awtEvent.source is java.awt.Canvas) return@AWTEventListener
                            val sourceWindow = (awtEvent.source as? java.awt.Window)
                                ?: (awtEvent.source as? Component)?.let { SwingUtilities.getWindowAncestor(it) }
                            if (sourceWindow !== window) return@AWTEventListener

                            refocusComposeCanvas(window, bringToFront = false)
                            val noModifiers = (awtEvent.modifiersEx and
                                (AwtKeyEvent.CTRL_DOWN_MASK or AwtKeyEvent.ALT_DOWN_MASK or AwtKeyEvent.META_DOWN_MASK)) == 0
                            if (noModifiers && awtEvent.keyCode == AwtKeyEvent.VK_F11) {
                                SwingUtilities.invokeLater { currentToggleFullscreen(true) }
                                awtEvent.consume()
                            } else if (noModifiers && awtEvent.keyCode == AwtKeyEvent.VK_F && awtFullscreenHotkeyAllowed) {
                                SwingUtilities.invokeLater { currentToggleFullscreen(false) }
                                awtEvent.consume()
                            }
                        }
                    }
                }
                Toolkit.getDefaultToolkit().addAWTEventListener(
                    listener,
                    AWTEvent.MOUSE_EVENT_MASK or AWTEvent.KEY_EVENT_MASK
                )
                liveStatsWsClient.onVolumeSync = { cmd ->
            musicController.handleRemoteVolumeSync(cmd)
        }
        liveStatsWsClient.onQueueReplace = { dto ->
            musicController.handleRemoteQueueReplace(dto)
        }
        liveStatsWsClient.onQueueCursor = { cursor ->
            musicController.handleRemoteQueueCursor(cursor)
        }
        liveStatsWsClient.onQueueAction = { action ->
            musicController.handleRemoteQueueAction(action)
        }
        onDispose {
                    window.removeWindowFocusListener(windowFocusListener)
                    window.removeComponentListener(resizeListener)
                    Toolkit.getDefaultToolkit().removeAWTEventListener(listener)
                }
            }
            val focusManager = LocalFocusManager.current
            LaunchedEffect(focusManager) {
                clearFocusAction = { focusManager.clearFocus() }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AaxionBg)
            ) {
                val activeSession = session
                if (activeSession == null) {
                    LoginScreen(viewModel = authViewModel)
                } else {
                    AaxionDesktopShell(
                        session = activeSession,
                        tokenManager = tokenManager,
                        activeTab = activeTab,
                        lastNonMusicTab = lastNonMusicTab,
                        onSelectTab = ::selectTab,
                        networkState = networkState,
                        preferencesStore = preferencesStore,
                        driveViewModel = driveViewModel,
                        musicViewModel = musicViewModel,
                        mediaHubViewModel = mediaHubViewModel,
                        videoCacheDb = videoCacheDb,
                        watchLibraryManager = watchLibraryManager,
                        recentPlaybackManager = recentPlaybackManager,
                        posterCache = posterCache,
                        uploadManager = uploadManager,
                        videoController = videoController,
                        musicController = musicController,
                        driveSearchFocusRequester = driveSearchFocusRequester,
                        driveOpenSelectedTrigger = driveOpenSelectedTrigger,
                        driveEditPathTrigger = driveEditPathTrigger,
                        driveHasOpenOverlay = driveHasOpenOverlay,
                        onDriveSearchFocusChanged = { driveSearchFocused = it },
                        onDrivePathEditFocusChanged = { drivePathFocused = it },
                        onMusicTypingFocusChanged = { musicTypingFocused = it },
                        onNetworkTypingFocusChanged = { networkTypingFocused = it },
                        isMusicImmersiveOpen = isMusicImmersiveOpen,
                        onOpenImmersiveMusic = { isMusicImmersiveOpen = true },
                        isRemoteImmersiveOpen = isRemoteImmersiveOpen,
                        isRemoteDockVisible = !isPlayerOpen &&
                            !isAudioSessionActive &&
                            !isRemoteImmersiveOpen &&
                            activeRemoteState != null &&
                            remoteDockKey != dismissedRemoteDockKey,
                        remoteDockState = activeRemoteState,
                        onOpenRemoteImmersive = ::openRemoteImmersive,
                        onDismissRemoteDock = { dismissedRemoteDockKey = remoteDockKey },
                        onDriveOverlayOpenChanged = { driveHasOpenOverlay = it },
                        onSelectAccent = { preferencesStore.setAccentTheme(it) },
                        onDiscoverLanServer = { resolveServerViaMdns(manual = true) },
                        onCheckAllIps = {
                            appScope.launch {
                                networkManager.checkAndRankAllIps(autoSwitchIfNeeded = true)
                            }
                        },
                        onSwitchServerUri = { uri, name -> switchServerUri(uri, name) },
                        onSaveTunnelUri = { raw -> networkManager.setTunnelServerUri(raw) },
                        appUpdateManager = appUpdateManager,
                        musicStatsDb = musicStatsDb,
                        statsSyncManager = statsSyncManager,
                        statsBackupManager = statsBackupManager,
                        liveStatsWsClient = liveStatsWsClient,
                        onSyncStatsNow = {
                            appScope.launch(Dispatchers.IO) {
                                val ok = statsSyncManager.onLoggedIn()
                                liveStatsWsClient.restart(appScope)
                                if (ok) AaxionToast.success("Playback stats & resume synced")
                                else AaxionToast.show("Saved locally; server sync unavailable")
                            }
                        },
                        onRefreshPing = {
                            val wasUnreachable = networkState.isReachable == false
                            networkManager.requestPingRefresh()
                            if (wasUnreachable && networkState.isLan) {
                                resolveServerViaMdns(manual = false)
                            }
                        },
                        onLogout = {
                            videoController.closePlayer()
                            musicController.stop()
                            driveViewModel.reset()
                            musicViewModel.reset()
                            mediaHubViewModel.reset()
                            authViewModel.logout()
                        }
                    )
                }

                if (isPlayerOpen) {
                    val activeFileUrl by videoController.currentStreamUrl.collectAsState()
                    DesktopVideoPlayerOverlay(
                        controller = videoController,
                        streamUrl = activeFileUrl,
                        isFullscreen = windowState.placement == WindowPlacement.Fullscreen,
                        onToggleFullscreen = { toggleFullscreen(fromF11 = false) }
                    )
                }

                val immersiveScrimAlpha by animateFloatAsState(
                    targetValue = if (isMusicImmersiveOpen && isAudioSessionActive) 0.78f else 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
                if (immersiveScrimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(AaxionBg.copy(alpha = immersiveScrimAlpha))
                    )
                }

                val islandMorphCurve = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
                AnimatedVisibility(
                    visible = isMusicImmersiveOpen && isAudioSessionActive,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 420, easing = islandMorphCurve),
                        initialOffsetY = { fullHeight -> (fullHeight * 0.24f).roundToInt() }
                    ) + scaleIn(
                        animationSpec = tween(durationMillis = 420, easing = islandMorphCurve),
                        initialScale = 0.90f,
                        transformOrigin = TransformOrigin(0.5f, 0.96f)
                    ) + fadeIn(
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                        targetOffsetY = { fullHeight -> (fullHeight * 0.20f).roundToInt() }
                    ) + scaleOut(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                        targetScale = 0.91f,
                        transformOrigin = TransformOrigin(0.5f, 0.96f)
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    )
                ) {
                    MusicImmersiveOverlay(
                        controller = musicController,
                        subtitlesRepository = musicSubtitlesRepository,
                        serverUri = activeSession?.serverUri.orEmpty(),
                        isFullscreen = windowState.placement == WindowPlacement.Fullscreen,
                        showQueue = isMusicImmersiveQueueOpen,
                        onToggleQueue = { isMusicImmersiveQueueOpen = !isMusicImmersiveQueueOpen },
                        onToggleFullscreen = { toggleFullscreen(fromF11 = false) },
                        onCollapse = { isMusicImmersiveOpen = false },
                        onStop = {
                            isMusicImmersiveOpen = false
                            musicController.stop()
                        },
                        onQueueSearchFocusChanged = { musicQueueSearchFocused = it },
                        onSubsPathUpdated = { trackId, subsPath ->
                            musicController.updateTrackSubsPath(trackId, subsPath)
                            musicViewModel.updateTrackSubsPath(trackId, subsPath)
                        }
                    )
                }

                val remoteScrimAlpha by animateFloatAsState(
                    targetValue = if (isRemoteImmersiveOpen && activeRemoteState != null) 0.78f else 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
                if (remoteScrimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(AaxionBg.copy(alpha = remoteScrimAlpha))
                    )
                }

                AnimatedVisibility(
                    visible = isRemoteImmersiveOpen && activeRemoteState != null,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 420, easing = islandMorphCurve),
                        initialOffsetY = { fullHeight -> (fullHeight * 0.24f).roundToInt() }
                    ) + scaleIn(
                        animationSpec = tween(durationMillis = 420, easing = islandMorphCurve),
                        initialScale = 0.90f,
                        transformOrigin = TransformOrigin(0.5f, 0.96f)
                    ) + fadeIn(
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                        targetOffsetY = { fullHeight -> (fullHeight * 0.20f).roundToInt() }
                    ) + scaleOut(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                        targetScale = 0.91f,
                        transformOrigin = TransformOrigin(0.5f, 0.96f)
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    )
                ) {
                    RemoteImmersiveOverlay(
                        initialDeviceId = remoteImmersiveDeviceId,
                        serverUri = activeSession?.serverUri.orEmpty(),
                        token = activeSession?.accessToken.orEmpty(),
                        preferencesStore = preferencesStore,
                        liveStatsWsClient = liveStatsWsClient,
                        statsSyncManager = statsSyncManager,
                        subtitlesRepository = musicSubtitlesRepository,
                        isFullscreen = windowState.placement == WindowPlacement.Fullscreen,
                        showQueue = isRemoteImmersiveQueueOpen,
                        onToggleQueue = { isRemoteImmersiveQueueOpen = !isRemoteImmersiveQueueOpen },
                        onToggleFullscreen = { toggleFullscreen(fromF11 = false) },
                        onCollapse = { isRemoteImmersiveOpen = false },
                        onQueueSearchFocusChanged = { remoteQueueSearchFocused = it }
                    )
                }

                val remoteQueuePrompt by statsSyncManager.remoteQueuePrompt.collectAsState()
                val activePrompt = remoteQueuePrompt
                if (activePrompt != null && activeSession != null) {
                    val sourceDevice = activePrompt.lastDeviceName.ifBlank { "another device" }
                    val promptShape = RoundedCornerShape(CornerRadiusPill)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 22.dp, bottom = 22.dp)
                            .clip(promptShape)
                            .background(SurfaceModalOled)
                            .border(1.dp, AaxionTheme.accent.copy(alpha = 0.45f), promptShape)
                            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = null,
                            tint = AaxionTheme.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Resume queue from $sourceDevice",
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(promptShape)
                                .background(AaxionTheme.accent.copy(alpha = 0.16f))
                                .border(1.dp, AaxionTheme.accent.copy(alpha = 0.50f), promptShape)
                                .clickable {
                                    statsSyncManager.dismissRemoteQueuePrompt()
                                    appScope.launch {
                                        val pulled = statsSyncManager.pullSyncedQueueIfNeeded(
                                            force = true,
                                            saveToLocalWhenIdle = false
                                        )
                                        if (pulled != null && pulled.items.isNotEmpty()) {
                                            musicController.resumeSavedQueue(
                                                session = pulled,
                                                serverUri = activeSession.serverUri,
                                                token = activeSession.accessToken
                                            )
                                        } else {
                                            AaxionToast.show("No remote queue available")
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Resume",
                                color = AaxionTheme.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable { statsSyncManager.dismissRemoteQueuePrompt() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                val toast by AaxionToast.current.collectAsState()
                toast?.let { msg ->
                    val toastAccent = when (msg.kind) {
                        ToastKind.SUCCESS -> AccentEmerald
                        ToastKind.WARNING -> AccentAmber
                        ToastKind.ERROR -> AaxionDanger
                        ToastKind.INFO -> AaxionTheme.accent
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 22.dp)
                            .clip(RoundedCornerShape(CornerRadiusPill))
                            .background(SurfaceModalOled)
                            .border(1.dp, toastAccent.copy(alpha = 0.55f), RoundedCornerShape(CornerRadiusPill))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(msg.text, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        }
        }
    } finally {
        runCatching { singleInstanceGuard.close() }
        runCatching { JmDnsServerDiscovery.terminateActiveSubprocesses() }
    }
}

@Composable
private fun AaxionDesktopShell(
    session: AuthSession,
    tokenManager: TokenManager,
    activeTab: DesktopNavTab,
    lastNonMusicTab: DesktopNavTab,
    onSelectTab: (DesktopNavTab) -> Unit,
    networkState: NetworkGlobalState,
    preferencesStore: PreferencesStore,
    driveViewModel: DriveViewModel,
    musicViewModel: MusicViewModel,
    mediaHubViewModel: MediaHubViewModel,
    videoCacheDb: VideoMetadataCacheDb,
    watchLibraryManager: WatchLibraryManager,
    recentPlaybackManager: RecentPlaybackManager,
    posterCache: PosterCacheManager,
    uploadManager: UploadManager,
    videoController: VideoPlayerController,
    musicController: MusicPlayerController,
    driveSearchFocusRequester: FocusRequester,
    driveOpenSelectedTrigger: Int,
    driveEditPathTrigger: Int,
    driveHasOpenOverlay: Boolean,
    onDriveSearchFocusChanged: (Boolean) -> Unit,
    onDrivePathEditFocusChanged: (Boolean) -> Unit,
    onMusicTypingFocusChanged: (Boolean) -> Unit,
    onNetworkTypingFocusChanged: (Boolean) -> Unit,
    isMusicImmersiveOpen: Boolean,
    onOpenImmersiveMusic: () -> Unit,
    isRemoteImmersiveOpen: Boolean,
    isRemoteDockVisible: Boolean,
    remoteDockState: com.codershubinc.aaxion_desk.core.model.RemoteNowPlayingState?,
    onOpenRemoteImmersive: (String?) -> Unit,
    onDismissRemoteDock: () -> Unit,
    onDriveOverlayOpenChanged: (Boolean) -> Unit,
    onSelectAccent: (AccentTheme) -> Unit,
    onDiscoverLanServer: () -> Unit,
    onCheckAllIps: () -> Unit,
    onSwitchServerUri: (String, String) -> Unit,
    onSaveTunnelUri: (String) -> Unit,
    appUpdateManager: AppUpdateManager,
    musicStatsDb: MusicStatsDb,
    statsSyncManager: StatsSyncManager,
    statsBackupManager: StatsBackupManager,
    liveStatsWsClient: LiveStatsWsClient,
    onSyncStatsNow: () -> Unit,
    onRefreshPing: () -> Unit,
    onLogout: () -> Unit
) {
    val accent = AaxionTheme.accent
    val pingStatus = networkState.pingStatus
    val isDiscoveringLanServer = networkState.isScanningLan
    val prefs by preferencesStore.preferences.collectAsState()
    val storageInfo by driveViewModel.storageInfo.collectAsState()
    val isStorageLoading by driveViewModel.isStorageLoading.collectAsState()
    val driveUiState by driveViewModel.uiState.collectAsState()
    val isWatchLibraryAvailable = remember(prefs.watchLibraryApiKey, prefs.watchLibraryBaseUrl) {
        watchLibraryManager.isConfigured()
    }

    val musicState by musicController.uiState.collectAsState()
    val isVideoOpen by videoController.isPlayerOpen.collectAsState()
    val isAudioBarVisible = !isVideoOpen && musicState.isActive && musicState.title.isNotBlank()

    LaunchedEffect(session.serverUri) {
        driveViewModel.ensureInitialized(session.serverUri)
    }

    var lastAutoPingRetryKey by remember { mutableStateOf("") }
    LaunchedEffect(driveUiState.currentPath, driveUiState.files.isNotEmpty(), storageInfo != null, pingStatus?.isReachable) {
        val retryKey = "${session.serverUri}|${driveUiState.currentPath}|${driveUiState.files.isNotEmpty()}|${storageInfo != null}"
        if (pingStatus?.isReachable == false &&
            (driveUiState.files.isNotEmpty() || storageInfo != null) &&
            lastAutoPingRetryKey != retryKey
        ) {
            lastAutoPingRetryKey = retryKey
            onRefreshPing()
        }
    }

    val isLan = remember(session.serverUri) { NetworkRouting.isLocalConnection(session.serverUri) }
    val isStandaloneMusicMode = activeTab == DesktopNavTab.MUSIC

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(AaxionBg)
            .padding(12.dp)
    ) {
        // Docked Desktop Sidebar (gently collapses when entering Standalone Music Mode)
        AnimatedVisibility(
            visible = !isStandaloneMusicMode,
            enter = expandHorizontally(
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Start
            ) + fadeIn(
                animationSpec = tween(durationMillis = 320, delayMillis = 40, easing = FastOutSlowInEasing)
            ),
            exit = shrinkHorizontally(
                animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Start
            ) + fadeOut(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
        ) {
            Row(modifier = Modifier.fillMaxHeight()) {
                AaxionCard(
                    modifier = Modifier
                        .width(268.dp)
                        .fillMaxHeight(),
                    accent = accent
                ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val pageBranding = remember(activeTab, accent) {
                    resolveAaxionPageBranding(currentTab = activeTab.brandIndex, accentColor = accent)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .pointerHand()
                        .clickable { onSelectTab(DesktopNavTab.NETWORK) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Crossfade(
                        targetState = pageBranding.iconAsset,
                        label = "sidebar_brand_icon"
                    ) { iconAsset ->
                        AaxionBrandArtwork(
                            asset = iconAsset,
                            contentDescription = "Aaxion logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(CornerRadiusPill))
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        AaxionDynamicBrandWordmark(
                            suffix = pageBranding.suffix,
                            suffixColor = pageBranding.suffixColor,
                            primaryFontSize = 14.5.sp,
                            suffixFontSize = 13.5.sp
                        )
                        Text(
                            text = "v${AppConstants.VERSION_NAME} • ${AppConstants.VERSION_CODENAME}",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMono
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "WORKSPACE",
                    color = TextTertiary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                DesktopNavTab.entries.filter { !it.isSystemGroup }.forEach { tab ->
                    if (tab == DesktopNavTab.MEDIA_HUB && !isWatchLibraryAvailable) return@forEach
                    if (tab == DesktopNavTab.DRIVE) {
                        var isTileHovered by remember { mutableStateOf(false) }
                        var isPopupHovered by remember { mutableStateOf(false) }
                        var showDrivesPopup by remember { mutableStateOf(false) }

                        LaunchedEffect(isTileHovered, isPopupHovered) {
                            if (isTileHovered || isPopupHovered) {
                                delay(100L)
                                showDrivesPopup = true
                            } else {
                                delay(140L)
                                showDrivesPopup = false
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            SidebarNavItem(
                                tab = tab,
                                isSelected = activeTab == tab,
                                accent = accent,
                                showTooltip = false,
                                onHoverChanged = { isTileHovered = it },
                                onClick = {
                                    showDrivesPopup = false
                                    isTileHovered = false
                                    onSelectTab(tab)
                                }
                            )
                            SidebarDriveMountPopup(
                                expanded = showDrivesPopup,
                                storageInfo = storageInfo,
                                isLoading = isStorageLoading,
                                onHoverChanged = { isPopupHovered = it },
                                onSelectMount = { mountPath ->
                                    showDrivesPopup = false
                                    isTileHovered = false
                                    isPopupHovered = false
                                    onSelectTab(DesktopNavTab.DRIVE)
                                    driveViewModel.navigateTo(mountPath)
                                },
                                onDismissRequest = {
                                    showDrivesPopup = false
                                    isTileHovered = false
                                    isPopupHovered = false
                                }
                            )
                        }
                    } else {
                        SidebarNavItem(
                            tab = tab,
                            isSelected = activeTab == tab,
                            accent = accent,
                            onClick = { onSelectTab(tab) }
                        )
                    }
                }

                Text(
                    text = "SYSTEM",
                    color = TextTertiary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)
                )

                DesktopNavTab.entries.filter { it.isSystemGroup }.forEach { tab ->
                    val tabAvatarUrl = if (tab == DesktopNavTab.ACCOUNT) {
                        resolveUserMediaUrl(session.serverUri, session.avatarUrl, session.accessToken)
                            .takeIf { it.isNotBlank() }
                    } else null
                    SidebarNavItem(
                        tab = tab,
                        isSelected = activeTab == tab,
                        accent = accent,
                        avatarUrl = tabAvatarUrl,
                        onClick = { onSelectTab(tab) }
                    )
                }

                // Scrollable Storage Volumes Section
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    SidebarStorageDevices(
                        storageInfo = storageInfo,
                        isLoading = isStorageLoading,
                        onRefresh = { driveViewModel.refreshStorage(session.serverUri) },
                        onSelectMount = { mountPath ->
                            onSelectTab(DesktopNavTab.DRIVE)
                            driveViewModel.navigateTo(mountPath)
                        },
                        onStorageHeaderClick = { onSelectTab(DesktopNavTab.STORAGE) }
                    )
                }

                SidebarUploadTile(uploadManager = uploadManager)

                SidebarSignOutFooter(
                    session = session,
                    networkState = networkState,
                    onDiscoverLanServer = onDiscoverLanServer,
                    onRefreshPing = onRefreshPing,
                    onOpenNetworkManager = { onSelectTab(DesktopNavTab.NETWORK) },
                    onLogout = onLogout
                )
            }
        }
                Spacer(modifier = Modifier.width(12.dp))
            }
        }

        // Main Live Content Pane
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val paneTopColor by animateColorAsState(
                targetValue = if (isStandaloneMusicMode) AaxionBg else Surface1,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
            val paneShape = RoundedCornerShape(CornerRadiusCard)
            val paneBorder = if (isStandaloneMusicMode) {
                androidx.compose.ui.graphics.SolidColor(GlassHairline)
            } else {
                GlassBrushes.specularBorder(null)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(paneShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(paneTopColor, AaxionBg)
                        )
                    )
                    .border(1.dp, paneBorder, paneShape)
                    .padding(if (isStandaloneMusicMode) 20.dp else 18.dp)
            ) {
                when (activeTab) {
                        DesktopNavTab.HOME -> HomeScreen(
                            serverUri = session.serverUri,
                            token = session.accessToken,
                            storageInfo = storageInfo,
                            isStorageLoading = isStorageLoading,
                            isServerOnline = pingStatus?.isReachable,
                            serverLatencyMs = pingStatus?.latencyMs,
                            serverPingError = pingStatus?.errorMessage,
                            isWatchLibraryConfigured = isWatchLibraryAvailable,
                            mediaDirectoryManager = driveViewModel.mediaDirectoryManager,
                            recentPlaybackManager = recentPlaybackManager,
                            omdbCacheDb = driveViewModel.omdbCacheDb,
                            omdbClient = driveViewModel.omdbClient,
                            videoCacheDb = videoCacheDb,
                            posterCache = posterCache,
                            videoController = videoController,
                            musicController = musicController,
                            preferencesStore = preferencesStore,
                            statsSyncManager = statsSyncManager,
                            liveStatsWsClient = liveStatsWsClient,
                            onRefreshTelemetry = {
                                onRefreshPing()
                                driveViewModel.refreshStorage(session.serverUri)
                            },
                            onNavigateToDrive = { path ->
                                onSelectTab(DesktopNavTab.DRIVE)
                                if (!path.isNullOrBlank()) {
                                    driveViewModel.navigateTo(path)
                                }
                            },
                            onNavigateToMusic = { onSelectTab(DesktopNavTab.MUSIC) },
                            onNavigateToStorage = { onSelectTab(DesktopNavTab.STORAGE) },
                            onNavigateToMediaHub = { onSelectTab(DesktopNavTab.MEDIA_HUB) },
                            onNavigateToSettings = { onSelectTab(DesktopNavTab.SETTINGS) },
                            onOpenImmersiveMusic = onOpenImmersiveMusic,
                            onOpenRemoteImmersive = { deviceId -> onOpenRemoteImmersive(deviceId) }
                        )
                        DesktopNavTab.DRIVE -> DriveFilesView(
                            viewModel = driveViewModel,
                            serverUri = session.serverUri,
                            token = session.accessToken,
                            videoCacheDb = videoCacheDb,
                            watchLibraryManager = watchLibraryManager,
                            posterCache = posterCache,
                            videoController = videoController,
                            musicController = musicController,
                            networkState = networkState,
                            preferencesStore = preferencesStore,
                            onSaveTunnelUri = onSaveTunnelUri,
                            searchFocusRequester = driveSearchFocusRequester,
                            openSelectedTrigger = driveOpenSelectedTrigger,
                            editPathTrigger = driveEditPathTrigger,
                            onSearchFocusChanged = onDriveSearchFocusChanged,
                            onPathEditFocusChanged = onDrivePathEditFocusChanged,
                            onOverlayOpenChanged = onDriveOverlayOpenChanged
                        )
                        DesktopNavTab.MUSIC -> MusicScreen(
                            viewModel = musicViewModel,
                            serverUri = session.serverUri,
                            token = session.accessToken,
                            activeRawPath = musicState.rawPath,
                            isPlaying = musicState.isPlaying,
                            musicState = musicState,
                            recentPlaybackManager = recentPlaybackManager,
                            musicController = musicController,
                            musicStatsDb = musicStatsDb,
                            statsSyncManager = statsSyncManager,
                            statsBackupManager = statsBackupManager,
                            liveStatsWsClient = liveStatsWsClient,
                            preferencesStore = preferencesStore,
                            onSyncStatsNow = onSyncStatsNow,
                            onTypingFocusChanged = onMusicTypingFocusChanged,
                            onPlayQueue = { tracks, startIndex, shuffle ->
                                val queue = tracks.map { track ->
                                    AudioQueueItem(
                                        id = track.id,
                                        title = track.displayTitle,
                                        subtitle = "${track.displayArtist} • ${track.album.ifBlank { "Single" }}",
                                        streamUrl = track.buildStreamUrl(session.serverUri, session.accessToken),
                                        rawPath = track.filePath,
                                        artworkUrl = track.buildArtworkUrl(session.serverUri, session.accessToken).takeIf { it.isNotBlank() },
                                        durationMs = (track.duration * 1000).toLong(),
                                        artist = track.displayArtist,
                                        album = track.album.ifBlank { "Single" },
                                        fileSize = track.size,
                                        imagePath = track.imagePath,
                                        subsPath = track.subsPath,
                                        ytUri = track.ytUri,
                                        isLibraryTrack = true
                                    )
                                }
                                musicController.playQueue(
                                    items = queue,
                                    startIndex = startIndex,
                                    shuffle = shuffle,
                                    queueLabel = "Music Library"
                                )
                            },
                            onSelectQueueIndex = { idx ->
                                if (musicState.queue.isNotEmpty()) {
                                    musicController.playQueue(
                                        items = musicState.queue,
                                        startIndex = idx,
                                        shuffle = musicState.isShuffle,
                                        allowInitialShuffle = false
                                    )
                                }
                            },
                            onExitMusicMode = { onSelectTab(lastNonMusicTab) },
                            onToggleShuffle = { musicController.toggleShuffle() },
                            onToggleRepeat = { musicController.toggleRepeat() },
                            onOpenImmersive = onOpenImmersiveMusic,
                            onOpenRemoteImmersive = { deviceId -> onOpenRemoteImmersive(deviceId) }
                        )
                        DesktopNavTab.MEDIA_HUB -> MediaHubScreen(
                            viewModel = mediaHubViewModel,
                            posterCache = posterCache,
                            omdbCacheDb = driveViewModel.omdbCacheDb,
                            videoCacheDb = videoCacheDb,
                            videoController = videoController,
                            serverUri = session.serverUri,
                            token = session.accessToken,
                            onOpenInDrive = { targetDir ->
                                onSelectTab(DesktopNavTab.DRIVE)
                                driveViewModel.navigateTo(targetDir)
                            }
                        )
                        DesktopNavTab.STORAGE -> StorageScreen(
                            storageInfo = storageInfo,
                            isLoading = isStorageLoading,
                            onRefresh = { driveViewModel.refreshStorage(session.serverUri) },
                            onOpenMountInDrive = { mountPath ->
                                onSelectTab(DesktopNavTab.DRIVE)
                                driveViewModel.navigateTo(mountPath)
                            }
                        )
                        DesktopNavTab.SETTINGS -> SettingsScreen(
                            preferencesStore = preferencesStore,
                            currentServerUri = session.serverUri,
                            isServerReachable = networkState.isReachable,
                            isDiscoveringLanServer = isDiscoveringLanServer,
                            onDiscoverLanServer = onDiscoverLanServer,
                            onSaveTunnelUri = onSaveTunnelUri,
                            updateManager = appUpdateManager,
                            musicStatsDb = musicStatsDb,
                            statsSyncManager = statsSyncManager,
                            statsBackupManager = statsBackupManager,
                            omdbCacheDb = driveViewModel.omdbCacheDb,
                            omdbClient = driveViewModel.omdbClient,
                            onSyncNow = onSyncStatsNow,
                            session = session,
                            onOpenAccount = { onSelectTab(DesktopNavTab.ACCOUNT) }
                        )
                        DesktopNavTab.ACCOUNT -> AccountScreen(
                            session = session,
                            tokenManager = tokenManager,
                            onTypingFocusChanged = onNetworkTypingFocusChanged
                        )
                        DesktopNavTab.NETWORK -> NetworkManagerScreen(
                            session = session,
                            networkState = networkState,
                            preferencesStore = preferencesStore,
                            onRefreshPing = onRefreshPing,
                            onDiscoverLanServer = onDiscoverLanServer,
                            onCheckAllIps = onCheckAllIps,
                            onSwitchServerUri = onSwitchServerUri,
                            onTypingFocusChanged = onNetworkTypingFocusChanged,
                            onSaveTunnelUri = onSaveTunnelUri
                        )
                }
            }

            val islandDockReveal by animateFloatAsState(
                targetValue = if (isMusicImmersiveOpen) 0f else 1f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
            AnimatedVisibility(
                visible = isAudioBarVisible,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    initialOffsetY = { it / 2 }
                ) + expandVertically(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Bottom
                ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    targetOffsetY = { it / 2 }
                ) + shrinkVertically(
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Bottom
                ) + fadeOut(animationSpec = tween(durationMillis = 160))
            ) {
                MusicMiniPlayerIsland(
                    musicState = musicState,
                    controller = musicController,
                    onOpenImmersive = onOpenImmersiveMusic,
                    modifier = Modifier.graphicsLayer {
                        alpha = islandDockReveal
                        translationY = -(1f - islandDockReveal) * 26.dp.toPx()
                        val scale = 1f + (1f - islandDockReveal) * 0.03f
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }

            val remoteDockReveal by animateFloatAsState(
                targetValue = if (isRemoteImmersiveOpen) 0f else 1f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
            AnimatedVisibility(
                visible = isRemoteDockVisible && remoteDockState != null,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    initialOffsetY = { it / 2 }
                ) + expandVertically(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Bottom
                ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    targetOffsetY = { it / 2 }
                ) + shrinkVertically(
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Bottom
                ) + fadeOut(animationSpec = tween(durationMillis = 160))
            ) {
                val dockRemote = remoteDockState ?: return@AnimatedVisibility
                RemoteMiniPlayerIsland(
                    remoteState = dockRemote,
                    serverUri = session.serverUri,
                    token = session.accessToken,
                    liveStatsWsClient = liveStatsWsClient,
                    onOpenRemoteImmersive = { onOpenRemoteImmersive(dockRemote.deviceId) },
                    onDismiss = onDismissRemoteDock,
                    modifier = Modifier.graphicsLayer {
                        alpha = remoteDockReveal
                        translationY = -(1f - remoteDockReveal) * 26.dp.toPx()
                        val scale = 1f + (1f - remoteDockReveal) * 0.03f
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    tab: DesktopNavTab,
    isSelected: Boolean,
    accent: Color,
    showTooltip: Boolean = true,
    avatarUrl: String? = null,
    onHoverChanged: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    val hoverInteraction = remember { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()
    val itemShape = RoundedCornerShape(CornerRadiusPill)
    var avatarLoadFailed by remember(avatarUrl) { mutableStateOf(false) }
    val showAvatar = !avatarUrl.isNullOrBlank() && !avatarLoadFailed

    LaunchedEffect(isHovered) {
        onHoverChanged(isHovered)
    }

    AaxionTooltip(text = if (showTooltip) "${tab.label} (${tab.shortcutHint})" else null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(itemShape)
                .hoverable(interactionSource = hoverInteraction)
                .background(
                    when {
                        isSelected -> accent.copy(alpha = 0.16f)
                        isHovered -> GlassSurfaceTint
                        else -> Color.Transparent
                    }
                )
                .border(
                    width = if (isSelected) 1.dp else 0.dp,
                    color = if (isSelected) accent.copy(alpha = 0.35f) else Color.Transparent,
                    shape = itemShape
                )
                .pointerHand()
                .clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 8.dp)
        ) {
            if (showAvatar) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Surface2)
                        .border(
                            width = if (isSelected) 1.dp else 0.75.dp,
                            color = if (isSelected) accent.copy(alpha = 0.75f) else GlassHairline,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    RemoteImage(
                        url = avatarUrl,
                        contentDescription = tab.label,
                        contentScale = ContentScale.Crop,
                        onError = { avatarLoadFailed = true },
                        modifier = Modifier.fillMaxSize(),
                        placeholder = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = if (isSelected) accent else TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    )
                }
            } else {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = if (isSelected) accent else TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = tab.label,
                color = if (isSelected) TextPrimary else TextSecondary,
                fontSize = 13.sp,
                fontFamily = ModernSans,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (isHovered || isSelected) {
                Text(
                    text = tab.shortcutHint.removePrefix("Ctrl+"),
                    color = if (isSelected) accent.copy(alpha = 0.85f) else TextTertiary,
                    fontSize = 9.5.sp,
                    fontFamily = JetBrainsMono
                )
            }
        }
    }
}

private fun findComposeCanvas(container: Container): Component? {
    for (child in container.components) {
        if (child is java.awt.Canvas) return child
        if (child is Container) {
            findComposeCanvas(child)?.let { return it }
        }
    }
    return null
}

private fun refocusComposeCanvas(window: java.awt.Window, bringToFront: Boolean) {
    SwingUtilities.invokeLater {
        if (!window.isVisible) return@invokeLater
        if (bringToFront) {
            window.toFront()
        }
        window.requestFocus()
        val canvas = (window as? Container)?.let(::findComposeCanvas)
        if (canvas != null) {
            canvas.requestFocusInWindow()
        } else {
            window.requestFocusInWindow()
        }
    }
}

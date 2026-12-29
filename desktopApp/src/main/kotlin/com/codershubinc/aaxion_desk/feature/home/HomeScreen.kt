package com.codershubinc.aaxion_desk.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.media.MediaDirectoryManager
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.model.AccessibleDirsResponse
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.feature.home.components.ContinuePlayingSection
import com.codershubinc.aaxion_desk.feature.home.components.HomeHeaderBar
import com.codershubinc.aaxion_desk.feature.home.components.MarkedDirectoriesSection
import com.codershubinc.aaxion_desk.feature.home.components.MediaHubBannerCard
import com.codershubinc.aaxion_desk.feature.home.components.StorageHeroCard
import com.codershubinc.aaxion_desk.feature.music.MusicContinueAndRemoteSlot
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import java.net.URI
import java.util.Calendar

@Composable
fun HomeScreen(
    serverUri: String,
    token: String,
    storageInfo: StorageInfoResponse?,
    isStorageLoading: Boolean,
    isServerOnline: Boolean?,
    serverLatencyMs: Long?,
    serverPingError: String? = null,
    isWatchLibraryConfigured: Boolean,
    mediaDirectoryManager: MediaDirectoryManager,
    recentPlaybackManager: RecentPlaybackManager,
    omdbCacheDb: OmdbMetadataCacheDb,
    omdbClient: OmdbClient,
    videoCacheDb: VideoMetadataCacheDb,
    posterCache: PosterCacheManager,
    videoController: VideoPlayerController,
    musicController: MusicPlayerController,
    preferencesStore: PreferencesStore? = null,
    statsSyncManager: StatsSyncManager? = null,
    liveStatsWsClient: LiveStatsWsClient? = null,
    onRefreshTelemetry: () -> Unit,
    onNavigateToDrive: (path: String?) -> Unit,
    onNavigateToMusic: () -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToMediaHub: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenImmersiveMusic: (() -> Unit)? = null,
    onOpenRemoteImmersive: ((deviceId: String) -> Unit)? = null
) {
    val accentColor = AaxionTheme.accent
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var accessibleDirs by remember { mutableStateOf<AccessibleDirsResponse?>(null) }

    LaunchedEffect(serverUri, token, refreshTrigger) {
        if (serverUri.isNotBlank() && token.isNotBlank()) {
            val res = runCatching {
                AaxionRetrofitFactory.getApiService(serverUri).getAccessibleDirs("Bearer $token")
            }.getOrNull()
            if (res?.isSuccessful == true) {
                accessibleDirs = res.body()
            }
        } else {
            accessibleDirs = null
        }
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..21 -> "Good Evening"
            else -> "Late Night Session"
        }
    }

    val displayHost = remember(serverUri) {
        runCatching { URI(serverUri).host }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: serverUri.ifBlank { "No Host Configured" }
    }
    val isLan = remember(serverUri) { NetworkRouting.isLocalConnection(serverUri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        HomeHeaderBar(
            greeting = greeting,
            displayHost = displayHost,
            isServerOnline = isServerOnline,
            serverLatencyMs = serverLatencyMs,
            pingErrorMessage = serverPingError,
            isLan = isLan,
            accentColor = accentColor,
            onOpenDrive = { onNavigateToDrive(null) },
            onOpenMusic = onNavigateToMusic,
            onOpenSettings = onNavigateToSettings,
            onRefresh = {
                refreshTrigger++
                onRefreshTelemetry()
            }
        )

        StorageHeroCard(
            storageInfo = storageInfo,
            accessibleDirs = accessibleDirs,
            isLoading = isStorageLoading,
            accentColor = accentColor,
            onOpenStorageHub = onNavigateToStorage,
            onSelectMountPoint = { path -> onNavigateToDrive(path) }
        )

        MediaHubBannerCard(
            isConfigured = isWatchLibraryConfigured,
            onOpenMediaHub = onNavigateToMediaHub,
            onOpenSettings = onNavigateToSettings
        )

        MarkedDirectoriesSection(
            serverUri = serverUri,
            token = token,
            isServerOnline = isServerOnline,
            refreshTrigger = refreshTrigger,
            accentColor = accentColor,
            mediaDirectoryManager = mediaDirectoryManager,
            onNavigateToDrive = onNavigateToDrive
        )

        MusicContinueAndRemoteSlot(
            serverUri = serverUri,
            token = token,
            recentPlaybackManager = recentPlaybackManager,
            musicController = musicController,
            preferencesStore = preferencesStore,
            statsSyncManager = statsSyncManager,
            liveStatsWsClient = liveStatsWsClient,
            musicLibraryRepository = MusicLibraryRepository.instance,
            onOpenMusicLibrary = onNavigateToMusic,
            onOpenImmersiveMusic = onOpenImmersiveMusic,
            onOpenRemoteImmersive = onOpenRemoteImmersive,
            showEmptyContinueCard = true
        )

        ContinuePlayingSection(
            serverUri = serverUri,
            token = token,
            accentColor = accentColor,
            recentPlaybackManager = recentPlaybackManager,
            omdbCacheDb = omdbCacheDb,
            omdbClient = omdbClient,
            videoCacheDb = videoCacheDb,
            posterCache = posterCache,
            videoController = videoController,
            onNavigateToDrive = onNavigateToDrive
        )
    }
}

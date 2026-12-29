package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.StatsBackupManager
import com.codershubinc.aaxion_desk.core.download.DesktopDownloadManager
import com.codershubinc.aaxion_desk.core.download.DownloadResult
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.core.media.music.MusicFilterTab
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.core.media.music.MusicOfflineCacheManager
import com.codershubinc.aaxion_desk.core.media.music.MusicPlaylist
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.media.music.toSavedQueueTrack
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.network.buildArtworkUrl
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.feature.music.stats.MusicStatsScreen
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusChip
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageQueueGlass
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import java.nio.file.Paths
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal data class UpNextQueueEntry(
    val key: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationMs: Long,
    val isCurrent: Boolean,
    val index: Int,
    val fromActiveQueue: Boolean
)

private enum class MusicScreenSubPage {
    LIBRARY,
    STATS
}

private fun MusicTrack.toAudioQueueItem(serverUri: String, token: String): AudioQueueItem {
    val cleanBase = serverUri.trim().trimEnd('/')
    val localOfflineArt = MusicOfflineCacheManager.instance.resolveLocalArtworkUri(filePath)
    val art = when {
        imagePath.isNotBlank() && cleanBase.isNotBlank() ->
            AaxionUrlBuilder.buildMusicArtworkUrl(cleanBase, imagePath, token).takeIf { it.isNotBlank() }
                ?: localOfflineArt
        else -> localOfflineArt
    }
    val streamUrl = if (cleanBase.isNotBlank()) buildStreamUrl(cleanBase, token) else filePath
    return AudioQueueItem(
        id = id,
        title = displayTitle,
        subtitle = "$displayArtist • ${album.ifBlank { "Single" }}",
        streamUrl = streamUrl,
        rawPath = filePath,
        artworkUrl = art,
        durationMs = (duration * 1000.0).toLong().coerceAtLeast(0L),
        artist = displayArtist,
        album = album.ifBlank { "Single" },
        fileSize = size,
        imagePath = imagePath,
        subsPath = subsPath,
        ytUri = ytUri,
        isLibraryTrack = true
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicScreen(
    viewModel: MusicViewModel,
    serverUri: String,
    token: String,
    activeRawPath: String = "",
    isPlaying: Boolean = false,
    musicState: MusicPlayerState = MusicPlayerState(),
    recentPlaybackManager: RecentPlaybackManager? = null,
    musicController: MusicPlayerController? = null,
    musicStatsDb: MusicStatsDb? = null,
    statsSyncManager: StatsSyncManager? = null,
    statsBackupManager: StatsBackupManager? = null,
    liveStatsWsClient: LiveStatsWsClient? = null,
    preferencesStore: PreferencesStore? = null,
    onSyncStatsNow: (() -> Unit)? = null,
    onTypingFocusChanged: (Boolean) -> Unit = {},
    onPlayQueue: (tracks: List<MusicTrack>, startIndex: Int, shuffle: Boolean) -> Unit,
    onSelectQueueIndex: (Int) -> Unit = {},
    onExitMusicMode: (() -> Unit)? = null,
    onToggleShuffle: (() -> Unit)? = null,
    onToggleRepeat: (() -> Unit)? = null,
    onOpenImmersive: (() -> Unit)? = null,
    onOpenRemoteImmersive: ((deviceId: String) -> Unit)? = null
) {
    val accentColor = AaxionTheme.accent
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsState()
    var activeSubPage by remember { mutableStateOf(MusicScreenSubPage.LIBRARY) }
    var showAddDialog by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(MusicLibraryViewMode.GRID) }

    var contextMenuTrackId by remember { mutableStateOf<Long?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var editMetadataTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var detailsTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSaveQueuePlaylistDialog by remember { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<MusicPlaylist?>(null) }

    val anyModalOpen = showAddDialog || playlistDialogTrack != null || editMetadataTrack != null ||
        detailsTrack != null || showCreatePlaylistDialog || showSaveQueuePlaylistDialog || renamePlaylistTarget != null
    LaunchedEffect(searchFocused, anyModalOpen) {
        onTypingFocusChanged(searchFocused || anyModalOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onTypingFocusChanged(false) }
    }

    LaunchedEffect(serverUri) {
        viewModel.ensureLoaded(serverUri)
    }

    val displayedTracks = state.filteredTracks
    val cachedCount = remember(state.tracks, state.offlineRecords) {
        state.tracks.count { it.filePath in state.offlineRecords }
    }
    val favoriteCount = remember(state.tracks, state.favoriteIds) {
        state.tracks.count { it.id in state.favoriteIds }
    }

    val summarySubtitle = remember(state.tracks, state.isOfflineFallback) {
        val base = state.libraryStats.formattedSummary
        if (state.isOfflineFallback) "$base • Offline" else base
    }

    val queueEntries = remember(musicState.isActive, musicState.queue, musicState.queueIndex, state.tracks, activeRawPath, serverUri, token) {
        buildUpNextQueueEntries(
            musicState = musicState,
            libraryTracks = state.tracks,
            activeRawPath = activeRawPath,
            serverUri = serverUri,
            token = token
        )
    }

    fun triggerTrackDownloadToDownloads(track: MusicTrack) {
        if (serverUri.isBlank()) {
            AaxionToast.show("Server offline")
            return
        }
        val fileName = track.filePath.substringAfterLast('/').ifBlank { "${track.displayTitle}.mp3" }
        val downloadsDir = Paths.get(System.getProperty("user.home", "."), "Downloads", "Aaxion")
        val targetPath = downloadsDir.resolve(fileName)
        val url = track.buildStreamUrl(serverUri, token)
        AaxionToast.show("Saving $fileName to Downloads/Aaxion...")
        scope.launch {
            when (val res = DesktopDownloadManager.downloadToFile(url, targetPath)) {
                is DownloadResult.Success -> AaxionToast.success("Saved ${targetPath.fileName}")
                is DownloadResult.Error -> AaxionToast.warning("Download failed: ${res.message}")
            }
        }
    }

    Crossfade(
        targetState = if (musicStatsDb != null) activeSubPage else MusicScreenSubPage.LIBRARY,
        animationSpec = tween(durationMillis = 200),
        modifier = Modifier.fillMaxSize()
    ) { subPage ->
        if (subPage == MusicScreenSubPage.STATS && musicStatsDb != null) {
            MusicStatsScreen(
                musicStatsDb = musicStatsDb,
                libraryTracks = state.tracks,
                serverUri = serverUri,
                token = token,
                statsSyncManager = statsSyncManager,
                statsBackupManager = statsBackupManager,
                liveStatsWsClient = liveStatsWsClient,
                onBackToLibrary = { activeSubPage = MusicScreenSubPage.LIBRARY },
                onExitMusicMode = onExitMusicMode,
                onPlayTrack = { track ->
                    val idx = state.tracks.indexOfFirst { it.id == track.id || it.filePath == track.filePath }
                    if (idx >= 0) {
                        onPlayQueue(state.tracks, idx, false)
                    } else {
                        onPlayQueue(listOf(track), 0, false)
                    }
                },
                onSyncNow = onSyncStatsNow
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MusicHeaderActions(
                    trackCount = state.tracks.size,
                    subtitleSummary = summarySubtitle,
                    searchQuery = state.searchQuery,
                    viewMode = viewMode,
                    cachedCount = cachedCount,
                    batchDownloadState = state.batchDownloadState,
                    accentColor = accentColor,
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    onViewModeChange = { viewMode = it },
                    onShuffleAll = {
                        if (displayedTracks.isNotEmpty()) {
                            onPlayQueue(displayedTracks, 0, true)
                        }
                    },
                    onPlayAll = {
                        if (displayedTracks.isNotEmpty()) {
                            onPlayQueue(displayedTracks, 0, false)
                        }
                    },
                    onDownloadAllOffline = {
                        if (state.batchDownloadState.isRunning) {
                            viewModel.cancelAllOfflineDownloads()
                            AaxionToast.show("Cancelled offline download")
                        } else {
                            val source = displayedTracks.ifEmpty { state.tracks }
                            val pending = source.count { it.filePath !in state.offlineRecords }
                            if (pending == 0) {
                                AaxionToast.success("All ${source.size} track(s) already cached offline")
                            } else {
                                AaxionToast.show("Caching $pending track(s) & artwork offline...")
                                viewModel.downloadAllOffline(source) { done, failed ->
                                    if (failed > 0) {
                                        AaxionToast.warning("Cached $done track(s) offline ($failed failed)")
                                    } else {
                                        AaxionToast.success("Saved $done track(s) & artwork offline")
                                    }
                                }
                            }
                        }
                    },
                    onRefresh = { viewModel.fetchTracks() },
                    onAddTrack = { showAddDialog = true },
                    onOpenStats = if (musicStatsDb != null) {
                        { activeSubPage = MusicScreenSubPage.STATS }
                    } else null,
                    onExitMusicMode = onExitMusicMode,
                    onSearchFocusChanged = { searchFocused = it }
                )

        if (state.isOfflineFallback) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerRadiusChip))
                    .background(Surface2)
                    .border(1.dp, accentColor.copy(alpha = 0.32f), RoundedCornerShape(CornerRadiusChip))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Offline mode • Playing $cachedCount locally cached track(s)",
                        color = TextPrimary,
                        fontSize = 11.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "Retry",
                    color = accentColor,
                    fontSize = 11.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CornerRadiusChip))
                        .pointerHand()
                        .clickable { viewModel.fetchTracks() }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        if (state.errorMessage != null && !state.isOfflineFallback) {
            Text(text = state.errorMessage!!, color = AaxionDanger, fontSize = 12.sp)
        }
        if (state.statusMessage != null) {
            Text(text = state.statusMessage!!, color = accentColor, fontSize = 12.sp)
        }

        if (recentPlaybackManager != null && musicController != null) {
            MusicContinueAndRemoteSlot(
                serverUri = serverUri,
                token = token,
                recentPlaybackManager = recentPlaybackManager,
                musicController = musicController,
                preferencesStore = preferencesStore,
                statsSyncManager = statsSyncManager,
                liveStatsWsClient = liveStatsWsClient,
                musicLibraryRepository = MusicLibraryRepository.instance,
                onOpenMusicLibrary = {},
                onOpenImmersiveMusic = onOpenImmersive,
                onOpenRemoteImmersive = onOpenRemoteImmersive,
                showEmptyContinueCard = false,
                showContinueCard = !musicState.isActive
            )
        }

        when {
            state.isLoading && state.tracks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accentColor)
                }
            }
            state.tracks.isEmpty() -> {
                MusicEmptyState(
                    accentColor = accentColor,
                    onAddTrackFromYouTube = { showAddDialog = true }
                )
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val showQueueRail = maxWidth >= 780.dp
                    val queueWidth = if (maxWidth >= 1200.dp) 340.dp else 308.dp

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Left Column: Playlists + Filters + Track Grid / Table
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlaylistsHorizontalStrip(
                                playlists = state.playlists,
                                offlinePaths = state.offlineRecords.keys,
                                accentColor = accentColor,
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                onPlayPlaylist = { pl, shuffled ->
                                    val tracks = pl.toMusicTracks()
                                    if (tracks.isNotEmpty()) {
                                        onPlayQueue(tracks, 0, shuffled)
                                    } else {
                                        AaxionToast.show("Playlist is empty")
                                    }
                                },
                                onSavePlaylistOffline = { pl ->
                                    val tracks = pl.toMusicTracks()
                                    if (tracks.isNotEmpty()) {
                                        viewModel.downloadAllOffline(tracks) { done, _ ->
                                            AaxionToast.success("Saved $done track(s) from ${pl.name} offline")
                                        }
                                    }
                                },
                                onRenamePlaylist = { pl -> renamePlaylistTarget = pl },
                                onDeletePlaylist = { pl ->
                                    viewModel.deletePlaylist(pl.id)
                                    AaxionToast.show("Deleted \"${pl.name}\"")
                                }
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.searchQuery.isBlank()) "ALL TRACKS (${displayedTracks.size})"
                                    else "MATCHING (${displayedTracks.size})",
                                    style = TextStyle(
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                MusicFilterTab.entries.forEach { tab ->
                                    val label = when (tab) {
                                        MusicFilterTab.FAVORITES -> if (favoriteCount > 0) "Favorites ($favoriteCount)" else tab.label
                                        MusicFilterTab.OFFLINE -> if (cachedCount > 0) "Offline ($cachedCount)" else tab.label
                                        MusicFilterTab.LOSSLESS -> if (state.libraryStats.losslessCount > 0) "Lossless (${state.libraryStats.losslessCount})" else tab.label
                                        else -> tab.label
                                    }
                                    LibraryFilterChip(
                                        label = label,
                                        selected = state.filterTab == tab,
                                        accentColor = accentColor,
                                        onClick = { viewModel.setFilterTab(tab) }
                                    )
                                }
                            }

                            if (displayedTracks.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when {
                                            state.searchQuery.isNotBlank() -> "No tracks match \"${state.searchQuery}\""
                                            state.filterTab == MusicFilterTab.FAVORITES -> "No favorite tracks yet"
                                            state.filterTab == MusicFilterTab.OFFLINE -> "No offline cached tracks yet"
                                            else -> "No tracks match current filter"
                                        },
                                        color = TextTertiary,
                                        fontSize = 13.sp
                                    )
                                }
                            } else if (viewMode == MusicLibraryViewMode.GRID) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 175.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(bottom = 14.dp)
                                ) {
                                    items(
                                        count = displayedTracks.size,
                                        key = { idx -> "grid-${displayedTracks[idx].id}" }
                                    ) { idx ->
                                        val track = displayedTracks[idx]
                                        val isActive = activeRawPath.isNotBlank() && track.filePath == activeRawPath
                                        val dlProgress = state.downloadingProgress[track.filePath]
                                        SongGridCard(
                                            track = track,
                                            serverUri = serverUri,
                                            token = token,
                                            isActive = isActive,
                                            isPlaying = isActive && isPlaying,
                                            isFavorite = track.id in state.favoriteIds,
                                            isOfflineCached = track.filePath in state.offlineRecords,
                                            downloadProgress = dlProgress,
                                            accentColor = accentColor,
                                            onClick = { onPlayQueue(displayedTracks, idx, false) },
                                            onToggleFavorite = { viewModel.toggleFavorite(track.id) },
                                            onOpenMenu = { contextMenuTrackId = track.id },
                                            menuContent = {
                                                MusicTrackContextMenu(
                                                    expanded = contextMenuTrackId == track.id,
                                                    track = track,
                                                    isCurrentTrack = isActive,
                                                    isPlaying = isActive && isPlaying,
                                                    isFavorite = track.id in state.favoriteIds,
                                                    isOfflineCached = track.filePath in state.offlineRecords,
                                                    isDownloadingOffline = dlProgress != null,
                                                    accentColor = accentColor,
                                                    onDismiss = { if (contextMenuTrackId == track.id) contextMenuTrackId = null },
                                                    onPlayOrTogglePause = {
                                                        if (isActive && musicController != null) {
                                                            musicController.togglePlayPause()
                                                        } else {
                                                            onPlayQueue(displayedTracks, idx, false)
                                                        }
                                                    },
                                                    onPlayNext = {
                                                        musicController?.enqueuePlayNext(track.toAudioQueueItem(serverUri, token))
                                                        AaxionToast.show("Playing \"${track.displayTitle}\" next")
                                                    },
                                                    onAddToQueue = {
                                                        musicController?.enqueueAddToEnd(track.toAudioQueueItem(serverUri, token))
                                                        AaxionToast.show("Added \"${track.displayTitle}\" to queue")
                                                    },
                                                    onToggleFavorite = { viewModel.toggleFavorite(track.id) },
                                                    onToggleOffline = {
                                                        if (track.filePath in state.offlineRecords) {
                                                            viewModel.removeTrackOffline(track.filePath)
                                                            AaxionToast.show("Removed offline copy")
                                                        } else {
                                                            AaxionToast.show("Saving offline...")
                                                            viewModel.downloadTrackOffline(track) { ok ->
                                                                if (ok) AaxionToast.success("Saved offline")
                                                                else AaxionToast.warning("Offline save failed")
                                                            }
                                                        }
                                                    },
                                                    onAddToPlaylist = { playlistDialogTrack = track },
                                                    onDownloadToDownloads = { triggerTrackDownloadToDownloads(track) },
                                                    onEditMetadata = { editMetadataTrack = track },
                                                    onShowDetails = { detailsTrack = track }
                                                )
                                            }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 14.dp)
                                ) {
                                    item(key = "table_header") {
                                        SongsTableHeader()
                                    }

                                    items(
                                        count = displayedTracks.size,
                                        key = { idx -> "row-${displayedTracks[idx].id}" }
                                    ) { idx ->
                                        val track = displayedTracks[idx]
                                        val isActive = activeRawPath.isNotBlank() && track.filePath == activeRawPath
                                        val dlProgress = state.downloadingProgress[track.filePath]
                                        SongTableRow(
                                            index = idx,
                                            track = track,
                                            serverUri = serverUri,
                                            token = token,
                                            isActive = isActive,
                                            isPlaying = isActive && isPlaying,
                                            isFavorite = track.id in state.favoriteIds,
                                            isOfflineCached = track.filePath in state.offlineRecords,
                                            downloadProgress = dlProgress,
                                            accentColor = accentColor,
                                            onClick = { onPlayQueue(displayedTracks, idx, false) },
                                            onOpenMenu = { contextMenuTrackId = track.id },
                                            menuContent = {
                                                MusicTrackContextMenu(
                                                    expanded = contextMenuTrackId == track.id,
                                                    track = track,
                                                    isCurrentTrack = isActive,
                                                    isPlaying = isActive && isPlaying,
                                                    isFavorite = track.id in state.favoriteIds,
                                                    isOfflineCached = track.filePath in state.offlineRecords,
                                                    isDownloadingOffline = dlProgress != null,
                                                    accentColor = accentColor,
                                                    onDismiss = { if (contextMenuTrackId == track.id) contextMenuTrackId = null },
                                                    onPlayOrTogglePause = {
                                                        if (isActive && musicController != null) {
                                                            musicController.togglePlayPause()
                                                        } else {
                                                            onPlayQueue(displayedTracks, idx, false)
                                                        }
                                                    },
                                                    onPlayNext = {
                                                        musicController?.enqueuePlayNext(track.toAudioQueueItem(serverUri, token))
                                                        AaxionToast.show("Playing \"${track.displayTitle}\" next")
                                                    },
                                                    onAddToQueue = {
                                                        musicController?.enqueueAddToEnd(track.toAudioQueueItem(serverUri, token))
                                                        AaxionToast.show("Added \"${track.displayTitle}\" to queue")
                                                    },
                                                    onToggleFavorite = { viewModel.toggleFavorite(track.id) },
                                                    onToggleOffline = {
                                                        if (track.filePath in state.offlineRecords) {
                                                            viewModel.removeTrackOffline(track.filePath)
                                                            AaxionToast.show("Removed offline copy")
                                                        } else {
                                                            AaxionToast.show("Saving offline...")
                                                            viewModel.downloadTrackOffline(track) { ok ->
                                                                if (ok) AaxionToast.success("Saved offline")
                                                                else AaxionToast.warning("Offline save failed")
                                                            }
                                                        }
                                                    },
                                                    onAddToPlaylist = { playlistDialogTrack = track },
                                                    onDownloadToDownloads = { triggerTrackDownloadToDownloads(track) },
                                                    onEditMetadata = { editMetadataTrack = track },
                                                    onShowDetails = { detailsTrack = track }
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Right Column: Interactive UP NEXT / QUEUE rail
                        if (showQueueRail) {
                            UpNextQueueRail(
                                entries = queueEntries,
                                isPlaying = isPlaying,
                                isQueueActive = musicState.isActive && musicState.queue.isNotEmpty(),
                                isShuffle = musicState.isShuffle,
                                isRepeat = musicState.isRepeat,
                                currentQueueIndex = musicState.queueIndex,
                                accentColor = accentColor,
                                onToggleShuffle = onToggleShuffle,
                                onToggleRepeat = onToggleRepeat,
                                onOpenImmersive = onOpenImmersive,
                                onSaveAsPlaylist = if (musicState.isActive && musicState.queue.isNotEmpty()) {
                                    { showSaveQueuePlaylistDialog = true }
                                } else null,
                                onSelectEntry = { entry ->
                                    if (entry.fromActiveQueue) {
                                        onSelectQueueIndex(entry.index)
                                    } else {
                                        onPlayQueue(state.tracks, entry.index, false)
                                    }
                                },
                                onPlayQueueNext = { idx -> musicController?.playQueueItemNext(idx) },
                                onMoveQueueItem = { from, to -> musicController?.moveQueueItem(from, to) },
                                onRemoveQueueItem = { idx -> musicController?.removeQueueItem(idx) },
                                modifier = Modifier.width(queueWidth).fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
        }
        }
    }

    if (showAddDialog) {
        AddMusicYouTubeDialog(
            isAdding = state.isAddingTrack,
            accentColor = accentColor,
            onDismiss = { showAddDialog = false },
            onSubmit = { cleanUrl ->
                viewModel.addTrack(cleanUrl)
                showAddDialog = false
            }
        )
    }

    playlistDialogTrack?.let { target ->
        AddTrackToPlaylistDialog(
            track = target,
            playlists = state.playlists,
            accentColor = accentColor,
            onDismiss = { playlistDialogTrack = null },
            onAddToExisting = { pl ->
                viewModel.addTrackToPlaylist(pl.id, target.toSavedQueueTrack())
                AaxionToast.success("Added to \"${pl.name}\"")
                playlistDialogTrack = null
            },
            onCreateAndAdd = { name ->
                val created = viewModel.createPlaylist(name, listOf(target.toSavedQueueTrack()))
                if (created != null) {
                    AaxionToast.success("Created \"${created.name}\"")
                }
                playlistDialogTrack = null
            }
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            title = "New Playlist",
            subtitle = "Create a local music playlist.",
            accentColor = accentColor,
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                val pl = viewModel.createPlaylist(name)
                if (pl != null) {
                    AaxionToast.success("Created \"${pl.name}\"")
                }
                showCreatePlaylistDialog = false
            }
        )
    }

    if (showSaveQueuePlaylistDialog && musicState.queue.isNotEmpty()) {
        CreatePlaylistDialog(
            title = "Save Queue as Playlist",
            subtitle = "Save ${musicState.queue.size} queued track(s) as a persistent playlist.",
            confirmLabel = "Save Playlist",
            accentColor = accentColor,
            onDismiss = { showSaveQueuePlaylistDialog = false },
            onConfirm = { name ->
                val items = musicState.queue.map { it.toSavedQueueTrack() }
                val pl = viewModel.createPlaylist(name, items)
                if (pl != null) {
                    AaxionToast.success("Saved \"${pl.name}\"")
                }
                showSaveQueuePlaylistDialog = false
            }
        )
    }

    renamePlaylistTarget?.let { target ->
        CreatePlaylistDialog(
            title = "Rename Playlist",
            subtitle = "Choose a new name for \"${target.name}\".",
            initialName = target.name,
            confirmLabel = "Rename",
            accentColor = accentColor,
            onDismiss = { renamePlaylistTarget = null },
            onConfirm = { newName ->
                viewModel.renamePlaylist(target.id, newName)
                renamePlaylistTarget = null
            }
        )
    }

    editMetadataTrack?.let { target ->
        EditTrackMetadataDialog(
            track = target,
            accentColor = accentColor,
            onDismiss = { editMetadataTrack = null },
            onSave = { req ->
                scope.launch {
                    val updated = viewModel.updateTrackMetadata(req)
                    if (updated != null) {
                        AaxionToast.success("Updated \"${updated.displayTitle}\"")
                    } else {
                        AaxionToast.warning("Failed to update track metadata")
                    }
                    editMetadataTrack = null
                }
            }
        )
    }

    detailsTrack?.let { target ->
        TrackDetailsDialog(
            track = target,
            isOfflineCached = target.filePath in state.offlineRecords,
            accentColor = accentColor,
            onDismiss = { detailsTrack = null }
        )
    }
}

@Composable
private fun PlaylistsHorizontalStrip(
    playlists: List<MusicPlaylist>,
    offlinePaths: Set<String>,
    accentColor: Color,
    onCreatePlaylist: () -> Unit,
    onPlayPlaylist: (MusicPlaylist, shuffled: Boolean) -> Unit,
    onSavePlaylistOffline: (MusicPlaylist) -> Unit,
    onRenamePlaylist: (MusicPlaylist) -> Unit,
    onDeletePlaylist: (MusicPlaylist) -> Unit
) {
    var openMenuPlaylistId by remember { mutableStateOf<String?>(null) }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "new_playlist") {
            val shape = RoundedCornerShape(CornerRadiusPill)
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(accentColor.copy(alpha = 0.12f))
                    .border(1.dp, accentColor.copy(alpha = 0.36f), shape)
                    .pointerHand()
                    .clickable(onClick = onCreatePlaylist)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "New Playlist",
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "New Playlist",
                    color = accentColor,
                    fontSize = 11.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        items(playlists.size, key = { idx -> "pl-${playlists[idx].id}" }) { idx ->
            val pl = playlists[idx]
            val shape = RoundedCornerShape(CornerRadiusPill)
            val cachedInPlaylist = pl.items.count { it.rawPath in offlinePaths }
            Box {
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(Surface2)
                        .border(1.dp, GlassDividerSubtle, shape)
                        .pointerHand()
                        .pointerInput(pl.id) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        openMenuPlaylistId = pl.id
                                    }
                                }
                            }
                        }
                        .clickable { onPlayPlaylist(pl, false) }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = pl.name,
                        color = TextPrimary,
                        fontSize = 11.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Text(
                        text = "${pl.items.size}",
                        style = TextStyle(
                            color = TextTertiary,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMono,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    if (cachedInPlaylist > 0 && cachedInPlaylist == pl.items.size) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = "Offline ready",
                            tint = accentColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                GlassContextMenu(
                    expanded = openMenuPlaylistId == pl.id,
                    onDismissRequest = { if (openMenuPlaylistId == pl.id) openMenuPlaylistId = null },
                    accentColor = accentColor
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = accentColor, modifier = Modifier.size(16.dp)) },
                        text = { Text("Play Playlist", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                        onClick = { openMenuPlaylistId = null; onPlayPlaylist(pl, false) },
                        modifier = Modifier.pointerHand()
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.Shuffle, null, tint = accentColor, modifier = Modifier.size(16.dp)) },
                        text = { Text("Shuffle Playlist", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                        onClick = { openMenuPlaylistId = null; onPlayPlaylist(pl, true) },
                        modifier = Modifier.pointerHand()
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.CloudDownload, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                        text = { Text("Save Playlist Offline", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                        onClick = { openMenuPlaylistId = null; onSavePlaylistOffline(pl) },
                        modifier = Modifier.pointerHand()
                    )
                    GlassMenuDivider()
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                        text = { Text("Rename", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                        onClick = { openMenuPlaylistId = null; onRenamePlaylist(pl) },
                        modifier = Modifier.pointerHand()
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = AaxionDanger, modifier = Modifier.size(16.dp)) },
                        text = { Text("Delete Playlist", fontFamily = ModernSans, fontSize = 12.5.sp, color = AaxionDanger) },
                        onClick = { openMenuPlaylistId = null; onDeletePlaylist(pl) },
                        modifier = Modifier.pointerHand()
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accentColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (selected) accentColor.copy(alpha = 0.42f) else GlassDividerSubtle, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = if (selected) accentColor else Color.White.copy(alpha = 0.58f),
                fontSize = 10.5.sp,
                fontFamily = ModernSans,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun UpNextQueueRail(
    entries: List<UpNextQueueEntry>,
    isPlaying: Boolean,
    isQueueActive: Boolean,
    isShuffle: Boolean,
    isRepeat: Boolean,
    currentQueueIndex: Int,
    accentColor: Color,
    onToggleShuffle: (() -> Unit)?,
    onToggleRepeat: (() -> Unit)?,
    onOpenImmersive: (() -> Unit)?,
    onSaveAsPlaylist: (() -> Unit)?,
    onSelectEntry: (UpNextQueueEntry) -> Unit,
    onPlayQueueNext: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var openQueueMenuIdx by remember(entries) { mutableStateOf<Int?>(null) }
    val shape = RoundedCornerShape(CornerRadiusMedium)
    Column(
        modifier = modifier
            .clip(shape)
            .background(StageQueueGlass.copy(alpha = 0.72f))
            .border(1.dp, GlassDividerSubtle, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "UP NEXT / QUEUE",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "(${entries.size} ${if (entries.size == 1) "track" else "tracks"})",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMono,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        if (onToggleShuffle != null || onToggleRepeat != null || onSaveAsPlaylist != null || (isQueueActive && onOpenImmersive != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onToggleShuffle != null) {
                    QueueModePill(
                        icon = Icons.Default.Shuffle,
                        label = "Shuffle",
                        active = isShuffle,
                        accentColor = accentColor,
                        onClick = onToggleShuffle
                    )
                }
                if (onToggleRepeat != null) {
                    QueueModePill(
                        icon = Icons.Default.Repeat,
                        label = "Repeat",
                        active = isRepeat,
                        accentColor = accentColor,
                        onClick = onToggleRepeat
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (onSaveAsPlaylist != null) {
                    QueueModePill(
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        label = "Save",
                        active = false,
                        accentColor = accentColor,
                        onClick = onSaveAsPlaylist
                    )
                }
                if (isQueueActive && onOpenImmersive != null) {
                    QueueModePill(
                        icon = Icons.Default.OpenInFull,
                        label = "Stage",
                        active = true,
                        accentColor = accentColor,
                        onClick = onOpenImmersive
                    )
                }
            }
        }

        if (entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Queue is empty",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(
                    count = entries.size,
                    key = { idx -> entries[idx].key }
                ) { idx ->
                    val entry = entries[idx]
                    Box {
                        UpNextQueueRow(
                            entry = entry,
                            isPlaying = entry.isCurrent && isPlaying,
                            accentColor = accentColor,
                            onClick = { onSelectEntry(entry) },
                            onSecondaryClick = {
                                if (entry.fromActiveQueue) {
                                    openQueueMenuIdx = entry.index
                                }
                            }
                        )
                        if (entry.fromActiveQueue) {
                            val qIdx = entry.index
                            val isAlreadyNext = currentQueueIndex >= 0 && qIdx == currentQueueIndex + 1
                            GlassContextMenu(
                                expanded = openQueueMenuIdx == qIdx,
                                onDismissRequest = { if (openQueueMenuIdx == qIdx) openQueueMenuIdx = null },
                                accentColor = accentColor
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = accentColor, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Play Now", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                                    onClick = { openQueueMenuIdx = null; onSelectEntry(entry) },
                                    modifier = Modifier.pointerHand()
                                )
                                DropdownMenuItem(
                                    enabled = !entry.isCurrent && !isAlreadyNext,
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Play Next", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                                    onClick = { openQueueMenuIdx = null; onPlayQueueNext(qIdx) },
                                    modifier = Modifier.pointerHand(enabled = !entry.isCurrent && !isAlreadyNext)
                                )
                                DropdownMenuItem(
                                    enabled = qIdx > 0,
                                    leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Move Up", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                                    onClick = { openQueueMenuIdx = null; onMoveQueueItem(qIdx, qIdx - 1) },
                                    modifier = Modifier.pointerHand(enabled = qIdx > 0)
                                )
                                DropdownMenuItem(
                                    enabled = qIdx < entries.lastIndex,
                                    leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Move Down", fontFamily = ModernSans, fontSize = 12.5.sp, color = TextPrimary) },
                                    onClick = { openQueueMenuIdx = null; onMoveQueueItem(qIdx, qIdx + 1) },
                                    modifier = Modifier.pointerHand(enabled = qIdx < entries.lastIndex)
                                )
                                GlassMenuDivider()
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = AaxionDanger, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Remove from Queue", fontFamily = ModernSans, fontSize = 12.5.sp, color = AaxionDanger) },
                                    onClick = { openQueueMenuIdx = null; onRemoveQueueItem(qIdx) },
                                    modifier = Modifier.pointerHand()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueModePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(shape)
            .background(if (active) accentColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (active) accentColor.copy(alpha = 0.36f) else GlassDividerSubtle, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) accentColor else Color.White.copy(alpha = 0.58f),
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            color = if (active) accentColor else Color.White.copy(alpha = 0.65f),
            fontSize = 10.5.sp,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun UpNextQueueRow(
    entry: UpNextQueueEntry,
    isPlaying: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onSecondaryClick: () -> Unit = {}
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(CornerRadiusSmall)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .hoverable(hoverSource)
            .background(
                when {
                    entry.isCurrent -> accentColor.copy(alpha = 0.09f)
                    isHovered -> Color.White.copy(alpha = 0.04f)
                    else -> Color.Transparent
                }
            )
            .pointerHand()
            .pointerInput(entry.key) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            onSecondaryClick()
                        }
                    }
                }
            }
            .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
            .padding(end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(if (entry.isCurrent) accentColor else Color.Transparent)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(Surface2),
            contentAlignment = Alignment.Center
        ) {
            RemoteImage(
                url = entry.artworkUrl.orEmpty(),
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                svgMaxSizePx = 160,
                modifier = Modifier.fillMaxSize(),
                placeholder = {
                    AaxionBrandArtwork(
                        asset = AaxionBrandIconAsset.MUSIC_LOGO,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.title,
                color = if (entry.isCurrent) accentColor else TextPrimary,
                fontSize = 12.5.sp,
                fontFamily = ModernSans,
                fontWeight = if (entry.isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.artist,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp,
                fontFamily = ModernSans,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (entry.isCurrent) {
                MusicRowEqualizerIcon(isPlaying = isPlaying, accentColor = accentColor)
            }
            Text(
                text = if (entry.durationMs > 0L) StringFormatters.formatDurationMs(entry.durationMs) else "--:--",
                style = TextStyle(
                    color = if (entry.isCurrent) accentColor else Color.White.copy(alpha = 0.50f),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun SongGridCard(
    track: MusicTrack,
    serverUri: String,
    token: String,
    isActive: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isOfflineCached: Boolean,
    downloadProgress: Float?,
    accentColor: Color,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenMenu: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val localOfflineArt = remember(track.filePath, isOfflineCached) {
        if (isOfflineCached) MusicOfflineCacheManager.instance.resolveLocalArtworkUri(track.filePath) else null
    }
    val artUrl = remember(track.id, track.imagePath, serverUri, token, localOfflineArt) {
        track.buildArtworkUrl(serverUri, token).takeIf { it.isNotBlank() } ?: localOfflineArt.orEmpty()
    }
    val formatLabel = remember(track.filePath) { trackFormatLabel(track.filePath) }
    val cardShape = RoundedCornerShape(CornerRadiusMedium)
    val onAccentTint = if (accentColor.luminance() > 0.45f) Color.Black else Color.White

    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .hoverable(hoverSource)
                .background(
                    when {
                        isActive -> accentColor.copy(alpha = 0.08f)
                        isHovered -> Surface2.copy(alpha = 0.85f)
                        else -> Surface1
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isActive) accentColor.copy(alpha = 0.45f) else GlassDividerSubtle,
                    shape = cardShape
                )
                .pointerHand()
                .pointerInput(track.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                onOpenMenu()
                            }
                        }
                    }
                }
                .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(CornerRadiusPill))
                    .background(Surface2),
                contentAlignment = Alignment.Center
            ) {
                RemoteImage(
                    url = artUrl,
                    contentDescription = track.displayTitle,
                    contentScale = ContentScale.Crop,
                    svgMaxSizePx = 320,
                    modifier = Modifier.fillMaxSize(),
                    placeholder = {
                        AaxionBrandArtwork(
                            asset = AaxionBrandIconAsset.MUSIC_LOGO,
                            contentDescription = track.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                )
                if (isHovered || isActive) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isActive && isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                            contentDescription = if (isActive) "Playing" else "Play track",
                            tint = onAccentTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                if (isFavorite || isHovered) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .pointerHand()
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) accentColor else TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (isHovered) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .pointerHand()
                            .clickable(onClick = onOpenMenu),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Track options",
                            tint = TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                if (downloadProgress != null || isOfflineCached) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (downloadProgress != null) {
                            CircularProgressIndicator(
                                progress = { downloadProgress },
                                color = accentColor,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Saved offline",
                                tint = accentColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = track.displayTitle,
                    color = if (isActive) accentColor else TextPrimary,
                    fontSize = 13.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 17.sp,
                    minLines = 1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.displayArtist,
                    color = Color.White.copy(alpha = 0.60f),
                    fontSize = 12.sp,
                    fontFamily = ModernSans,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(CornerRadiusSmall)
                ) {
                    Text(
                        text = formatLabel,
                        color = Color.White.copy(alpha = 0.72f),
                        fontFamily = JetBrainsMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                Text(
                    text = if (track.duration > 0) StringFormatters.formatDurationMs((track.duration * 1000).toLong()) else "--:--",
                    style = TextStyle(
                        color = if (isActive) accentColor else Color.White.copy(alpha = 0.55f),
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
        menuContent()
    }
}

@Composable
private fun SongsTableHeader() {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TableHeaderCell("#", Modifier.weight(0.06f))
            TableHeaderCell("TITLE", Modifier.weight(0.35f))
            TableHeaderCell("ARTIST", Modifier.weight(0.25f))
            TableHeaderCell("ALBUM", Modifier.weight(0.16f))
            TableHeaderCell("FORMAT", Modifier.weight(0.10f))
            TableHeaderCell("DURATION", Modifier.weight(0.13f), alignEnd = true)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(GlassDividerSubtle)
        )
    }
}

@Composable
private fun TableHeaderCell(text: String, modifier: Modifier, alignEnd: Boolean = false) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.40f),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        modifier = modifier
    )
}

@Composable
private fun SongTableRow(
    index: Int,
    track: MusicTrack,
    serverUri: String,
    token: String,
    isActive: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isOfflineCached: Boolean,
    downloadProgress: Float?,
    accentColor: Color,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val localOfflineArt = remember(track.filePath, isOfflineCached) {
        if (isOfflineCached) MusicOfflineCacheManager.instance.resolveLocalArtworkUri(track.filePath) else null
    }
    val artUrl = remember(track.id, track.imagePath, serverUri, token, localOfflineArt) {
        track.buildArtworkUrl(serverUri, token).takeIf { it.isNotBlank() } ?: localOfflineArt.orEmpty()
    }
    val formatLabel = remember(track.filePath) { trackFormatLabel(track.filePath) }
    val onAccentTint = if (accentColor.luminance() > 0.45f) Color.Black else Color.White

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .hoverable(hoverSource)
                .background(
                    when {
                        isActive -> accentColor.copy(alpha = 0.08f)
                        isHovered -> Color.White.copy(alpha = 0.04f)
                        else -> Color.Transparent
                    }
                )
                .pointerHand()
                .pointerInput(track.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                onOpenMenu()
                            }
                        }
                    }
                }
                .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(if (isActive) accentColor else Color.Transparent)
            )

            Spacer(modifier = Modifier.width(7.dp))

            Text(
                text = (index + 1).toString().padStart(2, '0'),
                style = TextStyle(
                    color = if (isActive) accentColor else Color.White.copy(alpha = 0.40f),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                modifier = Modifier.weight(0.06f)
            )

            Row(
                modifier = Modifier.weight(0.35f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(CornerRadiusSmall))
                        .background(Surface2),
                    contentAlignment = Alignment.Center
                ) {
                    RemoteImage(
                        url = artUrl,
                        contentDescription = track.displayTitle,
                        contentScale = ContentScale.Crop,
                        svgMaxSizePx = 160,
                        modifier = Modifier.fillMaxSize(),
                        placeholder = {
                            AaxionBrandArtwork(
                                asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                contentDescription = track.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    )
                }

                if (isActive) {
                    MusicRowEqualizerIcon(isPlaying = isPlaying, accentColor = accentColor)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.displayTitle,
                        color = if (isActive) accentColor else TextPrimary,
                        fontSize = 13.sp,
                        fontFamily = ModernSans,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track.releaseYear > 0) {
                        Text(
                            text = track.releaseYear.toString(),
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.38f),
                                fontFamily = JetBrainsMono,
                                fontSize = 9.5.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }

            Text(
                text = track.displayArtist,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 13.sp,
                fontFamily = ModernSans,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.25f).padding(end = 10.dp)
            )

            Text(
                text = track.album.ifBlank { "Single" },
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 13.sp,
                fontFamily = ModernSans,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.16f).padding(end = 10.dp)
            )

            Box(modifier = Modifier.weight(0.10f)) {
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(CornerRadiusSmall)
                ) {
                    Text(
                        text = formatLabel,
                        color = Color.White.copy(alpha = 0.70f),
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.weight(0.13f),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isFavorite) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Favorite",
                        tint = accentColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (downloadProgress != null) {
                    CircularProgressIndicator(
                        progress = { downloadProgress },
                        color = accentColor,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp)
                    )
                } else if (isOfflineCached) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = "Saved offline",
                        tint = accentColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (isHovered || isActive) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (isActive) accentColor else accentColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isActive && isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                            contentDescription = if (isActive) "Playing" else "Play",
                            tint = if (isActive) onAccentTint else accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                if (isHovered) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .pointerHand()
                            .clickable(onClick = onOpenMenu)
                    )
                }
                Text(
                    text = if (track.duration > 0) StringFormatters.formatDurationMs((track.duration * 1000).toLong()) else "--:--",
                    style = TextStyle(
                        color = if (isActive) accentColor else Color.White.copy(alpha = 0.55f),
                        fontFamily = JetBrainsMono,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
        menuContent()
    }
}

@Composable
private fun MusicEmptyState(
    accentColor: Color,
    onAddTrackFromYouTube: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AaxionBrandArtwork(
                asset = AaxionBrandIconAsset.MUSIC_LOGO,
                contentDescription = "Aaxion Music",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(CornerRadiusPill))
            )
            Text("No tracks in server Music library", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "Add tracks from YouTube or play audio directly from My Drive.",
                color = TextSecondary,
                fontSize = 12.sp
            )
            GlassTonalButton(
                text = "+ Add Music",
                accentColor = accentColor,
                isPrimary = true,
                onClick = onAddTrackFromYouTube
            )
        }
    }
}

@Composable
private fun MusicRowEqualizerIcon(isPlaying: Boolean, accentColor: Color) {
    val barFactors = if (isPlaying) listOf(0.45f, 0.95f, 0.65f, 0.85f) else listOf(0.28f, 0.28f, 0.28f, 0.28f)
    val barTint = if (isPlaying) accentColor else accentColor.copy(alpha = 0.45f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(12.dp)
    ) {
        barFactors.forEach { factor ->
            Box(
                modifier = Modifier
                    .width(2.2.dp)
                    .height((12.dp * factor).coerceAtLeast(3.dp))
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(barTint)
            )
        }
    }
}

internal fun trackFormatLabel(filePath: String): String {
    val ext = filePath.substringBefore('?').substringAfterLast('.', "").trim().uppercase()
    return ext.ifBlank { "AUDIO" }
}

internal fun isLosslessFormat(filePath: String): Boolean =
    trackFormatLabel(filePath) in setOf("FLAC", "WAV", "ALAC", "AIFF")

internal fun buildLibrarySummarySubtitle(tracks: List<MusicTrack>): String {
    if (tracks.isEmpty()) return "0 tracks"
    val totalMinutes = (tracks.sumOf { it.duration.coerceAtLeast(0.0) } / 60.0).roundToInt().coerceAtLeast(1)
    val hasLossless = tracks.any { isLosslessFormat(it.filePath) }
    val qualityTag = if (hasLossless) "High-Res Lossless" else "Audio Library"
    val countWord = if (tracks.size == 1) "track" else "tracks"
    return "${tracks.size} $countWord • $totalMinutes min • $qualityTag"
}

internal fun buildUpNextQueueEntries(
    musicState: MusicPlayerState,
    libraryTracks: List<MusicTrack>,
    activeRawPath: String,
    serverUri: String,
    token: String
): List<UpNextQueueEntry> {
    if (musicState.isActive && musicState.queue.isNotEmpty()) {
        return musicState.queue.mapIndexed { idx, item ->
            UpNextQueueEntry(
                key = "q-${idx}-${item.rawPath}",
                title = item.title,
                artist = item.artist.ifBlank { "Unknown Artist" },
                artworkUrl = item.artworkUrl,
                durationMs = item.durationMs,
                isCurrent = idx == musicState.queueIndex,
                index = idx,
                fromActiveQueue = true
            )
        }
    }
    return libraryTracks.mapIndexed { idx, track ->
        val art = track.buildArtworkUrl(serverUri, token).takeIf { it.isNotBlank() }
        UpNextQueueEntry(
            key = "lib-${track.id}",
            title = track.displayTitle,
            artist = track.displayArtist,
            artworkUrl = art,
            durationMs = (track.duration * 1000).toLong(),
            isCurrent = activeRawPath.isNotBlank() && track.filePath == activeRawPath,
            index = idx,
            fromActiveQueue = false
        )
    }
}

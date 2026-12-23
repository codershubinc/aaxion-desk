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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.StatsBackupManager
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.feature.music.stats.MusicStatsScreen
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.network.buildArtworkUrl
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageQueueGlass
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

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

internal enum class MusicLibraryFilterMode {
    ALL,
    LOSSLESS
}

private enum class MusicScreenSubPage {
    LIBRARY,
    STATS
}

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
    val state by viewModel.uiState.collectAsState()
    var activeSubPage by remember { mutableStateOf(MusicScreenSubPage.LIBRARY) }
    var showAddDialog by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(MusicLibraryViewMode.GRID) }
    var filterMode by remember { mutableStateOf(MusicLibraryFilterMode.ALL) }

    LaunchedEffect(searchFocused, showAddDialog) {
        onTypingFocusChanged(searchFocused || showAddDialog)
    }
    DisposableEffect(Unit) {
        onDispose { onTypingFocusChanged(false) }
    }

    LaunchedEffect(serverUri) {
        viewModel.ensureLoaded(serverUri)
    }

    val losslessCount = remember(state.filteredTracks) {
        state.filteredTracks.count { isLosslessFormat(it.filePath) }
    }
    val displayedTracks = remember(state.filteredTracks, filterMode) {
        if (filterMode == MusicLibraryFilterMode.LOSSLESS) {
            state.filteredTracks.filter { isLosslessFormat(it.filePath) }
        } else {
            state.filteredTracks
        }
    }

    val summarySubtitle = remember(state.tracks) {
        buildLibrarySummarySubtitle(state.tracks)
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
                    onRefresh = { viewModel.fetchTracks() },
                    onAddTrack = { showAddDialog = true },
                    onOpenStats = if (musicStatsDb != null) {
                        { activeSubPage = MusicScreenSubPage.STATS }
                    } else null,
                    onExitMusicMode = onExitMusicMode,
                    onSearchFocusChanged = { searchFocused = it }
                )

        if (state.errorMessage != null) {
            Text(text = state.errorMessage!!, color = AaxionDanger, fontSize = 12.sp)
        }
        if (state.statusMessage != null) {
            Text(text = state.statusMessage!!, color = AccentEmerald, fontSize = 12.sp)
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
                    CircularProgressIndicator(color = AccentEmerald)
                }
            }
            state.tracks.isEmpty() -> {
                MusicEmptyState(onAddTrackFromYouTube = { showAddDialog = true })
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val showQueueRail = maxWidth >= 780.dp
                    val queueWidth = if (maxWidth >= 1200.dp) 340.dp else 308.dp

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Left Column: ALL TRACKS cover grid (or table list when toggled)
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (state.searchQuery.isBlank()) "ALL TRACKS" else "MATCHING TRACKS (${displayedTracks.size})",
                                    style = TextStyle(
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        fontFeatureSettings = "tnum"
                                    )
                                )

                                if (losslessCount > 0 && losslessCount < state.filteredTracks.size) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LibraryFilterChip(
                                            label = "All (${state.filteredTracks.size})",
                                            selected = filterMode == MusicLibraryFilterMode.ALL,
                                            onClick = { filterMode = MusicLibraryFilterMode.ALL }
                                        )
                                        LibraryFilterChip(
                                            label = "Hi-Res Lossless ($losslessCount)",
                                            selected = filterMode == MusicLibraryFilterMode.LOSSLESS,
                                            onClick = { filterMode = MusicLibraryFilterMode.LOSSLESS }
                                        )
                                    }
                                }
                            }

                            if (displayedTracks.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (state.searchQuery.isNotBlank()) {
                                            "No tracks match \"${state.searchQuery}\""
                                        } else {
                                            "No lossless tracks match current filter"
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
                                        SongGridCard(
                                            track = track,
                                            serverUri = serverUri,
                                            token = token,
                                            isActive = isActive,
                                            isPlaying = isActive && isPlaying,
                                            onClick = { onPlayQueue(displayedTracks, idx, false) }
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
                                        SongTableRow(
                                            index = idx,
                                            track = track,
                                            serverUri = serverUri,
                                            token = token,
                                            isActive = isActive,
                                            isPlaying = isActive && isPlaying,
                                            onClick = { onPlayQueue(displayedTracks, idx, false) }
                                        )
                                    }
                                }
                            }
                        }

                        // Right Column: Slim UP NEXT / QUEUE rail
                        if (showQueueRail) {
                            UpNextQueueRail(
                                entries = queueEntries,
                                isPlaying = isPlaying,
                                isQueueActive = musicState.isActive && musicState.queue.isNotEmpty(),
                                isShuffle = musicState.isShuffle,
                                isRepeat = musicState.isRepeat,
                                onToggleShuffle = onToggleShuffle,
                                onToggleRepeat = onToggleRepeat,
                                onOpenImmersive = onOpenImmersive,
                                onSelectEntry = { entry ->
                                    if (entry.fromActiveQueue) {
                                        onSelectQueueIndex(entry.index)
                                    } else {
                                        onPlayQueue(state.tracks, entry.index, false)
                                    }
                                },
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
        var uriInput by remember { mutableStateOf("") }
        val uriFocusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            runCatching { uriFocusRequester.requestFocus() }
        }
        fun submitTrack() {
            if (uriInput.isNotBlank()) {
                viewModel.addTrack(uriInput)
                showAddDialog = false
            }
        }

        Dialog(onDismissRequest = { showAddDialog = false }) {
            val shape = RoundedCornerShape(CornerRadiusModal)
            Column(
                modifier = Modifier
                    .widthIn(min = 380.dp, max = 480.dp)
                    .clip(shape)
                    .background(SurfaceModalOled)
                    .border(1.dp, GlassBrushes.modalTopLitBorder(), shape)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                            showAddDialog = false
                            true
                        } else if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                            submitTrack()
                            true
                        } else {
                            false
                        }
                    }
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AaxionBrandArtwork(
                        asset = AaxionBrandIconAsset.MUSIC_LOGO,
                        contentDescription = "Aaxion Music",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                    )
                    Text(
                        "Add Track / Playlist from YouTube",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
                Text(
                    "Paste a YouTube video or playlist URL; Aaxion Server downloads & indexes it directly.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                val inputShape = RoundedCornerShape(CornerRadiusPill)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(inputShape)
                        .background(Surface2)
                        .border(1.dp, GlassHairline, inputShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (uriInput.isEmpty()) {
                        Text(
                            "https://youtube.com/watch?v=...",
                            color = TextTertiary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMono
                        )
                    }
                    BasicTextField(
                        value = uriInput,
                        onValueChange = { uriInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = JetBrainsMono),
                        cursorBrush = SolidColor(AccentEmerald),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(uriFocusRequester)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    GlassTonalButton(text = "Cancel", onClick = { showAddDialog = false })
                    GlassTonalButton(
                        text = if (state.isAddingTrack) "Adding..." else "Download Track",
                        accentColor = AccentEmerald,
                        isPrimary = uriInput.isNotBlank() && !state.isAddingTrack,
                        onClick = {
                            if (uriInput.isNotBlank() && !state.isAddingTrack) {
                                submitTrack()
                            }
                        }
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
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) AccentEmerald.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (selected) AccentEmerald.copy(alpha = 0.40f) else GlassDividerSubtle, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = if (selected) AccentEmerald else Color.White.copy(alpha = 0.58f),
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
    onToggleShuffle: (() -> Unit)?,
    onToggleRepeat: (() -> Unit)?,
    onOpenImmersive: (() -> Unit)?,
    onSelectEntry: (UpNextQueueEntry) -> Unit,
    modifier: Modifier = Modifier
) {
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

        if (onToggleShuffle != null || onToggleRepeat != null || (isQueueActive && onOpenImmersive != null)) {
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
                        onClick = onToggleShuffle
                    )
                }
                if (onToggleRepeat != null) {
                    QueueModePill(
                        icon = Icons.Default.Repeat,
                        label = "Repeat",
                        active = isRepeat,
                        onClick = onToggleRepeat
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isQueueActive && onOpenImmersive != null) {
                    QueueModePill(
                        icon = Icons.Default.OpenInFull,
                        label = "Stage",
                        active = true,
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
                    UpNextQueueRow(
                        entry = entry,
                        isPlaying = entry.isCurrent && isPlaying,
                        onClick = { onSelectEntry(entry) }
                    )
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
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(shape)
            .background(if (active) AccentEmerald.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (active) AccentEmerald.copy(alpha = 0.36f) else GlassTonalBorder, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) AccentEmerald else Color.White.copy(alpha = 0.58f),
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            color = if (active) AccentEmerald else Color.White.copy(alpha = 0.65f),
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
    onClick: () -> Unit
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
                    entry.isCurrent -> AccentEmerald.copy(alpha = 0.08f)
                    isHovered -> Color.White.copy(alpha = 0.04f)
                    else -> Color.Transparent
                }
            )
            .pointerHand()
            .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
            .padding(end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(if (entry.isCurrent) AccentEmerald else Color.Transparent)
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
                color = if (entry.isCurrent) AccentEmerald else TextPrimary,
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
                MusicRowEqualizerIcon(isPlaying = isPlaying)
            }
            Text(
                text = if (entry.durationMs > 0L) StringFormatters.formatDurationMs(entry.durationMs) else "--:--",
                style = TextStyle(
                    color = if (entry.isCurrent) AccentEmerald else Color.White.copy(alpha = 0.50f),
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
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val artUrl = remember(track.id, track.imagePath, serverUri, token) { track.buildArtworkUrl(serverUri, token) }
    val formatLabel = remember(track.filePath) { trackFormatLabel(track.filePath) }
    val cardShape = RoundedCornerShape(CornerRadiusMedium)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .hoverable(hoverSource)
            .background(
                when {
                    isActive -> AccentEmerald.copy(alpha = 0.08f)
                    isHovered -> Surface2.copy(alpha = 0.85f)
                    else -> Surface1
                }
            )
            .border(
                width = 1.dp,
                color = if (isActive) AccentEmerald.copy(alpha = 0.45f) else GlassDividerSubtle,
                shape = cardShape
            )
            .pointerHand()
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
                        .background(AccentEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isActive && isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                        contentDescription = if (isActive) "Playing" else "Play track",
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = track.displayTitle,
                color = if (isActive) AccentEmerald else TextPrimary,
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
                    color = if (isActive) AccentEmerald else Color.White.copy(alpha = 0.55f),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                )
            )
        }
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
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val artUrl = remember(track.id, track.imagePath, serverUri, token) { track.buildArtworkUrl(serverUri, token) }
    val formatLabel = remember(track.filePath) { trackFormatLabel(track.filePath) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(CornerRadiusSmall))
            .hoverable(hoverSource)
            .background(
                when {
                    isActive -> AccentEmerald.copy(alpha = 0.07f)
                    isHovered -> Color.White.copy(alpha = 0.04f)
                    else -> Color.Transparent
                }
            )
            .pointerHand()
            .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(if (isActive) AccentEmerald else Color.Transparent)
        )

        Spacer(modifier = Modifier.width(7.dp))

        Text(
            text = (index + 1).toString().padStart(2, '0'),
            style = TextStyle(
                color = if (isActive) AccentEmerald else Color.White.copy(alpha = 0.40f),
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
                MusicRowEqualizerIcon(isPlaying = isPlaying)
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.displayTitle,
                    color = if (isActive) AccentEmerald else TextPrimary,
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
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isHovered || isActive) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isActive) AccentEmerald else AccentEmerald.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isActive && isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                        contentDescription = if (isActive) "Playing" else "Play",
                        tint = if (isActive) Color.Black else AccentEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = if (track.duration > 0) StringFormatters.formatDurationMs((track.duration * 1000).toLong()) else "--:--",
                style = TextStyle(
                    color = if (isActive) AccentEmerald else Color.White.copy(alpha = 0.55f),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun MusicEmptyState(onAddTrackFromYouTube: () -> Unit) {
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
                accentColor = AccentEmerald,
                isPrimary = true,
                onClick = onAddTrackFromYouTube
            )
        }
    }
}

@Composable
private fun MusicRowEqualizerIcon(isPlaying: Boolean) {
    val barFactors = if (isPlaying) listOf(0.45f, 0.95f, 0.65f, 0.85f) else listOf(0.28f, 0.28f, 0.28f, 0.28f)
    val barTint = if (isPlaying) AccentEmerald else AccentEmerald.copy(alpha = 0.45f)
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

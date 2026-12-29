package com.codershubinc.aaxion_desk.feature.mediahub

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.external.watchlibrary.MediaHubFilter
import com.codershubinc.aaxion_desk.core.external.watchlibrary.MediaHubSort
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryMediaEntry
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.Fetcher
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.feature.drive.components.SearchBar
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassCard
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCompact
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.MediaPosterDark
import com.codershubinc.aaxion_desk.ui.theme.MediaScrimBase
import com.codershubinc.aaxion_desk.ui.theme.MediaScrimBottom
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageMintAccent
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextOverviewLight
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private object MediaHubSpacing {
    val sectionGap = 12.dp
    val gridGap = 14.dp
    val gridBottomPadding = 24.dp
    val cardPadding = 12.dp
    val cardGap = 8.dp
    val controlGap = 8.dp
    val dialogPadding = 20.dp
    val emptyCardPaddingH = 28.dp
    val emptyCardPaddingV = 24.dp
    val menuSectionPaddingH = 12.dp
    val menuSectionPaddingV = 6.dp
    val menuRowPaddingH = 12.dp
    val menuRowPaddingV = 7.dp
}

@Composable
fun MediaHubScreen(
    viewModel: MediaHubViewModel,
    posterCache: PosterCacheManager,
    omdbCacheDb: OmdbMetadataCacheDb? = null,
    videoCacheDb: VideoMetadataCacheDb? = null,
    videoController: VideoPlayerController? = null,
    serverUri: String = "",
    token: String = "",
    onOpenInDrive: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val omdbMap = omdbCacheDb?.cachedItems?.collectAsState()?.value.orEmpty()
    val accent = AaxionTheme.accent
    var selectedEntry by remember { mutableStateOf<WatchLibraryMediaEntry?>(null) }
    var filterMenuExpanded by remember { mutableStateOf(false) }

    val activeFilterCount = (if (state.selectedFilter != MediaHubFilter.ALL) 1 else 0) +
        (if (state.selectedSort != MediaHubSort.MODIFIED) 1 else 0) +
        (if (state.selectedStatus != null) 1 else 0) +
        (if (state.selectedGenre != null) 1 else 0)
    val hasActiveQueryOrFilters = activeFilterCount > 0 || state.searchQuery.isNotBlank()

    LaunchedEffect(Unit) {
        viewModel.ensureLoaded()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.sectionGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "MediaHub • by Watch Library",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (state.isLoading) {
                        "Syncing Watch Library..."
                    } else {
                        "${state.entries.size} / ${state.totalCount} indexed titles • ${state.selectedFilter.label} • ${state.selectedSort.label}" +
                            (state.selectedStatus?.let { " • $it" } ?: "")
                    },
                    color = if (state.isLoading) accent else TextSecondary,
                    fontSize = 12.sp
                )
            }
            GlassTonalButton(
                text = if (state.isLoading) "Refreshing..." else "Refresh",
                icon = Icons.Default.Refresh,
                accentColor = accent,
                isPrimary = state.isLoading,
                tooltip = "Refresh Watch Library",
                onClick = { if (!state.isLoading) viewModel.refresh() }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.controlGap)
        ) {
            SearchBar(
                query = state.searchQuery,
                onQueryChange = { viewModel.setQuery(it) },
                onClear = { viewModel.setQuery("") },
                modifier = Modifier.weight(1f)
            )
            Box {
                GlassTonalButton(
                    text = if (activeFilterCount > 0) "Filter ($activeFilterCount)" else "Filter",
                    icon = Icons.Default.FilterList,
                    accentColor = accent,
                    isPrimary = activeFilterCount > 0,
                    tooltip = "Filter & sort titles",
                    onClick = { filterMenuExpanded = true }
                )
                GlassContextMenu(
                    expanded = filterMenuExpanded,
                    onDismissRequest = { filterMenuExpanded = false },
                    accentColor = accent
                ) {
                    MediaHubMenuHeader("TYPE")
                    MediaHubFilter.entries.forEach { f ->
                        MediaHubMenuOption(
                            label = f.label,
                            selected = state.selectedFilter == f,
                            accent = accent,
                            onClick = {
                                viewModel.setFilter(f)
                                filterMenuExpanded = false
                            }
                        )
                    }

                    GlassMenuDivider()
                    MediaHubMenuHeader("SORT BY")
                    MediaHubSort.entries.forEach { s ->
                        MediaHubMenuOption(
                            label = s.label,
                            selected = state.selectedSort == s,
                            accent = accent,
                            onClick = {
                                viewModel.setSort(s)
                                filterMenuExpanded = false
                            }
                        )
                    }

                    if (state.availableStatuses.isNotEmpty()) {
                        GlassMenuDivider()
                        MediaHubMenuHeader("STATUS")
                        state.availableStatuses.forEach { st ->
                            MediaHubMenuOption(
                                label = st,
                                selected = state.selectedStatus == st,
                                accent = accent,
                                onClick = {
                                    viewModel.setStatus(st)
                                    filterMenuExpanded = false
                                }
                            )
                        }
                    }

                    if (activeFilterCount > 0) {
                        GlassMenuDivider()
                        MediaHubMenuOption(
                            label = "Clear Filters",
                            selected = false,
                            accent = AaxionDanger,
                            tint = AaxionDanger,
                            onClick = {
                                viewModel.clearFilters()
                                filterMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            GlassCard(
                accent = AaxionDanger,
                isHighlighted = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MediaHubSpacing.cardPadding + 2.dp, vertical = MediaHubSpacing.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.errorMessage!!,
                        color = AaxionDanger,
                        fontSize = 12.5.sp,
                        fontFamily = ModernSans,
                        modifier = Modifier.weight(1f).padding(end = MediaHubSpacing.cardPadding)
                    )
                    GlassButton(
                        text = "Retry",
                        icon = Icons.Default.Refresh,
                        isPrimary = true,
                        accentColor = accent,
                        onClick = { viewModel.refresh() }
                    )
                }
            }
        }

        Crossfade(
            targetState = state.isLoading,
            animationSpec = tween(durationMillis = 220),
            modifier = Modifier.fillMaxSize()
        ) { isLoading ->
            if (isLoading) {
                MediaHubSkeletonGrid()
            } else {
                val list = state.filteredEntries
                if (list.isEmpty()) {
                    MediaHubEmptyState(
                        hasActiveFilters = hasActiveQueryOrFilters,
                        hasError = state.errorMessage != null,
                        accent = accent,
                        onClearFilters = { viewModel.clearFilters() },
                        onRetry = { viewModel.refresh() }
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = MediaHubSpacing.gridBottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.gridGap),
                        verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.gridGap)
                    ) {
                        items(list, key = { it.id }) { entry ->
                            MediaHubPosterCard(
                                entry = entry,
                                posterCache = posterCache,
                                onClick = { selectedEntry = entry }
                            )
                        }
                        if (state.isLoadingMore) {
                            items(4, key = { idx -> "load_more_skeleton_$idx" }) {
                                MediaHubSkeletonPosterCard(shimmerFraction = 0.45f)
                            }
                        }
                        if (state.canLoadMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = MediaHubSpacing.controlGap),
                                    contentAlignment = Alignment.Center
                                ) {
                                    GlassTonalButton(
                                        text = if (state.isLoadingMore) "Loading..." else "Load More",
                                        accentColor = accent,
                                        isPrimary = true,
                                        onClick = { viewModel.loadMore() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        val matchedLocal = remember(entry.imdbId, entry.title, omdbMap) {
            findMatchingLocalMedia(entry, omdbMap.values)
        }
        MediaHubDetailsDialog(
            entry = entry,
            posterCache = posterCache,
            matchedLocal = matchedLocal,
            serverUri = serverUri,
            token = token,
            videoCacheDb = videoCacheDb,
            vlcController = videoController,
            onOpenInDrive = { targetDir ->
                selectedEntry = null
                onOpenInDrive(targetDir)
            },
            onDismiss = { selectedEntry = null }
        )
    }
}

@Composable
private fun MediaHubMenuHeader(title: String) {
    Text(
        text = title,
        color = TextTertiary,
        fontFamily = JetBrainsMono,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(
            horizontal = MediaHubSpacing.menuSectionPaddingH,
            vertical = MediaHubSpacing.menuSectionPaddingV
        )
    )
}

@Composable
private fun MediaHubMenuOption(
    label: String,
    selected: Boolean,
    accent: Color,
    tint: Color = TextPrimary,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(hoverSource)
            .background(
                when {
                    selected -> accent.copy(alpha = 0.12f)
                    isHovered -> GlassSurfaceTint
                    else -> Color.Transparent
                }
            )
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(
                horizontal = MediaHubSpacing.menuRowPaddingH,
                vertical = MediaHubSpacing.menuRowPaddingV
            )
    ) {
        Text(
            text = label,
            color = if (selected) accent else tint,
            fontFamily = ModernSans,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun MediaHubEmptyState(
    hasActiveFilters: Boolean,
    hasError: Boolean,
    accent: Color,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(modifier = Modifier.widthIn(max = 420.dp)) {
            Column(
                modifier = Modifier.padding(
                    horizontal = MediaHubSpacing.emptyCardPaddingH,
                    vertical = MediaHubSpacing.emptyCardPaddingV
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.sectionGap)
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = when {
                        hasActiveFilters -> "No matching titles"
                        hasError -> "Could not load Watch Library"
                        else -> "Watch Library is empty"
                    },
                    color = TextPrimary,
                    fontFamily = ModernSans,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        hasActiveFilters -> "Adjust your search or filter options to see more indexed movies and series."
                        else -> "Configure your Watch Library integration in Settings or retry syncing."
                    },
                    color = TextSecondary,
                    fontFamily = ModernSans,
                    fontSize = 12.5.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.controlGap)) {
                    if (hasActiveFilters) {
                        GlassButton(
                            text = "Clear Filters",
                            icon = Icons.Default.Close,
                            isPrimary = true,
                            accentColor = accent,
                            onClick = onClearFilters
                        )
                    }
                    GlassButton(
                        text = "Retry",
                        icon = Icons.Default.Refresh,
                        isPrimary = !hasActiveFilters,
                        accentColor = accent,
                        onClick = onRetry
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaHubSkeletonGrid(itemCount: Int = 12) {
    val transition = rememberInfiniteTransition(label = "mediahub_skeleton_shimmer")
    val shimmerFraction by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = false,
        contentPadding = PaddingValues(bottom = MediaHubSpacing.gridBottomPadding),
        horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.gridGap),
        verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.gridGap)
    ) {
        items(itemCount, key = { idx -> "mediahub_skeleton_$idx" }) { idx ->
            val phase = (shimmerFraction + idx * 0.06f) % 1f
            MediaHubSkeletonPosterCard(shimmerFraction = phase)
        }
    }
}

@Composable
private fun MediaHubSkeletonPosterCard(shimmerFraction: Float) {
    val cardShape = RoundedCornerShape(CornerRadiusMedium)
    val sweepOffset = -220f + shimmerFraction * 660f
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            Surface1,
            Surface2.copy(alpha = 0.92f),
            TextPrimary.copy(alpha = 0.08f),
            Surface2.copy(alpha = 0.92f),
            Surface1
        ),
        start = Offset(sweepOffset, sweepOffset * 0.6f),
        end = Offset(sweepOffset + 220f, sweepOffset * 0.6f + 260f)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .clip(cardShape)
            .background(shimmerBrush)
            .border(1.dp, GlassHairline, cardShape)
            .padding(MediaHubSpacing.cardPadding)
    ) {
        // Top-right media badge skeleton
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(44.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(Surface2)
        )

        // Bottom metadata & title lines skeleton
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(AccentAmber.copy(alpha = 0.16f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(Surface2)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(Surface2.copy(alpha = 0.8f))
            )
        }
    }
}

@Composable
private fun MediaHubPosterCard(
    entry: WatchLibraryMediaEntry,
    posterCache: PosterCacheManager,
    onClick: () -> Unit
) {
    val isSeries = entry.mediaType == DirectoryMediaType.SERIES
    var failed by remember(entry.posterUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(CornerRadiusMedium))
            .background(MediaPosterDark)
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(CornerRadiusMedium))
            .pointerHand()
            .clickable(onClick = onClick)
    ) {
        if (entry.hasPoster && !failed) {
            RemoteImage(
                url = entry.posterUrl,
                contentDescription = entry.title,
                posterCache = posterCache,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { failed = true }
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(MediaHubSpacing.cardPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isSeries) Icons.Default.LiveTv else Icons.Default.Movie,
                    contentDescription = null,
                    tint = (if (isSeries) AccentViolet else AccentAmber).copy(alpha = 0.65f),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(entry.title, color = TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }

        // Bottom scrim
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxSize(0.58f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MediaScrimBase)))
        )

        if (entry.status.equals("completed", ignoreCase = true)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Check, null, tint = StageMintAccent, modifier = Modifier.size(14.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(CornerRadiusCompact))
                .background(if (isSeries) AccentAmber else Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (isSeries) "SERIES" else "MOVIE",
                color = if (isSeries) Color.Black else Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(MediaHubSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val meta = buildList {
                if (isSeries && entry.season != null && entry.episode != null) {
                    add("S${entry.season} • E${entry.episode}")
                } else if (entry.year.isNotBlank()) {
                    add(entry.year)
                }
                entry.rating?.takeIf { it > 0.0 }?.let { add("★ $it") }
            }.joinToString(" • ")
            if (meta.isNotBlank()) {
                Text("• $meta", color = AccentAmber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = entry.title,
                color = TextPrimary,
                fontSize = 14.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun findMatchingLocalMedia(
    entry: WatchLibraryMediaEntry,
    cachedItems: Collection<OmdbMediaItem>
): OmdbMediaItem? {
    val withPath = cachedItems.filter { !it.isNotFound && it.rawPath.isNotBlank() }
    val imdb = entry.imdbId.trim()
    if (imdb.isNotBlank()) {
        withPath.firstOrNull { it.imdbId.equals(imdb, ignoreCase = true) }?.let { return it }
    }
    return withPath.firstOrNull { it.title.equals(entry.title.trim(), ignoreCase = true) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaHubDetailsDialog(
    entry: WatchLibraryMediaEntry,
    posterCache: PosterCacheManager,
    matchedLocal: OmdbMediaItem?,
    serverUri: String,
    token: String,
    videoCacheDb: VideoMetadataCacheDb?,
    vlcController: VideoPlayerController?,
    onOpenInDrive: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isResolvingPlayback by remember(entry.id) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        val modalShape = RoundedCornerShape(CornerRadiusModal)
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(modalShape)
                .background(SurfaceModalOled)
                .border(1.dp, GlassBrushes.modalTopLitBorder(), modalShape)
        ) {
            if (entry.hasPoster) {
                RemoteImage(
                    url = entry.posterUrl,
                    contentDescription = entry.title,
                    posterCache = posterCache,
                    svgMaxSizePx = 512,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), MediaScrimBottom)))
            )
            GlassPillIconButton(
                onClick = onDismiss,
                icon = Icons.Default.Close,
                contentDescription = "Close",
                size = 30.dp,
                iconSize = 15.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(MediaHubSpacing.dialogPadding),
                verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.cardGap)
            ) {
                Text(entry.title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                val info = listOfNotNull(
                    entry.year.takeIf { it.isNotBlank() },
                    entry.runtime.takeIf { it.isNotBlank() },
                    entry.rating?.takeIf { it > 0 }?.let { "★ $it" },
                    entry.formattedStatus.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (info.isNotBlank()) Text(info, color = AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (entry.genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entry.genres.take(4).forEach { g ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CornerRadiusCompact))
                                    .background(GlassTonalFill)
                                    .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusCompact))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(g, color = TextSecondary, fontSize = 10.5.sp)
                            }
                        }
                    }
                }
                if (entry.overview.isNotBlank()) {
                    Text(entry.overview, color = TextOverviewLight, fontSize = 12.5.sp, lineHeight = 18.sp)
                }
                if (matchedLocal != null) {
                    val rawPath = matchedLocal.rawPath
                    val isVideoFile = FileItem.isVideoFile(rawPath)
                    val targetDriveDir = if (isVideoFile) {
                        rawPath.substringBeforeLast('/', "").ifBlank { "/" }
                    } else {
                        rawPath
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (vlcController != null && serverUri.isNotBlank()) {
                            GlassTonalButton(
                                text = if (isResolvingPlayback) "Loading..." else "Play Now",
                                icon = Icons.Default.PlayArrow,
                                accentColor = AccentAmber,
                                isPrimary = true,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (isResolvingPlayback) return@GlassTonalButton
                                    if (isVideoFile) {
                                        val fileItem = FileItem(
                                            name = rawPath.substringAfterLast('/'),
                                            isDir = false,
                                            size = 0L,
                                            path = rawPath,
                                            rawPath = rawPath
                                        )
                                        val parsed = MediaTitleParser.parse(fileItem.name, isSeriesHint = entry.mediaType == DirectoryMediaType.SERIES)
                                        onDismiss()
                                        vlcController.playVideo(
                                            file = fileItem,
                                            streamUrl = fileItem.buildStreamUrl(serverUri, token),
                                            title = parsed.getFormattedTitle(entry.title),
                                            resume = true,
                                            isSeries = entry.mediaType == DirectoryMediaType.SERIES,
                                            season = parsed.seasonNumber,
                                            episode = parsed.episodeNumber
                                        )
                                    } else {
                                        isResolvingPlayback = true
                                        scope.launch {
                                            val resolved = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val service = Fetcher.getInstance().getService(serverUri)
                                                    val top = service.listFiles(rawPath, "Bearer $token").body().orEmpty()
                                                    val directVideos = top.filter { !it.isDir && it.isVideo }
                                                    if (directVideos.isNotEmpty()) {
                                                        directVideos
                                                    } else {
                                                        val firstSeason = top.firstOrNull { it.isDir }
                                                        if (firstSeason != null) {
                                                            service.listFiles(firstSeason.rawPath, "Bearer $token").body().orEmpty()
                                                                .filter { !it.isDir && it.isVideo }
                                                        } else {
                                                            emptyList()
                                                        }
                                                    }
                                                }.getOrDefault(emptyList())
                                            }
                                            isResolvingPlayback = false
                                            if (resolved.isNotEmpty()) {
                                                val targetFile = resolved.maxByOrNull { f ->
                                                    videoCacheDb?.get(f.rawPath)?.lastUpdatedTs ?: 0L
                                                }?.takeIf { (videoCacheDb?.get(it.rawPath)?.positionMs ?: 0L) > 0L }
                                                    ?: resolved.minByOrNull { it.name.lowercase() }!!
                                                val parsed = MediaTitleParser.parse(targetFile.name, isSeriesHint = true)
                                                onDismiss()
                                                vlcController.playVideo(
                                                    file = targetFile,
                                                    streamUrl = targetFile.buildStreamUrl(serverUri, token),
                                                    title = parsed.getFormattedTitle(entry.title),
                                                    resume = true,
                                                    isSeries = true,
                                                    season = parsed.seasonNumber,
                                                    episode = parsed.episodeNumber,
                                                    siblingVideos = resolved,
                                                    streamUrlProvider = { it.buildStreamUrl(serverUri, token) }
                                                )
                                            } else {
                                                AaxionToast.warning("Opening directory in Drive")
                                                onOpenInDrive(targetDriveDir)
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        GlassTonalButton(
                            text = "Open in Drive",
                            icon = Icons.Default.FolderOpen,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenInDrive(targetDriveDir) }
                        )
                    }
                }
            }
        }
    }
}

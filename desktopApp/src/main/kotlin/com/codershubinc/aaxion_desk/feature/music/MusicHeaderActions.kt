package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary

enum class MusicLibraryViewMode {
    GRID,
    LIST
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicHeaderActions(
    trackCount: Int,
    subtitleSummary: String,
    searchQuery: String,
    viewMode: MusicLibraryViewMode,
    onSearchQueryChange: (String) -> Unit,
    onViewModeChange: (MusicLibraryViewMode) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayAll: () -> Unit,
    onRefresh: () -> Unit,
    onAddTrack: (() -> Unit)? = null,
    onOpenStats: (() -> Unit)? = null,
    onExitMusicMode: (() -> Unit)? = null,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left Title Block (+ Top-left Exit Music Mode pill when sidebar is hidden)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onExitMusicMode != null) {
                ExitMusicModePill(onClick = onExitMusicMode)

                AaxionBrandArtwork(
                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                    contentDescription = "Aaxion Music",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(CornerRadiusPill))
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Music Library",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitleSummary,
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 11.5.sp,
                        fontFamily = ModernSans,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Right Toolbar Cluster
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            CompactLibrarySearchField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                onFocusChanged = onSearchFocusChanged,
                fieldWidth = if (onExitMusicMode != null) 168.dp else 220.dp
            )

            ShufflePrimaryPill(
                text = if (trackCount > 0) "Shuffle ($trackCount)" else "Shuffle",
                onClick = onShuffleAll
            )

            SecondaryToolbarPill(
                text = "Play All",
                icon = Icons.Default.PlayArrow,
                onClick = onPlayAll
            )

            if (onAddTrack != null) {
                SecondaryToolbarPill(
                    text = "+ Add Music",
                    icon = Icons.Default.LibraryAdd,
                    onClick = onAddTrack
                )
            }

            SecondaryToolbarPill(
                text = "Refresh",
                icon = Icons.Default.Refresh,
                onClick = onRefresh
            )

            if (onOpenStats != null) {
                SecondaryToolbarPill(
                    text = "Stats",
                    icon = Icons.Default.BarChart,
                    onClick = onOpenStats
                )
            }

            ViewModeSegmentedToggle(
                viewMode = viewMode,
                onViewModeChange = onViewModeChange
            )
        }
    }
}

@Composable
private fun ExitMusicModePill(onClick: () -> Unit) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(CornerRadiusCard)

    AaxionTooltip(text = "Show sidebar & return to AaxionDesk") {
        Surface(
            onClick = onClick,
            shape = shape,
            color = Color.White.copy(alpha = if (isHovered) 0.12f else 0.06f),
            border = BorderStroke(1.dp, if (isHovered) AccentEmerald.copy(alpha = 0.42f) else GlassTonalBorder),
            modifier = Modifier
                .height(36.dp)
                .hoverable(hoverSource)
                .pointerHand()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Exit Music Mode",
                    tint = if (isHovered) AccentEmerald else TextPrimary.copy(alpha = 0.88f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Exit Music Mode",
                    color = TextPrimary,
                    fontSize = 11.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun CompactLibrarySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    fieldWidth: androidx.compose.ui.unit.Dp = 230.dp
) {
    val shape = RoundedCornerShape(CornerRadiusCard)
    Row(
        modifier = Modifier
            .width(fieldWidth)
            .height(36.dp)
            .clip(shape)
            .background(GlassTonalFill)
            .border(1.dp, GlassTonalBorder, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = "Search",
            tint = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp)
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = "Search tracks, artists, albums...",
                    color = Color.White.copy(alpha = 0.35f),
                    fontSize = 11.5.sp,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = ModernSans),
                cursorBrush = SolidColor(AccentEmerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChanged(it.isFocused) }
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Clear search",
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(14.dp)
                    .pointerHand()
                    .clickable { onValueChange("") }
            )
        }
    }
}

@Composable
private fun ShufflePrimaryPill(
    text: String,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(CornerRadiusCard)

    Box(
        modifier = Modifier
            .height(36.dp)
            .drawBehind {
                val glowAlpha = if (isHovered) 0.35f else 0.16f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentEmerald.copy(alpha = glowAlpha), Color.Transparent),
                        center = center,
                        radius = size.maxDimension * 0.72f
                    ),
                    radius = size.maxDimension * 0.72f
                )
            }
            .clip(shape)
            .hoverable(hoverSource)
            .background(AccentEmerald)
            .pointerHand()
            .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = TextStyle(
                    color = Color.Black,
                    fontSize = 11.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
internal fun SecondaryToolbarPill(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(CornerRadiusCard)

    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.White.copy(alpha = if (isHovered) 0.12f else 0.06f),
        border = BorderStroke(1.dp, GlassTonalBorder),
        modifier = Modifier
            .height(36.dp)
            .hoverable(hoverSource)
            .pointerHand()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextPrimary.copy(alpha = 0.88f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                color = TextPrimary,
                fontSize = 11.5.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ViewModeSegmentedToggle(
    viewMode: MusicLibraryViewMode,
    onViewModeChange: (MusicLibraryViewMode) -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusCard)
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .background(GlassTonalFill)
            .border(1.dp, GlassHairline, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SegmentButton(
            icon = Icons.Default.GridView,
            contentDescription = "Grid view",
            tooltip = "Cover grid view",
            selected = viewMode == MusicLibraryViewMode.GRID,
            onClick = { onViewModeChange(MusicLibraryViewMode.GRID) }
        )
        SegmentButton(
            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
            contentDescription = "List view",
            tooltip = "Table list view",
            selected = viewMode == MusicLibraryViewMode.LIST,
            onClick = { onViewModeChange(MusicLibraryViewMode.LIST) }
        )
    }
}

@Composable
private fun SegmentButton(
    icon: ImageVector,
    contentDescription: String,
    tooltip: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    AaxionTooltip(text = tooltip) {
        Box(
            modifier = Modifier
                .size(width = 30.dp, height = 28.dp)
                .clip(RoundedCornerShape(CornerRadiusCard))
                .background(if (selected) AccentEmerald.copy(alpha = 0.18f) else Color.Transparent)
                .pointerHand()
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) AccentEmerald else TextSecondary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

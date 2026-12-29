package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.core.media.music.MusicPlaylistRepository
import com.codershubinc.aaxion_desk.core.media.music.toSavedQueueTrack
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageQueueGlass
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

@Composable
internal fun TranslucentQueuePanel(
    queue: List<AudioQueueItem>,
    currentIndex: Int,
    isPlaying: Boolean,
    isShuffled: Boolean,
    primaryAccent: Color,
    isSearchOpen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
    onCloseSearch: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onPlayNext: (Int) -> Unit = {},
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onRemoveTrack: (Int) -> Unit = {}
) {
    val listState = rememberLazyListState()
    var contextMenuTrackIdx by remember(queue) { mutableStateOf<Int?>(null) }
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    LaunchedEffect(currentIndex) {
        if (currentIndex in queue.indices && searchQuery.isBlank()) {
            listState.animateScrollToItem(currentIndex)
        }
    }

    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val indexedItems = remember(queue, searchQuery) {
        val q = searchQuery.trim().lowercase()
        queue.mapIndexedNotNull { idx, item ->
            if (q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.artist.lowercase().contains(q) ||
                item.album.lowercase().contains(q)
            ) {
                idx to item
            } else {
                null
            }
        }
    }

    val queueShape = RoundedCornerShape(CornerRadiusMedium)
    Column(
        modifier = Modifier
            .padding(top = 8.dp, end = 16.dp, bottom = 16.dp)
            .width(310.dp)
            .fillMaxHeight()
            .clip(queueShape)
            .background(StageQueueGlass.copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), queueShape)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PLAYING QUEUE (${queue.size})",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.55f),
                        letterSpacing = 0.9.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (isShuffled) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(primaryAccent.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "SHUFFLE",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMono,
                            color = primaryAccent,
                            letterSpacing = 0.6.sp
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (queue.isNotEmpty()) {
                    AaxionTooltip(text = "Save queue as playlist") {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Save as Playlist",
                            tint = primaryAccent,
                            modifier = Modifier
                                .size(15.dp)
                                .pointerHand()
                                .clickable { showSavePlaylistDialog = true }
                        )
                    }
                }
                Text(
                    text = "${queue.size} track${if (queue.size == 1) "" else "s"}",
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMono,
                        color = Color.White.copy(alpha = 0.40f),
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        AnimatedVisibility(visible = isSearchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(CornerRadiusPill))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.8.dp, primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusPill))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(14.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text("Filter queue...", color = Color.White.copy(alpha = 0.35f), fontSize = 11.5.sp)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = ModernSans),
                        cursorBrush = SolidColor(primaryAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                            .onFocusChanged { onSearchFocusChanged(it.isFocused) }
                    )
                }
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear filter",
                    tint = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier
                        .size(14.dp)
                        .pointerHand()
                        .clickable { onCloseSearch() }
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(
                count = indexedItems.size,
                key = { pos ->
                    val (idx, item) = indexedItems[pos]
                    "${item.rawPath}-$idx"
                }
            ) { pos ->
                val (idx, item) = indexedItems[pos]
                val isCurrent = idx == currentIndex
                val isMenuOpen = contextMenuTrackIdx == idx
                val hoverInteraction = remember { MutableInteractionSource() }
                val isHovered by hoverInteraction.collectIsHoveredAsState()

                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .hoverable(interactionSource = hoverInteraction)
                            .background(
                                when {
                                    isCurrent -> primaryAccent.copy(alpha = 0.10f)
                                    isMenuOpen -> Color.White.copy(alpha = 0.09f)
                                    isHovered -> Color.White.copy(alpha = 0.05f)
                                    else -> Color.Transparent
                                }
                            )
                            .pointerHand()
                            .pointerInput(idx) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            event.changes.forEach { it.consume() }
                                            contextMenuTrackIdx = idx
                                        }
                                    }
                                }
                            }
                            .clickable { onSelectTrack(idx) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 3.dp left-edge accent bar on active row
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(if (isCurrent) primaryAccent else Color.Transparent)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(Surface2),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.artworkUrl.isNullOrBlank()) {
                                RemoteImage(
                                    url = item.artworkUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    svgMaxSizePx = 160,
                                    modifier = Modifier.fillMaxSize(),
                                    placeholder = {
                                        AaxionBrandArtwork(
                                            asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                )
                            } else {
                                AaxionBrandArtwork(
                                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = if (isCurrent) primaryAccent else TextPrimary,
                                fontSize = 12.5.sp,
                                fontFamily = ModernSans,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.artist.ifBlank { item.subtitle },
                                color = TextSecondary.copy(alpha = 0.80f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            if (item.durationMs > 0L) {
                                Text(
                                    text = TimeFormatHelper.formatDuration(item.durationMs),
                                    style = TextStyle(
                                        color = if (isCurrent) primaryAccent.copy(alpha = 0.85f) else TextTertiary,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.5.sp,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                            if (isCurrent) {
                                MiniQueueEqualizerIcon(isPlaying = isPlaying, tint = primaryAccent)
                            }
                        }
                    }

                    QueueTrackContextMenu(
                        expanded = isMenuOpen,
                        item = item,
                        trackIndex = idx,
                        currentIndex = currentIndex,
                        queueSize = queue.size,
                        primaryAccent = primaryAccent,
                        onDismiss = {
                            if (contextMenuTrackIdx == idx) contextMenuTrackIdx = null
                        },
                        onPlayNow = { onSelectTrack(idx) },
                        onPlayNext = { onPlayNext(idx) },
                        onMoveUp = { onMoveTrack(idx, idx - 1) },
                        onMoveDown = { onMoveTrack(idx, idx + 1) },
                        onRemove = { onRemoveTrack(idx) }
                    )
                }
            }
        }
    }
    ImmersiveSavePlaylistDialogBridge(
        visible = showSavePlaylistDialog,
        queue = queue,
        accentColor = primaryAccent,
        onDismiss = { showSavePlaylistDialog = false }
    )
}

@Composable
private fun QueueTrackContextMenu(
    expanded: Boolean,
    item: AudioQueueItem,
    trackIndex: Int,
    currentIndex: Int,
    queueSize: Int,
    primaryAccent: Color,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val isCurrent = trackIndex == currentIndex
    val isAlreadyNext = currentIndex >= 0 && trackIndex == currentIndex + 1

    GlassContextMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        accentColor = primaryAccent
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = if (isCurrent) "NOW PLAYING" else "#${trackIndex + 1} IN QUEUE",
                fontFamily = JetBrainsMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = if (isCurrent) primaryAccent else TextTertiary
            )
            Text(
                text = item.title,
                fontFamily = ModernSans,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
            val sub = item.artist.ifBlank { item.subtitle }
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    fontFamily = ModernSans,
                    fontSize = 11.sp,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        GlassMenuDivider()

        if (!isCurrent) {
            QueueContextMenuAction(
                label = "Play Now",
                icon = Icons.Default.PlayArrow,
                tint = primaryAccent,
                onClick = {
                    onDismiss()
                    onPlayNow()
                }
            )
            QueueContextMenuAction(
                label = if (isAlreadyNext) "Already Up Next" else "Play Next in Queue",
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                enabled = !isAlreadyNext,
                onClick = {
                    onDismiss()
                    onPlayNext()
                }
            )
        }

        QueueContextMenuAction(
            label = "Move Up",
            icon = Icons.Default.KeyboardArrowUp,
            enabled = trackIndex > 0,
            onClick = {
                onDismiss()
                onMoveUp()
            }
        )
        QueueContextMenuAction(
            label = "Move Down",
            icon = Icons.Default.KeyboardArrowDown,
            enabled = trackIndex < queueSize - 1,
            onClick = {
                onDismiss()
                onMoveDown()
            }
        )

        GlassMenuDivider()
        QueueContextMenuAction(
            label = "Remove from Queue",
            icon = Icons.Default.DeleteOutline,
            tint = AaxionDanger,
            onClick = {
                onDismiss()
                onRemove()
            }
        )
    }
}

@Composable
private fun QueueContextMenuAction(
    label: String,
    icon: ImageVector,
    tint: Color = TextPrimary,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val contentTint = if (enabled) tint else TextTertiary.copy(alpha = 0.55f)
    DropdownMenuItem(
        enabled = enabled,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(16.dp)
            )
        },
        text = {
            Text(
                text = label,
                fontFamily = ModernSans,
                fontSize = 12.5.sp,
                color = contentTint
            )
        },
        onClick = onClick,
        modifier = if (enabled) Modifier.pointerHand() else Modifier
    )
}

@Composable
private fun ImmersiveSavePlaylistDialogBridge(
    visible: Boolean,
    queue: List<AudioQueueItem>,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    if (!visible) return
    CreatePlaylistDialog(
        title = "Save Queue as Playlist",
        subtitle = "Save ${queue.size} queued track(s) as a persistent playlist.",
        initialName = "",
        confirmLabel = "Save Playlist",
        accentColor = accentColor,
        onDismiss = onDismiss,
        onConfirm = { name ->
            val items = queue.map { it.toSavedQueueTrack() }
            if (MusicPlaylistRepository.instance.createPlaylist(name, items) != null) {
                AaxionToast.success("Saved playlist \"$name\"")
            }
            onDismiss()
        }
    )
}

@Composable
private fun MiniQueueEqualizerIcon(isPlaying: Boolean, tint: Color) {
    val barFactors = if (isPlaying) listOf(0.45f, 0.95f, 0.65f, 0.85f) else listOf(0.28f, 0.28f, 0.28f, 0.28f)
    val barTint = if (isPlaying) tint else tint.copy(alpha = 0.45f)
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

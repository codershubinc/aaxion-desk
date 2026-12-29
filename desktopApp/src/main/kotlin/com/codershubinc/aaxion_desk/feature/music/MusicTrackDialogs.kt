package com.codershubinc.aaxion_desk.feature.music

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.music.MusicPlaylist
import com.codershubinc.aaxion_desk.core.media.music.extractSharedMusicUrl
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.model.UpdateTrackRequest
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassDialog
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.InsetGlassDivider
import com.codershubinc.aaxion_desk.ui.components.InsetGroupedGlassCard
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private object MusicDialogSpacing {
    val HeaderBadgeSize = 28.dp
    val HeaderBadgeIcon = 15.dp
    val HeaderCloseSize = 28.dp
    val HeaderGap = 10.dp
    val RowPadH = 12.dp
    val RowPadV = 9.dp
    val SpecLabelWidth = 86.dp
}

@Composable
internal fun ObsidianModalHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color,
    canClose: Boolean = true,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MusicDialogSpacing.HeaderGap)
    ) {
        val badgeShape = RoundedCornerShape(CornerRadiusSmall)
        Box(
            modifier = Modifier
                .size(MusicDialogSpacing.HeaderBadgeSize)
                .clip(badgeShape)
                .background(accentColor.copy(alpha = 0.14f))
                .border(1.dp, accentColor.copy(alpha = 0.35f), badgeShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(MusicDialogSpacing.HeaderBadgeIcon)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = TextPrimary,
                fontFamily = ModernSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontFamily = ModernSans,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (canClose) {
            GlassPillIconButton(
                onClick = onClose,
                icon = Icons.Default.Close,
                contentDescription = "Close",
                size = MusicDialogSpacing.HeaderCloseSize,
                iconSize = 14.dp,
                tint = TextSlateLight
            )
        }
    }
}

@Composable
internal fun MusicTrackContextMenu(
    expanded: Boolean,
    track: MusicTrack,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isOfflineCached: Boolean,
    isDownloadingOffline: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
    onPlayOrTogglePause: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleOffline: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadToDownloads: () -> Unit,
    onEditMetadata: () -> Unit,
    onShowDetails: () -> Unit
) {
    GlassContextMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        accentColor = accentColor
    ) {
        Text(
            text = track.displayTitle,
            color = TextPrimary,
            fontFamily = ModernSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 220.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
        GlassMenuDivider()

        TrackMenuRow(
            icon = if (isCurrentTrack && isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            label = if (isCurrentTrack && isPlaying) "Pause" else "Play Now",
            tint = accentColor,
            onClick = { onDismiss(); onPlayOrTogglePause() }
        )
        TrackMenuRow(
            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
            label = "Play Next",
            onClick = { onDismiss(); onPlayNext() }
        )
        TrackMenuRow(
            icon = Icons.AutoMirrored.Filled.QueueMusic,
            label = "Add to Queue",
            onClick = { onDismiss(); onAddToQueue() }
        )

        GlassMenuDivider()

        TrackMenuRow(
            icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            label = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
            tint = if (isFavorite) accentColor else TextPrimary,
            onClick = { onDismiss(); onToggleFavorite() }
        )
        TrackMenuRow(
            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
            label = "Add to Playlist",
            onClick = { onDismiss(); onAddToPlaylist() }
        )
        TrackMenuRow(
            icon = if (isOfflineCached) Icons.Default.CloudDone else Icons.Default.CloudDownload,
            label = when {
                isDownloadingOffline -> "Caching Offline..."
                isOfflineCached -> "Remove Offline Cache"
                else -> "Save for Offline"
            },
            tint = if (isOfflineCached) accentColor else TextPrimary,
            enabled = !isDownloadingOffline,
            onClick = { onDismiss(); onToggleOffline() }
        )
        TrackMenuRow(
            icon = Icons.Default.Download,
            label = "Save Copy to Downloads",
            onClick = { onDismiss(); onDownloadToDownloads() }
        )

        GlassMenuDivider()

        TrackMenuRow(
            icon = Icons.Default.Edit,
            label = "Edit Metadata",
            onClick = { onDismiss(); onEditMetadata() }
        )
        TrackMenuRow(
            icon = Icons.Default.ContentCopy,
            label = if (track.ytUri.isNotBlank()) "Copy YouTube URL" else "Copy File Path",
            onClick = {
                onDismiss()
                val text = track.ytUri.ifBlank { track.filePath }
                DesktopPlatformActions.copyToClipboard(text)
                AaxionToast.show("Copied to clipboard")
            }
        )
        TrackMenuRow(
            icon = Icons.Default.Info,
            label = "Track Details",
            onClick = { onDismiss(); onShowDetails() }
        )
    }
}

@Composable
private fun TrackMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = TextPrimary,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val resolvedTint = if (enabled) tint else TextTertiary.copy(alpha = 0.55f)
    DropdownMenuItem(
        enabled = enabled,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(16.dp)
            )
        },
        text = {
            Text(
                text = label,
                fontFamily = ModernSans,
                fontSize = 12.5.sp,
                color = resolvedTint
            )
        },
        onClick = onClick,
        modifier = if (enabled) Modifier.pointerHand() else Modifier
    )
}

@Composable
internal fun AddMusicYouTubeDialog(
    isAdding: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var uriInput by remember { mutableStateOf("") }
    val uriFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { uriFocusRequester.requestFocus() }
    }

    fun submitTrack() {
        val resolved = extractSharedMusicUrl(uriInput) ?: uriInput.trim()
        if (resolved.isNotBlank() && !isAdding) {
            onSubmit(resolved)
        }
    }

    GlassDialog(
        onDismissRequest = { if (!isAdding) onDismiss() },
        modifier = Modifier
            .widthIn(min = 400.dp, max = 500.dp)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape && !isAdding) {
                    onDismiss()
                    true
                } else if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                    submitTrack()
                    true
                } else {
                    false
                }
            },
        actions = {
            GlassTonalButton(text = "Cancel", accentColor = accentColor, onClick = { if (!isAdding) onDismiss() })
            GlassTonalButton(
                text = if (isAdding) "Adding..." else "Download Track",
                accentColor = accentColor,
                isPrimary = uriInput.isNotBlank() && !isAdding,
                onClick = { submitTrack() }
            )
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MusicDialogSpacing.HeaderGap)
        ) {
            AaxionBrandArtwork(
                asset = AaxionBrandIconAsset.MUSIC_LOGO,
                contentDescription = "Aaxion Music",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(MusicDialogSpacing.HeaderBadgeSize)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Add Track / Playlist from YouTube",
                    color = TextPrimary,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Text(
                    "Paste a YouTube or YT Music link to index onto server",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            if (!isAdding) {
                GlassPillIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = "Close",
                    size = MusicDialogSpacing.HeaderCloseSize,
                    iconSize = 14.dp,
                    tint = TextSlateLight
                )
            }
        }

        val inputShape = RoundedCornerShape(CornerRadiusPill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(inputShape)
                .background(Surface2)
                .border(1.dp, GlassHairline, inputShape)
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (uriInput.isEmpty()) {
                    Text(
                        "https://music.youtube.com/watch?v=...",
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
                    cursorBrush = SolidColor(accentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(uriFocusRequester)
                )
            }
            GlassTonalButton(
                text = "Paste",
                icon = Icons.Default.ContentPaste,
                accentColor = accentColor,
                onClick = {
                    val pasted = DesktopPlatformActions.readClipboardText().orEmpty()
                    val cleaned = extractSharedMusicUrl(pasted) ?: pasted.trim()
                    if (cleaned.isNotBlank()) {
                        uriInput = cleaned
                    } else {
                        AaxionToast.show("Clipboard does not contain text")
                    }
                }
            )
        }
    }
}

@Composable
internal fun AddTrackToPlaylistDialog(
    track: MusicTrack,
    playlists: List<MusicPlaylist>,
    accentColor: Color,
    onDismiss: () -> Unit,
    onAddToExisting: (MusicPlaylist) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    GlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 360.dp, max = 440.dp),
        actions = {
            GlassTonalButton(text = "Close", accentColor = accentColor, onClick = onDismiss)
        }
    ) {
        ObsidianModalHeader(
            title = "Add to Playlist",
            subtitle = track.displayTitle,
            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
            accentColor = accentColor,
            onClose = onDismiss
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val inputShape = RoundedCornerShape(CornerRadiusPill)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(inputShape)
                    .background(Surface2)
                    .border(1.dp, GlassHairline, inputShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (newName.isEmpty()) {
                    Text("New playlist name...", color = TextTertiary, fontSize = 12.sp)
                }
                BasicTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = ModernSans),
                    cursorBrush = SolidColor(accentColor),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            GlassTonalButton(
                text = "Create",
                icon = Icons.Default.Add,
                accentColor = accentColor,
                isPrimary = newName.isNotBlank(),
                onClick = { if (newName.isNotBlank()) onCreateAndAdd(newName.trim()) }
            )
        }

        if (playlists.isNotEmpty()) {
            InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    items(playlists.size, key = { idx -> playlists[idx].id }) { idx ->
                        val pl = playlists[idx]
                        val alreadyIn = pl.items.any { it.rawPath == track.filePath }
                        val hover = remember { MutableInteractionSource() }
                        val isHovered by hover.collectIsHoveredAsState()
                        if (idx > 0) {
                            InsetGlassDivider(startIndent = MusicDialogSpacing.RowPadH)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hoverable(hover)
                                .background(
                                    when {
                                        alreadyIn -> accentColor.copy(alpha = 0.12f)
                                        isHovered -> Color.White.copy(alpha = 0.04f)
                                        else -> Color.Transparent
                                    }
                                )
                                .pointerHand(enabled = !alreadyIn)
                                .clickable(enabled = !alreadyIn) { onAddToExisting(pl) }
                                .padding(horizontal = MusicDialogSpacing.RowPadH, vertical = MusicDialogSpacing.RowPadV),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = if (alreadyIn) accentColor else TextPrimary,
                                    fontFamily = ModernSans,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pl.items.size} track(s) • ${pl.totalMinutes} min",
                                    color = TextTertiary,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.5.sp
                                )
                            }
                            if (alreadyIn) {
                                Text(
                                    text = "Added",
                                    color = accentColor,
                                    fontFamily = ModernSans,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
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
internal fun CreatePlaylistDialog(
    title: String,
    subtitle: String,
    initialName: String = "",
    confirmLabel: String = "Create",
    accentColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val focusReq = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusReq.requestFocus() } }

    GlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .widthIn(min = 340.dp, max = 420.dp)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    onDismiss(); true
                } else if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && name.isNotBlank()) {
                    onConfirm(name.trim()); true
                } else false
            },
        actions = {
            GlassTonalButton(text = "Cancel", accentColor = accentColor, onClick = onDismiss)
            GlassTonalButton(
                text = confirmLabel,
                accentColor = accentColor,
                isPrimary = name.isNotBlank(),
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) }
            )
        }
    ) {
        ObsidianModalHeader(
            title = title,
            subtitle = subtitle,
            icon = Icons.Default.LibraryMusic,
            accentColor = accentColor,
            onClose = onDismiss
        )

        val inputShape = RoundedCornerShape(CornerRadiusPill)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(inputShape)
                .background(Surface2)
                .border(1.dp, GlassHairline, inputShape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (name.isEmpty()) {
                Text("Playlist name...", color = TextTertiary, fontSize = 12.sp)
            }
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 12.5.sp, fontFamily = ModernSans),
                cursorBrush = SolidColor(accentColor),
                modifier = Modifier.fillMaxWidth().focusRequester(focusReq)
            )
        }
    }
}

@Composable
internal fun EditTrackMetadataDialog(
    track: MusicTrack,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSave: (UpdateTrackRequest) -> Unit
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var yearText by remember(track.id) {
        mutableStateOf(if (track.releaseYear > 0) track.releaseYear.toString() else "")
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 380.dp, max = 460.dp),
        actions = {
            GlassTonalButton(text = "Cancel", accentColor = accentColor, onClick = onDismiss)
            GlassTonalButton(
                text = "Save Metadata",
                accentColor = accentColor,
                isPrimary = title.isNotBlank(),
                onClick = {
                    onSave(
                        UpdateTrackRequest(
                            id = track.id,
                            title = title.trim(),
                            artist = artist.trim(),
                            album = album.trim(),
                            releaseYear = yearText.toIntOrNull() ?: track.releaseYear
                        )
                    )
                }
            )
        }
    ) {
        ObsidianModalHeader(
            title = "Edit Track Metadata",
            subtitle = track.displayTitle,
            icon = Icons.Default.Edit,
            accentColor = accentColor,
            onClose = onDismiss
        )

        InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
            Column(modifier = Modifier.padding(MusicDialogSpacing.RowPadH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledField("Title", title, { title = it }, accentColor)
                LabeledField("Artist", artist, { artist = it }, accentColor)
                LabeledField("Album", album, { album = it }, accentColor)
                LabeledField("Release Year", yearText, { yearText = it.filter(Char::isDigit).take(4) }, accentColor)
            }
        }
    }
}

@Composable
private fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label.uppercase(),
            color = TextTertiary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        val inputShape = RoundedCornerShape(CornerRadiusSmall)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(inputShape)
                .background(Surface2)
                .border(1.dp, GlassHairline, inputShape)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 12.5.sp, fontFamily = ModernSans),
                cursorBrush = SolidColor(accentColor),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrackDetailsDialog(
    track: MusicTrack,
    isOfflineCached: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 380.dp, max = 480.dp),
        actions = {
            GlassTonalButton(
                text = "Copy Path",
                icon = Icons.Default.ContentCopy,
                accentColor = accentColor,
                onClick = {
                    DesktopPlatformActions.copyToClipboard(track.filePath)
                    AaxionToast.show("Copied track path")
                }
            )
            GlassTonalButton(
                text = "Close",
                accentColor = accentColor,
                isPrimary = true,
                onClick = onDismiss
            )
        }
    ) {
        ObsidianModalHeader(
            title = "Track Details",
            subtitle = track.displayTitle,
            icon = Icons.Default.Info,
            accentColor = accentColor,
            onClose = onDismiss
        )

        val tags = buildList {
            add(trackFormatLabel(track.filePath))
            if (track.duration > 0) {
                add(TimeFormatHelper.formatDuration((track.duration * 1000).toLong()))
            }
            if (track.size > 0L) {
                add(StringFormatters.formatFileSize(track.size))
            }
            if (track.releaseYear > 0) {
                add(track.releaseYear.toString())
            }
            add(if (isOfflineCached) "OFFLINE CACHED" else "STREAM")
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val pillShape = RoundedCornerShape(CornerRadiusPill)
            tags.forEach { badge ->
                Text(
                    text = badge,
                    color = if (badge == "OFFLINE CACHED") accentColor else TextSlateLight,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(pillShape)
                        .background(Surface2)
                        .border(0.75.dp, GlassHairline, pillShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        val rows = buildList {
            add("Artist" to track.displayArtist)
            add("Album" to track.album.ifBlank { "Single" })
            add("Path" to track.filePath)
            if (track.ytUri.isNotBlank()) {
                add("Source URL" to track.ytUri)
            }
        }
        InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
            rows.forEachIndexed { idx, (label, value) ->
                if (idx > 0) {
                    InsetGlassDivider(startIndent = MusicDialogSpacing.RowPadH)
                }
                DetailRow(label = label, value = value)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MusicDialogSpacing.RowPadH, vertical = MusicDialogSpacing.RowPadV),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.5.sp,
            fontFamily = ModernSans,
            modifier = Modifier.width(MusicDialogSpacing.SpecLabelWidth)
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 11.5.sp,
            fontFamily = JetBrainsMono,
            maxLines = 2,
            overflow = TextOverflow.MiddleEllipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

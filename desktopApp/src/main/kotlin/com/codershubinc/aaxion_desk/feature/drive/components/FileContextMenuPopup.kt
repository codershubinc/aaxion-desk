package com.codershubinc.aaxion_desk.feature.drive.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.delay

@Composable
fun FileContextMenuPopup(
    file: FileItem,
    expanded: Boolean,
    isSelected: Boolean = false,
    explicitDirType: DirectoryMediaType,
    videoProgress: VideoPlaybackMeta?,
    onDismissRequest: () -> Unit,
    onToggleSelect: () -> Unit = {},
    onOpen: () -> Unit,
    onPlayVideo: (resume: Boolean) -> Unit,
    onPlayAudio: () -> Unit,
    onOpenExternal: () -> Unit,
    onDownload: () -> Unit,
    onCopyStreamUrl: () -> Unit,
    onCopyPath: () -> Unit,
    onSetDirectoryType: (DirectoryMediaType) -> Unit,
    onOpenDetailsModal: () -> Unit,
    onRefreshImdb: (() -> Unit)? = null,
    onShareFile: (() -> Unit)? = null
) {
    val accent = AaxionTheme.accent
    val metaText = remember(file.rawPath, file.isDir, file.size) {
        if (file.isDir) "Directory" else StringFormatters.formatFileSize(file.size)
    }

    var isFolderTypeRowHovered by remember(expanded) { mutableStateOf(false) }
    var isFolderSubmenuHovered by remember(expanded) { mutableStateOf(false) }
    var isFolderSubmenuPinned by remember(expanded) { mutableStateOf(false) }
    var showFolderSubmenu by remember(expanded) { mutableStateOf(false) }

    LaunchedEffect(expanded, isFolderTypeRowHovered, isFolderSubmenuHovered, isFolderSubmenuPinned) {
        if (!expanded) {
            showFolderSubmenu = false
            return@LaunchedEffect
        }
        if (isFolderTypeRowHovered || isFolderSubmenuHovered || isFolderSubmenuPinned) {
            showFolderSubmenu = true
        } else {
            delay(180L)
            showFolderSubmenu = false
        }
    }

    GlassContextMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = 224.dp, max = 264.dp),
        accentColor = accent
    ) {
        // Compact header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = file.name,
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
            Text(
                text = metaText,
                color = TextTertiary,
                style = MonoSmall,
                maxLines = 1
            )
        }

        GlassMenuDivider()

        when {
            file.isDir -> {
                ContextMenuRow(
                    icon = Icons.Default.FolderOpen,
                    label = "Open Folder",
                    tint = accent,
                    onClick = { onDismissRequest(); onOpen() }
                )
            }
            file.isVideo -> {
                val hasResume = videoProgress != null && videoProgress.positionMs >= 5000L
                if (hasResume) {
                    ContextMenuRow(
                        icon = Icons.Default.PlayArrow,
                        label = "Resume (${videoProgress!!.formattedPosition})",
                        tint = AccentAmber,
                        onClick = { onDismissRequest(); onPlayVideo(true) }
                    )
                    ContextMenuRow(
                        icon = Icons.Default.Replay,
                        label = "Restart from Beginning",
                        tint = TextSlateLight,
                        onClick = { onDismissRequest(); onPlayVideo(false) }
                    )
                } else {
                    ContextMenuRow(
                        icon = Icons.Default.PlayArrow,
                        label = "Play Video",
                        tint = AccentAmber,
                        onClick = { onDismissRequest(); onPlayVideo(false) }
                    )
                }
                ContextMenuRow(
                    icon = Icons.AutoMirrored.Filled.Launch,
                    label = "Open Externally",
                    tint = TextSlateLight,
                    onClick = { onDismissRequest(); onOpenExternal() }
                )
                if (onRefreshImdb != null) {
                    ContextMenuRow(
                        icon = Icons.Default.Refresh,
                        label = "Refresh IMDb Cache",
                        tint = TextSlateLight,
                        onClick = { onDismissRequest(); onRefreshImdb() }
                    )
                }
            }
            file.isAudio -> {
                ContextMenuRow(
                    icon = Icons.Default.PlayArrow,
                    label = "Play Audio",
                    tint = AccentEmerald,
                    onClick = { onDismissRequest(); onPlayAudio() }
                )
                ContextMenuRow(
                    icon = Icons.AutoMirrored.Filled.Launch,
                    label = "Open Externally",
                    tint = TextSlateLight,
                    onClick = { onDismissRequest(); onOpenExternal() }
                )
                if (onRefreshImdb != null) {
                    ContextMenuRow(
                        icon = Icons.Default.Refresh,
                        label = "Refresh IMDb Cache",
                        tint = TextSlateLight,
                        onClick = { onDismissRequest(); onRefreshImdb() }
                    )
                }
            }
            file.isImage -> {
                ContextMenuRow(
                    icon = Icons.Default.Image,
                    label = "Preview Image",
                    tint = accent,
                    onClick = { onDismissRequest(); onOpen() }
                )
            }
            else -> {
                ContextMenuRow(
                    icon = Icons.Default.Description,
                    label = "Open",
                    tint = accent,
                    onClick = { onDismissRequest(); onOpen() }
                )
            }
        }

        GlassMenuDivider()

        ContextMenuRow(
            icon = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
            label = if (isSelected) "Deselect Item" else "Select Item",
            tint = accent,
            onClick = { onDismissRequest(); onToggleSelect() }
        )

        if (file.isDir) {
            GlassMenuDivider()
            val rowHoverSource = remember { MutableInteractionSource() }
            val rowHovered by rowHoverSource.collectIsHoveredAsState()
            LaunchedEffect(rowHovered) {
                isFolderTypeRowHovered = rowHovered
            }

            val (typeIcon, typeTint, typeTag) = when (explicitDirType) {
                DirectoryMediaType.SERIES -> Triple(Icons.Default.LiveTv, AccentViolet, "Series")
                DirectoryMediaType.MOVIES -> Triple(Icons.Default.Movie, AccentAmber, "Movies")
                DirectoryMediaType.NONE -> Triple(Icons.Default.Folder, TextSecondary, "Normal")
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .hoverable(interactionSource = rowHoverSource)
                        .background(if (showFolderSubmenu || rowHovered) GlassSurfaceTint else Color.Transparent)
                        .pointerHand()
                        .clickable { isFolderSubmenuPinned = !isFolderSubmenuPinned }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Folder Type",
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = typeTag,
                        color = typeTint,
                        style = MonoSmall
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }

                FolderTypeSubmenuPopup(
                    expanded = showFolderSubmenu,
                    currentType = explicitDirType,
                    onHoverChanged = { isFolderSubmenuHovered = it },
                    onSelectType = { chosen ->
                        isFolderSubmenuPinned = false
                        showFolderSubmenu = false
                        onDismissRequest()
                        onSetDirectoryType(chosen)
                    },
                    onDismissRequest = {
                        isFolderSubmenuPinned = false
                        showFolderSubmenu = false
                    }
                )
            }
        } else {
            GlassMenuDivider()
            ContextMenuRow(
                icon = Icons.Default.Download,
                label = "Download...",
                tint = TextSlateLight,
                onClick = { onDismissRequest(); onDownload() }
            )
            if (onShareFile != null) {
                ContextMenuRow(
                    icon = Icons.Default.Share,
                    label = "Share File (Link & QR)...",
                    tint = accent,
                    onClick = { onDismissRequest(); onShareFile() }
                )
            }
            ContextMenuRow(
                icon = Icons.Default.ContentCopy,
                label = "Copy Stream URL",
                tint = TextSlateLight,
                onClick = { onDismissRequest(); onCopyStreamUrl() }
            )
        }

        ContextMenuRow(
            icon = Icons.Default.ContentCopy,
            label = "Copy Full Path",
            tint = TextSecondary,
            onClick = { onDismissRequest(); onCopyPath() }
        )

        GlassMenuDivider()

        ContextMenuRow(
            icon = Icons.Default.Tune,
            label = "Details & Metadata...",
            tint = accent,
            onClick = { onDismissRequest(); onOpenDetailsModal() }
        )
    }
}

/**
 * Secondary cascading modal popup showing Series / Movies / Normal folder types on hover or click.
 */
@Composable
fun FolderTypeSubmenuPopup(
    expanded: Boolean,
    currentType: DirectoryMediaType,
    onHoverChanged: (Boolean) -> Unit,
    onSelectType: (DirectoryMediaType) -> Unit,
    onDismissRequest: () -> Unit
) {
    if (!expanded) return

    val positionProvider = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val spaceRight = windowSize.width - anchorBounds.right
                val x = if (spaceRight >= popupContentSize.width) {
                    anchorBounds.right - 2
                } else {
                    (anchorBounds.left - popupContentSize.width + 2).coerceAtLeast(0)
                }
                val y = anchorBounds.top.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
                return IntOffset(x, y)
            }
        }
    }

    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered) {
        onHoverChanged(isHovered)
    }
    DisposableEffect(Unit) {
        onDispose { onHoverChanged(false) }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false)
    ) {
        val shape = RoundedCornerShape(CornerRadiusPill)
        Surface(
            modifier = Modifier
                .widthIn(min = 186.dp, max = 216.dp)
                .hoverable(interactionSource = hoverSource)
                .border(1.dp, GlassHairline, shape),
            shape = shape,
            color = SurfaceModalOled,
            shadowElevation = 16.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                Text(
                    text = "FOLDER TYPE",
                    color = TextTertiary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                listOf(
                    Triple(DirectoryMediaType.SERIES, "TV Series", AccentViolet to Icons.Default.LiveTv),
                    Triple(DirectoryMediaType.MOVIES, "Movies", AccentAmber to Icons.Default.Movie),
                    Triple(DirectoryMediaType.NONE, "Normal", TextSecondary to Icons.Default.Folder)
                ).forEach { (type, label, visual) ->
                    val (tint, icon) = visual
                    ContextMenuRow(
                        icon = icon,
                        label = label,
                        tint = tint,
                        isChecked = currentType == type,
                        onClick = { onSelectType(type) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    isChecked: Boolean = false,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interactionSource = hoverSource)
            .background(if (isHovered) GlassSurfaceTint else Color.Transparent)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 12.5.sp,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isChecked) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

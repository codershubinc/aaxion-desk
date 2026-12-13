package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isSecondary
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.designsystem.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.designsystem.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.designsystem.components.FileVisualIcon
import com.codershubinc.aaxion_desk.ui.designsystem.components.resolveFileStyle
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBorder
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private const val DOUBLE_CLICK_WINDOW_MS = 400L

/**
 * Shared desktop click/double-click/modifier-selection and right-click context handler for Drive items.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
fun Modifier.driveItemPointerAndClick(
    itemKey: String,
    doubleClickToOpen: Boolean,
    isSelectionMode: Boolean,
    onOpen: () -> Unit,
    onSelectSingle: () -> Unit,
    onToggleSelect: () -> Unit,
    onRangeSelect: () -> Unit,
    onOpenMenu: () -> Unit
): Modifier = composed {
    var lastPlainClickMs by remember(itemKey) { mutableStateOf(0L) }
    var lastPressCtrl by remember(itemKey) { mutableStateOf(false) }
    var lastPressShift by remember(itemKey) { mutableStateOf(false) }

    this
        .pointerHand()
        .pointerInput(itemKey) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press) {
                        lastPressCtrl = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                        lastPressShift = event.keyboardModifiers.isShiftPressed
                        if (event.button.isSecondary || event.awtEventOrNull?.button == 3) {
                            onOpenMenu()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        }
        .combinedClickable(
            onClick = {
                when {
                    lastPressShift -> {
                        lastPlainClickMs = 0L
                        onRangeSelect()
                    }
                    lastPressCtrl -> {
                        lastPlainClickMs = 0L
                        onToggleSelect()
                    }
                    isSelectionMode -> {
                        lastPlainClickMs = 0L
                        onToggleSelect()
                    }
                    !doubleClickToOpen -> {
                        lastPlainClickMs = 0L
                        onOpen()
                    }
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastPlainClickMs in 1L..DOUBLE_CLICK_WINDOW_MS) {
                            lastPlainClickMs = 0L
                            onOpen()
                        } else {
                            lastPlainClickMs = now
                            onSelectSingle()
                        }
                    }
                }
            },
            onLongClick = onOpenMenu
        )
}

@Composable
fun DriveMultiSelectBar(
    selectedFiles: List<FileItem>,
    totalVisibleCount: Int,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDownloadSelected: (List<FileItem>) -> Unit,
    onCopyPaths: (List<FileItem>) -> Unit,
    onSetFoldersType: (List<FileItem>, DirectoryMediaType) -> Unit,
    onOpenSingleDetails: (FileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = AaxionTheme.accent
    val downloadableFiles = remember(selectedFiles) { selectedFiles.filter { !it.isDir } }
    val selectedDirs = remember(selectedFiles) { selectedFiles.filter { it.isDir } }
    val totalDownloadBytes = remember(downloadableFiles) { downloadableFiles.sumOf { it.size } }
    val allSelected = totalVisibleCount > 0 && selectedFiles.size >= totalVisibleCount

    val subtitle = remember(selectedFiles.size, downloadableFiles.size, selectedDirs.size, totalDownloadBytes) {
        when {
            selectedFiles.isEmpty() -> "Drag or Ctrl+Click across items to select • Shift+Click for range"
            downloadableFiles.isNotEmpty() && selectedDirs.isNotEmpty() ->
                "${downloadableFiles.size} file${if (downloadableFiles.size == 1) "" else "s"} (${StringFormatters.formatFileSize(totalDownloadBytes)}) • ${selectedDirs.size} folder${if (selectedDirs.size == 1) "" else "s"}"
            downloadableFiles.isNotEmpty() ->
                "${downloadableFiles.size} file${if (downloadableFiles.size == 1) "" else "s"} • ${StringFormatters.formatFileSize(totalDownloadBytes)}"
            else ->
                "${selectedDirs.size} folder${if (selectedDirs.size == 1) "" else "s"}"
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerRadiusMedium))
            .background(SurfaceModalOled.copy(alpha = 0.96f))
            .border(1.dp, AaxionBorder, RoundedCornerShape(CornerRadiusMedium))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            GlassPillIconButton(
                onClick = onClearSelection,
                icon = Icons.Default.Close,
                contentDescription = "Clear selection",
                tooltip = "Exit multi-select (Esc)",
                size = 32.dp,
                iconSize = 16.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "${selectedFiles.size} selected",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = TextTertiary,
                    style = MonoSmall
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassTonalButton(
                text = if (allSelected) "Deselect All" else "Select All",
                icon = Icons.Default.SelectAll,
                accentColor = accent,
                tooltip = if (allSelected) "Clear selection (Esc)" else "Select all visible items (Ctrl+A)",
                onClick = { if (allSelected) onClearSelection() else onSelectAll() }
            )

            if (selectedDirs.isNotEmpty() && downloadableFiles.isEmpty()) {
                GlassTonalButton(
                    text = "TV Series",
                    icon = Icons.Default.LiveTv,
                    accentColor = AccentViolet,
                    onClick = { onSetFoldersType(selectedDirs, DirectoryMediaType.SERIES) }
                )
                GlassTonalButton(
                    text = "Movies",
                    icon = Icons.Default.Movie,
                    accentColor = AccentAmber,
                    onClick = { onSetFoldersType(selectedDirs, DirectoryMediaType.MOVIES) }
                )
                GlassTonalButton(
                    text = "Normal",
                    icon = Icons.Default.FolderOpen,
                    onClick = { onSetFoldersType(selectedDirs, DirectoryMediaType.NONE) }
                )
            }

            if (selectedFiles.isNotEmpty()) {
                GlassTonalButton(
                    text = "Copy Paths",
                    icon = Icons.Default.ContentCopy,
                    tooltip = "Copy selected paths to clipboard",
                    onClick = { onCopyPaths(selectedFiles) }
                )
            }

            if (selectedFiles.size == 1) {
                GlassTonalButton(
                    text = "Details",
                    icon = Icons.Default.Tune,
                    tooltip = "Open Details & Metadata",
                    onClick = { onOpenSingleDetails(selectedFiles.first()) }
                )
            }

            if (downloadableFiles.isNotEmpty()) {
                GlassTonalButton(
                    text = "Download (${downloadableFiles.size})",
                    icon = Icons.Default.Download,
                    accentColor = accent,
                    isPrimary = true,
                    tooltip = "Choose folder and download ${downloadableFiles.size} file${if (downloadableFiles.size == 1) "" else "s"}",
                    onClick = { onDownloadSelected(downloadableFiles) }
                )
            }
        }
    }
}

/**
 * Compact bottom-right pill shown when hovering a file or folder in Drive.
 */
@Composable
fun HoverFileInfoPill(
    file: FileItem,
    dirType: DirectoryMediaType = DirectoryMediaType.NONE,
    modifier: Modifier = Modifier
) {
    val fileStyle = resolveFileStyle(file)
    val infoText = remember(file.rawPath, file.isDir, file.size, dirType) {
        if (file.isDir) {
            when (dirType) {
                DirectoryMediaType.SERIES -> "Series Folder"
                DirectoryMediaType.MOVIES -> "Movies Folder"
                DirectoryMediaType.NONE -> "Folder"
            }
        } else {
            val sizeText = StringFormatters.formatFileSize(file.size)
            val extText = file.extension.uppercase()
            if (extText.isNotBlank()) "$sizeText • $extText" else sizeText
        }
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(CornerRadiusPill))
            .background(SurfaceModalOled.copy(alpha = 0.92f))
            .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FileVisualIcon(fileStyle = fileStyle, iconSize = 13.dp)
        Text(
            text = infoText,
            color = TextPrimary,
            style = MonoSmall,
            maxLines = 1
        )
    }
}

package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.file.DrivePathHelper
import com.codershubinc.aaxion_desk.feature.drive.state.DriveUiState
import com.codershubinc.aaxion_desk.feature.drive.state.FileCategory
import com.codershubinc.aaxion_desk.feature.drive.state.SortField
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextMuted
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusTiny

@Composable
fun DriveTopBar(
    uiState: DriveUiState,
    onNavigate: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateBack: () -> Unit = onNavigateUp,
    onNavigateForward: () -> Unit = {},
    onRefresh: () -> Unit,
    onToggleViewMode: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (FileCategory) -> Unit,
    onSelectSortField: (SortField) -> Unit,
    onToggleSortDirection: () -> Unit,
    onNewFolder: () -> Unit,
    onUploadFiles: () -> Unit,
    onToggleSelectMode: () -> Unit = {},
    searchFocusRequester: FocusRequester? = null,
    editPathTrigger: Int = 0,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    onPathEditFocusChanged: (Boolean) -> Unit = {}
) {
    val accent = AaxionTheme.accent
    val segments = remember(uiState.currentPath) { DrivePathHelper.buildBreadcrumbSegments(uiState.currentPath) }
    var isEditingPath by remember { mutableStateOf(false) }
    var pathFieldValue by remember { mutableStateOf(TextFieldValue(uiState.currentPath)) }
    var pendingSelectAll by remember { mutableStateOf(false) }
    var focusRequestNonce by remember { mutableStateOf(0) }
    val pathFocusRequester = remember { FocusRequester() }

    fun openPathEditor() {
        val current = uiState.currentPath
        pathFieldValue = TextFieldValue(text = current, selection = TextRange(0, current.length))
        pendingSelectAll = true
        isEditingPath = true
        focusRequestNonce++
    }

    fun closePathEditor() {
        pendingSelectAll = false
        isEditingPath = false
        onPathEditFocusChanged(false)
    }

    fun submitEditedPath() {
        val resolved = DrivePathHelper.resolveInputPath(uiState.currentPath, pathFieldValue.text)
        closePathEditor()
        if (resolved == DrivePathHelper.normalizePath(uiState.currentPath)) {
            onRefresh()
        } else {
            onNavigate(resolved)
        }
    }

    LaunchedEffect(editPathTrigger) {
        if (editPathTrigger > 0) {
            openPathEditor()
        }
    }

    LaunchedEffect(uiState.currentPath) {
        if (!isEditingPath) {
            pathFieldValue = TextFieldValue(uiState.currentPath)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onPathEditFocusChanged(false) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Row 1: Breadcrumbs + Toolbar Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(CornerRadiusPill))
                    .background(Surface2)
                    .border(
                        width = 1.dp,
                        color = if (isEditingPath) accent.copy(alpha = 0.65f) else GlassHairline,
                        shape = RoundedCornerShape(CornerRadiusPill)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                NavHistoryIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back (Alt+Left / Backspace)",
                    enabled = uiState.canGoBack,
                    accent = accent,
                    onClick = onNavigateBack
                )
                Spacer(modifier = Modifier.width(4.dp))
                NavHistoryIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Forward (Alt+Right)",
                    enabled = uiState.canGoForward,
                    accent = accent,
                    onClick = onNavigateForward
                )
                Spacer(modifier = Modifier.width(4.dp))
                NavHistoryIconButton(
                    icon = Icons.Default.ArrowUpward,
                    contentDescription = "Parent Folder (Alt+Up)",
                    enabled = uiState.canNavigateUp,
                    accent = accent,
                    onClick = onNavigateUp
                )
                Spacer(modifier = Modifier.width(8.dp))

                if (isEditingPath) {
                    LaunchedEffect(focusRequestNonce) {
                        runCatching { pathFocusRequester.requestFocus() }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (pathFieldValue.text.isEmpty()) {
                            Text(
                                text = "Enter path (e.g. /Movies or ../folder)...",
                                color = TextTertiary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMono
                            )
                        }
                        BasicTextField(
                            value = pathFieldValue,
                            onValueChange = { pathFieldValue = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontFamily = JetBrainsMono
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { submitEditedPath() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(pathFocusRequester)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused && pendingSelectAll) {
                                        pendingSelectAll = false
                                        pathFieldValue = pathFieldValue.copy(
                                            selection = TextRange(0, pathFieldValue.text.length)
                                        )
                                    }
                                    onPathEditFocusChanged(focusState.isFocused)
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type != KeyEventType.KeyDown) {
                                        false
                                    } else when {
                                        ev.key == Key.Enter || ev.key == Key.NumPadEnter -> {
                                            submitEditedPath()
                                            true
                                        }
                                        ev.key == Key.Escape -> {
                                            closePathEditor()
                                            true
                                        }
                                        !ev.isShiftPressed && !ev.isCtrlPressed && !ev.isMetaPressed && !ev.isAltPressed &&
                                            !pathFieldValue.selection.collapsed &&
                                            ev.key == Key.DirectionLeft -> {
                                            pathFieldValue = pathFieldValue.copy(selection = TextRange(pathFieldValue.selection.min))
                                            true
                                        }
                                        !ev.isShiftPressed && !ev.isCtrlPressed && !ev.isMetaPressed && !ev.isAltPressed &&
                                            !pathFieldValue.selection.collapsed &&
                                            ev.key == Key.DirectionRight -> {
                                            pathFieldValue = pathFieldValue.copy(selection = TextRange(pathFieldValue.selection.max))
                                            true
                                        }
                                        !ev.isShiftPressed && !ev.isCtrlPressed && !ev.isMetaPressed && !ev.isAltPressed &&
                                            !pathFieldValue.selection.collapsed &&
                                            ev.key == Key.MoveHome -> {
                                            pathFieldValue = pathFieldValue.copy(selection = TextRange(0))
                                            true
                                        }
                                        !ev.isShiftPressed && !ev.isCtrlPressed && !ev.isMetaPressed && !ev.isAltPressed &&
                                            !pathFieldValue.selection.collapsed &&
                                            ev.key == Key.MoveEnd -> {
                                            pathFieldValue = pathFieldValue.copy(selection = TextRange(pathFieldValue.text.length))
                                            true
                                        }
                                        else -> false
                                    }
                                }
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    NavHistoryIconButton(
                        icon = Icons.Default.Check,
                        contentDescription = "Go to path (Enter)",
                        enabled = true,
                        accent = accent,
                        onClick = { submitEditedPath() }
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    NavHistoryIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Cancel (Esc)",
                        enabled = true,
                        accent = TextSecondary,
                        onClick = { closePathEditor() }
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .pointerHand()
                            .clickable { openPathEditor() }
                    ) {
                        segments.forEachIndexed { index, seg ->
                            val isLast = index == segments.size - 1
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CornerRadiusSmall))
                                    .background(if (isLast) accent.copy(alpha = 0.14f) else Color.Transparent)
                                    .pointerHand()
                                    .clickable {
                                        if (isLast) {
                                            openPathEditor()
                                        } else {
                                            onNavigate(seg.fullPath)
                                        }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                if (seg.isRoot) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(CornerRadiusTiny))
                                            .background(if (seg.isExternal) StreamerOrange.copy(alpha = 0.2f) else accent.copy(alpha = 0.2f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = if (seg.isExternal) "EXT" else "SYS",
                                            color = if (seg.isExternal) StreamerOrange else accent,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Icon(
                                        imageVector = if (seg.isExternal) Icons.Default.Usb else Icons.Default.Dns,
                                        contentDescription = null,
                                        tint = if (isLast) (if (seg.isExternal) StreamerOrange else accent) else TextSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = seg.name,
                                    color = if (isLast) TextPrimary else TextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = ModernSans,
                                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                            if (!isLast) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = TextMuted.copy(alpha = 0.6f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    NavHistoryIconButton(
                        icon = Icons.Default.Edit,
                        contentDescription = "Edit Path (Ctrl+G)",
                        enabled = true,
                        accent = TextSecondary,
                        onClick = { openPathEditor() }
                    )
                }
            }

            GlassTonalButton(
                text = if (uiState.isMultiSelectActive) {
                    val count = uiState.selectedPaths.size
                    if (count > 0) "Select ($count)" else "Selecting"
                } else {
                    "Select"
                },
                icon = Icons.Default.Checklist,
                accentColor = accent,
                isPrimary = uiState.isMultiSelectActive,
                tooltip = if (uiState.isMultiSelectActive) {
                    "Exit multi-select mode (Esc)"
                } else {
                    "Multi-select files & folders (Drag / Ctrl+Click / Ctrl+A)"
                },
                onClick = onToggleSelectMode
            )
            GlassTonalButton(
                text = "Upload",
                icon = Icons.Default.UploadFile,
                accentColor = accent,
                isPrimary = true,
                tooltip = "Upload files (or drag & drop)",
                onClick = onUploadFiles
            )
            GlassPillIconButton(
                onClick = onNewFolder,
                icon = Icons.Default.CreateNewFolder,
                contentDescription = "New Folder",
                tooltip = "New Folder"
            )
            GlassPillIconButton(
                onClick = onToggleViewMode,
                icon = if (uiState.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                contentDescription = "Toggle Grid/List",
                tooltip = if (uiState.isGridView) "Switch to List view" else "Switch to Grid view"
            )
            GlassPillIconButton(
                onClick = onRefresh,
                icon = Icons.Default.Refresh,
                contentDescription = "Refresh",
                tooltip = "Refresh (Ctrl+R / F5)"
            )
        }

        // Row 2: Search + Filters + Sort
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                onClear = { onSearchQueryChange("") },
                modifier = Modifier.width(260.dp),
                placeholder = "Search files... (Ctrl+F)",
                focusRequester = searchFocusRequester,
                onFocusChanged = onSearchFocusChanged
            )
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileCategory.entries.forEach { cat ->
                    FilterChip(
                        label = cat.name.lowercase().replaceFirstChar { it.uppercase() },
                        isSelected = uiState.selectedCategory == cat,
                        onClick = { onSelectCategory(cat) }
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                SortField.entries.forEach { field ->
                    FilterChip(
                        label = field.displayName,
                        isSelected = uiState.sortField == field,
                        onClick = { onSelectSortField(field) }
                    )
                }
                GlassPillIconButton(
                    onClick = onToggleSortDirection,
                    icon = if (uiState.sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = "Sort Order",
                    size = 30.dp,
                    iconSize = 15.dp
                )
            }
        }
    }
}

@Composable
private fun NavHistoryIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    AaxionTooltip(text = contentDescription) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(if (enabled) accent.copy(alpha = 0.14f) else Color.Transparent)
                .pointerHand(enabled = enabled)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) accent else TextMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

package com.codershubinc.aaxion_desk.feature.viewer

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.codershubinc.aaxion_desk.core.network.buildDownloadUrl
import com.codershubinc.aaxion_desk.core.network.buildImageViewUrl
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.core.download.DesktopDownloadManager
import com.codershubinc.aaxion_desk.core.download.DownloadResult
import com.codershubinc.aaxion_desk.core.util.text.TextContentOptimizer
import com.codershubinc.aaxion_desk.feature.viewer.code.SupportedLanguage
import com.codershubinc.aaxion_desk.feature.viewer.code.highlightCodeLine
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.PlaybackSpeed
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.components.PlaybackSpeedDialog
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.components.TrackSelectionDialog
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.components.UpNextOverlay
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.InsetGlassDivider
import com.codershubinc.aaxion_desk.ui.components.InsetGroupedGlassCard
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSearchPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusTiny
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.ImdbGold
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.LocalAccentColor
import com.codershubinc.aaxion_desk.ui.theme.MediaPosterBg
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

@Composable
fun CodeAndTextViewerModal(
    file: FileItem,
    serverUri: String,
    token: String,
    onDismiss: () -> Unit
) {
    val accent = AaxionTheme.accent
    val scope = rememberCoroutineScope()
    val streamUrl = remember(file.rawPath, serverUri, token) { file.buildStreamUrl(serverUri, token) }
    val downloadUrl = remember(file.rawPath, serverUri, token) { file.buildDownloadUrl(serverUri, token) }
    val language = remember(file.name, file.extension) { SupportedLanguage.fromFile(file.name, file.extension) }

    var lines by remember(file.rawPath) { mutableStateOf<List<String>>(emptyList()) }
    var rawText by remember(file.rawPath) { mutableStateOf("") }
    var isLoading by remember(file.rawPath) { mutableStateOf(true) }
    var errorMsg by remember(file.rawPath) { mutableStateOf<String?>(null) }

    var wrapLines by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val matchingLineIndices = remember(lines, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else lines.mapIndexedNotNull { idx, line ->
            if (line.contains(searchQuery, ignoreCase = true)) idx else null
        }
    }

    LaunchedEffect(searchQuery, matchingLineIndices.size) {
        activeMatchIdx = 0
        if (matchingLineIndices.isNotEmpty()) {
            listState.scrollToItem(matchingLineIndices.first())
        }
    }

    LaunchedEffect(showSearch) {
        if (showSearch) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(streamUrl) {
        isLoading = true
        errorMsg = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(streamUrl).get().build()
                HttpClientFactory.apiClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        error(
                            com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter.formatOkHttpError(
                                response = res,
                                fallbackMessage = "Failed to load file content."
                            )
                        )
                    }
                    res.body?.string().orEmpty()
                }
            }
        }
        loaded.onSuccess { text ->
            rawText = text
            lines = TextContentOptimizer.optimize(text, file.extension, file.name)
            isLoading = false
        }.onFailure { err ->
            errorMsg = err.localizedMessage ?: "Failed to load file content"
            isLoading = false
        }
    }

    fun jumpMatch(delta: Int) {
        if (matchingLineIndices.isEmpty()) return
        val next = (activeMatchIdx + delta).mod(matchingLineIndices.size)
        activeMatchIdx = next
        scope.launch { listState.animateScrollToItem(matchingLineIndices[next]) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .clip(RoundedCornerShape(CornerRadiusModal))
                .background(SurfaceModalOled)
                .border(1.dp, GlassBrushes.modalTopLitBorder(), RoundedCornerShape(CornerRadiusModal))
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val modCtrl = ev.isCtrlPressed || ev.isMetaPressed
                    when {
                        modCtrl && ev.key == Key.F -> {
                            showSearch = true
                            true
                        }
                        ev.key == Key.Escape && showSearch -> {
                            showSearch = false
                            searchQuery = ""
                            true
                        }
                        ev.key == Key.Escape -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(Surface1).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(language.badgeColor.copy(alpha = 0.2f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(language.displayName, color = language.badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(file.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (lines.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("${lines.size} lines", color = TextTertiary, style = MonoSmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassTonalButton(
                        text = if (wrapLines) "Wrap: On" else "Wrap: Off",
                        icon = Icons.AutoMirrored.Filled.WrapText,
                        accentColor = accent,
                        isPrimary = wrapLines,
                        onClick = { wrapLines = !wrapLines }
                    )
                    GlassPillIconButton(
                        onClick = { showSearch = !showSearch },
                        icon = Icons.Default.Search,
                        contentDescription = "Find in file",
                        tooltip = "Find in file (Ctrl+F)",
                        accentHighlight = if (showSearch) accent else null
                    )
                    if (rawText.isNotEmpty()) {
                        GlassTonalButton(
                            text = "Copy All",
                            icon = Icons.Default.ContentCopy,
                            onClick = {
                                DesktopPlatformActions.copyToClipboard(rawText)
                                AaxionToast.success("Copied file content")
                            }
                        )
                    }
                    GlassPillIconButton(
                        onClick = {
                            val dest = DesktopPlatformActions.pickDownloadDestination(file.name)
                            if (dest != null) {
                                AaxionToast.show("Downloading ${file.name}...")
                                scope.launch {
                                    when (val res = DesktopDownloadManager.downloadToFile(downloadUrl, dest)) {
                                        is DownloadResult.Success -> AaxionToast.success("Saved ${res.savedPath.fileName}")
                                        is DownloadResult.Error -> AaxionToast.error(res.message)
                                    }
                                }
                            }
                        },
                        icon = Icons.Default.Download,
                        contentDescription = "Download file"
                    )
                    GlassPillIconButton(onClick = onDismiss, icon = Icons.Default.Close, contentDescription = "Close", tooltip = "Close (Esc)")
                }
            }

            if (showSearch) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Surface2)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text("Find in file... (Enter next • Esc close)", color = TextTertiary, style = MonoSmall)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = TextPrimary, fontFamily = JetBrainsMono, fontSize = 12.sp),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                        jumpMatch(1)
                                        true
                                    } else false
                                }
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        val counterText = if (matchingLineIndices.isEmpty()) {
                            "0 matches"
                        } else {
                            "${activeMatchIdx + 1} / ${matchingLineIndices.size}"
                        }
                        Text(counterText, color = TextSecondary, style = MonoSmall)
                        GlassPillIconButton(
                            onClick = { jumpMatch(-1) },
                            icon = Icons.Default.KeyboardArrowUp,
                            contentDescription = "Previous match",
                            size = 26.dp,
                            iconSize = 15.dp
                        )
                        GlassPillIconButton(
                            onClick = { jumpMatch(1) },
                            icon = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Next match",
                            size = 26.dp,
                            iconSize = 15.dp
                        )
                    }
                    GlassPillIconButton(
                        onClick = { showSearch = false; searchQuery = "" },
                        icon = Icons.Default.Close,
                        contentDescription = "Close find bar",
                        size = 26.dp,
                        iconSize = 14.dp
                    )
                }
            }

            when {
                isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
                errorMsg != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(errorMsg!!, color = AaxionDanger, fontSize = 13.sp)
                }
                else -> {
                    val hScrollState = rememberScrollState()
                    val codeModifier = if (wrapLines) {
                        Modifier.fillMaxSize().padding(14.dp)
                    } else {
                        Modifier.fillMaxSize().horizontalScroll(hScrollState).padding(14.dp)
                    }
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = codeModifier,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            itemsIndexed(lines) { index, line ->
                                val isMatched = searchQuery.isNotBlank() && line.contains(searchQuery, ignoreCase = true)
                                val isCurrentMatch = matchingLineIndices.getOrNull(activeMatchIdx) == index
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            when {
                                                isCurrentMatch -> accent.copy(alpha = 0.22f)
                                                isMatched -> accent.copy(alpha = 0.10f)
                                                else -> Color.Transparent
                                            }
                                        )
                                ) {
                                    DisableSelection {
                                        Text(
                                            text = "${index + 1}".padStart(4),
                                            color = if (isMatched) accent else TextTertiary,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.width(44.dp)
                                        )
                                    }
                                    Text(
                                        text = highlightCodeLine(line, language),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        softWrap = wrapLines
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ImageViewerModal(
    file: FileItem,
    serverUri: String,
    token: String,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val accent = AaxionTheme.accent
    val imageUrl = remember(file.rawPath, serverUri, token) { file.buildImageViewUrl(serverUri, token) }
    val downloadUrl = remember(file.rawPath, serverUri, token) { file.buildDownloadUrl(serverUri, token) }
    var useDownloadFallback by remember(file.rawPath) { mutableStateOf(file.extension == "svg") }
    var triedFallback by remember(file.rawPath) { mutableStateOf(false) }
    var loadFailed by remember(file.rawPath) { mutableStateOf(false) }
    val activeUrl = if (useDownloadFallback) downloadUrl else imageUrl
    var zoomScale by remember(file.rawPath) { mutableFloatStateOf(1f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                        onDismiss()
                        true
                    } else false
                }
                .pointerInput(file.rawPath) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) {
                                val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (scrollY != 0f) {
                                    val factor = if (scrollY < 0f) 1.15f else 0.87f
                                    zoomScale = (zoomScale * factor).coerceIn(0.4f, 5.0f)
                                }
                            }
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.88f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) {
                RemoteImage(
                    url = activeUrl,
                    contentDescription = file.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                        },
                    contentScale = ContentScale.Fit,
                    svgMaxSizePx = 1280,
                    onError = {
                        if (!triedFallback && downloadUrl != imageUrl) {
                            triedFallback = true
                            useDownloadFallback = !useDownloadFallback
                        } else {
                            loadFailed = true
                        }
                    },
                    onSuccess = { loadFailed = false },
                    placeholder = {
                        if (loadFailed) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.BrokenImage, contentDescription = null, tint = AaxionDanger, modifier = Modifier.size(40.dp))
                                Text("Unable to preview ${file.name}", color = TextSecondary, fontSize = 13.sp)
                                GlassTonalButton(
                                    text = "Open Externally",
                                    icon = Icons.AutoMirrored.Filled.Launch,
                                    accentColor = accent,
                                    onClick = { DesktopPlatformActions.openUrl(downloadUrl) }
                                )
                            }
                        } else {
                            CircularProgressIndicator(color = accent)
                        }
                    }
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerRadiusPill))
                    .background(SurfaceModalOled.copy(alpha = 0.85f))
                    .border(1.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${file.name}  •  Scroll / +/- Zoom • Esc Close",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassPillIconButton(
                        onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.4f) },
                        icon = Icons.Default.ZoomOut,
                        contentDescription = "Zoom out"
                    )
                    GlassTonalButton(
                        text = "${(zoomScale * 100).toInt()}%",
                        onClick = { zoomScale = 1f }
                    )
                    GlassPillIconButton(
                        onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(5.0f) },
                        icon = Icons.Default.ZoomIn,
                        contentDescription = "Zoom in"
                    )
                    GlassPillIconButton(
                        onClick = {
                            val dest = DesktopPlatformActions.pickDownloadDestination(file.name)
                            if (dest != null) {
                                AaxionToast.show("Downloading ${file.name}...")
                                scope.launch {
                                    when (val res = DesktopDownloadManager.downloadToFile(downloadUrl, dest)) {
                                        is DownloadResult.Success -> AaxionToast.success("Saved ${res.savedPath.fileName}")
                                        is DownloadResult.Error -> AaxionToast.error(res.message)
                                    }
                                }
                            }
                        },
                        icon = Icons.Default.Download,
                        contentDescription = "Download image"
                    )
                    GlassPillIconButton(onClick = onDismiss, icon = Icons.Default.Close, contentDescription = "Close", tooltip = "Close (Esc)")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DesktopVideoPlayerOverlay(
    controller: VideoPlayerController,
    streamUrl: String,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {}
) {
    val uiState by controller.uiState.collectAsState()
    val frame by controller.videoFrame.collectAsState()
    val accentColor = LocalAccentColor.current
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var showMediaDetailsPopup by remember { mutableStateOf(false) }
    var interactionPulse by remember { mutableStateOf(0) }

    LaunchedEffect(
        interactionPulse,
        uiState.areControlsVisible,
        uiState.isPlaying,
        showSpeedDialog,
        showTrackDialog,
        showMediaDetailsPopup,
        uiState.errorMessage
    ) {
        if (uiState.areControlsVisible &&
            uiState.isPlaying &&
            !showSpeedDialog &&
            !showTrackDialog &&
            !showMediaDetailsPopup &&
            uiState.errorMessage == null
        ) {
            kotlinx.coroutines.delay(3500L)
            controller.setControlsVisible(false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AaxionBg)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Move -> {
                                if (!controller.uiState.value.areControlsVisible) {
                                    controller.setControlsVisible(true)
                                }
                                interactionPulse++
                            }
                            PointerEventType.Scroll -> {
                                val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (scrollY != 0f) {
                                    val delta = if (scrollY < 0f) 5 else -5
                                    controller.setVolume(controller.uiState.value.volumePercent + delta)
                                    interactionPulse++
                                }
                            }
                        }
                    }
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    controller.toggleControls()
                    interactionPulse++
                },
                onDoubleClick = onToggleFullscreen
            )
    ) {
        val currentFrame = frame
        if (currentFrame != null) {
            Image(
                bitmap = currentFrame,
                contentDescription = uiState.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        // Centered Buffering / Reconnecting / Timeout-Retry HUD (works over black canvas OR frozen frame)
        if (uiState.errorMessage != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val cardShape = RoundedCornerShape(CornerRadiusMedium)
                Column(
                    modifier = Modifier
                        .widthIn(min = 300.dp, max = 420.dp)
                        .clip(cardShape)
                        .background(SurfaceModalOled.copy(alpha = 0.94f))
                        .border(1.dp, AaxionDanger.copy(alpha = 0.45f), cardShape)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.WifiOff,
                            contentDescription = "Connection lost",
                            tint = AaxionDanger,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = uiState.errorMessage!!,
                            color = TextPrimary,
                            fontSize = 13.5.sp,
                            fontFamily = ModernSans,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassTonalButton(
                            text = "Reload / Try Again",
                            icon = Icons.Default.Refresh,
                            accentColor = accentColor,
                            isPrimary = true,
                            onClick = { controller.retryPlayback() }
                        )
                        GlassTonalButton(
                            text = "Open External",
                            icon = Icons.AutoMirrored.Filled.Launch,
                            accentColor = TextSecondary,
                            onClick = { DesktopPlatformActions.openUrl(streamUrl) }
                        )
                    }
                }
            }
        } else if (currentFrame == null || (uiState.isBuffering && uiState.isRecoveringConnection)) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = accentColor)
                    Text(
                        text = if (uiState.isRecoveringConnection) {
                            "Connection interrupted, retrying..."
                        } else {
                            "Loading ${uiState.title}..."
                        },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontFamily = ModernSans
                    )
                }
            }
        }

        if (uiState.showUpNextOverlay && uiState.nextEpisode != null) {
            UpNextOverlay(
                nextEpisode = uiState.nextEpisode!!,
                countdownSeconds = uiState.upNextCountdownSeconds,
                accentColor = AccentAmber,
                onPlayNow = { controller.playNextEpisode() },
                onDismiss = { controller.dismissUpNext() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = if (uiState.areControlsVisible) 118.dp else 24.dp)
            )
        }

        if (uiState.areControlsVisible || uiState.errorMessage != null) {
            // Top bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(uiState.title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subHint = if (uiState.loadedSidecarSubtitles.isNotEmpty()) {
                        " • Sidecar: ${uiState.loadedSidecarSubtitles.first()}"
                    } else ""
                    Text(
                        "Embedded LibVLC (${PlaybackSpeed.fromSpeed(uiState.playbackSpeed).label})$subHint • Space Play/Pause • ←/→ Seek • ↑/↓ Vol • M Mute • F Fullscreen • Esc Exit",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillIconButton(
                        onClick = {
                            val opening = !showMediaDetailsPopup
                            showMediaDetailsPopup = opening
                            if (opening) controller.refreshTechnicalDetails()
                        },
                        icon = Icons.Default.Info,
                        contentDescription = "Media Details",
                        tooltip = "Media & Stream Specs",
                        accentHighlight = if (showMediaDetailsPopup) accentColor else null
                    )
                    GlassPillIconButton(
                        onClick = onToggleFullscreen,
                        icon = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit Fullscreen (F)" else "Fullscreen (F)"
                    )
                    GlassPillIconButton(
                        onClick = { DesktopPlatformActions.openUrl(streamUrl) },
                        icon = Icons.AutoMirrored.Filled.Launch,
                        contentDescription = "Open externally"
                    )
                    GlassPillIconButton(
                        onClick = { controller.closePlayer() },
                        icon = Icons.Default.Close,
                        contentDescription = "Close player"
                    )
                }
            }

            // Bottom transport controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                val dur = uiState.durationMs.coerceAtLeast(1L)
                val pos = uiState.currentPositionMs.coerceIn(0L, dur)
                Slider(
                    value = pos.toFloat() / dur.toFloat(),
                    onValueChange = { frac -> controller.seekTo((frac * dur).toLong()) },
                    colors = SliderDefaults.colors(thumbColor = AccentAmber, activeTrackColor = AccentAmber)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "${TimeFormatHelper.formatDuration(pos)} / ${TimeFormatHelper.formatDuration(uiState.durationMs)}",
                            color = TextPrimary,
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp
                        )
                        // Volume control
                        GlassPillIconButton(
                            onClick = { controller.toggleMute() },
                            icon = if (uiState.isMuted || uiState.volumePercent == 0) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = "Mute (M)",
                            size = 30.dp,
                            iconSize = 16.dp
                        )
                        Slider(
                            value = uiState.volumePercent.toFloat() / 150f,
                            onValueChange = { frac -> controller.setVolume((frac * 150f).toInt()) },
                            colors = SliderDefaults.colors(thumbColor = AccentAmber, activeTrackColor = AccentAmber),
                            modifier = Modifier.width(96.dp)
                        )
                        Text(
                            text = "${uiState.volumePercent}%",
                            color = TextSecondary,
                            style = MonoSmall,
                            modifier = Modifier.width(34.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.hasPreviousEpisode) {
                            GlassPillIconButton(
                                onClick = { controller.playPreviousEpisode() },
                                icon = Icons.Default.SkipPrevious,
                                contentDescription = "Previous Episode"
                            )
                        }
                        GlassPillIconButton(
                            onClick = { controller.seekBy(-10_000L) },
                            icon = Icons.Default.Replay10,
                            contentDescription = "Back 10s (←)",
                            tooltip = "Back 10s (←)"
                        )
                        AaxionTooltip(text = "Play / Pause (Space)") {
                            val playCorner by animateDpAsState(
                                targetValue = if (uiState.isPlaying) CornerRadiusSearchPill else CornerRadiusPill,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                label = "desktop_video_play_corner"
                            )
                            val playShape = RoundedCornerShape(playCorner)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(playShape)
                                    .background(accentColor)
                                    .pointerHand()
                                    .clickable { controller.togglePlayPause() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause (Space)",
                                    tint = Color.Black
                                )
                            }
                        }
                        GlassPillIconButton(
                            onClick = { controller.seekBy(10_000L) },
                            icon = Icons.Default.Forward10,
                            contentDescription = "Forward 10s (→)",
                            tooltip = "Forward 10s (→)"
                        )
                        if (uiState.hasNextEpisode) {
                            GlassPillIconButton(
                                onClick = { controller.playNextEpisode() },
                                icon = Icons.Default.SkipNext,
                                contentDescription = "Next Episode"
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPillIconButton(onClick = { showSpeedDialog = true }, icon = Icons.Default.Speed, contentDescription = "Speed")
                        GlassPillIconButton(onClick = { showTrackDialog = true }, icon = Icons.Default.Subtitles, contentDescription = "Tracks")
                        GlassPillIconButton(onClick = { showTrackDialog = true }, icon = Icons.Default.Audiotrack, contentDescription = "Audio")
                    }
                }
            }
        }
    }

    if (showMediaDetailsPopup) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { showMediaDetailsPopup = false }
                )
                .padding(top = 68.dp, start = 24.dp, end = 24.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            DesktopMediaDetailsPopup(
                state = uiState,
                accentColor = accentColor,
                onDismiss = { showMediaDetailsPopup = false }
            )
        }
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = uiState.playbackSpeed,
            onSelectSpeed = {
                controller.setPlaybackSpeed(it)
                showSpeedDialog = false
            },
            onDismiss = { showSpeedDialog = false }
        )
    }
    if (showTrackDialog) {
        TrackSelectionDialog(
            audioTracks = uiState.audioTracks,
            selectedAudioId = uiState.selectedAudioTrackId,
            subtitleTracks = uiState.subtitleTracks,
            selectedSubtitleId = uiState.selectedSubtitleTrackId,
            audioDelayUs = uiState.audioDelayUs,
            subtitleDelayUs = uiState.subtitleDelayUs,
            onSelectAudio = { controller.selectAudioTrack(it) },
            onSelectSubtitle = { controller.selectSubtitleTrack(it) },
            onAdjustAudioDelay = { delta -> controller.adjustAudioDelay(uiState.audioDelayUs + delta) },
            onAdjustSubtitleDelay = { delta -> controller.adjustSubtitleDelay(uiState.subtitleDelayUs + delta) },
            onDismiss = { showTrackDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopMediaDetailsPopup(
    state: com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.VlcPlayerState,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val popupShape = RoundedCornerShape(CornerRadiusModal)
    val omdb = state.omdbItem
    val poster = state.curatedPosterUrl ?: omdb?.posterUrl?.takeIf { omdb.hasPoster }
    val tech = state.technicalDetails

    Box(
        modifier = Modifier
            .widthIn(min = 340.dp, max = 440.dp)
            .clip(popupShape)
            .background(SurfaceModalOled)
            .border(1.dp, GlassBrushes.specularBorder(accentColor), popupShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(0.8.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusSmall)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = "Media Details",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                GlassPillIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = "Close",
                    size = 28.dp,
                    iconSize = 14.dp,
                    tint = TextSlateLight
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (!poster.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(width = 68.dp, height = 100.dp)
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(MediaPosterBg)
                            .border(1.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
                    ) {
                        RemoteImage(
                            url = poster,
                            contentDescription = state.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = state.title,
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 19.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val hasMetaRow = !state.curatedRating.isNullOrBlank() ||
                        !omdb?.year.isNullOrBlank() ||
                        (!omdb?.runtime.isNullOrBlank() && omdb?.runtime != "N/A")
                    if (hasMetaRow) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!state.curatedRating.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(CornerRadiusTiny))
                                        .background(ImdbGold.copy(alpha = 0.16f))
                                        .border(0.6.dp, ImdbGold.copy(alpha = 0.45f), RoundedCornerShape(CornerRadiusTiny))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = state.curatedRating!!,
                                        color = ImdbGold,
                                        fontSize = 9.5.sp,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (!omdb?.year.isNullOrBlank()) {
                                Text(omdb!!.year, color = TextSecondary, fontSize = 11.sp, fontFamily = JetBrainsMono)
                            }
                            if (!omdb?.runtime.isNullOrBlank() && omdb!!.runtime != "N/A") {
                                Text("•", color = TextTertiary, fontSize = 10.sp)
                                Text(omdb!!.runtime, color = TextSecondary, fontSize = 11.sp, fontFamily = ModernSans)
                            }
                        }
                    }

                    if (!omdb?.genre.isNullOrBlank() && omdb!!.genre != "N/A") {
                        Text(
                            text = omdb!!.genre,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = ModernSans,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val chips = listOfNotNull(
                        tech.qualityLabel.takeIf { it.isNotBlank() },
                        tech.videoCodec.takeIf { it.isNotBlank() },
                        tech.fpsText.takeIf { it.isNotBlank() },
                        tech.container.takeIf { it.isNotBlank() }
                    )
                    if (chips.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            chips.forEachIndexed { idx, chip ->
                                val isPrimary = idx == 0 && tech.qualityLabel.isNotBlank()
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(CornerRadiusTiny))
                                        .background(if (isPrimary) accentColor.copy(alpha = 0.16f) else GlassTonalFill)
                                        .border(
                                            0.6.dp,
                                            if (isPrimary) accentColor.copy(alpha = 0.42f) else GlassTonalBorder,
                                            RoundedCornerShape(CornerRadiusTiny)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = chip,
                                        color = if (isPrimary) accentColor else TextSlateLight,
                                        fontSize = 9.5.sp,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!omdb?.plot.isNullOrBlank() && omdb!!.plot != "N/A") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SYNOPSIS",
                        color = TextTertiary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMono,
                        letterSpacing = 0.9.sp,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                        Text(
                            text = omdb!!.plot,
                            color = TextSlateLight,
                            fontSize = 11.5.sp,
                            fontFamily = ModernSans,
                            lineHeight = 16.5.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            val videoDetail = listOfNotNull(
                tech.resolutionText.takeIf { it.isNotBlank() },
                tech.videoCodec.takeIf { it.isNotBlank() },
                tech.fpsText.takeIf { it.isNotBlank() }
            ).joinToString(" · ").ifBlank { "—" }

            val bitrateValue = listOfNotNull(
                tech.avgBitrateText.takeIf { it.isNotBlank() }?.let { "Avg $it" },
                tech.videoBitrateText.takeIf { it.isNotBlank() }?.let { "Video $it" }
            ).joinToString(" · ").ifBlank { "—" }

            val sizeAndFormat = listOfNotNull(
                tech.fileSizeText.takeIf { it.isNotBlank() },
                tech.container.takeIf { it.isNotBlank() }
            ).joinToString(" · ").ifBlank { "—" }

            val audioDetail = listOfNotNull(
                tech.audioCodec.takeIf { it.isNotBlank() },
                tech.audioChannelsText.takeIf { it.isNotBlank() },
                tech.audioSampleRateText.takeIf { it.isNotBlank() },
                tech.audioBitrateText.takeIf { it.isNotBlank() }
            ).joinToString(" · ").ifBlank { "—" }

            val durationText = if (state.durationMs > 0L) TimeFormatHelper.formatDuration(state.durationMs) else "—"
            val playbackSummary = buildString {
                append(durationText)
                if (state.playbackSpeed != 1.0f) append(" · ${state.playbackSpeed}x")
                if (tech.droppedFrames > 0) append(" · ${tech.droppedFrames} dropped")
            }
            val tracksSummary = "${state.audioTracks.size} Audio · ${state.subtitleTracks.size} Sub"

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "STREAM & FILE SPECS",
                    color = TextTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMono,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                    DesktopMediaSpecRow("Video", videoDetail, valueColor = TextPrimary)
                    InsetGlassDivider(startIndent = 12.dp)
                    DesktopMediaSpecRow("Bitrate", bitrateValue, valueColor = accentColor)
                    InsetGlassDivider(startIndent = 12.dp)
                    DesktopMediaSpecRow("Audio", audioDetail)
                    InsetGlassDivider(startIndent = 12.dp)
                    DesktopMediaSpecRow("Size & Format", sizeAndFormat)
                    InsetGlassDivider(startIndent = 12.dp)
                    DesktopMediaSpecRow("Playback", "$playbackSummary · $tracksSummary")
                    if (tech.filename.isNotBlank()) {
                        InsetGlassDivider(startIndent = 12.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "SOURCE FILE",
                                color = TextTertiary,
                                fontSize = 9.sp,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = tech.filename,
                                color = TextSlateLight,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMono,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopMediaSpecRow(
    label: String,
    value: String,
    valueColor: Color = TextSlateLight
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

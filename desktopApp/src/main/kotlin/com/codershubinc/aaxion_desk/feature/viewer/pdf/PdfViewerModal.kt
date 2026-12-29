package com.codershubinc.aaxion_desk.feature.viewer.pdf

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.download.DesktopDownloadManager
import com.codershubinc.aaxion_desk.core.download.DownloadResult
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.codershubinc.aaxion_desk.core.network.buildDownloadUrl
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.InsetGlassDivider
import com.codershubinc.aaxion_desk.ui.components.InsetGroupedGlassCard
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCompact
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextMuted
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

private val NIGHT_INVERT_COLOR_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

/**
 * Built-in Desktop PDF viewer modal powered by Apache PDFBox, styled with the
 * Aaxion Obsidian Flagship Design System. Supports multi-page scrolling, zoom,
 * thumbnail sidebar, cross-page text search (Ctrl+F), AMOLED night mode,
 * password-protected unlock, text copy, download, and share actions.
 */
@Composable
fun PdfViewerModal(
    file: FileItem,
    serverUri: String,
    token: String,
    onShareFile: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val accent = AaxionTheme.accent
    val scope = rememberCoroutineScope()
    val downloadUrl = remember(file.rawPath, serverUri, token) { file.buildDownloadUrl(serverUri, token) }

    var cachedPdfFile by remember(file.rawPath) { mutableStateOf<File?>(null) }
    var session by remember(file.rawPath) { mutableStateOf<PdfDocumentSession?>(null) }
    var isLoading by remember(file.rawPath) { mutableStateOf(true) }
    var downloadProgress by remember(file.rawPath) { mutableFloatStateOf(0f) }
    var needsPassword by remember(file.rawPath) { mutableStateOf(false) }
    var passwordInput by remember(file.rawPath) { mutableStateOf("") }
    var passwordError by remember(file.rawPath) { mutableStateOf<String?>(null) }
    var errorMessage by remember(file.rawPath) { mutableStateOf<String?>(null) }

    var zoomScale by remember(file.rawPath) { mutableFloatStateOf(1f) }
    var isNightMode by remember { mutableStateOf(false) }
    var showSidebar by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchMatches by remember(file.rawPath) { mutableStateOf<List<PdfSearchMatch>>(emptyList()) }
    var activeMatchIdx by remember { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val pageCount = session?.pageCount ?: 0
    val currentPageIndex = listState.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

    fun openFromCachedFile(localFile: File, password: String? = null) {
        when (val outcome = PdfDocumentSession.open(localFile, password)) {
            is PdfDocumentSession.OpenOutcome.Success -> {
                session?.close()
                session = outcome.session
                needsPassword = false
                passwordError = null
                errorMessage = null
            }
            is PdfDocumentSession.OpenOutcome.PasswordRequired -> {
                needsPassword = true
                passwordError = if (password != null) "Incorrect password. Please try again." else null
                errorMessage = null
            }
            is PdfDocumentSession.OpenOutcome.Error -> {
                needsPassword = false
                errorMessage = outcome.message
            }
        }
    }

    LaunchedEffect(downloadUrl) {
        isLoading = true
        downloadProgress = 0f
        errorMessage = null
        needsPassword = false
        session?.close()
        session = null

        withContext(Dispatchers.IO) {
            runCatching {
                val cacheRoot = DesktopAppPaths.cacheDir.resolve("pdf_preview").toFile().apply { mkdirs() }
                val cacheKey = "${file.rawPath}_${file.size}".hashCode().toUInt().toString(16)
                val localFile = File(cacheRoot, "preview_$cacheKey.pdf")

                if (!localFile.exists() || localFile.length() == 0L) {
                    val req = Request.Builder().url(downloadUrl).get().build()
                    HttpClientFactory.apiClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful || res.body == null) {
                            error(
                                com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter.formatOkHttpError(
                                    response = res,
                                    fallbackAction = "download",
                                    fallbackMessage = "Failed to download PDF."
                                )
                            )
                        }
                        val body = res.body!!
                        val total = body.contentLength().coerceAtLeast(0L)
                        var copied = 0L
                        val buf = ByteArray(16 * 1024)
                        body.byteStream().use { input ->
                            FileOutputStream(localFile).use { out ->
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    copied += read
                                    if (total > 0L) {
                                        downloadProgress = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    }
                                }
                            }
                        }
                    }
                }
                cachedPdfFile = localFile
                openFromCachedFile(localFile)
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: "Failed to load PDF document"
            }
        }
        isLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            session?.close()
            session = null
        }
    }

    LaunchedEffect(showSearch) {
        if (showSearch) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(session, searchQuery) {
        val activeSession = session
        if (activeSession == null || searchQuery.isBlank()) {
            searchMatches = emptyList()
            activeMatchIdx = 0
        } else {
            val found = withContext(Dispatchers.Default) { activeSession.search(searchQuery) }
            searchMatches = found
            activeMatchIdx = 0
            if (found.isNotEmpty()) {
                listState.animateScrollToItem(found.first().pageIndex)
            }
        }
    }

    fun jumpToPage(targetIdx: Int) {
        if (pageCount <= 0) return
        val clamped = targetIdx.coerceIn(0, pageCount - 1)
        scope.launch { listState.animateScrollToItem(clamped) }
    }

    fun jumpMatch(delta: Int) {
        if (searchMatches.isEmpty()) return
        val next = (activeMatchIdx + delta).mod(searchMatches.size)
        activeMatchIdx = next
        jumpToPage(searchMatches[next].pageIndex)
    }

    val modalShape = RoundedCornerShape(CornerRadiusModal)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .clip(modalShape)
                .background(SurfaceModalOled)
                .border(1.dp, GlassBrushes.modalTopLitBorder(), modalShape)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val modCtrl = ev.isCtrlPressed || ev.isMetaPressed
                    when {
                        modCtrl && ev.key == Key.F -> {
                            showSearch = true
                            true
                        }
                        modCtrl && (ev.key == Key.Equals || ev.key == Key.NumPadAdd) -> {
                            zoomScale = (zoomScale + 0.25f).coerceAtMost(3.0f)
                            true
                        }
                        modCtrl && (ev.key == Key.Minus || ev.key == Key.NumPadSubtract) -> {
                            zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.5f)
                            true
                        }
                        modCtrl && ev.key == Key.Zero -> {
                            zoomScale = 1f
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
                        !showSearch && ev.key == Key.PageDown -> {
                            jumpToPage(currentPageIndex + 1)
                            true
                        }
                        !showSearch && ev.key == Key.PageUp -> {
                            jumpToPage(currentPageIndex - 1)
                            true
                        }
                        !showSearch && ev.key == Key.MoveHome -> {
                            jumpToPage(0)
                            true
                        }
                        !showSearch && ev.key == Key.MoveEnd -> {
                            jumpToPage(pageCount - 1)
                            true
                        }
                        else -> false
                    }
                }
        ) {
            // 1. Header Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface1)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(AaxionDanger.copy(alpha = 0.16f))
                            .border(0.8.dp, AaxionDanger.copy(alpha = 0.40f), RoundedCornerShape(CornerRadiusSmall))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "PDF",
                            color = AaxionDanger,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontFamily = ModernSans,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = if (pageCount > 0) {
                            "Page ${currentPageIndex + 1} / $pageCount • ${StringFormatters.formatFileSize(file.size)}"
                        } else {
                            StringFormatters.formatFileSize(file.size)
                        }
                        Text(
                            text = meta,
                            color = TextTertiary,
                            style = MonoSmall
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pageCount > 0) {
                        GlassPillIconButton(
                            onClick = { showSidebar = !showSidebar },
                            icon = Icons.AutoMirrored.Filled.ViewSidebar,
                            contentDescription = "Toggle page thumbnails",
                            tooltip = "Page thumbnails",
                            accentHighlight = if (showSidebar) accent else null
                        )

                        GlassPillIconButton(
                            onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.5f) },
                            icon = Icons.Default.ZoomOut,
                            contentDescription = "Zoom out",
                            tooltip = "Zoom out (Ctrl+-)"
                        )
                        GlassTonalButton(
                            text = "${(zoomScale * 100).roundToInt()}%",
                            onClick = { zoomScale = 1f },
                            tooltip = "Reset zoom (Ctrl+0)"
                        )
                        GlassPillIconButton(
                            onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(3.0f) },
                            icon = Icons.Default.ZoomIn,
                            contentDescription = "Zoom in",
                            tooltip = "Zoom in (Ctrl++)"
                        )

                        GlassTonalButton(
                            text = "Night",
                            icon = Icons.Default.DarkMode,
                            accentColor = accent,
                            isPrimary = isNightMode,
                            tooltip = "Toggle dark reading inversion",
                            onClick = { isNightMode = !isNightMode }
                        )

                        GlassPillIconButton(
                            onClick = { showSearch = !showSearch },
                            icon = Icons.Default.Search,
                            contentDescription = "Find in PDF",
                            tooltip = "Find in PDF (Ctrl+F)",
                            accentHighlight = if (showSearch) accent else null
                        )

                        GlassPillIconButton(
                            onClick = {
                                val activeSession = session ?: return@GlassPillIconButton
                                scope.launch {
                                    val text = withContext(Dispatchers.Default) {
                                        activeSession.extractPageText(currentPageIndex)
                                    }
                                    if (text.isNotBlank()) {
                                        DesktopPlatformActions.copyToClipboard(text)
                                        AaxionToast.success("Copied page ${currentPageIndex + 1} text")
                                    } else {
                                        AaxionToast.show("No selectable text on page ${currentPageIndex + 1}")
                                    }
                                }
                            },
                            icon = Icons.Default.ContentCopy,
                            contentDescription = "Copy page text",
                            tooltip = "Copy page ${currentPageIndex + 1} text"
                        )
                    }

                    if (onShareFile != null) {
                        GlassPillIconButton(
                            onClick = onShareFile,
                            icon = Icons.Default.QrCode2,
                            contentDescription = "Share PDF",
                            tooltip = "Share QR & Link",
                            accentHighlight = accent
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
                        contentDescription = "Save PDF as...",
                        tooltip = "Save PDF to disk"
                    )

                    Box {
                        GlassPillIconButton(
                            onClick = { showOverflowMenu = true },
                            icon = Icons.Default.MoreVert,
                            contentDescription = "More PDF options",
                            tooltip = "More options"
                        )
                        GlassContextMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            accentColor = accent
                        ) {
                            if (pageCount > 1) {
                                PdfMenuRow(
                                    text = "First Page",
                                    icon = Icons.Default.VerticalAlignTop,
                                    onClick = {
                                        showOverflowMenu = false
                                        jumpToPage(0)
                                    }
                                )
                                PdfMenuRow(
                                    text = "Last Page ($pageCount)",
                                    icon = Icons.Default.VerticalAlignBottom,
                                    onClick = {
                                        showOverflowMenu = false
                                        jumpToPage(pageCount - 1)
                                    }
                                )
                                GlassMenuDivider()
                            }
                            PdfMenuRow(
                                text = "Open in External Viewer",
                                icon = Icons.AutoMirrored.Filled.Launch,
                                onClick = {
                                    showOverflowMenu = false
                                    DesktopPlatformActions.openUrl(downloadUrl)
                                }
                            )
                            PdfMenuRow(
                                text = "Copy Download Link",
                                icon = Icons.Default.ContentCopy,
                                onClick = {
                                    showOverflowMenu = false
                                    DesktopPlatformActions.copyToClipboard(downloadUrl)
                                    AaxionToast.success("Download link copied")
                                }
                            )
                        }
                    }

                    GlassPillIconButton(
                        onClick = onDismiss,
                        icon = Icons.Default.Close,
                        contentDescription = "Close",
                        tooltip = "Close (Esc)"
                    )
                }
            }

            // 2. Search Bar (Ctrl+F)
            if (showSearch && pageCount > 0) {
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
                            Text("Search text across PDF pages... (Enter next • Esc close)", color = TextTertiary, style = MonoSmall)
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
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                        jumpMatch(1)
                                        true
                                    } else false
                                }
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        val matchSummary = if (searchMatches.isEmpty()) {
                            "0 matches"
                        } else {
                            "Match ${activeMatchIdx + 1}/${searchMatches.size} pages"
                        }
                        Text(
                            text = matchSummary,
                            color = if (searchMatches.isEmpty()) AaxionDanger else accent,
                            style = MonoSmall
                        )
                    }
                    GlassPillIconButton(
                        onClick = { jumpMatch(-1) },
                        icon = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Previous matching page",
                        size = 28.dp,
                        iconSize = 16.dp
                    )
                    GlassPillIconButton(
                        onClick = { jumpMatch(1) },
                        icon = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Next matching page",
                        size = 28.dp,
                        iconSize = 16.dp
                    )
                    GlassPillIconButton(
                        onClick = {
                            showSearch = false
                            searchQuery = ""
                        },
                        icon = Icons.Default.Close,
                        contentDescription = "Close search",
                        size = 28.dp,
                        iconSize = 15.dp
                    )
                }
            }

            HorizontalDivider(color = GlassHairline, thickness = 1.dp)

            // 3. Body Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(AaxionBg)
            ) {
                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.widthIn(max = 320.dp)
                            ) {
                                CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp)
                                Text(
                                    text = "Loading ${file.name}...",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    fontFamily = ModernSans,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (downloadProgress > 0f && downloadProgress < 1f) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgress },
                                        color = accent,
                                        trackColor = GlassTonalFill,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    needsPassword -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            InsetGroupedGlassCard(
                                cornerRadius = CornerRadiusMedium,
                                modifier = Modifier.widthIn(max = 380.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
                                    Text(
                                        text = "Password-Protected PDF",
                                        color = TextPrimary,
                                        fontSize = 15.sp,
                                        fontFamily = ModernSans,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(CornerRadiusSmall))
                                            .background(GlassSurfaceTint)
                                            .border(1.dp, GlassTonalBorder, RoundedCornerShape(CornerRadiusSmall))
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        if (passwordInput.isEmpty()) {
                                            Text("Enter PDF password...", color = TextTertiary, fontSize = 12.5.sp, fontFamily = ModernSans)
                                        }
                                        BasicTextField(
                                            value = passwordInput,
                                            onValueChange = { passwordInput = it },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, fontFamily = JetBrainsMono),
                                            cursorBrush = SolidColor(accent),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (passwordError != null) {
                                        Text(passwordError!!, color = AaxionDanger, fontSize = 11.5.sp, fontFamily = ModernSans)
                                    }
                                    GlassButton(
                                        text = "Unlock Document",
                                        isPrimary = true,
                                        accentColor = accent,
                                        onClick = {
                                            val fileToOpen = cachedPdfFile ?: return@GlassButton
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    openFromCachedFile(fileToOpen, passwordInput)
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    errorMessage != null -> {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AaxionDanger, modifier = Modifier.size(40.dp))
                                Text(
                                    text = errorMessage ?: "Unable to render PDF",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontFamily = ModernSans,
                                    textAlign = TextAlign.Center
                                )
                                GlassTonalButton(
                                    text = "Open in External Viewer",
                                    icon = Icons.AutoMirrored.Filled.Launch,
                                    accentColor = accent,
                                    isPrimary = true,
                                    onClick = { DesktopPlatformActions.openUrl(downloadUrl) }
                                )
                            }
                        }
                    }

                    session != null && pageCount > 0 -> {
                        val activeSession = session!!
                        val matchedPages = remember(searchMatches) { searchMatches.map { it.pageIndex }.toSet() }
                        val renderDpi = remember(zoomScale) {
                            (144f * zoomScale.coerceIn(0.75f, 1.5f)).roundToInt()
                        }

                        Row(modifier = Modifier.fillMaxSize()) {
                            // Optional Thumbnail Rail
                            AnimatedVisibility(
                                visible = showSidebar,
                                enter = expandHorizontally() + fadeIn(),
                                exit = shrinkHorizontally() + fadeOut()
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .width(172.dp)
                                        .fillMaxHeight()
                                        .background(Surface1)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(count = pageCount, key = { "thumb_$it" }) { idx ->
                                        PdfThumbnailItem(
                                            session = activeSession,
                                            pageIndex = idx,
                                            isCurrent = idx == currentPageIndex,
                                            isMatch = idx in matchedPages,
                                            isNightMode = isNightMode,
                                            accentColor = accent,
                                            onClick = { jumpToPage(idx) }
                                        )
                                    }
                                }
                            }

                            if (showSidebar) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(1.dp)
                                        .background(GlassHairline)
                                )
                            }

                            // Main Scrollable Document Pages
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .pointerInput(file.rawPath) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.type == PointerEventType.Scroll && event.keyboardModifiers.isCtrlPressed) {
                                                    val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                                    if (scrollY != 0f) {
                                                        val factor = if (scrollY < 0f) 1.12f else 0.89f
                                                        zoomScale = (zoomScale * factor).coerceIn(0.5f, 3.0f)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    .horizontalScroll(rememberScrollState()),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                val targetPageWidth = (780f * zoomScale).dp
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .width(targetPageWidth)
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(top = 18.dp, bottom = 74.dp, start = 16.dp, end = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    items(count = pageCount, key = { "page_$it" }) { pageIdx ->
                                        PdfPageCard(
                                            session = activeSession,
                                            pageIndex = pageIdx,
                                            renderDpi = renderDpi,
                                            isNightMode = isNightMode,
                                            isSearchMatch = pageIdx in matchedPages,
                                            accentColor = accent
                                        )
                                    }
                                }
                            }
                        }

                        // Floating Bottom Page Navigation Capsule
                        if (pageCount > 1) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceModalOled.copy(alpha = 0.94f))
                                    .border(1.dp, GlassBrushes.modalTopLitBorder(), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassPillIconButton(
                                    onClick = { jumpToPage(currentPageIndex - 1) },
                                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous page",
                                    size = 28.dp,
                                    iconSize = 16.dp
                                )
                                Text(
                                    text = "Page ${currentPageIndex + 1} / $pageCount",
                                    color = TextPrimary,
                                    fontSize = 11.5.sp,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                GlassPillIconButton(
                                    onClick = { jumpToPage(currentPageIndex + 1) },
                                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next page",
                                    size = 28.dp,
                                    iconSize = 16.dp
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
private fun PdfPageCard(
    session: PdfDocumentSession,
    pageIndex: Int,
    renderDpi: Int,
    isNightMode: Boolean,
    isSearchMatch: Boolean,
    accentColor: Color
) {
    val aspectRatio = remember(session, pageIndex) { session.getPageAspectRatio(pageIndex) }
    var bitmap by remember(session, pageIndex, renderDpi) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(session, pageIndex, renderDpi) {
        bitmap = withContext(Dispatchers.Default) {
            runCatching { session.renderPage(pageIndex, renderDpi) }.getOrNull()
        }
    }

    val shape = RoundedCornerShape(CornerRadiusCompact)
    val borderColor = if (isSearchMatch) accentColor else GlassHairline

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(if (isNightMode) AaxionBg else TextPrimary)
            .border(if (isSearchMatch) 1.5.dp else 1.dp, borderColor, shape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                colorFilter = if (isNightMode) NIGHT_INVERT_COLOR_FILTER else null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                color = if (isNightMode) accentColor else TextMuted,
                strokeWidth = 2.dp,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun PdfThumbnailItem(
    session: PdfDocumentSession,
    pageIndex: Int,
    isCurrent: Boolean,
    isMatch: Boolean,
    isNightMode: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val aspectRatio = remember(session, pageIndex) { session.getPageAspectRatio(pageIndex) }
    var thumb by remember(session, pageIndex) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(session, pageIndex) {
        thumb = withContext(Dispatchers.Default) {
            runCatching { session.renderThumbnail(pageIndex) }.getOrNull()
        }
    }

    val shape = RoundedCornerShape(CornerRadiusSmall)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isCurrent) accentColor.copy(alpha = 0.14f) else GlassSurfaceTint)
            .border(
                width = if (isCurrent || isMatch) 1.2.dp else 0.8.dp,
                color = when {
                    isCurrent -> accentColor
                    isMatch -> accentColor.copy(alpha = 0.55f)
                    else -> GlassHairline
                },
                shape = shape
            )
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(RoundedCornerShape(CornerRadiusCompact))
                .background(if (isNightMode) AaxionBg else TextPrimary),
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!,
                    contentDescription = "Thumbnail page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    colorFilter = if (isNightMode) NIGHT_INVERT_COLOR_FILTER else null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Text(
            text = "Page ${pageIndex + 1}",
            color = if (isCurrent) accentColor else TextSecondary,
            fontSize = 10.sp,
            fontFamily = JetBrainsMono,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun PdfMenuRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSlateLight,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            color = TextPrimary,
            fontSize = 12.5.sp,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Medium
        )
    }
}

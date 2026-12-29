package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.NetworkGlobalState
import com.codershubinc.aaxion_desk.core.network.buildDownloadUrl
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.core.download.DesktopDownloadManager
import com.codershubinc.aaxion_desk.core.download.DownloadResult
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.feature.drive.DriveViewModel
import com.codershubinc.aaxion_desk.feature.drive.modals.CreateFolderModal
import com.codershubinc.aaxion_desk.feature.drive.modals.FileActionModal
import com.codershubinc.aaxion_desk.feature.drive.modals.FileShareModal
import com.codershubinc.aaxion_desk.feature.viewer.CodeAndTextViewerModal
import com.codershubinc.aaxion_desk.feature.viewer.ImageViewerModal
import com.codershubinc.aaxion_desk.feature.viewer.pdf.PdfViewerModal
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextMuted
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.launch
import java.net.URI
import java.nio.file.Files
import java.nio.file.Paths

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun DriveFilesView(
    viewModel: DriveViewModel,
    serverUri: String,
    token: String,
    videoCacheDb: VideoMetadataCacheDb,
    watchLibraryManager: WatchLibraryManager,
    posterCache: PosterCacheManager,
    videoController: VideoPlayerController,
    musicController: MusicPlayerController,
    networkState: NetworkGlobalState = NetworkGlobalState(),
    preferencesStore: PreferencesStore? = null,
    onSaveTunnelUri: (String) -> Unit = { raw -> preferencesStore?.setTunnelServerUri(raw) },
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    openSelectedTrigger: Int = 0,
    editPathTrigger: Int = 0,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    onPathEditFocusChanged: (Boolean) -> Unit = {},
    onOverlayOpenChanged: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val dirTypesMap by viewModel.mediaDirectoryManager.directoryTypes.collectAsState()
    val omdbMap by viewModel.omdbCacheDb.cachedItems.collectAsState()

    var showCreateFolder by remember { mutableStateOf(false) }
    var actionModalFile by remember { mutableStateOf<FileItem?>(null) }
    var shareModalFile by remember { mutableStateOf<FileItem?>(null) }
    var contextMenuFilePath by remember { mutableStateOf<String?>(null) }
    var viewingCodeFile by remember { mutableStateOf<FileItem?>(null) }
    var viewingImageFile by remember { mutableStateOf<FileItem?>(null) }
    var viewingPdfFile by remember { mutableStateOf<FileItem?>(null) }
    var hoveredFile by remember(uiState.currentPath) { mutableStateOf<FileItem?>(null) }
    var isDragHovering by remember { mutableStateOf(false) }
    val accent = AaxionTheme.accent

    val hasOpenOverlay = showCreateFolder ||
        actionModalFile != null ||
        shareModalFile != null ||
        contextMenuFilePath != null ||
        viewingCodeFile != null ||
        viewingImageFile != null ||
        viewingPdfFile != null
    LaunchedEffect(hasOpenOverlay) {
        onOverlayOpenChanged(hasOpenOverlay)
    }
    DisposableEffect(Unit) {
        onDispose {
            onSearchFocusChanged(false)
            onOverlayOpenChanged(false)
        }
    }

    val dropTarget = remember(viewModel) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isDragHovering = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isDragHovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isDragHovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDragHovering = false
                val data = event.dragData() as? DragData.FilesList ?: return false
                val droppedPaths = data.readFiles().mapNotNull { raw ->
                    runCatching {
                        if (raw.startsWith("file:", ignoreCase = true)) Paths.get(URI(raw)) else Paths.get(raw)
                    }.getOrNull()?.takeIf { Files.isRegularFile(it) }
                }
                if (droppedPaths.isEmpty()) return false
                viewModel.enqueueUploads(droppedPaths)
                AaxionToast.show("Queued ${droppedPaths.size} dropped file${if (droppedPaths.size > 1) "s" else ""}")
                return true
            }
        }
    }

    LaunchedEffect(serverUri) {
        viewModel.ensureInitialized(serverUri)
    }

    fun playVideoFile(file: FileItem, resume: Boolean) {
        val isSeries = uiState.currentDirectoryMediaType == DirectoryMediaType.SERIES
        val parsed = MediaTitleParser.parse(file.name, isSeriesHint = isSeries)
        val cachedOmdb = viewModel.omdbCacheDb.getForMedia(parsed, file.rawPath)
        val siblingVideos = uiState.files.filter { !it.isDir && it.isVideo }
        val siblingSubtitles = uiState.files.filter { !it.isDir && it.extension in VideoPlayerController.SUBTITLE_EXTS }
        videoController.playVideo(
            file = file,
            streamUrl = file.buildStreamUrl(serverUri, token),
            title = parsed.getFormattedTitle(cachedOmdb?.title),
            resume = resume,
            isSeries = isSeries || parsed.isSeries,
            season = parsed.seasonNumber,
            episode = parsed.episodeNumber,
            siblingVideos = siblingVideos,
            siblingSubtitles = siblingSubtitles,
            streamUrlProvider = { it.buildStreamUrl(serverUri, token) }
        )
    }

    fun playAudioFile(file: FileItem) {
        val audioSiblings = uiState.filteredFiles.filter { !it.isDir && it.isAudio }
        if (audioSiblings.size > 1) {
            val queue = audioSiblings.map { item ->
                AudioQueueItem(
                    title = item.nameWithoutExtension.ifBlank { item.name },
                    subtitle = StringFormatters.formatFileSize(item.size),
                    streamUrl = item.buildStreamUrl(serverUri, token),
                    rawPath = item.rawPath,
                    fileSize = item.size,
                    isLibraryTrack = false
                )
            }
            val startIndex = audioSiblings.indexOfFirst { it.rawPath == file.rawPath }.coerceAtLeast(0)
            musicController.playQueue(items = queue, startIndex = startIndex, shuffle = false, queueLabel = "Drive Audio")
        } else {
            musicController.playTrack(
                title = file.nameWithoutExtension.ifBlank { file.name },
                streamUrl = file.buildStreamUrl(serverUri, token),
                rawPath = file.rawPath,
                subtitle = StringFormatters.formatFileSize(file.size),
                fileSize = file.size,
                isLibraryTrack = false,
                queueLabel = "Drive Audio"
            )
        }
    }

    fun openFile(file: FileItem) {
        when {
            file.isDir -> viewModel.navigateTo(file.rawPath)
            file.isVideo -> playVideoFile(file, resume = true)
            file.isAudio -> playAudioFile(file)
            file.isImage -> viewingImageFile = file
            file.extension.equals("pdf", ignoreCase = true) -> viewingPdfFile = file
            file.extension in setOf("kt", "java", "py", "ts", "js", "rs", "go", "json", "yaml", "yml", "xml", "md", "txt", "log", "sh", "c", "cpp", "h", "html", "css", "sql") ||
                file.name.lowercase() in FileItem.CODE_FILENAMES || file.name.lowercase() in FileItem.DOC_FILENAMES -> {
                viewingCodeFile = file
            }
            else -> actionModalFile = file
        }
    }

    @Composable
    fun renderContextPopup(file: FileItem) {
        val isExpanded = contextMenuFilePath == file.rawPath
        val explicitType = remember(dirTypesMap, file.rawPath, file.isDir) {
            if (file.isDir) viewModel.mediaDirectoryManager.getExplicitType(file.rawPath) else DirectoryMediaType.NONE
        }
        val videoProgress = remember(file.rawPath, isExpanded) {
            if (isExpanded && file.isVideo) videoCacheDb.get(file.rawPath) else null
        }
        FileContextMenuPopup(
            file = file,
            expanded = isExpanded,
            isSelected = file.rawPath in uiState.selectedPaths,
            explicitDirType = explicitType,
            videoProgress = videoProgress,
            onDismissRequest = { if (contextMenuFilePath == file.rawPath) contextMenuFilePath = null },
            onToggleSelect = { viewModel.toggleItemSelection(file.rawPath) },
            onOpen = { openFile(file) },
            onPlayVideo = { resume -> playVideoFile(file, resume) },
            onPlayAudio = { playAudioFile(file) },
            onOpenExternal = { DesktopPlatformActions.openUrl(file.buildStreamUrl(serverUri, token)) },
            onDownload = {
                val dest = DesktopPlatformActions.pickDownloadDestination(file.name)
                if (dest != null) {
                    AaxionToast.show("Downloading ${file.name}...")
                    val downloadUrl = file.buildDownloadUrl(serverUri, token)
                    scope.launch {
                        when (val res = DesktopDownloadManager.downloadToFile(downloadUrl, dest)) {
                            is DownloadResult.Success -> AaxionToast.success("Saved ${res.savedPath.fileName}")
                            is DownloadResult.Error -> AaxionToast.error(res.message)
                        }
                    }
                }
            },
            onCopyStreamUrl = {
                DesktopPlatformActions.copyToClipboard(file.buildStreamUrl(serverUri, token))
                AaxionToast.success("Stream URL copied")
            },
            onCopyPath = {
                DesktopPlatformActions.copyToClipboard(file.rawPath)
                AaxionToast.success("Path copied")
            },
            onSetDirectoryType = { type ->
                viewModel.setDirectoryMediaType(file.rawPath, type)
                val label = when (type) {
                    DirectoryMediaType.MOVIES -> "Movies"
                    DirectoryMediaType.SERIES -> "TV Series"
                    DirectoryMediaType.NONE -> "Standard Folder"
                }
                AaxionToast.success("Marked as $label")
            },
            onOpenDetailsModal = { actionModalFile = file },
            onRefreshImdb = if (file.isVideo) {
                {
                    val isSeries = uiState.currentDirectoryMediaType == DirectoryMediaType.SERIES
                    AaxionToast.show("Refreshing IMDb cache for ${file.name}...")
                    scope.launch {
                        val res = viewModel.omdbClient.fetchMovieMetadataResult(
                            fileName = file.name,
                            rawPath = file.rawPath,
                            isSeries = isSeries,
                            forceRefresh = true
                        )
                        when (res) {
                            is com.codershubinc.aaxion_desk.core.network.ServerImdbResult.Success ->
                                AaxionToast.success("Matched: ${res.item.title}")
                            else ->
                                AaxionToast.error(res.errorMessageOrNull ?: "IMDb match failed")
                        }
                    }
                }
            } else null,
            onShareFile = if (!file.isDir) { { shareModalFile = file } } else null
        )
    }

    LaunchedEffect(openSelectedTrigger) {
        if (openSelectedTrigger > 0) {
            val targetPath = uiState.selectedPaths.singleOrNull()
            val targetFile = uiState.filteredFiles.firstOrNull { it.rawPath == targetPath }
            if (targetFile != null) {
                openFile(targetFile)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event -> event.dragData() is DragData.FilesList },
                target = dropTarget
            )
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DriveTopBar(
            uiState = uiState,
            onNavigate = { viewModel.navigateTo(it) },
            onNavigateUp = { viewModel.navigateUp() },
            onNavigateBack = { viewModel.navigateBack() },
            onNavigateForward = { viewModel.navigateForward() },
            onRefresh = { viewModel.refresh() },
            onToggleViewMode = { viewModel.toggleViewMode() },
            onSearchQueryChange = { viewModel.setSearchQuery(it) },
            onSelectCategory = { viewModel.setCategory(it) },
            onSelectSortField = { viewModel.setSort(it) },
            onToggleSortDirection = { viewModel.toggleSortDirection() },
            onNewFolder = { showCreateFolder = true },
            onUploadFiles = {
                val picked = DesktopPlatformActions.pickFilesForUpload()
                if (picked.isNotEmpty()) {
                    viewModel.enqueueUploads(picked)
                    AaxionToast.show("Queued ${picked.size} file${if (picked.size > 1) "s" else ""} for upload")
                }
            },
            onToggleSelectMode = { viewModel.toggleMultiSelectMode() },
            searchFocusRequester = searchFocusRequester,
            editPathTrigger = editPathTrigger,
            onSearchFocusChanged = onSearchFocusChanged,
            onPathEditFocusChanged = onPathEditFocusChanged
        )

        PulseRefreshBar(isRefreshing = uiState.isLoading)

        val currentUiState by rememberUpdatedState(uiState)
        val density = LocalDensity.current
        val gridState = rememberLazyGridState()
        val listState = rememberLazyListState()
        var containerRootOffset by remember { mutableStateOf(Offset.Zero) }
        val itemBoundsInRoot = remember(uiState.currentPath, uiState.isGridView) {
            mutableStateMapOf<String, Rect>()
        }
        var marqueeRect by remember(uiState.currentPath, uiState.isGridView) { mutableStateOf<Rect?>(null) }

        LaunchedEffect(uiState.selectionFocusPath, uiState.isGridView, uiState.filteredFiles.size) {
            val focusPath = uiState.selectionFocusPath ?: return@LaunchedEffect
            val idx = uiState.filteredFiles.indexOfFirst { it.rawPath == focusPath }
            if (idx < 0) return@LaunchedEffect
            if (uiState.isGridView) {
                val visible = gridState.layoutInfo.visibleItemsInfo
                if (visible.isNotEmpty()) {
                    val first = visible.first().index
                    val last = visible.last().index
                    if (idx < first || idx > last) {
                        gridState.animateScrollToItem(idx)
                    }
                }
            } else {
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isNotEmpty()) {
                    val first = visible.first().index
                    val last = visible.last().index
                    if (idx < first || idx > last) {
                        listState.animateScrollToItem(idx)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { containerRootOffset = it.positionInRoot() }
                .pointerInput(uiState.currentPath, uiState.isGridView) {
                    awaitEachGesture {
                        val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                        val downChange = downEvent.changes.firstOrNull() ?: return@awaitEachGesture
                        if (downEvent.type != PointerEventType.Press || !downEvent.buttons.isPrimaryPressed) {
                            return@awaitEachGesture
                        }
                        val startPos = downChange.position
                        val ctrlPressed = downEvent.keyboardModifiers.isCtrlPressed || downEvent.keyboardModifiers.isMetaPressed
                        val shiftPressed = downEvent.keyboardModifiers.isShiftPressed
                        var baseSelection: Set<String> = emptySet()
                        var isMarqueeDragging = false

                        while (true) {
                            val moveOrUp = awaitPointerEvent(PointerEventPass.Initial)
                            val change = moveOrUp.changes.firstOrNull { it.id == downChange.id } ?: moveOrUp.changes.firstOrNull()
                            val released = change == null || !change.pressed || moveOrUp.type == PointerEventType.Release || !moveOrUp.buttons.isPrimaryPressed
                            if (released) {
                                if (isMarqueeDragging) {
                                    change?.consume()
                                    marqueeRect = null
                                } else if (!ctrlPressed && !shiftPressed && change != null) {
                                    val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                                    val finalChange = finalEvent.changes.firstOrNull { it.id == change.id } ?: finalEvent.changes.firstOrNull()
                                    if (finalChange != null && !finalChange.isConsumed &&
                                        (currentUiState.selectedPaths.isNotEmpty() || currentUiState.isMultiSelectActive)
                                    ) {
                                        viewModel.clearSelection()
                                    }
                                }
                                break
                            }

                            val currentPos = change.position
                            if (!isMarqueeDragging && (currentPos - startPos).getDistance() > 10f) {
                                isMarqueeDragging = true
                                baseSelection = if (ctrlPressed || shiftPressed) currentUiState.selectedPaths else emptySet()
                            }

                            if (isMarqueeDragging) {
                                change.consume()
                                val clampedX = currentPos.x.coerceIn(0f, size.width.toFloat())
                                val clampedY = currentPos.y.coerceIn(0f, size.height.toFloat())
                                val box = Rect(
                                    left = minOf(startPos.x, clampedX),
                                    top = minOf(startPos.y, clampedY),
                                    right = maxOf(startPos.x, clampedX),
                                    bottom = maxOf(startPos.y, clampedY)
                                )
                                marqueeRect = box
                                val intersecting = itemBoundsInRoot.entries.mapNotNull { (path, rootRect) ->
                                    val localRect = rootRect.translate(-containerRootOffset.x, -containerRootOffset.y)
                                    if (localRect.overlaps(box)) path else null
                                }
                                viewModel.setMultiSelection(baseSelection + intersecting)
                            }
                        }
                    }
                }
        ) {
            when {
                uiState.errorMessage != null && uiState.files.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(uiState.errorMessage!!, color = AaxionDanger, fontSize = 13.5.sp)
                            GlassTonalButton(text = "Retry", accentColor = AaxionTheme.accent, isPrimary = true, onClick = { viewModel.refresh() })
                        }
                    }
                }
                !uiState.isLoading && uiState.filteredFiles.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = TextMuted, modifier = Modifier.size(52.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (uiState.searchQuery.isNotBlank()) "No files match '${uiState.searchQuery}'" else "Folder is empty",
                                color = TextSecondary,
                                fontSize = 13.5.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Drag and drop files here to upload",
                                color = TextTertiary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
                uiState.isGridView -> {
                    val isMediaPosterGrid = remember(uiState.currentDirectoryMediaType, uiState.filteredFiles) {
                        uiState.currentDirectoryMediaType != DirectoryMediaType.NONE || uiState.filteredFiles.any { it.isVideo }
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 128.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                val spacingPx = with(density) { 12.dp.roundToPx() }
                                val minSizePx = with(density) { 128.dp.roundToPx() }
                                val cols = maxOf((coords.size.width + spacingPx) / (minSizePx + spacingPx), 1)
                                viewModel.setGridColumnCount(cols)
                            },
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(uiState.filteredFiles, key = { it.rawPath }) { file ->
                            FileGridItem(
                                file = file,
                                baseUrl = serverUri,
                                token = token,
                                dirTypesMap = dirTypesMap,
                                omdbMap = omdbMap,
                                mediaDirectoryManager = viewModel.mediaDirectoryManager,
                                omdbCacheDb = viewModel.omdbCacheDb,
                                posterCache = posterCache,
                                isMediaPosterGrid = isMediaPosterGrid,
                                isSelected = file.rawPath in uiState.selectedPaths,
                                isSelectionMode = uiState.isMultiSelectActive,
                                isMenuOpen = contextMenuFilePath == file.rawPath,
                                doubleClickToOpen = uiState.doubleClickToOpen,
                                onOpen = { openFile(file) },
                                onSelectSingle = { viewModel.selectSingle(file.rawPath) },
                                onToggleSelect = { viewModel.toggleItemSelection(file.rawPath) },
                                onRangeSelect = { viewModel.selectRangeTo(file.rawPath) },
                                onHoverChanged = { hovered ->
                                    if (hovered) hoveredFile = file
                                    else if (hoveredFile?.rawPath == file.rawPath) hoveredFile = null
                                },
                                onBoundsChanged = { rect ->
                                    if (rect != null) itemBoundsInRoot[file.rawPath] = rect
                                    else itemBoundsInRoot.remove(file.rawPath)
                                },
                                onOpenMenu = { contextMenuFilePath = file.rawPath },
                                menuContent = { renderContextPopup(file) }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(uiState.filteredFiles, key = { it.rawPath }) { file ->
                            FileListItem(
                                file = file,
                                baseUrl = serverUri,
                                token = token,
                                isSelected = file.rawPath in uiState.selectedPaths,
                                isSelectionMode = uiState.isMultiSelectActive,
                                isMenuOpen = contextMenuFilePath == file.rawPath,
                                doubleClickToOpen = uiState.doubleClickToOpen,
                                onOpen = { openFile(file) },
                                onSelectSingle = { viewModel.selectSingle(file.rawPath) },
                                onToggleSelect = { viewModel.toggleItemSelection(file.rawPath) },
                                onRangeSelect = { viewModel.selectRangeTo(file.rawPath) },
                                onHoverChanged = { hovered ->
                                    if (hovered) hoveredFile = file
                                    else if (hoveredFile?.rawPath == file.rawPath) hoveredFile = null
                                },
                                onBoundsChanged = { rect ->
                                    if (rect != null) itemBoundsInRoot[file.rawPath] = rect
                                    else itemBoundsInRoot.remove(file.rawPath)
                                },
                                onOpenMenu = { contextMenuFilePath = file.rawPath },
                                menuContent = { renderContextPopup(file) }
                            )
                        }
                    }
                }
            }

            marqueeRect?.let { box ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    val topLeft = Offset(box.left, box.top)
                    val boxSize = Size(box.width, box.height)
                    drawRoundRect(
                        color = accent.copy(alpha = 0.14f),
                        topLeft = topLeft,
                        size = boxSize,
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = accent.copy(alpha = 0.85f),
                        topLeft = topLeft,
                        size = boxSize,
                        cornerRadius = radius,
                        style = Stroke(width = 1.25.dp.toPx())
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = hoveredFile != null && !uiState.isLoading,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                hoveredFile?.let { file ->
                    val hoveredDirType = remember(dirTypesMap, file.rawPath, file.isDir) {
                        if (file.isDir) viewModel.mediaDirectoryManager.resolveDirectoryType(file.rawPath) else DirectoryMediaType.NONE
                    }
                    HoverFileInfoPill(
                        file = file,
                        dirType = hoveredDirType
                    )
                }
            }
        }

        AnimatedVisibility(visible = uiState.isMultiSelectActive) {
            val selectedItems = remember(uiState.filteredFiles, uiState.selectedPaths) {
                uiState.filteredFiles.filter { it.rawPath in uiState.selectedPaths }
            }
            DriveMultiSelectBar(
                selectedFiles = selectedItems,
                totalVisibleCount = uiState.filteredFiles.size,
                onClearSelection = { viewModel.clearSelection() },
                onSelectAll = { viewModel.selectAllFiltered() },
                onDownloadSelected = { downloadable ->
                    val targetDir = DesktopPlatformActions.pickDownloadDirectory() ?: return@DriveMultiSelectBar
                    val itemsToDownload = downloadable.toList()
                    viewModel.clearSelection()
                    AaxionToast.show("Downloading ${itemsToDownload.size} file${if (itemsToDownload.size == 1) "" else "s"}...")
                    scope.launch {
                        var okCount = 0
                        var failCount = 0
                        for (item in itemsToDownload) {
                            val dest = DesktopPlatformActions.resolveUniqueDestination(targetDir, item.name)
                            val url = item.buildDownloadUrl(serverUri, token)
                            when (DesktopDownloadManager.downloadToFile(url, dest)) {
                                is DownloadResult.Success -> okCount++
                                is DownloadResult.Error -> failCount++
                            }
                        }
                        if (failCount == 0) {
                            AaxionToast.success("Saved $okCount file${if (okCount == 1) "" else "s"} to ${targetDir.fileName ?: targetDir}")
                        } else {
                            AaxionToast.error("Downloaded $okCount, failed $failCount")
                        }
                    }
                },
                onCopyPaths = { items ->
                    DesktopPlatformActions.copyToClipboard(items.joinToString("\n") { it.rawPath })
                    AaxionToast.success("Copied ${items.size} path${if (items.size == 1) "" else "s"}")
                },
                onSetFoldersType = { dirs, type ->
                    dirs.forEach { viewModel.setDirectoryMediaType(it.rawPath, type) }
                    val label = when (type) {
                        DirectoryMediaType.SERIES -> "TV Series"
                        DirectoryMediaType.MOVIES -> "Movies"
                        DirectoryMediaType.NONE -> "Normal"
                    }
                    AaxionToast.success("Marked ${dirs.size} folder${if (dirs.size == 1) "" else "s"} as $label")
                },
                onOpenSingleDetails = { actionModalFile = it }
            )
        }
        }

        if (isDragHovering) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(CornerRadiusMedium))
                    .background(SurfaceModalOled.copy(alpha = 0.88f))
                    .border(2.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(CornerRadiusMedium))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = accent, modifier = Modifier.size(44.dp))
                    Text(
                        text = "Drop files to upload to ${uiState.currentPath}",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showCreateFolder) {
        CreateFolderModal(
            onConfirm = { name ->
                scope.launch {
                    val errorMessage = viewModel.createDirectory(name)
                    if (errorMessage == null) AaxionToast.success("Created '$name'") else AaxionToast.error(errorMessage)
                }
            },
            onDismiss = { showCreateFolder = false }
        )
    }

    actionModalFile?.let { file ->
        FileActionModal(
            file = file,
            baseUrl = serverUri,
            token = token,
            mediaDirectoryManager = viewModel.mediaDirectoryManager,
            omdbCacheDb = viewModel.omdbCacheDb,
            omdbClient = viewModel.omdbClient,
            videoCacheDb = videoCacheDb,
            watchLibraryManager = watchLibraryManager,
            posterCache = posterCache,
            onSetDirectoryType = { type -> viewModel.setDirectoryMediaType(file.rawPath, type) },
            onPlayVideo = { resume -> playVideoFile(file, resume) },
            onPlayAudio = { playAudioFile(file) },
            onOpen = { openFile(file) },
            onOpenAsCode = if (!file.isDir) { { viewingCodeFile = file } } else null,
            onShareFile = if (!file.isDir) { { shareModalFile = file } } else null,
            onDismiss = { actionModalFile = null }
        )
    }

    shareModalFile?.let { file ->
        val prefsState = preferencesStore?.preferences?.collectAsState()?.value
        val savedTunnel = prefsState?.tunnelServerUri?.ifBlank { networkState.tunnelUri } ?: networkState.tunnelUri
        FileShareModal(
            file = file,
            activeServerUri = serverUri,
            token = token,
            configuredTunnelUri = savedTunnel,
            checkedEndpoints = networkState.checkedEndpoints,
            discoveredServers = networkState.discoveredServers,
            savedServers = prefsState?.savedServers.orEmpty(),
            onSaveTunnelUri = onSaveTunnelUri,
            onDismiss = { shareModalFile = null }
        )
    }

    viewingCodeFile?.let { file ->
        CodeAndTextViewerModal(file = file, serverUri = serverUri, token = token, onDismiss = { viewingCodeFile = null })
    }
    viewingImageFile?.let { file ->
        ImageViewerModal(file = file, serverUri = serverUri, token = token, onDismiss = { viewingImageFile = null })
    }
    viewingPdfFile?.let { file ->
        PdfViewerModal(
            file = file,
            serverUri = serverUri,
            token = token,
            onShareFile = { shareModalFile = file },
            onDismiss = { viewingPdfFile = null }
        )
    }
}

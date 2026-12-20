package com.codershubinc.aaxion_desk.feature.drive.fileactions

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryMediaStatus
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryResult
import com.codershubinc.aaxion_desk.ui.components.FileVisualStyle
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.ParsedMediaInfo
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.OmdbSearchResult
import com.codershubinc.aaxion_desk.core.network.buildImageViewUrl
import com.codershubinc.aaxion_desk.core.network.buildThumbUrl
import com.codershubinc.aaxion_desk.core.download.DesktopDownloadManager
import com.codershubinc.aaxion_desk.core.download.DownloadResult
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.feature.drive.components.FolderTypeSubmenuPopup
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.ActionCardDivider
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.FileIconBadge
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusChip

@Composable
fun ModalActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    isMonospace: Boolean = false,
    isPrimaryHighlight: Boolean = false,
    onClick: () -> Unit,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (isPrimaryHighlight) accentColor.copy(alpha = 0.16f) else GlassTonalFill)
                .border(
                    width = 1.dp,
                    color = if (isPrimaryHighlight) accentColor.copy(alpha = 0.35f) else GlassTonalBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = TextPrimary, fontSize = 13.sp, fontFamily = ModernSans, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (isMonospace) TextSecondary else TextTertiary,
                fontSize = if (isMonospace) 10.5.sp else 11.sp,
                fontFamily = if (isMonospace) JetBrainsMono else ModernSans,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}

@Composable
fun FileModalHeader(
    file: FileItem,
    baseUrl: String,
    token: String,
    cachedOmdb: OmdbMediaItem?,
    parsedMedia: ParsedMediaInfo?,
    fileStyle: FileVisualStyle,
    posterCache: PosterCacheManager
) {
    val hasPoster = cachedOmdb != null && cachedOmdb.hasPoster
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (hasPoster) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(CornerRadiusChip))
                    .background(Surface2)
                    .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusChip))
            ) {
                RemoteImage(
                    url = cachedOmdb!!.posterUrl,
                    contentDescription = cachedOmdb.title,
                    posterCache = posterCache,
                    svgMaxSizePx = 160,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else if (file.isImage) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(CornerRadiusChip))
                    .background(Surface2)
                    .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusChip))
            ) {
                RemoteImage(
                    url = if (file.extension == "svg") file.buildImageViewUrl(baseUrl, token) else file.buildThumbUrl(baseUrl, token),
                    contentDescription = file.name,
                    svgMaxSizePx = 160,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            FileIconBadge(fileStyle = fileStyle, size = 44.dp, iconSize = 22.dp)
        }

        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            val headline = parsedMedia?.getFormattedTitle(cachedOmdb?.title)
                ?: cachedOmdb?.title?.takeIf { it.isNotBlank() }
                ?: file.name
            Text(headline, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = buildList {
                if (file.isDir) add("Directory") else add(StringFormatters.formatFileSize(file.size))
                val rating = cachedOmdb?.rating?.trim().orEmpty()
                if (rating.isNotEmpty() && !rating.equals("N/A", ignoreCase = true)) add("★ $rating")
            }.joinToString(" • ")
            Text(meta, color = if (meta.contains("★")) AccentAmber else TextSecondary, fontSize = 11.5.sp)
        }
    }
}

@Composable
fun VideoActionSection(
    file: FileItem,
    streamUrl: String,
    videoProgress: VideoPlaybackMeta?,
    cachedOmdb: OmdbMediaItem?,
    parsedMedia: ParsedMediaInfo?,
    resolvedDirType: DirectoryMediaType,
    omdbClient: OmdbClient,
    watchLibraryManager: WatchLibraryManager,
    onOmdbUpdated: (OmdbMediaItem?) -> Unit,
    onPlayVideo: (resume: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val hasResume = videoProgress != null && videoProgress.positionMs >= 5000L
    val isSeries = resolvedDirType == DirectoryMediaType.SERIES || parsedMedia?.isSeries == true

    ActionSectionCard {
        if (hasResume) {
            ModalActionItem(
                icon = Icons.Default.PlayArrow,
                title = "Resume Video (${videoProgress!!.formattedPosition})",
                subtitle = "Continue watching in embedded LibVLC player",
                accentColor = AccentAmber,
                isPrimaryHighlight = true,
                onClick = { onDismiss(); onPlayVideo(true) },
                trailingContent = {
                    GlassTonalButton(
                        text = "Restart",
                        icon = Icons.Default.Replay,
                        onClick = { onDismiss(); onPlayVideo(false) }
                    )
                }
            )
        } else {
            ModalActionItem(
                icon = Icons.Default.PlayCircle,
                title = "Play Video",
                subtitle = "Embedded hardware-accelerated LibVLC player",
                accentColor = AccentAmber,
                isPrimaryHighlight = true,
                onClick = { onDismiss(); onPlayVideo(false) }
            )
        }

        ActionCardDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassTonalButton(
                text = "Open in External VLC / Browser",
                icon = Icons.AutoMirrored.Filled.Launch,
                modifier = Modifier.weight(1f),
                onClick = {
                    onDismiss()
                    DesktopPlatformActions.openUrl(streamUrl)
                }
            )
        }
    }

    ActionSectionCard {
        ImdbMetadataSubmenu(
            file = file,
            cachedOmdb = cachedOmdb,
            parsedMedia = parsedMedia,
            isSeriesDefault = isSeries,
            omdbClient = omdbClient,
            onOmdbUpdated = onOmdbUpdated
        )
        ActionCardDivider()
        WatchLibrarySubmenu(
            file = file,
            cachedOmdb = cachedOmdb,
            parsedMedia = parsedMedia,
            isSeriesDefault = isSeries,
            watchLibraryManager = watchLibraryManager,
            omdbClient = omdbClient
        )
    }
}

@Composable
fun AudioActionSection(
    streamUrl: String,
    onPlayAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    ActionSectionCard {
        ModalActionItem(
            icon = Icons.Default.PlayArrow,
            title = "Play Audio",
            subtitle = "Stream directly inside AaxionDesk",
            accentColor = AccentEmerald,
            isPrimaryHighlight = true,
            onClick = { onDismiss(); onPlayAudio() }
        )
        ActionCardDivider()
        ModalActionItem(
            icon = Icons.AutoMirrored.Filled.Launch,
            title = "Open Stream Externally",
            subtitle = "Open audio stream in system default player",
            accentColor = TextSlateLight,
            onClick = { onDismiss(); DesktopPlatformActions.openUrl(streamUrl) }
        )
    }
}

@Composable
fun DocumentActionSection(
    file: FileItem,
    onOpen: () -> Unit
) {
    val accent = AaxionTheme.accent
    val ext = file.extension.lowercase()
    val isCode = ext in FileItem.CODE_FILENAMES || FileItem.isDocFile(file.name) || ext in setOf("kt", "java", "py", "ts", "js", "rs", "go", "json", "yaml", "yml", "xml", "md", "txt", "log", "sh")
    val (title, sub, icon) = when {
        file.isImage -> Triple("Preview Image", "Open high-resolution image viewer", Icons.Default.Image)
        isCode || ext == "md" || ext == "txt" || ext == "log" -> Triple("Open Text / Code Viewer", "Inspect formatted content in app", Icons.Default.Code)
        else -> Triple("Open File", "Inspect or open externally", Icons.Default.Description)
    }
    ActionSectionCard {
        ModalActionItem(
            icon = icon,
            title = title,
            subtitle = sub,
            accentColor = accent,
            isPrimaryHighlight = true,
            onClick = onOpen
        )
    }
}

@Composable
fun DirectoryActionSection(
    file: FileItem,
    currentExplicitType: DirectoryMediaType,
    cachedOmdb: OmdbMediaItem?,
    parsedMedia: ParsedMediaInfo?,
    omdbClient: OmdbClient,
    watchLibraryManager: WatchLibraryManager,
    onSetDirectoryType: (DirectoryMediaType) -> Unit,
    onOmdbUpdated: (OmdbMediaItem?) -> Unit,
    onOpen: () -> Unit
) {
    val rowHoverSource = remember { MutableInteractionSource() }
    val isRowHovered by rowHoverSource.collectIsHoveredAsState()
    var isSubmenuHovered by remember { mutableStateOf(false) }
    var isPinnedOpen by remember { mutableStateOf(false) }
    var showTypeSubmenu by remember { mutableStateOf(false) }

    LaunchedEffect(isRowHovered, isSubmenuHovered, isPinnedOpen) {
        if (isRowHovered || isSubmenuHovered || isPinnedOpen) {
            showTypeSubmenu = true
        } else {
            delay(180)
            showTypeSubmenu = false
        }
    }

    val typeLabel = when (currentExplicitType) {
        DirectoryMediaType.SERIES -> "TV Series"
        DirectoryMediaType.MOVIES -> "Movies"
        DirectoryMediaType.NONE -> "Normal"
    }

    ActionSectionCard {
        ModalActionItem(
            icon = Icons.Default.FolderOpen,
            title = "Open Directory",
            subtitle = "Browse contents of this folder",
            accentColor = AaxionTheme.accent,
            isPrimaryHighlight = true,
            onClick = onOpen
        )
        ActionCardDivider()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .hoverable(rowHoverSource)
        ) {
            ModalActionItem(
                icon = when (currentExplicitType) {
                    DirectoryMediaType.SERIES -> Icons.Default.LiveTv
                    DirectoryMediaType.MOVIES -> Icons.Default.Movie
                    DirectoryMediaType.NONE -> Icons.Default.FolderOpen
                },
                title = "Folder Type",
                subtitle = "Currently: $typeLabel • Hover to choose",
                accentColor = when (currentExplicitType) {
                    DirectoryMediaType.SERIES -> AccentViolet
                    DirectoryMediaType.MOVIES -> AccentAmber
                    DirectoryMediaType.NONE -> TextSlateLight
                },
                onClick = { isPinnedOpen = !isPinnedOpen },
                trailingContent = {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = if (showTypeSubmenu) TextPrimary else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
            FolderTypeSubmenuPopup(
                expanded = showTypeSubmenu,
                currentType = currentExplicitType,
                onHoverChanged = { isSubmenuHovered = it },
                onSelectType = { chosen ->
                    isPinnedOpen = false
                    showTypeSubmenu = false
                    onSetDirectoryType(chosen)
                    val label = when (chosen) {
                        DirectoryMediaType.SERIES -> "TV Series"
                        DirectoryMediaType.MOVIES -> "Movies"
                        DirectoryMediaType.NONE -> "Normal"
                    }
                    AaxionToast.success("Marked as $label")
                },
                onDismissRequest = {
                    isPinnedOpen = false
                    isSubmenuHovered = false
                    showTypeSubmenu = false
                }
            )
        }
    }

    ActionSectionCard {
        ImdbMetadataSubmenu(
            file = file,
            cachedOmdb = cachedOmdb,
            parsedMedia = parsedMedia,
            isSeriesDefault = currentExplicitType == DirectoryMediaType.SERIES,
            omdbClient = omdbClient,
            onOmdbUpdated = onOmdbUpdated
        )
        ActionCardDivider()
        WatchLibrarySubmenu(
            file = file,
            cachedOmdb = cachedOmdb,
            parsedMedia = parsedMedia,
            isSeriesDefault = currentExplicitType == DirectoryMediaType.SERIES,
            watchLibraryManager = watchLibraryManager,
            omdbClient = omdbClient
        )
    }
}

@Composable
fun CommonFileFooterSection(
    file: FileItem,
    streamUrl: String,
    downloadUrl: String,
    onShareFile: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val accent = AaxionTheme.accent
    val scope = rememberCoroutineScope()
    ActionSectionCard {
        if (!file.isDir) {
            if (onShareFile != null) {
                ModalActionItem(
                    icon = Icons.Default.Share,
                    title = "Share File (Link & QR)",
                    subtitle = "Create Local or Tunnel link with QR code",
                    accentColor = accent,
                    onClick = {
                        onDismiss()
                        onShareFile()
                    }
                )
                ActionCardDivider()
            }
            ModalActionItem(
                icon = Icons.Default.Download,
                title = "Download File",
                subtitle = "Save copy to computer",
                accentColor = TextSlateLight,
                onClick = {
                    val dest = DesktopPlatformActions.pickDownloadDestination(file.name)
                    if (dest != null) {
                        onDismiss()
                        AaxionToast.show("Downloading ${file.name}...")
                        scope.launch {
                            when (val res = DesktopDownloadManager.downloadToFile(downloadUrl, dest)) {
                                is DownloadResult.Success -> AaxionToast.success("Saved ${res.savedPath.fileName}")
                                is DownloadResult.Error -> AaxionToast.error(res.message)
                            }
                        }
                    }
                }
            )
            ActionCardDivider()
            ModalActionItem(
                icon = Icons.Default.ContentCopy,
                title = "Copy Stream URL",
                subtitle = "Copy authenticated stream link to clipboard",
                accentColor = TextSlateLight,
                onClick = {
                    onDismiss()
                    DesktopPlatformActions.copyToClipboard(streamUrl)
                    AaxionToast.success("Stream URL copied")
                }
            )
            ActionCardDivider()
        }

        ModalActionItem(
            icon = Icons.Default.Folder,
            title = "Copy Server Path",
            subtitle = file.rawPath,
            isMonospace = true,
            accentColor = TextSlateLight,
            onClick = {
                onDismiss()
                DesktopPlatformActions.copyToClipboard(file.rawPath)
                AaxionToast.success("Path copied")
            }
        )
    }
}

@Composable
fun ImdbMetadataSubmenu(
    file: FileItem,
    cachedOmdb: OmdbMediaItem?,
    parsedMedia: ParsedMediaInfo?,
    isSeriesDefault: Boolean,
    omdbClient: OmdbClient,
    onOmdbUpdated: (OmdbMediaItem?) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isExpanded by remember { mutableStateOf(false) }
    var queryInput by remember { mutableStateOf(parsedMedia?.cleanTitle ?: file.nameWithoutExtension) }
    var results by remember { mutableStateOf<List<OmdbSearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    ModalActionItem(
        icon = Icons.Default.MovieFilter,
        title = if (cachedOmdb != null && !cachedOmdb.isNotFound) "IMDb Metadata (${cachedOmdb.title})" else "IMDb / OMDB Metadata",
        subtitle = if (cachedOmdb != null && !cachedOmdb.isNotFound) {
            "${cachedOmdb.year} • ${cachedOmdb.imdbId} • Click to search"
        } else {
            "Auto-detect or search custom title / tt... ID"
        },
        accentColor = TextSlateLight,
        onClick = { isExpanded = !isExpanded },
        trailingContent = {
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    )

    AnimatedVisibility(visible = isExpanded) {
        Column(
            modifier = Modifier.fillMaxWidth().background(Surface2.copy(alpha = 0.5f)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .background(Surface2)
                        .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(AccentAmber),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                GlassTonalButton(
                    text = if (isSearching) "..." else "Search",
                    icon = Icons.Default.Search,
                    accentColor = AccentAmber,
                    isPrimary = true,
                    onClick = {
                        if (isSearching || queryInput.isBlank()) return@GlassTonalButton
                        isSearching = true
                        scope.launch {
                            val idMatch = OmdbClient.extractImdbId(queryInput)
                            if (idMatch != null) {
                                val item = omdbClient.lookupByImdbId(idMatch, file.rawPath, parsedMedia?.queryKey)
                                onOmdbUpdated(item)
                                results = emptyList()
                            } else {
                                results = omdbClient.searchMovies(
                                    query = queryInput,
                                    type = if (isSeriesDefault) "series" else null
                                )
                            }
                            isSearching = false
                        }
                    }
                )
            }

            results.take(5).forEach { match ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerRadiusChip))
                        .background(Color.White.copy(alpha = 0.04f))
                        .pointerHand()
                        .clickable {
                            scope.launch {
                                val resolved = omdbClient.lookupByImdbId(match.imdbId, file.rawPath, parsedMedia?.queryKey)
                                onOmdbUpdated(resolved)
                                results = emptyList()
                                AaxionToast.success("Linked ${match.title}")
                            }
                        }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${match.title} (${match.year})", color = TextPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(match.imdbId, color = AccentAmber, fontFamily = JetBrainsMono, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun WatchLibrarySubmenu(
    file: FileItem,
    cachedOmdb: OmdbMediaItem?,
    parsedMedia: ParsedMediaInfo?,
    isSeriesDefault: Boolean,
    watchLibraryManager: WatchLibraryManager,
    omdbClient: OmdbClient
) {
    val scope = rememberCoroutineScope()
    val parsed = remember(file.name, parsedMedia, isSeriesDefault) {
        parsedMedia ?: MediaTitleParser.parse(file.name, isSeriesHint = isSeriesDefault)
    }
    val isSeries = isSeriesDefault || parsed.isSeries || parsed.seasonNumber != null || parsed.episodeNumber != null
    val title = cachedOmdb?.title?.takeIf { it.isNotBlank() && !cachedOmdb.isNotFound } ?: parsed.cleanTitle
    val imdbId = cachedOmdb?.imdbId?.takeIf { it.isNotBlank() && it != "NOT_FOUND" }
    val identifier = imdbId ?: title

    var isExpanded by remember { mutableStateOf(false) }
    var isNeverAdd by remember(imdbId, title) { mutableStateOf(watchLibraryManager.isNeverAdd(imdbId, title)) }
    var status by remember(identifier) { mutableStateOf<WatchLibraryMediaStatus>(WatchLibraryMediaStatus.Idle) }
    var isScrobbling by remember { mutableStateOf(false) }

    LaunchedEffect(isExpanded, isNeverAdd, identifier) {
        if (isExpanded && !isNeverAdd && status is WatchLibraryMediaStatus.Idle && watchLibraryManager.isConfigured()) {
            status = WatchLibraryMediaStatus.Checking
            status = when (val res = watchLibraryManager.checkMediaExists(identifier)) {
                is WatchLibraryResult.Success -> res.data?.let { WatchLibraryMediaStatus.InLibrary(it) } ?: WatchLibraryMediaStatus.NotInLibrary
                is WatchLibraryResult.Error -> WatchLibraryMediaStatus.Error(res.message)
            }
        }
    }

    ModalActionItem(
        icon = if (isNeverAdd) Icons.Default.Block else if (status is WatchLibraryMediaStatus.InLibrary) Icons.Default.CheckCircle else Icons.Default.MovieFilter,
        title = "Watch Library",
        subtitle = when {
            isNeverAdd -> "Blocked from Watch Library • Click to allow"
            status is WatchLibraryMediaStatus.InLibrary -> "In Watch Library (${(status as WatchLibraryMediaStatus.InLibrary).item.status})"
            else -> "Scrobble status or block title • Click to expand"
        },
        accentColor = if (isNeverAdd) AaxionDanger else if (status is WatchLibraryMediaStatus.InLibrary) AccentEmerald else TextSlateLight,
        onClick = { isExpanded = !isExpanded },
        trailingContent = {
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    )

    AnimatedVisibility(visible = isExpanded) {
        Column(
            modifier = Modifier.fillMaxWidth().background(Surface2.copy(alpha = 0.55f)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!watchLibraryManager.isConfigured()) {
                Text("Configure Watch Library URL / API Key in Settings first.", color = TextSecondary, fontSize = 12.sp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("watching" to "Watching", "completed" to "Completed", "plan_to_watch" to "Plan", "on_hold" to "On Hold").forEach { (key, label) ->
                        GlassTonalButton(
                            text = label,
                            accentColor = AccentEmerald,
                            onClick = {
                                if (isScrobbling) return@GlassTonalButton
                                isScrobbling = true
                                scope.launch {
                                    val resolvedId = imdbId ?: omdbClient.fetchMetadata(parsed, file.rawPath)?.imdbId
                                    if (resolvedId.isNullOrBlank() || resolvedId == "NOT_FOUND") {
                                        AaxionToast.warning("IMDb ID required before scrobbling")
                                    } else {
                                        when (val res = watchLibraryManager.scrobble(
                                            imdbId = resolvedId,
                                            type = if (isSeries) "series" else "movie",
                                            title = title,
                                            season = parsed.seasonNumber,
                                            episode = parsed.episodeNumber,
                                            status = key
                                        )) {
                                            is WatchLibraryResult.Success -> {
                                                status = WatchLibraryMediaStatus.InLibrary(res.data)
                                                AaxionToast.success("Updated Watch Library: $label")
                                            }
                                            is WatchLibraryResult.Error -> AaxionToast.error(res.message)
                                        }
                                    }
                                    isScrobbling = false
                                }
                            }
                        )
                    }
                }
            }

            GlassTonalButton(
                text = if (isNeverAdd) "Allow in Watch Library" else "Never Add to Watch Library",
                icon = Icons.Default.Block,
                accentColor = if (isNeverAdd) AccentEmerald else AaxionDanger,
                onClick = {
                    val next = !isNeverAdd
                    watchLibraryManager.setNeverAdd(imdbId, title, next)
                    isNeverAdd = next
                    AaxionToast.show(if (next) "Blocked from Watch Library" else "Allowed in Watch Library")
                }
            )
        }
    }
}

package com.codershubinc.aaxion_desk.feature.drive.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaDirectoryManager
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.buildDownloadUrl
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.feature.drive.fileactions.AudioActionSection
import com.codershubinc.aaxion_desk.feature.drive.fileactions.CommonFileFooterSection
import com.codershubinc.aaxion_desk.feature.drive.fileactions.DirectoryActionSection
import com.codershubinc.aaxion_desk.feature.drive.fileactions.DocumentActionSection
import com.codershubinc.aaxion_desk.feature.drive.fileactions.FileModalHeader
import com.codershubinc.aaxion_desk.feature.drive.fileactions.VideoActionSection
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.resolveFileStyle
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMicro
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.ScrimDark
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

@Composable
fun FileActionModal(
    file: FileItem,
    baseUrl: String,
    token: String,
    mediaDirectoryManager: MediaDirectoryManager,
    omdbCacheDb: OmdbMetadataCacheDb,
    omdbClient: OmdbClient,
    videoCacheDb: VideoMetadataCacheDb,
    watchLibraryManager: WatchLibraryManager,
    posterCache: PosterCacheManager,
    onSetDirectoryType: (DirectoryMediaType) -> Unit,
    onPlayVideo: (resume: Boolean) -> Unit,
    onPlayAudio: () -> Unit,
    onOpen: () -> Unit,
    onOpenAsCode: (() -> Unit)? = null,
    onShareFile: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val streamUrl = remember(baseUrl, file.rawPath, token) { file.buildStreamUrl(baseUrl, token) }
    val downloadUrl = remember(baseUrl, file.rawPath, token) { file.buildDownloadUrl(baseUrl, token) }
    val fileStyle = resolveFileStyle(file)

    val dirTypes by mediaDirectoryManager.directoryTypes.collectAsState()
    val explicitType = remember(dirTypes, file.rawPath) { mediaDirectoryManager.getExplicitType(file.rawPath) }
    val resolvedType = remember(dirTypes, file.rawPath) { mediaDirectoryManager.resolveDirectoryType(file.rawPath) }

    val parsedMedia = remember(file.name, file.isDir, resolvedType, explicitType) {
        when {
            file.isVideo -> MediaTitleParser.parse(file.name, isSeriesHint = resolvedType == DirectoryMediaType.SERIES)
            file.isDir && resolvedType == DirectoryMediaType.SERIES && explicitType == DirectoryMediaType.NONE ->
                MediaTitleParser.parse(file.name, isSeriesHint = true)
            else -> null
        }
    }

    val omdbMap by omdbCacheDb.cachedItems.collectAsState()
    var cachedOmdb by remember(omdbMap, file.rawPath, parsedMedia) {
        mutableStateOf(omdbCacheDb.getForMedia(parsedMedia, file.rawPath) ?: omdbCacheDb.getByPath(file.rawPath))
    }
    val videoProgress = remember(file.rawPath) { videoCacheDb.get(file.rawPath) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ScrimDark)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(CornerRadiusMicro))
                        .background(TextTertiary.copy(alpha = 0.45f))
                )

                val modalShape = RoundedCornerShape(CornerRadiusModal)
                val modalSurfaceColor = SurfaceModalOled

                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .clip(modalShape)
                        .background(modalSurfaceColor)
                        .border(1.dp, GlassBrushes.modalTopLitBorder(), modalShape)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 18.dp)
                    ) {
                        FileModalHeader(
                            file = file,
                            baseUrl = baseUrl,
                            token = token,
                            cachedOmdb = cachedOmdb,
                            parsedMedia = parsedMedia,
                            fileStyle = fileStyle,
                            posterCache = posterCache
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when {
                                file.isDir -> DirectoryActionSection(
                                    file = file,
                                    currentExplicitType = explicitType,
                                    cachedOmdb = cachedOmdb,
                                    parsedMedia = parsedMedia,
                                    omdbClient = omdbClient,
                                    watchLibraryManager = watchLibraryManager,
                                    onSetDirectoryType = onSetDirectoryType,
                                    onOmdbUpdated = { cachedOmdb = it },
                                    onOpen = { onDismiss(); onOpen() }
                                )
                                file.isVideo -> VideoActionSection(
                                    file = file,
                                    streamUrl = streamUrl,
                                    videoProgress = videoProgress,
                                    cachedOmdb = cachedOmdb,
                                    parsedMedia = parsedMedia,
                                    resolvedDirType = resolvedType,
                                    omdbClient = omdbClient,
                                    watchLibraryManager = watchLibraryManager,
                                    onOmdbUpdated = { cachedOmdb = it },
                                    onPlayVideo = onPlayVideo,
                                    onDismiss = onDismiss
                                )
                                file.isAudio -> AudioActionSection(
                                    streamUrl = streamUrl,
                                    onPlayAudio = onPlayAudio,
                                    onDismiss = onDismiss
                                )
                                else -> DocumentActionSection(
                                    file = file,
                                    streamUrl = streamUrl,
                                    onOpen = { onDismiss(); onOpen() },
                                    onOpenAsCode = onOpenAsCode,
                                    onDismiss = onDismiss
                                )
                            }

                            CommonFileFooterSection(
                                file = file,
                                streamUrl = streamUrl,
                                downloadUrl = downloadUrl,
                                onShareFile = onShareFile,
                                onDismiss = onDismiss
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(20.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, modalSurfaceColor)))
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                GlassButton(text = "Close", isPrimary = false, onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

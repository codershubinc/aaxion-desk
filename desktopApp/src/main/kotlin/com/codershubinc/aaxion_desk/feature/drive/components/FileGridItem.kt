package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaDirectoryManager
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.buildImageViewUrl
import com.codershubinc.aaxion_desk.core.network.buildThumbUrl
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.FileVisualIcon
import com.codershubinc.aaxion_desk.ui.components.resolveFileStyle
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBorder
import com.codershubinc.aaxion_desk.ui.theme.AaxionBorderLight
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceLow
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.StreamerPurple
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import com.codershubinc.aaxion_desk.ui.theme.BadgePurpleText
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusChip
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusTiny
import com.codershubinc.aaxion_desk.ui.theme.FileGridGradEnd
import com.codershubinc.aaxion_desk.ui.theme.FileGridGradMid
import com.codershubinc.aaxion_desk.ui.theme.FileGridSurface

@Composable
fun FileGridItem(
    file: FileItem,
    baseUrl: String,
    token: String,
    dirTypesMap: Map<String, DirectoryMediaType>,
    omdbMap: Map<String, OmdbMediaItem>,
    mediaDirectoryManager: MediaDirectoryManager,
    omdbCacheDb: OmdbMetadataCacheDb,
    posterCache: PosterCacheManager,
    isMediaPosterGrid: Boolean,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    isMenuOpen: Boolean = false,
    doubleClickToOpen: Boolean = true,
    onOpen: () -> Unit,
    onSelectSingle: () -> Unit = {},
    onToggleSelect: () -> Unit = {},
    onRangeSelect: () -> Unit = {},
    onHoverChanged: (Boolean) -> Unit = {},
    onBoundsChanged: (Rect?) -> Unit = {},
    onOpenMenu: () -> Unit,
    menuContent: @Composable () -> Unit = {}
) {
    val fileStyle = resolveFileStyle(file)
    val thumbUrl = remember(baseUrl, file.rawPath, token, file.extension) {
        if (file.extension == "svg") file.buildImageViewUrl(baseUrl, token) else file.buildThumbUrl(baseUrl, token)
    }

    val designatedType = remember(dirTypesMap, file.rawPath, file.isDir) {
        if (file.isDir) mediaDirectoryManager.resolveDirectoryType(file.rawPath) else DirectoryMediaType.NONE
    }
    val explicitType = remember(dirTypesMap, file.rawPath, file.isDir) {
        if (file.isDir) mediaDirectoryManager.getExplicitType(file.rawPath) else DirectoryMediaType.NONE
    }

    val parsedMedia = remember(file.name, file.isDir, file.isVideo, designatedType, explicitType) {
        when {
            file.isVideo -> MediaTitleParser.parse(file.name, isSeriesHint = designatedType == DirectoryMediaType.SERIES)
            file.isDir && designatedType == DirectoryMediaType.SERIES && explicitType == DirectoryMediaType.NONE ->
                MediaTitleParser.parse(file.name, isSeriesHint = true)
            else -> null
        }
    }

    val omdbItem = remember(omdbMap, file.rawPath, parsedMedia) {
        if (parsedMedia != null) omdbCacheDb.getForMedia(parsedMedia, file.rawPath) else null
    }

    val isEligibleForPoster = when {
        file.isVideo -> true
        file.isDir -> explicitType == DirectoryMediaType.NONE &&
            designatedType == DirectoryMediaType.SERIES &&
            parsedMedia != null &&
            parsedMedia.isSeries
        else -> false
    }

    val hasOmdbPoster = isEligibleForPoster && omdbItem != null && omdbItem.hasPoster
    val seasonBadge = if (isEligibleForPoster) parsedMedia?.seasonEpisodeBadge else null
    val ratingText = omdbItem?.rating?.trim().orEmpty()
    val hasValidRating = ratingText.isNotEmpty() && !ratingText.equals("N/A", ignoreCase = true)

    val accent = AaxionTheme.accent
    val hoverInteraction = remember { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()

    LaunchedEffect(isHovered) {
        onHoverChanged(isHovered)
    }
    DisposableEffect(file.rawPath) {
        onDispose {
            onHoverChanged(false)
            onBoundsChanged(null)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .clip(RoundedCornerShape(CornerRadiusPill))
            .hoverable(interactionSource = hoverInteraction)
            .background(
                when {
                    isSelected -> accent.copy(alpha = 0.14f)
                    isHovered -> GlassSurfaceTint
                    else -> Color.Transparent
                }
            )
            .border(
                width = when {
                    isSelected -> 1.25.dp
                    isHovered -> 0.75.dp
                    else -> 0.dp
                },
                color = when {
                    isSelected -> accent.copy(alpha = 0.78f)
                    isHovered -> AaxionBorderLight
                    else -> Color.Transparent
                },
                shape = RoundedCornerShape(CornerRadiusPill)
            )
            .driveItemPointerAndClick(
                itemKey = file.rawPath,
                doubleClickToOpen = doubleClickToOpen,
                isSelectionMode = isSelectionMode,
                onOpen = onOpen,
                onSelectSingle = onSelectSingle,
                onToggleSelect = onToggleSelect,
                onRangeSelect = onRangeSelect,
                onOpenMenu = onOpenMenu
            )
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isEligibleForPoster) {
                var posterLoadFailed by remember(omdbItem?.posterUrl) { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .background(FileGridSurface)
                        .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasOmdbPoster && !posterLoadFailed) {
                        RemoteImage(
                            url = omdbItem!!.posterUrl,
                            contentDescription = omdbItem.title,
                            posterCache = posterCache,
                            svgMaxSizePx = 320,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            onError = { posterLoadFailed = true },
                            onSuccess = { posterLoadFailed = false },
                            placeholder = {
                                PosterPlaceholderCover(
                                    title = parsedMedia?.cleanTitle?.takeIf { it.isNotBlank() } ?: file.displayName(24),
                                    isSeries = parsedMedia?.isSeries == true,
                                    tint = fileStyle.tint
                                )
                            }
                        )
                    } else {
                        PosterPlaceholderCover(
                            title = parsedMedia?.cleanTitle?.takeIf { it.isNotBlank() } ?: file.displayName(24),
                            isSeries = parsedMedia?.isSeries == true,
                            tint = fileStyle.tint
                        )
                    }

                    if (hasValidRating) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(CornerRadiusTiny))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("★ $ratingText", color = AccentAmber, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (seasonBadge != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(CornerRadiusTiny))
                                .background(Color.Black.copy(alpha = 0.88f))
                                .border(0.6.dp, StreamerPurple.copy(alpha = 0.75f), RoundedCornerShape(CornerRadiusTiny))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(seasonBadge, color = BadgePurpleText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                val usePosterFolderRatio = file.isDir && isMediaPosterGrid
                val tileModifier = if (usePosterFolderRatio) {
                    Modifier.width(86.dp).aspectRatio(2f / 3f)
                } else {
                    Modifier.size(72.dp)
                }

                Box(
                    modifier = tileModifier
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .background(GlassSurfaceLow)
                        .border(1.dp, AaxionBorder, RoundedCornerShape(CornerRadiusPill))
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(fileStyle.tint.copy(alpha = 0.18f), Color.Transparent),
                                    center = center,
                                    radius = size.minDimension / 1.4f
                                )
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (file.isImage) {
                        RemoteImage(
                            url = thumbUrl,
                            contentDescription = file.name,
                            svgMaxSizePx = 160,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(CornerRadiusChip)),
                            contentScale = ContentScale.Crop,
                            placeholder = { FileVisualIcon(fileStyle = fileStyle, iconSize = 36.dp) }
                        )
                    } else {
                        FileVisualIcon(fileStyle = fileStyle, iconSize = 38.dp)
                    }

                    if (file.isDir && designatedType != DirectoryMediaType.NONE) {
                        val isMovie = designatedType == DirectoryMediaType.MOVIES
                        val badgeColor = if (isMovie) StreamerOrange else StreamerPurple
                        if (usePosterFolderRatio) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(CornerRadiusTiny))
                                    .background(badgeColor.copy(alpha = 0.22f))
                                    .border(0.5.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(CornerRadiusTiny))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (isMovie) "MOVIES" else "SERIES",
                                    color = badgeColor,
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(if (usePosterFolderRatio) 4.dp else 2.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                                .border(1.2.dp, Color.Black, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isMovie) Icons.Default.Movie else Icons.Default.Tv,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val displayTitle = if (isEligibleForPoster) {
                parsedMedia?.getCompactGridTitle(omdbItem?.title)
                    ?: omdbItem?.title?.takeIf { it.isNotBlank() }
                    ?: file.displayName(30)
            } else {
                file.name
            }

            Text(
                text = displayTitle,
                color = TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (isEligibleForPoster) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = if (isEligibleForPoster) 2 else 1,
                softWrap = isEligibleForPoster,
                overflow = if (isEligibleForPoster) TextOverflow.Ellipsis else TextOverflow.MiddleEllipsis,
                modifier = Modifier.fillMaxWidth()
            )

            val subtitleText = when {
                parsedMedia != null && parsedMedia.isSeries && parsedMedia.episodeNumber != null ->
                    omdbItem?.title?.takeIf { it.isNotBlank() && !it.equals("N/A", true) } ?: parsedMedia.cleanTitle
                hasOmdbPoster && omdbItem!!.year.isNotBlank() -> omdbItem.year
                parsedMedia?.year != null -> parsedMedia.year
                else -> null
            }
            if (subtitleText != null) {
                Text(
                    text = subtitleText,
                    color = TextTertiary,
                    fontSize = 9.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (file.isDir && !isMediaPosterGrid && designatedType != DirectoryMediaType.NONE) {
                val isMovie = designatedType == DirectoryMediaType.MOVIES
                val badgeColor = if (isMovie) StreamerOrange else StreamerPurple
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CornerRadiusTiny))
                        .background(badgeColor.copy(alpha = 0.18f))
                        .border(0.5.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(CornerRadiusTiny))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(if (isMovie) "MOVIES" else "SERIES", color = badgeColor, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Desktop quick action menu button on the top-right (visible on hover or when menu is open)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
        ) {
            if (isHovered || isMenuOpen) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .pointerHand()
                        .clickable(onClick = onOpenMenu)
                        .padding(4.dp)
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Actions", tint = TextSecondary, modifier = Modifier.size(14.dp))
                }
            }
            menuContent()
        }
    }
}

@Composable
private fun PosterPlaceholderCover(
    title: String,
    isSeries: Boolean,
    tint: Color
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(tint.copy(alpha = 0.20f), FileGridGradMid, FileGridGradEnd)
                )
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(
                imageVector = if (isSeries) Icons.Default.Tv else Icons.Default.Movie,
                contentDescription = null,
                tint = tint.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                color = TextSecondary.copy(alpha = 0.85f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

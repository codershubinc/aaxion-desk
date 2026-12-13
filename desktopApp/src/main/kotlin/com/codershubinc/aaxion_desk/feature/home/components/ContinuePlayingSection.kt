package com.codershubinc.aaxion_desk.feature.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.ui.designsystem.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceLow
import com.codershubinc.aaxion_desk.ui.theme.StreamerGreen
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class RecentMediaFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Music")
}

@Composable
fun ContinuePlayingSection(
    serverUri: String,
    token: String,
    accentColor: Color,
    recentPlaybackManager: RecentPlaybackManager,
    omdbCacheDb: OmdbMetadataCacheDb,
    omdbClient: OmdbClient,
    videoCacheDb: VideoMetadataCacheDb,
    posterCache: PosterCacheManager,
    videoController: VideoPlayerController,
    musicController: MusicPlayerController,
    onNavigateToDrive: (path: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val recentItems by recentPlaybackManager.recentItems.collectAsState()
    val omdbCache by omdbCacheDb.cachedItems.collectAsState()
    val videoState by videoController.uiState.collectAsState()
    val musicState by musicController.uiState.collectAsState()
    var selectedFilter by remember { mutableStateOf(RecentMediaFilter.ALL) }

    LaunchedEffect(
        omdbCache.size,
        videoState.isPlaying,
        videoState.rawPath,
        musicState.isPlaying,
        musicState.rawPath
    ) {
        withContext(Dispatchers.IO) {
            recentPlaybackManager.refreshFromCache()
        }
    }

    LaunchedEffect(recentItems.size, serverUri) {
        if (serverUri.isNotBlank() && recentItems.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                var anyFetched = false
                recentItems.filter { it.isVideo }.take(8).forEach { item ->
                    val parsed = MediaTitleParser.parse(item.rawPath.substringAfterLast('/'))
                    if (omdbCacheDb.getForMedia(parsed, item.rawPath) == null) {
                        if (omdbClient.fetchMetadata(parsed, item.rawPath) != null) {
                            anyFetched = true
                        }
                    }
                }
                if (anyFetched) recentPlaybackManager.refreshFromCache()
            }
        }
    }

    val filteredRecentItems = remember(recentItems, selectedFilter) {
        when (selectedFilter) {
            RecentMediaFilter.VIDEO -> recentItems.filter { it.isVideo }
            RecentMediaFilter.AUDIO -> recentItems.filter { it.isAudio }
            RecentMediaFilter.ALL -> recentItems
        }
    }

    val videoCount = remember(recentItems) { recentItems.count { it.isVideo } }
    val musicCount = remember(recentItems) { recentItems.count { it.isAudio } }
    val hasBothTypes = videoCount > 0 && musicCount > 0

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "CONTINUE PLAYING",
            actionText = if (recentItems.isNotEmpty()) "Clear" else null,
            accentColor = accentColor,
            onActionClick = { recentPlaybackManager.clearAll() }
        )

        if (hasBothTypes) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecentMediaFilter.entries.forEach { filter ->
                    val isSelected = selectedFilter == filter
                    val count = when (filter) {
                        RecentMediaFilter.ALL -> recentItems.size
                        RecentMediaFilter.VIDEO -> videoCount
                        RecentMediaFilter.AUDIO -> musicCount
                    }
                    val tabTint = when (filter) {
                        RecentMediaFilter.VIDEO -> StreamerOrange
                        RecentMediaFilter.AUDIO -> StreamerGreen
                        RecentMediaFilter.ALL -> accentColor
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) tabTint.copy(alpha = 0.22f) else GlassSurfaceLow)
                            .border(
                                width = if (isSelected) 1.dp else 0.5.dp,
                                color = if (isSelected) tabTint.copy(alpha = 0.6f) else GlassHairline,
                                shape = RoundedCornerShape(50)
                            )
                            .pointerHand()
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = filter.label,
                                color = if (isSelected) Color.White else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$count",
                                color = if (isSelected) tabTint else TextTertiary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (filteredRecentItems.isEmpty()) {
            ActionSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(CornerRadiusPill))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(0.5.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircleOutline,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (recentItems.isEmpty()) "No Recent Media" else "No matching items",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (recentItems.isEmpty()) {
                                "Videos and music tracks you play will appear here for instant resume."
                            } else {
                                "No items found in this filter."
                            },
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(filteredRecentItems.take(12), key = { it.rawPath }) { item ->
                    val fileItem = item.toFileItem()
                    val streamUrl = fileItem.buildStreamUrl(serverUri, token)
                    val isCurrentTrack = if (item.isAudio) {
                        musicState.isActive && musicState.rawPath == item.rawPath
                    } else {
                        videoState.rawPath == item.rawPath
                    }
                    val isActivePlaying = isCurrentTrack && if (item.isAudio) musicState.isPlaying else videoState.isPlaying

                    val parsedInfo = remember(item.rawPath) { MediaTitleParser.parse(item.rawPath.substringAfterLast('/')) }
                    val omdbItem = remember(omdbCache, item.rawPath, parsedInfo) {
                        omdbCacheDb.getForMedia(parsedInfo, item.rawPath)
                    }
                    val videoMeta = remember(item.rawPath, videoState.currentPositionMs) {
                        if (item.isVideo) videoCacheDb.get(item.rawPath) else null
                    }

                    RecentMediaGlassCard(
                        item = item,
                        serverUri = serverUri,
                        token = token,
                        omdbItem = omdbItem,
                        videoMeta = videoMeta,
                        posterCache = posterCache,
                        isActivePlaying = isActivePlaying,
                        livePositionMs = when {
                            isCurrentTrack && item.isAudio -> musicState.currentPositionMs
                            isCurrentTrack -> videoState.currentPositionMs
                            else -> null
                        },
                        liveDurationMs = when {
                            isCurrentTrack && item.isAudio && musicState.durationMs > 0L -> musicState.durationMs
                            isCurrentTrack && videoState.durationMs > 0L -> videoState.durationMs
                            else -> null
                        },
                        onPlayClick = {
                            if (isCurrentTrack && item.isAudio) {
                                musicController.togglePlayPause()
                            } else if (item.isVideo) {
                                val resolvedTitle = parsedInfo.getFormattedTitle(omdbItem?.title).ifBlank { item.title }
                                videoController.playVideo(
                                    file = fileItem,
                                    streamUrl = streamUrl,
                                    title = resolvedTitle,
                                    resume = (videoMeta?.positionMs ?: item.progressMs) >= 5000L,
                                    isSeries = parsedInfo.isSeries,
                                    season = parsedInfo.seasonNumber,
                                    episode = parsedInfo.episodeNumber
                                )
                            } else {
                                musicController.playTrack(
                                    title = item.title,
                                    streamUrl = streamUrl,
                                    rawPath = item.rawPath,
                                    subtitle = item.subtitle,
                                    artworkUrl = item.artworkUrl,
                                    durationMs = item.durationMs
                                )
                            }
                        },
                        onOpenFolder = { folderPath -> onNavigateToDrive(folderPath) },
                        onRemove = { recentPlaybackManager.removeItem(item.rawPath) }
                    )
                }
            }
        }
    }
}

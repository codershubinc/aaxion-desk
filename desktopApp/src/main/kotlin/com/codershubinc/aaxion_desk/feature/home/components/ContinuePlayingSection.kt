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
import androidx.compose.runtime.remember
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
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.buildStreamUrl
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    onNavigateToDrive: (path: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val recentItems by recentPlaybackManager.recentItems.collectAsState()
    val omdbCache by omdbCacheDb.cachedItems.collectAsState()
    val videoState by videoController.uiState.collectAsState()

    LaunchedEffect(
        omdbCache.size,
        videoState.isPlaying,
        videoState.rawPath
    ) {
        withContext(Dispatchers.IO) {
            recentPlaybackManager.refreshFromCache()
        }
    }

    val videoRecentItems = remember(recentItems) { recentItems.filter { it.isVideo } }

    LaunchedEffect(videoRecentItems.size, serverUri) {
        if (serverUri.isNotBlank() && videoRecentItems.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                var anyFetched = false
                videoRecentItems.take(8).forEach { item ->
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

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "CONTINUE WATCHING",
            actionText = if (videoRecentItems.isNotEmpty()) "Clear" else null,
            accentColor = accentColor,
            onActionClick = { recentPlaybackManager.clearAll() }
        )

        if (videoRecentItems.isEmpty()) {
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
                            text = "No Recent Videos",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Movies and episodes you watch will appear here for instant resume.",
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
                items(videoRecentItems.take(12), key = { it.rawPath }) { item ->
                    val fileItem = item.toFileItem()
                    val streamUrl = fileItem.buildStreamUrl(serverUri, token)
                    val isCurrentTrack = videoState.rawPath == item.rawPath
                    val isActivePlaying = isCurrentTrack && videoState.isPlaying

                    val parsedInfo = remember(item.rawPath) { MediaTitleParser.parse(item.rawPath.substringAfterLast('/')) }
                    val omdbItem = remember(omdbCache, item.rawPath, parsedInfo) {
                        omdbCacheDb.getForMedia(parsedInfo, item.rawPath)
                    }
                    val videoMeta = remember(item.rawPath, videoState.currentPositionMs) {
                        videoCacheDb.get(item.rawPath)
                    }

                    RecentMediaGlassCard(
                        item = item,
                        serverUri = serverUri,
                        token = token,
                        omdbItem = omdbItem,
                        videoMeta = videoMeta,
                        posterCache = posterCache,
                        isActivePlaying = isActivePlaying,
                        livePositionMs = if (isCurrentTrack) videoState.currentPositionMs else null,
                        liveDurationMs = if (isCurrentTrack && videoState.durationMs > 0L) videoState.durationMs else null,
                        onPlayClick = {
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
                        },
                        onOpenFolder = { folderPath -> onNavigateToDrive(folderPath) },
                        onRemove = { recentPlaybackManager.removeItem(item.rawPath) }
                    )
                }
            }
        }
    }
}

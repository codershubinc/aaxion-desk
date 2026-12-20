package com.codershubinc.aaxion_desk.feature.home.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import com.codershubinc.aaxion_desk.core.media.RecentMediaItem
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionCard
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StreamerGreen
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.StreamerPurple
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.BadgePurpleText
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusBadge
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusBar
import com.codershubinc.aaxion_desk.ui.theme.MediaCardScrimMid
import com.codershubinc.aaxion_desk.ui.theme.MediaScrimBase
import com.codershubinc.aaxion_desk.ui.theme.MediaScrimBottom
import com.codershubinc.aaxion_desk.ui.theme.MediaScrimDeep
import com.codershubinc.aaxion_desk.ui.theme.MediaScrimOverlay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentMediaGlassCard(
    item: RecentMediaItem,
    serverUri: String,
    token: String,
    omdbItem: OmdbMediaItem?,
    videoMeta: VideoPlaybackMeta?,
    posterCache: PosterCacheManager,
    isActivePlaying: Boolean,
    livePositionMs: Long? = null,
    liveDurationMs: Long? = null,
    onPlayClick: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mediaTint = if (item.isVideo) StreamerOrange else StreamerGreen
    val parsedInfo = remember(item.rawPath) { MediaTitleParser.parse(item.rawPath.substringAfterLast('/')) }
    val displayTitle = remember(omdbItem, parsedInfo, item.title) {
        omdbItem?.title?.takeIf { it.isNotBlank() && !omdbItem.isNotFound }
            ?: parsedInfo.cleanTitle.ifBlank { item.title }
    }

    val artworkUrl = remember(omdbItem, item.artworkUrl, item.isVideo, serverUri, token, item.rawPath) {
        omdbItem?.posterUrl?.takeIf { omdbItem.hasPoster }
            ?: item.artworkUrl?.takeIf { it.isNotBlank() }
            ?: if (item.isVideo && serverUri.isNotBlank()) AaxionUrlBuilder.buildThumbUrl(serverUri, item.rawPath, token) else null
    }

    val effectivePos = livePositionMs ?: videoMeta?.positionMs?.takeIf { it > 0L } ?: item.progressMs
    val effectiveDur = liveDurationMs ?: videoMeta?.durationMs?.takeIf { it > 0L } ?: item.durationMs
    val progressFraction = if (effectiveDur > 0L) (effectivePos.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
    else if (effectivePos > 0L) 0.08f else 0f

    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "recent_media_progress"
    )

    val remainingMs = if (effectiveDur > effectivePos) effectiveDur - effectivePos else 0L
    val percent = if (effectiveDur > 0L) ((effectivePos * 100) / effectiveDur).toInt().coerceIn(0, 100) else null

    val leftText = when {
        isActivePlaying && effectivePos > 0L -> "Playing • ${StringFormatters.formatDurationMs(effectivePos)}"
        remainingMs > 0L -> "${StringFormatters.formatDurationMs(remainingMs)} left"
        effectivePos > 0L -> "At ${StringFormatters.formatDurationMs(effectivePos)}"
        else -> if (item.isVideo) "Tap to resume" else "Audio track"
    }
    val rightText = percent?.let { "$it%" } ?: item.subtitle

    AaxionCard(
        modifier = modifier
            .width(320.dp)
            .height(122.dp)
            .pointerHand()
            .combinedClickable(
                onClick = onPlayClick,
                onLongClick = { onOpenFolder(item.rawPath.substringBeforeLast('/', "").ifBlank { "/" }) }
            ),
        accent = mediaTint,
        isHighlighted = isActivePlaying,
        cornerRadius = CornerRadiusCard
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!artworkUrl.isNullOrBlank()) {
                RemoteImage(
                    url = artworkUrl,
                    contentDescription = displayTitle,
                    posterCache = posterCache,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.Black.copy(alpha = 0.25f),
                                0.45f to MediaCardScrimMid,
                                1.0f to MediaScrimBottom
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(listOf(mediaTint.copy(alpha = 0.20f), MediaScrimBase)))
                ) {
                    if (!item.isVideo) {
                        AaxionBrandArtwork(
                            asset = AaxionBrandIconAsset.MUSIC_LOGO,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(CornerRadiusCard)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.48f),
                                        0.55f to MediaScrimOverlay,
                                        1.0f to MediaScrimDeep
                                    )
                                )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(56.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (parsedInfo.seasonEpisodeBadge != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .clip(RoundedCornerShape(CornerRadiusBadge))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .border(0.6.dp, StreamerPurple.copy(alpha = 0.75f), RoundedCornerShape(CornerRadiusBadge))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(parsedInfo.seasonEpisodeBadge!!, color = BadgePurpleText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        if (animatedProgress > 0f) {
                            CircularProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.fillMaxSize(),
                                color = mediaTint,
                                trackColor = Color.White.copy(alpha = 0.16f),
                                strokeWidth = 2.5.dp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .border(0.75.dp, mediaTint.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isActivePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isActivePlaying) "Pause" else "Play",
                                tint = mediaTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (item.isVideo) {
                                Icon(
                                    imageVector = Icons.Default.Movie,
                                    contentDescription = null,
                                    tint = mediaTint,
                                    modifier = Modifier.size(12.dp)
                                )
                            } else {
                                AaxionBrandArtwork(
                                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(13.dp).clip(RoundedCornerShape(CornerRadiusBar))
                                )
                            }
                            Text(
                                text = if (item.isVideo) "VIDEO" else "AUDIO",
                                color = mediaTint,
                                fontSize = 9.sp,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .border(0.5.dp, GlassHairline, CircleShape)
                                    .pointerHand()
                                    .clickable {
                                        val parent = item.rawPath.substringBeforeLast('/', "").ifBlank { "/" }
                                        onOpenFolder(parent)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = "Open folder", tint = TextSecondary, modifier = Modifier.size(12.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .border(0.5.dp, GlassHairline, CircleShape)
                                    .pointerHand()
                                    .clickable(onClick = onRemove),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove from recent", tint = TextSecondary, modifier = Modifier.size(12.dp))
                            }
                        }
                    }

                    Text(
                        text = displayTitle,
                        color = TextPrimary,
                        fontSize = 13.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(leftText, color = TextSecondary, fontSize = 10.5.sp, fontFamily = JetBrainsMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (rightText.isNotBlank()) {
                            Text(rightText, color = mediaTint, fontSize = 10.5.sp, fontFamily = JetBrainsMono, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

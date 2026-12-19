package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

private val AUDIO_EXT_REGEX = Regex("""\.(?:mp3|flac|wav|m4a|aac|ogg|opus|wma|alac|aiff)$""", RegexOption.IGNORE_CASE)

data class ContinueMusicStatsSummary(
    val songTitle: String,
    val subtitleLine: String,
    val statsLine: String,
    val queueBadgeText: String,
    val progressFraction: Float
)

fun cleanMusicTitle(rawTitle: String): String {
    val trimmed = rawTitle.trim()
    if (trimmed.isBlank()) return "Ready to resume"
    val withoutExt = AUDIO_EXT_REGEX.replace(trimmed, "").trim().ifBlank { trimmed }
    val primarySegment = withoutExt
        .split(Regex("""\s*\|\s*"""))
        .firstOrNull { it.isNotBlank() }
        ?.trim()
        ?: withoutExt
    val withoutArtist = if (primarySegment.contains(" - ")) {
        primarySegment.substringAfter(" - ").trim().ifBlank { primarySegment }
    } else {
        primarySegment
    }
    val withoutTag = Regex("""\s*\(([^)]+)\)\s*$""").replace(withoutArtist, "").trim()
    return withoutTag.ifBlank { primarySegment }
}

fun buildContinueMusicStats(
    session: SavedAudioQueueSession?,
    activeMusicState: MusicPlayerState? = null,
    livePositionMs: Long? = null
): ContinueMusicStatsSummary {
    val savedActive = session?.activeTrack
    val isLiveSession = activeMusicState != null && activeMusicState.isActive && activeMusicState.queue.isNotEmpty()
    if (session == null || savedActive == null) {
        if (!isLiveSession) {
            return ContinueMusicStatsSummary(
                songTitle = "Ready to resume",
                subtitleLine = "Open your library to start a queue",
                statsLine = "0:00 / --:-- • 0%",
                queueBadgeText = "IDLE",
                progressFraction = 0f
            )
        }
    }

    val totalCount = when {
        isLiveSession -> activeMusicState!!.queue.size
        else -> session?.items?.size ?: 0
    }.coerceAtLeast(1)

    val rawIndex = when {
        isLiveSession -> activeMusicState!!.queueIndex
        else -> session?.currentIndex ?: 0
    }.coerceIn(0, totalCount - 1)
    val oneBasedIndex = rawIndex + 1

    val isShuffled = if (isLiveSession) activeMusicState!!.isShuffle else (session?.isShuffled == true)
    val isPlayingNow = isLiveSession && activeMusicState!!.isPlaying

    val rawTitle = if (isLiveSession) {
        activeMusicState!!.title
    } else {
        savedActive!!.title
    }
    val songTitle = cleanMusicTitle(rawTitle)

    val rawArtist = if (isLiveSession) activeMusicState!!.artist else savedActive!!.artist
    val rawAlbum = if (isLiveSession) activeMusicState!!.album else savedActive!!.album
    val artist = rawArtist.trim().ifBlank { "Unknown Artist" }
    val album = rawAlbum.trim()
        .takeUnless { it.isBlank() || it.equals("Single", ignoreCase = true) || it.equals(songTitle, ignoreCase = true) }
    val subtitleLine = if (album != null) "$artist • $album" else artist

    val posMs = (livePositionMs ?: if (isLiveSession) {
        activeMusicState!!.currentPositionMs
    } else {
        session?.positionMs ?: 0L
    }).coerceAtLeast(0L)

    val durMs = when {
        isLiveSession && activeMusicState!!.durationMs > 0L -> activeMusicState.durationMs
        session != null && session.durationMs > 0L -> session.durationMs
        savedActive != null && savedActive.durationMs > 0L -> savedActive.durationMs
        else -> 0L
    }.coerceAtLeast(0L)

    val progressFraction = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
    val percent = (progressFraction * 100f).roundToInt().coerceIn(0, 100)

    val totalQueueMs = if (isLiveSession) {
        activeMusicState!!.queue.sumOf { it.durationMs.coerceAtLeast(0L) }
    } else {
        session?.items?.sumOf { it.durationMs.coerceAtLeast(0L) } ?: 0L
    }
    val queueMinutes = if (totalQueueMs > 0L) {
        (totalQueueMs / 60_000.0).roundToInt().coerceAtLeast(1)
    } else {
        0
    }

    val posText = TimeFormatHelper.formatDuration(posMs)
    val durText = if (durMs > 0L) TimeFormatHelper.formatDuration(durMs) else "--:--"
    val statsLine = if (queueMinutes > 0) {
        "$posText / $durText • $percent% • ${queueMinutes}m queue"
    } else {
        "$posText / $durText • $percent%"
    }

    val queueBadgeText = when {
        isPlayingNow -> "PLAYING • $oneBasedIndex/$totalCount"
        isShuffled -> "SHUFFLE • $oneBasedIndex/$totalCount"
        else -> "TRACK $oneBasedIndex OF $totalCount"
    }

    return ContinueMusicStatsSummary(
        songTitle = songTitle,
        subtitleLine = subtitleLine,
        statsLine = statsLine,
        queueBadgeText = queueBadgeText,
        progressFraction = progressFraction
    )
}

/**
 * Dedicated queue-resume music card shown on HomeScreen and (when idle) at the top of MusicScreen.
 * Subscribes only to non-position controller state at the card root and isolates `currentPositionMs`
 * updates into a thin leaf telemetry/progress composable so high-frequency ticks never recompose the card.
 */
@Composable
fun ContinueMusicCard(
    serverUri: String,
    token: String,
    recentPlaybackManager: RecentPlaybackManager,
    musicController: MusicPlayerController,
    onOpenMusicLibrary: () -> Unit,
    onOpenImmersiveMusic: (() -> Unit)? = null,
    showWhenEmpty: Boolean = true,
    sectionTitle: String = "CONTINUE YOUR MUSIC",
    modifier: Modifier = Modifier
) {
    val savedQueue by recentPlaybackManager.savedAudioQueue.collectAsState()
    val staticMusicState by remember(musicController) {
        musicController.uiState.map { it.copy(currentPositionMs = 0L) }.distinctUntilChanged()
    }.collectAsState(initial = musicController.uiState.value.copy(currentPositionMs = 0L))

    val activeSavedTrack = savedQueue?.activeTrack
    if (activeSavedTrack == null && !staticMusicState.isActive) {
        if (!showWhenEmpty) return
        ContinueMusicEmptyCard(
            onOpenMusicLibrary = onOpenMusicLibrary,
            sectionTitle = sectionTitle,
            modifier = modifier
        )
        return
    }

    val isLiveNow = staticMusicState.isActive && staticMusicState.queue.isNotEmpty()
    val staticSummary = remember(savedQueue, staticMusicState) {
        buildContinueMusicStats(session = savedQueue, activeMusicState = staticMusicState)
    }

    val activeImagePath = if (isLiveNow) staticMusicState.imagePath else activeSavedTrack?.imagePath.orEmpty()
    val fallbackArtwork = if (isLiveNow) staticMusicState.artworkUrl else activeSavedTrack?.artworkUrl
    val resolvedArtworkUrl = remember(serverUri, token, activeImagePath, fallbackArtwork) {
        if (activeImagePath.isNotBlank() && serverUri.isNotBlank()) {
            AaxionUrlBuilder.buildMusicArtworkUrl(serverUri, activeImagePath, token).takeIf { it.isNotBlank() }
        } else {
            fallbackArtwork
        }
    }

    val positionFlow = remember(musicController, isLiveNow) {
        if (isLiveNow) {
            musicController.uiState.map { it.currentPositionMs }.distinctUntilChanged()
        } else {
            emptyFlow()
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sectionTitle.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = sectionTitle,
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                savedQueue?.queueLabel?.takeIf { it.isNotBlank() }?.let { label ->
                    Text(
                        text = label.uppercase(),
                        fontFamily = JetBrainsMono,
                        color = TextTertiary,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }

        ActionSectionCard {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(CornerRadiusMedium))
                            .background(Surface2)
                            .border(1.dp, GlassHairline, RoundedCornerShape(CornerRadiusMedium)),
                        contentAlignment = Alignment.Center
                    ) {
                        RemoteImage(
                            url = resolvedArtworkUrl,
                            contentDescription = staticSummary.songTitle,
                            contentScale = ContentScale.Crop,
                            svgMaxSizePx = 128,
                            modifier = Modifier.size(64.dp),
                            placeholder = {
                                AaxionBrandArtwork(
                                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                    contentDescription = staticSummary.songTitle,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(CornerRadiusPill),
                                color = AccentEmerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.34f))
                            ) {
                                Text(
                                    text = staticSummary.queueBadgeText,
                                    style = TextStyle(
                                        color = AccentEmerald,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = staticSummary.songTitle,
                            fontFamily = ModernSans,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = staticSummary.subtitleLine,
                            fontFamily = ModernSans,
                            fontSize = 12.5.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        ContinueMusicStatsLeaf(
                            session = savedQueue,
                            staticMusicState = staticMusicState,
                            positionFlow = positionFlow
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isPlaying = isLiveNow && staticMusicState.isPlaying
                        Surface(
                            onClick = {
                                if (isLiveNow) {
                                    musicController.togglePlayPause()
                                } else {
                                    savedQueue?.let { session ->
                                        musicController.resumeSavedQueue(session, serverUri, token)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(CornerRadiusPill),
                            color = AccentEmerald,
                            modifier = Modifier.pointerHand()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Resume",
                                    tint = Color.Black,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = when {
                                        isPlaying -> "Pause"
                                        isLiveNow -> "Resume"
                                        else -> "Resume Queue"
                                    },
                                    color = Color.Black,
                                    fontFamily = ModernSans,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (isLiveNow && onOpenImmersiveMusic != null) {
                            AaxionTooltip(text = "Open Immersive Stage") {
                                Surface(
                                    onClick = onOpenImmersiveMusic,
                                    shape = RoundedCornerShape(CornerRadiusMedium),
                                    color = Color.White.copy(alpha = 0.06f),
                                    border = BorderStroke(1.dp, GlassHairline),
                                    modifier = Modifier.pointerHand()
                                ) {
                                    Box(
                                        modifier = Modifier.padding(8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInFull,
                                            contentDescription = "Open Immersive Stage",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            GlassTonalButton(
                                text = "Library",
                                icon = Icons.Default.LibraryMusic,
                                onClick = onOpenMusicLibrary
                            )
                        }

                        if (savedQueue != null) {
                            AaxionTooltip(text = "Clear saved music queue") {
                                Surface(
                                    onClick = { recentPlaybackManager.clearAudioQueueSession() },
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.05f),
                                    border = BorderStroke(1.dp, GlassHairline),
                                    modifier = Modifier.pointerHand()
                                ) {
                                    Box(
                                        modifier = Modifier.padding(7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear saved queue",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ContinueMusicProgressBarLeaf(
                    session = savedQueue,
                    staticMusicState = staticMusicState,
                    positionFlow = positionFlow
                )
            }
        }
    }
}

@Composable
private fun ContinueMusicStatsLeaf(
    session: SavedAudioQueueSession?,
    staticMusicState: MusicPlayerState,
    positionFlow: Flow<Long>
) {
    val isLiveNow = staticMusicState.isActive && staticMusicState.queue.isNotEmpty()
    val livePos by positionFlow.collectAsState(
        initial = if (isLiveNow) staticMusicState.currentPositionMs else (session?.positionMs ?: 0L)
    )
    val summary = remember(session, staticMusicState, livePos / 1000L) {
        buildContinueMusicStats(
            session = session,
            activeMusicState = staticMusicState,
            livePositionMs = if (isLiveNow) livePos else session?.positionMs
        )
    }
    Text(
        text = summary.statsLine,
        style = TextStyle(
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            color = TextTertiary,
            fontFeatureSettings = "tnum"
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ContinueMusicProgressBarLeaf(
    session: SavedAudioQueueSession?,
    staticMusicState: MusicPlayerState,
    positionFlow: Flow<Long>
) {
    val isLiveNow = staticMusicState.isActive && staticMusicState.queue.isNotEmpty()
    val livePos by positionFlow.collectAsState(
        initial = if (isLiveNow) staticMusicState.currentPositionMs else (session?.positionMs ?: 0L)
    )
    val fraction = remember(session, staticMusicState, livePos) {
        buildContinueMusicStats(
            session = session,
            activeMusicState = staticMusicState,
            livePositionMs = if (isLiveNow) livePos else session?.positionMs
        ).progressFraction
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(Color.White.copy(alpha = 0.06f))
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(AccentEmerald)
            )
        }
    }
}

@Composable
private fun ContinueMusicEmptyCard(
    onOpenMusicLibrary: () -> Unit,
    sectionTitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sectionTitle.isNotBlank()) {
            Text(
                text = sectionTitle,
                color = TextTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
        }
        ActionSectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .background(AccentEmerald.copy(alpha = 0.12f))
                        .border(0.5.dp, AccentEmerald.copy(alpha = 0.28f), RoundedCornerShape(CornerRadiusPill)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Continue Your Music",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Open your library to start a queue",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                GlassTonalButton(
                    text = "Open Music",
                    icon = Icons.Default.LibraryMusic,
                    accentColor = AccentEmerald,
                    onClick = onOpenMusicLibrary
                )
            }
        }
    }
}

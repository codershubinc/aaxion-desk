package com.codershubinc.aaxion_desk.feature.music.stats

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsAnalytics
import com.codershubinc.aaxion_desk.core.media.music.MusicTopArtistEntry
import com.codershubinc.aaxion_desk.core.media.music.MusicTopSongEntry
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.buildArtworkUrl
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.GlassCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.InsetGlassDivider
import com.codershubinc.aaxion_desk.ui.components.InsetGroupedGlassCard
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private const val COLLAPSED_RECENT_SESSIONS_LIMIT = 5

@Composable
internal fun TopSongsCard(
    songs: List<MusicTopSongEntry>,
    tracksById: Map<Long, MusicTrack>,
    tracksByPath: Map<String, MusicTrack>,
    serverUri: String,
    token: String,
    onPlayTrack: ((MusicTrack) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val accent = AaxionTheme.accent
    val maxPlays = remember(songs) { songs.maxOfOrNull { maxOf(it.playCount, 1L) } ?: 1L }
    val maxListen = remember(songs) { songs.maxOfOrNull { maxOf(it.totalListenMs, 1L) } ?: 1L }

    GlassCard(
        cornerRadius = CornerRadiusMedium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(StatsSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOP TRACKS",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = TextTertiary
                )
                Text(
                    text = "${songs.size} shown",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.5.sp,
                    color = TextTertiary
                )
            }

            if (songs.isEmpty()) {
                Text(
                    text = "No tracks recorded in this range yet.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = StatsSpacing.kpiGap)
                )
            } else {
                InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                    songs.forEachIndexed { idx, entry ->
                        val matchedTrack = (if (entry.trackId > 0L) tracksById[entry.trackId] else null)
                            ?: entry.rawPath.takeIf { it.isNotBlank() }?.let { tracksByPath[it] }
                        val artworkUrl = matchedTrack?.buildArtworkUrl(serverUri, token)?.takeIf { it.isNotBlank() }
                        val ratio = if (entry.playCount > 0L) {
                            (entry.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0.06f, 1f)
                        } else {
                            (entry.totalListenMs.toFloat() / maxListen.toFloat()).coerceIn(0.04f, 1f)
                        }
                        val hoverSource = remember { MutableInteractionSource() }
                        val isHovered by hoverSource.collectIsHoveredAsState()

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isHovered) GlassSurfaceTint else Color.Transparent)
                                .hoverable(hoverSource)
                                .then(
                                    if (matchedTrack != null && onPlayTrack != null) {
                                        Modifier.pointerHand().clickable { onPlayTrack(matchedTrack) }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(2.dp)
                                    .align(Alignment.BottomStart)
                                    .background(accent.copy(alpha = if (idx == 0) 0.85f else 0.45f))
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = StatsSpacing.rowPaddingH, vertical = StatsSpacing.rowPaddingV),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = TextStyle(
                                        color = if (idx < 3) accent else TextTertiary,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier.width(20.dp)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(CornerRadiusSmall))
                                        .background(Surface2),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!artworkUrl.isNullOrBlank()) {
                                        RemoteImage(
                                            url = artworkUrl,
                                            contentDescription = entry.title,
                                            contentScale = ContentScale.Crop,
                                            svgMaxSizePx = 160,
                                            modifier = Modifier.fillMaxSize(),
                                            placeholder = {
                                                AaxionBrandArtwork(
                                                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                                    contentDescription = entry.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        )
                                    } else {
                                        AaxionBrandArtwork(
                                            asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                            contentDescription = entry.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (isHovered && matchedTrack != null && onPlayTrack != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.52f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Play",
                                                tint = accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        color = TextPrimary,
                                        fontFamily = ModernSans,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.artist,
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${entry.playCount} play${if (entry.playCount == 1L) "" else "s"}",
                                        style = TextStyle(
                                            color = if (idx == 0) accent else TextPrimary,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    Text(
                                        text = MusicStatsAnalytics.formatListenDuration(entry.totalListenMs),
                                        style = TextStyle(
                                            color = TextTertiary,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            }
                        }
                        if (idx < songs.lastIndex) {
                            InsetGlassDivider(startIndent = 42.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopArtistsCard(
    artists: List<MusicTopArtistEntry>,
    serverUri: String = "",
    modifier: Modifier = Modifier
) {
    val accent = AaxionTheme.accent
    val maxPlays = remember(artists) { artists.maxOfOrNull { maxOf(it.playCount, 1L) } ?: 1L }
    val maxListen = remember(artists) { artists.maxOfOrNull { maxOf(it.totalListenMs, 1L) } ?: 1L }

    GlassCard(
        cornerRadius = CornerRadiusMedium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(StatsSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOP ARTISTS",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = TextTertiary
                )
                Text(
                    text = "${artists.size} shown",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.5.sp,
                    color = TextTertiary
                )
            }

            if (artists.isEmpty()) {
                Text(
                    text = "No artist activity in this range yet.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = StatsSpacing.kpiGap)
                )
            } else {
                InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                    artists.forEachIndexed { idx, entry ->
                        val ratio = if (entry.playCount > 0L) {
                            (entry.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0.06f, 1f)
                        } else {
                            (entry.totalListenMs.toFloat() / maxListen.toFloat()).coerceIn(0.04f, 1f)
                        }
                        val initial = entry.artist.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(2.dp)
                                    .align(Alignment.BottomStart)
                                    .background(accent.copy(alpha = if (idx == 0) 0.85f else 0.40f))
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = StatsSpacing.rowPaddingH, vertical = StatsSpacing.rowPaddingV),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = TextStyle(
                                        color = if (idx < 3) accent else TextTertiary,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier.width(20.dp)
                                )

                                val artistImageUrl = remember(serverUri, entry.artist, entry.artistKey, entry.imageUrl) {
                                    AaxionUrlBuilder.buildArtistImageUrl(
                                        baseUrl = serverUri,
                                        artistName = entry.artist,
                                        artistKey = entry.artistKey,
                                        imageUrl = entry.imageUrl
                                    ).takeIf { it.isNotBlank() }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = if (idx == 0) 0.22f else 0.11f))
                                        .border(0.8.dp, accent.copy(alpha = 0.28f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (artistImageUrl != null) {
                                        RemoteImage(
                                            url = artistImageUrl,
                                            contentDescription = entry.artist,
                                            contentScale = ContentScale.Crop,
                                            svgMaxSizePx = 128,
                                            modifier = Modifier.fillMaxSize(),
                                            placeholder = {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = initial,
                                                        color = accent,
                                                        fontFamily = ModernSans,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        )
                                    } else {
                                        Text(
                                            text = initial,
                                            color = accent,
                                            fontFamily = ModernSans,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.artist,
                                        color = TextPrimary,
                                        fontFamily = ModernSans,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.uniqueSongs} track${if (entry.uniqueSongs == 1) "" else "s"}",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${entry.playCount} play${if (entry.playCount == 1L) "" else "s"}",
                                        style = TextStyle(
                                            color = if (idx == 0) accent else TextPrimary,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    Text(
                                        text = MusicStatsAnalytics.formatListenDuration(entry.totalListenMs),
                                        style = TextStyle(
                                            color = TextTertiary,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            }
                        }
                        if (idx < artists.lastIndex) {
                            InsetGlassDivider(startIndent = 42.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeviceBreakdownCard(sessions: List<LocalPlaySessionRecord>) {
    val accent = AaxionTheme.accent
    val breakdown = remember(sessions) {
        sessions.groupBy { MusicStatsAnalytics.formatSourceBadge(it.sourceApp) }
            .map { (source, rows) ->
                Triple(
                    source,
                    rows.count { it.countedPlay }.toLong(),
                    rows.sumOf { it.listenedMs.coerceAtLeast(0L) }
                )
            }
            .sortedByDescending { it.third }
    }
    if (breakdown.isEmpty()) return
    val totalMs = remember(breakdown) { breakdown.sumOf { it.third }.coerceAtLeast(1L) }

    GlassCard(
        cornerRadius = CornerRadiusMedium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(StatsSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DEVICE & SOURCE BREAKDOWN",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = TextTertiary
                )
                Text(
                    text = "${breakdown.size} source${if (breakdown.size == 1) "" else "s"}",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.5.sp,
                    color = TextTertiary
                )
            }

            InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                breakdown.forEachIndexed { idx, (source, plays, listenMs) ->
                    val pct = ((listenMs * 100.0) / totalMs.toDouble()).coerceIn(0.0, 100.0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StatsSpacing.rowPaddingH, vertical = StatsSpacing.rowPaddingV),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(accent.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = source,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        Text(
                            text = "$plays play${if (plays == 1L) "" else "s"}",
                            style = TextStyle(
                                color = TextSecondary,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${MusicStatsAnalytics.formatListenDuration(listenMs)} (${pct.toInt()}%)",
                            style = TextStyle(
                                color = TextPrimary,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                    if (idx < breakdown.lastIndex) {
                        InsetGlassDivider(startIndent = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecentSessionsCard(sessions: List<LocalPlaySessionRecord>) {
    val accent = AaxionTheme.accent
    var showAll by remember { mutableStateOf(false) }
    val visibleSessions = remember(sessions, showAll) {
        if (showAll) sessions else sessions.take(COLLAPSED_RECENT_SESSIONS_LIMIT)
    }

    GlassCard(
        cornerRadius = CornerRadiusMedium,
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(
            modifier = Modifier.padding(StatsSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT SESSIONS",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = TextTertiary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap)
                ) {
                    Text(
                        text = "${visibleSessions.size} / ${sessions.size} shown",
                        fontFamily = JetBrainsMono,
                        fontSize = 9.5.sp,
                        color = TextTertiary
                    )
                    if (sessions.size > COLLAPSED_RECENT_SESSIONS_LIMIT) {
                        GlassTonalButton(
                            text = if (showAll) "Show Less" else "Show All (${sessions.size})",
                            icon = if (showAll) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            accentColor = accent,
                            isPrimary = showAll,
                            onClick = { showAll = !showAll }
                        )
                    }
                }
            }

            InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium) {
                visibleSessions.forEachIndexed { idx, rec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StatsSpacing.rowPaddingH, vertical = StatsSpacing.rowPaddingV),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (rec.dirty) AccentAmber else AccentEmerald)
                        )

                        Text(
                            text = MusicStatsAnalytics.formatRelativeSessionTime(rec.startedAtMs),
                            style = TextStyle(
                                color = TextTertiary,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.width(105.dp)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.title.ifBlank { "Unknown Track" },
                                color = TextPrimary,
                                fontFamily = ModernSans,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val artistText = rec.artists.filter { it.isNotBlank() }.joinToString(", ")
                            if (artistText.isNotBlank()) {
                                Text(
                                    text = artistText,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(GlassSurfaceTint)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = MusicStatsAnalytics.formatSourceBadge(rec.sourceApp),
                                fontFamily = JetBrainsMono,
                                fontSize = 9.sp,
                                color = TextSecondary,
                                letterSpacing = 0.5.sp
                            )
                        }

                        val statusText = when {
                            rec.completed -> "COMPLETE"
                            rec.countedPlay -> "PLAYED"
                            else -> "SKIP"
                        }
                        val statusTint = if (rec.countedPlay || rec.completed) AccentEmerald else TextTertiary
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(statusTint.copy(alpha = if (rec.countedPlay || rec.completed) 0.14f else 0.08f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusText,
                                fontFamily = JetBrainsMono,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusTint
                            )
                        }

                        val durPart = if (rec.durationMs > 0L) " / ${TimeFormatHelper.formatDuration(rec.durationMs)}" else ""
                        Text(
                            text = "${TimeFormatHelper.formatDuration(rec.listenedMs)}$durPart",
                            style = TextStyle(
                                color = TextSecondary,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.width(88.dp)
                        )
                    }
                    if (idx < visibleSessions.lastIndex) {
                        InsetGlassDivider(startIndent = 30.dp)
                    }
                }
            }
        }
    }
}

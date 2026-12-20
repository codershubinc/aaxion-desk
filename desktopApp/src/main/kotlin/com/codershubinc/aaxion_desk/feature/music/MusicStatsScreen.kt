package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.media.music.MusicDailyBarPoint
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsAnalytics
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsRange
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsSnapshot
import com.codershubinc.aaxion_desk.core.media.music.MusicTopArtistEntry
import com.codershubinc.aaxion_desk.core.media.music.MusicTopSongEntry
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.ServerSyncSupport
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.network.buildArtworkUrl
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DailyChartMetric(val label: String) {
    TIME("TIME"),
    PLAYS("PLAYS")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicStatsScreen(
    musicStatsDb: MusicStatsDb,
    libraryTracks: List<MusicTrack> = emptyList(),
    serverUri: String = "",
    token: String = "",
    statsSyncManager: StatsSyncManager? = null,
    liveStatsWsClient: LiveStatsWsClient? = null,
    onBackToLibrary: () -> Unit,
    onExitMusicMode: (() -> Unit)? = null,
    onPlayTrack: ((MusicTrack) -> Unit)? = null,
    onSyncNow: (() -> Unit)? = null
) {
    val dbSummary by musicStatsDb.summary.collectAsState()
    val syncStatus = statsSyncManager?.status?.collectAsState()?.value
    val wsUpdateTick = liveStatsWsClient?.lastRemoteStatsUpdateMs?.collectAsState()?.value ?: 0L
    val scope = rememberCoroutineScope()

    var selectedRange by remember { mutableStateOf(MusicStatsRange.DAYS_7) }
    var chartMetric by remember { mutableStateOf(DailyChartMetric.TIME) }
    var manualRefreshTick by remember { mutableStateOf(0) }
    var snapshot by remember {
        mutableStateOf(MusicStatsAnalytics.buildSnapshot(emptyList(), MusicStatsRange.DAYS_7))
    }

    LaunchedEffect(selectedRange, dbSummary, wsUpdateTick, manualRefreshTick) {
        val loaded = withContext(Dispatchers.IO) {
            val sessions = musicStatsDb.getAllSessions(limit = 10_000)
            MusicStatsAnalytics.buildSnapshot(sessions, selectedRange)
        }
        snapshot = loaded
    }

    val tracksById = remember(libraryTracks) {
        libraryTracks.associateBy { it.id }
    }
    val tracksByPath = remember(libraryTracks) {
        libraryTracks.associateBy { it.filePath }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatsHeaderPill(
                    text = "Library",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    tooltip = "Return to Music Library",
                    onClick = onBackToLibrary
                )
                if (onExitMusicMode != null) {
                    AaxionBrandArtwork(
                        asset = AaxionBrandIconAsset.MUSIC_LOGO,
                        contentDescription = "Aaxion Music",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(CornerRadiusPill))
                            .pointerHand()
                            .clickable(onClick = onExitMusicMode)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Music Stats",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = syncStatus?.statusNote ?: "Local SQLite playback analytics",
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 11.5.sp,
                            fontFamily = ModernSans,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                RangeSegmentedControl(
                    selected = selectedRange,
                    onSelect = { selectedRange = it }
                )
                if (statsSyncManager != null) {
                    SecondaryToolbarPill(
                        text = if (syncStatus?.isSyncing == true) "Syncing..." else "Sync Now",
                        icon = Icons.Default.Sync,
                        onClick = {
                            if (syncStatus?.isSyncing != true) {
                                if (onSyncNow != null) {
                                    onSyncNow()
                                } else {
                                    scope.launch(Dispatchers.IO) {
                                        statsSyncManager.onLoggedIn()
                                        manualRefreshTick++
                                    }
                                }
                            }
                        }
                    )
                }
                SecondaryToolbarPill(
                    text = "Refresh",
                    icon = Icons.Default.Refresh,
                    onClick = {
                        musicStatsDb.refreshSummaryState()
                        manualRefreshTick++
                    }
                )
            }
        }

        if (snapshot.recentSessions.isEmpty() && snapshot.totalListenMs == 0L && snapshot.todayPlays == 0L) {
            MusicStatsEmptyState(onBackToLibrary = onBackToLibrary)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "kpis") {
                    StatsKpiRow(
                        snapshot = snapshot,
                        serverSupport = syncStatus?.serverSupport ?: ServerSyncSupport.UNKNOWN
                    )
                }

                item(key = "daily_chart") {
                    DailyActivityChartCard(
                        dailySeries = snapshot.dailySeries,
                        metric = chartMetric,
                        onMetricChange = { chartMetric = it }
                    )
                }

                item(key = "breakdown") {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val twoCol = maxWidth >= 820.dp
                        if (twoCol) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                TopSongsCard(
                                    songs = snapshot.topSongs,
                                    tracksById = tracksById,
                                    tracksByPath = tracksByPath,
                                    serverUri = serverUri,
                                    token = token,
                                    onPlayTrack = onPlayTrack,
                                    modifier = Modifier.weight(1f)
                                )
                                TopArtistsCard(
                                    artists = snapshot.topArtists,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                TopSongsCard(
                                    songs = snapshot.topSongs,
                                    tracksById = tracksById,
                                    tracksByPath = tracksByPath,
                                    serverUri = serverUri,
                                    token = token,
                                    onPlayTrack = onPlayTrack,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                TopArtistsCard(
                                    artists = snapshot.topArtists,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item(key = "recent_sessions") {
                    RecentSessionsCard(sessions = snapshot.recentSessions)
                }
            }
        }
    }
}

@Composable
private fun StatsHeaderPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tooltip: String,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    AaxionTooltip(text = tooltip) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(CornerRadiusCard),
            color = Color.White.copy(alpha = if (isHovered) 0.12f else 0.06f),
            border = BorderStroke(1.dp, if (isHovered) AccentEmerald.copy(alpha = 0.42f) else GlassTonalBorder),
            modifier = Modifier
                .height(36.dp)
                .hoverable(hoverSource)
                .pointerHand()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = text,
                    tint = if (isHovered) AccentEmerald else TextPrimary.copy(alpha = 0.88f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = text,
                    color = TextPrimary,
                    fontSize = 11.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun RangeSegmentedControl(
    selected: MusicStatsRange,
    onSelect: (MusicStatsRange) -> Unit
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(CornerRadiusPill))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(CornerRadiusPill))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicStatsRange.entries.forEach { range ->
            val isSelected = range == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CornerRadiusPill))
                    .background(if (isSelected) AccentEmerald.copy(alpha = 0.18f) else Color.Transparent)
                    .border(
                        width = if (isSelected) 0.8.dp else 0.dp,
                        color = if (isSelected) AccentEmerald.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(CornerRadiusPill)
                    )
                    .pointerHand()
                    .clickable { onSelect(range) }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = range.label,
                    style = TextStyle(
                        color = if (isSelected) AccentEmerald else TextSecondary,
                        fontFamily = JetBrainsMono,
                        fontSize = 10.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

@Composable
private fun StatsKpiRow(
    snapshot: MusicStatsSnapshot,
    serverSupport: ServerSyncSupport
) {
    val syncLabel = when {
        snapshot.unsyncedCount == 0 && serverSupport == ServerSyncSupport.SUPPORTED -> "ALL SYNCED"
        snapshot.unsyncedCount > 0 -> "${snapshot.unsyncedCount} PENDING"
        serverSupport == ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE -> "LOCAL ONLY"
        else -> "LOCAL FIRST"
    }
    val syncColor = when {
        snapshot.unsyncedCount == 0 && serverSupport == ServerSyncSupport.SUPPORTED -> AccentEmerald
        snapshot.unsyncedCount > 0 -> AccentAmber
        else -> TextSecondary
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 780.dp
        if (wide) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatsKpiCard(
                    label = "TODAY",
                    value = snapshot.todayPlays.toString(),
                    subtitle = "${MusicStatsAnalytics.formatListenDuration(snapshot.todayListenMs)} listened",
                    accentColor = AccentEmerald,
                    modifier = Modifier.weight(1f)
                )
                StatsKpiCard(
                    label = "TOTAL PLAYS (${snapshot.range.label})",
                    value = snapshot.totalPlays.toString(),
                    subtitle = "${snapshot.uniqueSongsCount} unique track${if (snapshot.uniqueSongsCount == 1) "" else "s"}",
                    accentColor = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatsKpiCard(
                    label = "LISTEN TIME (${snapshot.range.label})",
                    value = MusicStatsAnalytics.formatListenDuration(snapshot.totalListenMs),
                    subtitle = "${MusicStatsAnalytics.formatListenDuration(snapshot.avgDailyListenMs)} / day avg",
                    accentColor = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatsKpiCard(
                    label = "STREAK & SYNC",
                    value = "${snapshot.currentStreakDays}d",
                    subtitle = syncLabel,
                    subtitleColor = syncColor,
                    accentColor = if (snapshot.currentStreakDays > 0) AccentEmerald else TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsKpiCard(
                        label = "TODAY",
                        value = snapshot.todayPlays.toString(),
                        subtitle = "${MusicStatsAnalytics.formatListenDuration(snapshot.todayListenMs)} listened",
                        accentColor = AccentEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    StatsKpiCard(
                        label = "TOTAL PLAYS",
                        value = snapshot.totalPlays.toString(),
                        subtitle = "${snapshot.uniqueSongsCount} unique tracks",
                        accentColor = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsKpiCard(
                        label = "LISTEN TIME",
                        value = MusicStatsAnalytics.formatListenDuration(snapshot.totalListenMs),
                        subtitle = "${MusicStatsAnalytics.formatListenDuration(snapshot.avgDailyListenMs)} / day avg",
                        accentColor = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatsKpiCard(
                        label = "STREAK & SYNC",
                        value = "${snapshot.currentStreakDays}d",
                        subtitle = syncLabel,
                        subtitleColor = syncColor,
                        accentColor = if (snapshot.currentStreakDays > 0) AccentEmerald else TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsKpiCard(
    label: String,
    value: String,
    subtitle: String,
    accentColor: Color = TextPrimary,
    subtitleColor: Color = TextSecondary,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(CornerRadiusMedium),
        color = Surface1.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, GlassHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = TextTertiary
            )
            Text(
                text = value,
                style = TextStyle(
                    color = accentColor,
                    fontFamily = ModernSans,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = TextStyle(
                    color = subtitleColor,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyActivityChartCard(
    dailySeries: List<MusicDailyBarPoint>,
    metric: DailyChartMetric,
    onMetricChange: (DailyChartMetric) -> Unit
) {
    var hoveredIdx by remember { mutableStateOf<Int?>(null) }
    val activePoint = hoveredIdx?.let { dailySeries.getOrNull(it) } ?: dailySeries.lastOrNull()
    val maxMetric = remember(dailySeries, metric) {
        dailySeries.maxOfOrNull {
            if (metric == DailyChartMetric.TIME) it.totalListenMs else it.playCount
        }?.coerceAtLeast(1L) ?: 1L
    }

    Surface(
        shape = RoundedCornerShape(CornerRadiusMedium),
        color = Surface1.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, GlassHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "DAILY LISTENING ACTIVITY",
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        color = TextTertiary
                    )
                    if (activePoint != null) {
                        Text(
                            text = "${activePoint.dateLocal}  •  ${activePoint.playCount} play${if (activePoint.playCount == 1L) "" else "s"}  •  ${MusicStatsAnalytics.formatListenDuration(activePoint.totalListenMs)}",
                            style = TextStyle(
                                color = if (hoveredIdx != null) AccentEmerald else TextSecondary,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(CornerRadiusPill))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    DailyChartMetric.entries.forEach { m ->
                        val isSel = m == metric
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CornerRadiusPill))
                                .background(if (isSel) AccentEmerald.copy(alpha = 0.18f) else Color.Transparent)
                                .pointerHand()
                                .clickable { onMetricChange(m) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = m.label,
                                fontFamily = JetBrainsMono,
                                fontSize = 9.5.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) AccentEmerald else TextTertiary
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .pointerInput(dailySeries.size) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Move -> {
                                        val pos = event.changes.firstOrNull()?.position
                                        if (pos != null && size.width > 0 && dailySeries.isNotEmpty()) {
                                            val slotW = size.width.toFloat() / dailySeries.size.toFloat()
                                            hoveredIdx = (pos.x / slotW).toInt().coerceIn(0, dailySeries.lastIndex)
                                        }
                                    }
                                    PointerEventType.Exit -> hoveredIdx = null
                                    else -> Unit
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = dailySeries.size
                    if (count == 0) return@Canvas
                    val gridColor = Color.White.copy(alpha = 0.06f)
                    val topPad = 8.dp.toPx()
                    val bottomPad = 4.dp.toPx()
                    val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

                    // Subtle horizontal guide lines
                    for (line in 0..2) {
                        val y = topPad + (chartH * (line / 2f))
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                    }

                    val slotW = size.width / count.toFloat()
                    val barW = (slotW * 0.62f).coerceIn(3.dp.toPx(), 42.dp.toPx())
                    val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                    dailySeries.forEachIndexed { idx, pt ->
                        val rawVal = if (metric == DailyChartMetric.TIME) pt.totalListenMs else pt.playCount
                        val fraction = (rawVal.toFloat() / maxMetric.toFloat()).coerceIn(0f, 1f)
                        val barH = if (rawVal > 0L) (fraction * chartH).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
                        val left = idx * slotW + (slotW - barW) / 2f
                        val top = topPad + chartH - barH
                        val isHover = hoveredIdx == idx

                        val brush = when {
                            rawVal <= 0L -> Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.05f))
                            )
                            isHover || pt.isToday -> Brush.verticalGradient(
                                listOf(AccentEmerald, AccentEmerald.copy(alpha = 0.45f))
                            )
                            else -> Brush.verticalGradient(
                                listOf(AccentEmerald.copy(alpha = 0.78f), AccentEmerald.copy(alpha = 0.24f))
                            )
                        }
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(left, top),
                            size = Size(barW, barH),
                            cornerRadius = corner
                        )
                    }
                }
            }

            // Axis labels (sparse on 30D / ALL to prevent crowding)
            val labelStep = when {
                dailySeries.size <= 10 -> 1
                dailySeries.size <= 35 -> 5
                else -> 12
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                dailySeries.forEachIndexed { idx, pt ->
                    val showLabel = idx % labelStep == 0 || idx == dailySeries.lastIndex
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (showLabel) {
                            Text(
                                text = pt.shortLabel,
                                style = TextStyle(
                                    color = if (pt.isToday || hoveredIdx == idx) AccentEmerald else TextTertiary,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopSongsCard(
    songs: List<MusicTopSongEntry>,
    tracksById: Map<Long, MusicTrack>,
    tracksByPath: Map<String, MusicTrack>,
    serverUri: String,
    token: String,
    onPlayTrack: ((MusicTrack) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val maxPlays = remember(songs) { songs.maxOfOrNull { maxOf(it.playCount, 1L) } ?: 1L }
    val maxListen = remember(songs) { songs.maxOfOrNull { maxOf(it.totalListenMs, 1L) } ?: 1L }

    Surface(
        shape = RoundedCornerShape(CornerRadiusMedium),
        color = Surface1.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, GlassHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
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
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(if (isHovered) Color.White.copy(alpha = 0.06f) else Surface2.copy(alpha = 0.35f))
                            .hoverable(hoverSource)
                            .then(
                                if (matchedTrack != null && onPlayTrack != null) {
                                    Modifier.pointerHand().clickable { onPlayTrack(matchedTrack) }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        // Proportional background fill bar
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(end = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(2.dp)
                                    .align(Alignment.BottomStart)
                                    .background(AccentEmerald.copy(alpha = if (idx == 0) 0.85f else 0.45f))
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = TextStyle(
                                    color = if (idx < 3) AccentEmerald else TextTertiary,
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
                                            tint = AccentEmerald,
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
                                        color = if (idx == 0) AccentEmerald else TextPrimary,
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
                }
            }
        }
    }
}

@Composable
private fun TopArtistsCard(
    artists: List<MusicTopArtistEntry>,
    modifier: Modifier = Modifier
) {
    val maxPlays = remember(artists) { artists.maxOfOrNull { maxOf(it.playCount, 1L) } ?: 1L }
    val maxListen = remember(artists) { artists.maxOfOrNull { maxOf(it.totalListenMs, 1L) } ?: 1L }

    Surface(
        shape = RoundedCornerShape(CornerRadiusMedium),
        color = Surface1.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, GlassHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                artists.forEachIndexed { idx, entry ->
                    val ratio = if (entry.playCount > 0L) {
                        (entry.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0.06f, 1f)
                    } else {
                        (entry.totalListenMs.toFloat() / maxListen.toFloat()).coerceIn(0.04f, 1f)
                    }
                    val initial = entry.artist.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .background(Surface2.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .height(2.dp)
                                .align(Alignment.BottomStart)
                                .background(AccentEmerald.copy(alpha = if (idx == 0) 0.85f else 0.40f))
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = TextStyle(
                                    color = if (idx < 3) AccentEmerald else TextTertiary,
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
                                    .clip(CircleShape)
                                    .background(AccentEmerald.copy(alpha = if (idx == 0) 0.22f else 0.11f))
                                    .border(0.8.dp, AccentEmerald.copy(alpha = 0.28f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial,
                                    color = AccentEmerald,
                                    fontFamily = ModernSans,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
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
                                        color = if (idx == 0) AccentEmerald else TextPrimary,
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
                }
            }
        }
    }
}

@Composable
private fun RecentSessionsCard(sessions: List<LocalPlaySessionRecord>) {
    Surface(
        shape = RoundedCornerShape(CornerRadiusMedium),
        color = Surface1.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, GlassHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT LISTENING SESSIONS",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = TextTertiary
                )
                Text(
                    text = "${sessions.size} latest",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.5.sp,
                    color = TextTertiary
                )
            }

            sessions.forEach { rec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerRadiusSmall))
                        .background(Surface2.copy(alpha = 0.28f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                            .background(Color.White.copy(alpha = 0.06f))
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
            }
        }
    }
}

@Composable
private fun MusicStatsEmptyState(onBackToLibrary: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(CornerRadiusCard),
            color = Surface1.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, GlassHairline)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 36.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(AccentEmerald.copy(alpha = 0.14f))
                        .border(1.dp, AccentEmerald.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = "No listening stats yet",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Play a few tracks to track listening time, streaks, top artists, and cross-device sync.",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                SecondaryToolbarPill(
                    text = "Go to Library",
                    icon = Icons.Default.GraphicEq,
                    onClick = onBackToLibrary
                )
            }
        }
    }
}

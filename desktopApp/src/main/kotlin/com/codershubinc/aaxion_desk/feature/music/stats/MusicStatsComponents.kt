package com.codershubinc.aaxion_desk.feature.music.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.music.MusicDailyBarPoint
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsAnalytics
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsRange
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsSnapshot
import com.codershubinc.aaxion_desk.core.network.ServerSyncSupport
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

internal object StatsSpacing {
    val screenGap = 16.dp
    val sectionGap = 14.dp
    val kpiGap = 12.dp
    val compactGap = 10.dp
    val controlGap = 7.dp
    val cardPadding = 16.dp
    val kpiPaddingH = 16.dp
    val kpiPaddingV = 14.dp
    val rowPaddingH = 12.dp
    val rowPaddingV = 9.dp
    val listBottomPadding = 24.dp
    val chartHeight = 150.dp
    val emptyPaddingH = 36.dp
    val emptyPaddingV = 32.dp
}

internal enum class DailyChartMetric(val label: String) {
    TIME("TIME"),
    PLAYS("PLAYS")
}

@Composable
internal fun RangeSegmentedControl(
    selected: MusicStatsRange,
    onSelect: (MusicStatsRange) -> Unit
) {
    val accent = AaxionTheme.accent
    Row(
        horizontalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicStatsRange.entries.forEach { range ->
            GlassTonalButton(
                text = range.label,
                isPrimary = range == selected,
                accentColor = accent,
                onClick = { onSelect(range) }
            )
        }
    }
}

@Composable
internal fun StatsKpiRow(
    snapshot: MusicStatsSnapshot,
    serverSupport: ServerSyncSupport
) {
    val accent = AaxionTheme.accent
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StatsSpacing.kpiGap)) {
                StatsKpiCard(
                    label = "TODAY",
                    value = snapshot.todayPlays.toString(),
                    subtitle = "${MusicStatsAnalytics.formatListenDuration(snapshot.todayListenMs)} listened",
                    accentColor = accent,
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
            Column(verticalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)) {
                    StatsKpiCard(
                        label = "TODAY",
                        value = snapshot.todayPlays.toString(),
                        subtitle = "${MusicStatsAnalytics.formatListenDuration(snapshot.todayListenMs)} listened",
                        accentColor = accent,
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)) {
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
internal fun StatsKpiCard(
    label: String,
    value: String,
    subtitle: String,
    accentColor: Color = TextPrimary,
    subtitleColor: Color = TextSecondary,
    modifier: Modifier = Modifier
) {
    GlassCard(
        cornerRadius = CornerRadiusMedium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = StatsSpacing.kpiPaddingH,
                vertical = StatsSpacing.kpiPaddingV
            ),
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
internal fun DailyActivityChartCard(
    dailySeries: List<MusicDailyBarPoint>,
    metric: DailyChartMetric,
    onMetricChange: (DailyChartMetric) -> Unit
) {
    val accent = AaxionTheme.accent
    var hoveredIdx by remember { mutableStateOf<Int?>(null) }
    val activePoint = hoveredIdx?.let { dailySeries.getOrNull(it) } ?: dailySeries.lastOrNull()
    val maxMetric = remember(dailySeries, metric) {
        dailySeries.maxOfOrNull {
            if (metric == DailyChartMetric.TIME) it.totalListenMs else it.playCount
        }?.coerceAtLeast(1L) ?: 1L
    }

    GlassCard(
        cornerRadius = CornerRadiusMedium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(StatsSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(StatsSpacing.kpiGap)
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
                                color = if (hoveredIdx != null) accent else TextSecondary,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap)) {
                    DailyChartMetric.entries.forEach { m ->
                        GlassTonalButton(
                            text = m.label,
                            isPrimary = m == metric,
                            accentColor = accent,
                            onClick = { onMetricChange(m) }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StatsSpacing.chartHeight)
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
                    val topPad = 8.dp.toPx()
                    val bottomPad = 4.dp.toPx()
                    val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

                    for (line in 0..2) {
                        val y = topPad + (chartH * (line / 2f))
                        drawLine(
                            color = GlassDividerSubtle,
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
                                listOf(accent, accent.copy(alpha = 0.45f))
                            )
                            else -> Brush.verticalGradient(
                                listOf(accent.copy(alpha = 0.78f), accent.copy(alpha = 0.24f))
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
                                    color = if (pt.isToday || hoveredIdx == idx) accent else TextTertiary,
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
internal fun MusicStatsEmptyState(onBackToLibrary: () -> Unit) {
    val accent = AaxionTheme.accent
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        GlassCard {
            Column(
                modifier = Modifier.padding(
                    horizontal = StatsSpacing.emptyPaddingH,
                    vertical = StatsSpacing.emptyPaddingV
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(StatsSpacing.kpiGap)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = accent,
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
                GlassButton(
                    text = "Go to Library",
                    icon = Icons.Default.GraphicEq,
                    isPrimary = true,
                    accentColor = accent,
                    onClick = onBackToLibrary
                )
            }
        }
    }
}

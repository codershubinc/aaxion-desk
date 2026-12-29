package com.codershubinc.aaxion_desk.feature.music.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.StatsBackupManager
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsAnalytics
import com.codershubinc.aaxion_desk.core.media.music.MusicStatsRange
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.ServerSyncSupport
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MusicTextMuted
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicStatsScreen(
    musicStatsDb: MusicStatsDb,
    libraryTracks: List<MusicTrack> = emptyList(),
    serverUri: String = "",
    token: String = "",
    statsSyncManager: StatsSyncManager? = null,
    statsBackupManager: StatsBackupManager? = null,
    liveStatsWsClient: LiveStatsWsClient? = null,
    onBackToLibrary: () -> Unit,
    onExitMusicMode: (() -> Unit)? = null,
    onPlayTrack: ((MusicTrack) -> Unit)? = null,
    onSyncNow: (() -> Unit)? = null
) {
    val accent = AaxionTheme.accent
    val dbSummary by musicStatsDb.summary.collectAsState()
    val syncStatus = statsSyncManager?.status?.collectAsState()?.value
    val wsUpdateTick = liveStatsWsClient?.lastRemoteStatsUpdateMs?.collectAsState()?.value ?: 0L
    val scope = rememberCoroutineScope()

    var selectedRange by remember { mutableStateOf(MusicStatsRange.DAYS_7) }
    var chartMetric by remember { mutableStateOf(DailyChartMetric.TIME) }
    var manualRefreshTick by remember { mutableStateOf(0) }
    var showBackupDialog by remember { mutableStateOf(false) }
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

    val tracksById = remember(libraryTracks) { libraryTracks.associateBy { it.id } }
    val tracksByPath = remember(libraryTracks) { libraryTracks.associateBy { it.filePath } }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(StatsSpacing.screenGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StatsSpacing.compactGap)
            ) {
                GlassTonalButton(
                    text = "Library",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    accentColor = accent,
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
                            color = MusicTextMuted,
                            fontSize = 11.5.sp,
                            fontFamily = ModernSans,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap, Alignment.CenterVertically),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                RangeSegmentedControl(
                    selected = selectedRange,
                    onSelect = { selectedRange = it }
                )
                if (statsSyncManager != null) {
                    GlassTonalButton(
                        text = if (syncStatus?.isSyncing == true) "Syncing..." else "Sync Now",
                        icon = Icons.Default.Sync,
                        accentColor = accent,
                        isPrimary = syncStatus?.isSyncing == true,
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
                GlassPillIconButton(
                    icon = Icons.Default.Archive,
                    contentDescription = "Backups & Data",
                    tooltip = "Stats Backups & Sync",
                    onClick = { showBackupDialog = true }
                )
                GlassPillIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh Stats",
                    tooltip = "Refresh stats",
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
                verticalArrangement = Arrangement.spacedBy(StatsSpacing.sectionGap),
                contentPadding = PaddingValues(bottom = StatsSpacing.listBottomPadding)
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
                                horizontalArrangement = Arrangement.spacedBy(StatsSpacing.sectionGap),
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
                                    serverUri = serverUri,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(StatsSpacing.sectionGap)) {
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
                                    serverUri = serverUri,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item(key = "device_breakdown") {
                    DeviceBreakdownCard(sessions = snapshot.recentSessions)
                }

                item(key = "recent_sessions") {
                    RecentSessionsCard(sessions = snapshot.recentSessions)
                }
            }
        }
    }

    if (showBackupDialog) {
        MusicStatsBackupDialog(
            musicStatsDb = musicStatsDb,
            statsSyncManager = statsSyncManager,
            statsBackupManager = statsBackupManager,
            onSyncNow = onSyncNow,
            onDismiss = { showBackupDialog = false }
        )
    }
}

package com.codershubinc.aaxion_desk.feature.music.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.StatsBackupManager
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassDialog
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.InsetGroupedGlassCard
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Paths

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicStatsBackupDialog(
    musicStatsDb: MusicStatsDb,
    statsSyncManager: StatsSyncManager?,
    statsBackupManager: StatsBackupManager?,
    onSyncNow: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val accent = AaxionTheme.accent
    val summary by musicStatsDb.summary.collectAsState()
    val syncStatus = statsSyncManager?.status?.collectAsState()?.value
    val scope = rememberCoroutineScope()
    var confirmWipe by remember { mutableStateOf(false) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Stats Backups & Sync",
        subtitle = "Export, merge-import, or trigger telemetry sync",
        actions = {
            GlassButton(
                text = "Close",
                onClick = onDismiss
            )
        }
    ) {
        InsetGroupedGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(StatsSpacing.kpiPaddingH),
                verticalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap)
            ) {
                Text(
                    text = "${summary.totalPlays} plays (${summary.todayPlays} today) • ${StringFormatters.formatDurationMs(summary.totalListenMs)} • ${summary.unsyncedCount} pending sync",
                    color = TextPrimary,
                    style = MonoSmall,
                    fontWeight = FontWeight.Medium
                )
                if (syncStatus != null) {
                    Text(
                        text = syncStatus.statusNote,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                if (statsBackupManager != null) {
                    Text(
                        text = "Rolling backups: ${DesktopAppPaths.dataDir.resolve("backups")}",
                        color = TextTertiary,
                        style = MonoSmall
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(StatsSpacing.controlGap)
        ) {
            if (statsSyncManager != null) {
                GlassTonalButton(
                    text = if (syncStatus?.isSyncing == true) "Syncing..." else "Sync Now",
                    icon = Icons.Default.Sync,
                    accentColor = accent,
                    isPrimary = true,
                    onClick = {
                        if (syncStatus?.isSyncing != true) {
                            if (onSyncNow != null) {
                                onSyncNow()
                            } else {
                                scope.launch(Dispatchers.IO) {
                                    val ok = statsSyncManager.onLoggedIn()
                                    withContext(Dispatchers.Main) {
                                        if (ok) AaxionToast.success("Playback stats synced")
                                        else AaxionToast.show("Saved locally; server sync unavailable")
                                    }
                                }
                            }
                        }
                    }
                )
            }

            if (statsBackupManager != null) {
                GlassTonalButton(
                    text = "Export Backup",
                    icon = Icons.Default.Save,
                    accentColor = accent,
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val dialog = withContext(Dispatchers.Main) {
                                FileDialog(null as Frame?, "Export Playback Backup", FileDialog.SAVE).apply {
                                    file = "aaxion_playback_backup.json.gz"
                                    isVisible = true
                                }
                            }
                            val dir = dialog.directory
                            val name = dialog.file
                            if (!dir.isNullOrBlank() && !name.isNullOrBlank()) {
                                runCatching { statsBackupManager.exportBackupToFile(Paths.get(dir, name)) }
                                    .onSuccess { AaxionToast.success("Backup saved to ${it.fileName}") }
                                    .onFailure { AaxionToast.error("Export failed: ${it.message}") }
                            }
                        }
                    }
                )
                GlassTonalButton(
                    text = "Import & Merge",
                    icon = Icons.Default.Download,
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val dialog = withContext(Dispatchers.Main) {
                                FileDialog(null as Frame?, "Import Playback Backup", FileDialog.LOAD).apply {
                                    isVisible = true
                                }
                            }
                            val dir = dialog.directory
                            val name = dialog.file
                            if (!dir.isNullOrBlank() && !name.isNullOrBlank()) {
                                runCatching { statsBackupManager.importBackupFromFile(Paths.get(dir, name)) }
                                    .onSuccess { res ->
                                        AaxionToast.success("Merged ${res.musicSessionsMerged} plays & ${res.playbackItemsMerged} video states")
                                    }
                                    .onFailure { AaxionToast.error("Import failed: ${it.message}") }
                            }
                        }
                    }
                )
            }

            GlassTonalButton(
                text = if (confirmWipe) "Confirm Wipe Stats" else "Wipe Local Stats",
                icon = Icons.Default.DeleteSweep,
                accentColor = AaxionDanger,
                isPrimary = confirmWipe,
                onClick = {
                    if (!confirmWipe) {
                        confirmWipe = true
                    } else {
                        confirmWipe = false
                        scope.launch(Dispatchers.IO) {
                            musicStatsDb.wipeAllData()
                            AaxionToast.show("Local music stats wiped")
                        }
                    }
                }
            )
        }
    }
}

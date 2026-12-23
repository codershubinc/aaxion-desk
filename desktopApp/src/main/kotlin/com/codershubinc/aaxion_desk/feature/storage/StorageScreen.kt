package com.codershubinc.aaxion_desk.feature.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoMedium
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private object StorageSpacing {
    val sectionGap = 16.dp
    val gridGap = 12.dp
    val compactGap = 8.dp
    val cardPadding = 16.dp
    val summaryPaddingH = 18.dp
    val summaryPaddingV = 14.dp
    val loadingPadding = 40.dp
}

@Composable
fun StorageScreen(
    storageInfo: StorageInfoResponse?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenMountInDrive: (String) -> Unit
) {
    val accent = AaxionTheme.accent

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(StorageSpacing.sectionGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Storage Volumes",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Click any host partition or mounted external drive to browse it in Drive",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )
            }
            GlassTonalButton(
                text = if (isLoading) "Refreshing..." else "Refresh",
                icon = Icons.Default.Refresh,
                accentColor = accent,
                isPrimary = isLoading,
                tooltip = "Refresh storage volumes",
                onClick = { if (!isLoading) onRefresh() }
            )
        }

        if (isLoading && storageInfo == null) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(StorageSpacing.loadingPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = accent)
            }
        } else if (storageInfo == null) {
            GlassCard(
                accent = AaxionDanger,
                cornerRadius = CornerRadiusMedium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(StorageSpacing.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(StorageSpacing.compactGap)
                    ) {
                        Text("Storage metrics unavailable", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Unable to fetch ${ApiEndpoints.SYSTEM.STORAGE} from the server.",
                            color = TextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                    GlassButton(
                        text = "Retry",
                        icon = Icons.Default.Refresh,
                        isPrimary = true,
                        accentColor = accent,
                        onClick = onRefresh
                    )
                }
            }
        } else {
            val extList = storageInfo.externalDevices.orEmpty()
            val totalCapacity = remember(storageInfo) {
                storageInfo.total + extList.sumOf { it.total }
            }
            val totalFree = remember(storageInfo) {
                storageInfo.available + extList.sumOf { it.available }
            }
            val totalUsed = remember(storageInfo) {
                storageInfo.used + extList.sumOf { it.used }
            }

            // Desktop Capacity Summary Strip
            GlassCard(
                accent = accent,
                isHighlighted = true,
                cornerRadius = CornerRadiusMedium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = StorageSpacing.summaryPaddingH,
                        vertical = StorageSpacing.summaryPaddingV
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StorageMetricBlock(
                        label = "VOLUMES",
                        value = "${1 + extList.size} Mounted",
                        valueColor = accent
                    )
                    StorageMetricBlock(
                        label = "USED",
                        value = StringFormatters.formatFileSize(totalUsed),
                        valueColor = TextPrimary
                    )
                    StorageMetricBlock(
                        label = "AVAILABLE",
                        value = StringFormatters.formatFileSize(totalFree),
                        valueColor = AccentEmerald
                    )
                    StorageMetricBlock(
                        label = "TOTAL CAPACITY",
                        value = StringFormatters.formatFileSize(totalCapacity),
                        valueColor = TextSecondary
                    )
                }
            }

            // 2-column desktop volume grid
            val allTiles = buildList {
                add(
                    StorageTileSpec(
                        title = "System Volume",
                        subtitleBadge = "HOST • ${StringFormatters.formatFileSize(storageInfo.total)} total",
                        mountPoint = "/",
                        icon = Icons.Rounded.Dns,
                        baseTint = accent,
                        used = storageInfo.used,
                        total = storageInfo.total,
                        usagePct = storageInfo.usagePercentage
                    )
                )
                extList.forEach { dev ->
                    add(
                        StorageTileSpec(
                            title = dev.displayName,
                            subtitleBadge = "${dev.filesystemType.uppercase().ifBlank { "EXT" }} • ${StringFormatters.formatFileSize(dev.total)}",
                            mountPoint = dev.mountPoint.ifBlank { "/" },
                            icon = Icons.Rounded.Usb,
                            baseTint = StreamerOrange,
                            used = dev.used,
                            total = dev.total,
                            usagePct = dev.usagePercentage
                        )
                    )
                }
            }

            allTiles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(StorageSpacing.gridGap)
                ) {
                    pair.forEach { spec ->
                        StorageVolumeTile(
                            title = spec.title,
                            subtitleBadge = spec.subtitleBadge,
                            mountPoint = spec.mountPoint,
                            icon = spec.icon,
                            baseTint = spec.baseTint,
                            usedBytes = spec.used,
                            totalBytes = spec.total,
                            usagePercentage = spec.usagePct,
                            onClick = { onOpenMountInDrive(spec.mountPoint) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            if (extList.isEmpty()) {
                GlassCard(
                    cornerRadius = CornerRadiusMedium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(StorageSpacing.cardPadding)) {
                        Text("No external USB/storage drives mounted", color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private data class StorageTileSpec(
    val title: String,
    val subtitleBadge: String,
    val mountPoint: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val baseTint: androidx.compose.ui.graphics.Color,
    val used: Long,
    val total: Long,
    val usagePct: Double
)

@Composable
private fun StorageMetricBlock(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            color = TextTertiary,
            fontSize = 9.5.sp,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Text(
            text = value,
            color = valueColor,
            style = MonoMedium
        )
    }
}

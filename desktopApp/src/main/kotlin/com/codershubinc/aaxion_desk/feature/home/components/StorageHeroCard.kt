package com.codershubinc.aaxion_desk.feature.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.feature.storage.StorageVolumeTile
import com.codershubinc.aaxion_desk.ui.designsystem.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private data class HomeVolumeEntry(
    val title: String,
    val badge: String,
    val mountPoint: String,
    val usedBytes: Long,
    val totalBytes: Long,
    val usagePercentage: Double,
    val isExternal: Boolean
)

@Composable
fun StorageHeroCard(
    storageInfo: StorageInfoResponse?,
    isLoading: Boolean,
    accentColor: Color,
    onOpenStorageHub: () -> Unit,
    onSelectMountPoint: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val volumes = if (storageInfo == null) {
        emptyList()
    } else {
        buildList {
            add(
                HomeVolumeEntry(
                    title = "System Volume",
                    badge = "HOST",
                    mountPoint = "/",
                    usedBytes = storageInfo.used,
                    totalBytes = storageInfo.total,
                    usagePercentage = storageInfo.usagePercentage,
                    isExternal = false
                )
            )
            storageInfo.externalDevices.orEmpty().forEach { dev ->
                add(
                    HomeVolumeEntry(
                        title = dev.displayName,
                        badge = "USB",
                        mountPoint = dev.mountPoint.ifBlank { "/" },
                        usedBytes = dev.used,
                        totalBytes = dev.total,
                        usagePercentage = dev.usagePercentage,
                        isExternal = true
                    )
                )
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "STORAGE VOLUMES",
                color = TextTertiary,
                fontSize = 11.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(CornerRadiusPill))
                    .pointerHand()
                    .clickable(onClick = onOpenStorageHub)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("Storage Hub", color = accentColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.width(2.dp))
                Icon(Icons.Default.ChevronRight, contentDescription = "Open Storage Hub", tint = accentColor, modifier = Modifier.size(14.dp))
            }
        }

        when {
            volumes.isNotEmpty() -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    volumes.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { vol ->
                                StorageVolumeTile(
                                    title = vol.title,
                                    subtitleBadge = vol.badge,
                                    mountPoint = vol.mountPoint,
                                    icon = if (vol.isExternal) Icons.Rounded.Usb else Icons.Rounded.Dns,
                                    baseTint = if (vol.isExternal) StreamerOrange else accentColor,
                                    usedBytes = vol.usedBytes,
                                    totalBytes = vol.totalBytes,
                                    usagePercentage = vol.usagePercentage,
                                    onClick = { onSelectMountPoint(vol.mountPoint) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            isLoading -> {
                ActionSectionCard {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                }
            }
            else -> {
                ActionSectionCard(modifier = Modifier.pointerHand().clickable(onClick = onOpenStorageHub)) {
                    Text(
                        text = "Storage metrics unavailable — click to inspect in Storage Hub",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

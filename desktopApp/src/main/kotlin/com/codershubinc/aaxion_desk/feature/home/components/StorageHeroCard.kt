package com.codershubinc.aaxion_desk.feature.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Folder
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.model.AccessibleDirDto
import com.codershubinc.aaxion_desk.core.model.AccessibleDirsResponse
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.feature.storage.StorageVolumeTile
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusTiny
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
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
    modifier: Modifier = Modifier,
    accessibleDirs: AccessibleDirsResponse? = null
) {
    val showAccessibleDirs = accessibleDirs != null && (
        accessibleDirs.restricted ||
            (storageInfo == null && accessibleDirs.directories.isNotEmpty())
        )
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
                text = if (showAccessibleDirs) "ACCESSIBLE DIRECTORIES" else "STORAGE VOLUMES",
                color = TextTertiary,
                fontSize = 11.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp
            )
            if (!showAccessibleDirs) {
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
        }

        when {
            showAccessibleDirs -> {
                val dirs = accessibleDirs!!.directories
                if (!accessibleDirs.canReadFiles || dirs.isEmpty()) {
                    ActionSectionCard {
                        Text(
                            text = if (!accessibleDirs.canReadFiles) {
                                "You don't have permission to browse directories."
                            } else {
                                "No accessible directories assigned."
                            },
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        dirs.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { dir ->
                                    AccessibleDirectoryTile(
                                        dir = dir,
                                        accentColor = accentColor,
                                        onClick = { onSelectMountPoint(dir.path) },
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
            }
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

@Composable
private fun AccessibleDirectoryTile(
    dir: AccessibleDirDto,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (!dir.exists) AaxionDanger else if (dir.canWrite) AccentEmerald else accentColor
    val badge = when {
        !dir.exists -> "MISSING"
        dir.canWrite -> "R/W"
        else -> "READ"
    }
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GlassBrushes.glassSurface(accent = tint, isHighlighted = false))
            .border(0.75.dp, GlassBrushes.specularBorder(tint.copy(alpha = 0.35f)), shape)
            .pointerHand(dir.exists)
            .clickable(enabled = dir.exists, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(tint.copy(alpha = 0.15f))
                .border(0.5.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusSmall)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Folder, contentDescription = dir.name, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = dir.name.ifBlank { dir.path },
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CornerRadiusTiny))
                        .background(tint.copy(alpha = 0.16f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        color = tint,
                        fontSize = 8.5.sp,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = dir.path,
                color = TextSecondary,
                fontSize = 10.sp,
                fontFamily = JetBrainsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

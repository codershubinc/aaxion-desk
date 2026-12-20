package com.codershubinc.aaxion_desk.feature.storage

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AaxionWarning
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import java.util.Locale
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusTiny

@Composable
fun SidebarStorageDevices(
    storageInfo: StorageInfoResponse?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onSelectMount: (String) -> Unit,
    onStorageHeaderClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = AaxionTheme.accent
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "STORAGE",
                color = TextTertiary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(CornerRadiusTiny))
                    .pointerHand()
                    .clickable(onClick = onStorageHeaderClick)
                    .padding(horizontal = 2.dp, vertical = 2.dp)
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .pointerHand()
                    .clickable(onClick = onRefresh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Storage",
                    tint = TextTertiary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (isLoading && storageInfo == null) {
            Box(
                modifier = Modifier.fillMaxWidth().height(36.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = accentColor, strokeWidth = 1.5.dp, modifier = Modifier.size(14.dp))
            }
        } else if (storageInfo != null) {
            StorageVolumeTile(
                title = "System Volume",
                subtitleBadge = "HOST",
                mountPoint = "/",
                icon = Icons.Rounded.Dns,
                baseTint = accentColor,
                usedBytes = storageInfo.used,
                totalBytes = storageInfo.total,
                usagePercentage = storageInfo.usagePercentage,
                onClick = { onSelectMount("/") }
            )

            storageInfo.externalDevices.orEmpty().forEach { dev ->
                Spacer(modifier = Modifier.height(6.dp))
                StorageVolumeTile(
                    title = dev.displayName,
                    subtitleBadge = "USB",
                    mountPoint = dev.mountPoint,
                    icon = Icons.Rounded.Usb,
                    baseTint = StreamerOrange,
                    usedBytes = dev.used,
                    totalBytes = dev.total,
                    usagePercentage = dev.usagePercentage,
                    onClick = { onSelectMount(dev.mountPoint.ifBlank { "/" }) }
                )
            }
        }
    }
}

@Composable
fun StorageVolumeTile(
    title: String,
    subtitleBadge: String,
    mountPoint: String,
    icon: ImageVector,
    baseTint: Color,
    usedBytes: Long,
    totalBytes: Long,
    usagePercentage: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeUsage = if (usagePercentage.isNaN()) 0.0 else usagePercentage
    val rawProgress = (safeUsage / 100f).toFloat().coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "storage_progress"
    )
    val statusTint = when {
        rawProgress >= 0.90f -> AaxionDanger
        rawProgress >= 0.75f -> AaxionWarning
        else -> baseTint
    }
    val freeBytes = (totalBytes - usedBytes).coerceAtLeast(0L)
    val shape = RoundedCornerShape(CornerRadiusPill)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GlassBrushes.glassSurface(accent = statusTint, isHighlighted = false))
            .border(0.75.dp, GlassBrushes.specularBorder(statusTint.copy(alpha = 0.35f)), shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(statusTint.copy(alpha = 0.15f))
                    .border(0.5.dp, statusTint.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusSmall)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = statusTint, modifier = Modifier.size(14.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusTiny))
                            .background(statusTint.copy(alpha = 0.16f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(text = subtitleBadge, color = statusTint, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = mountPoint,
                    color = TextSecondary,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = String.format(Locale.US, "%.0f%%", safeUsage),
                color = statusTint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            if (animatedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(listOf(statusTint.copy(alpha = 0.70f), statusTint))
                        )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${StringFormatters.formatFileSize(usedBytes)} used",
                color = TextSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${StringFormatters.formatFileSize(freeBytes)} free",
                color = TextSecondary,
                fontSize = 9.5.sp
            )
        }
    }
}

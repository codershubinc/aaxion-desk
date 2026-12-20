package com.codershubinc.aaxion_desk.feature.storage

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AaxionWarning
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StreamerOrange
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import java.util.Locale
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusTiny

data class DrivePopupEntry(
    val title: String,
    val badge: String,
    val mountPoint: String,
    val availableBytes: Long,
    val usagePercentage: Double,
    val isExternal: Boolean
)

fun buildDrivePopupEntries(storageInfo: StorageInfoResponse?): List<DrivePopupEntry> {
    if (storageInfo == null) return emptyList()
    return buildList {
        add(
            DrivePopupEntry(
                title = "System Volume",
                badge = "HOST",
                mountPoint = "/",
                availableBytes = storageInfo.available,
                usagePercentage = storageInfo.usagePercentage,
                isExternal = false
            )
        )
        storageInfo.externalDevices.orEmpty().forEach { dev ->
            add(
                DrivePopupEntry(
                    title = dev.displayName,
                    badge = "USB",
                    mountPoint = dev.mountPoint.ifBlank { "/" },
                    availableBytes = dev.available,
                    usagePercentage = dev.usagePercentage,
                    isExternal = true
                )
            )
        }
    }
}

/**
 * Compact hover popup anchored next to the sidebar "My Drive" nav tile,
 * listing host and external mounted drives for 1-click navigation.
 */
@Composable
fun SidebarDriveMountPopup(
    expanded: Boolean,
    storageInfo: StorageInfoResponse?,
    isLoading: Boolean,
    onHoverChanged: (Boolean) -> Unit,
    onSelectMount: (String) -> Unit,
    onDismissRequest: () -> Unit
) {
    if (!expanded) return

    val accent = AaxionTheme.accent
    val entries = remember(storageInfo) { buildDrivePopupEntries(storageInfo) }

    val positionProvider = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val spaceRight = windowSize.width - anchorBounds.right
                val x = if (spaceRight >= popupContentSize.width) {
                    anchorBounds.right - 2
                } else {
                    (anchorBounds.left - popupContentSize.width + 2).coerceAtLeast(0)
                }
                val y = anchorBounds.top.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
                return IntOffset(x, y)
            }
        }
    }

    val popupHoverSource = remember { MutableInteractionSource() }
    val isPopupHovered by popupHoverSource.collectIsHoveredAsState()
    LaunchedEffect(isPopupHovered) {
        onHoverChanged(isPopupHovered)
    }
    DisposableEffect(Unit) {
        onDispose { onHoverChanged(false) }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = false, dismissOnClickOutside = true)
    ) {
        val shape = RoundedCornerShape(CornerRadiusMedium)
        Surface(
            modifier = Modifier
                .widthIn(min = 244.dp, max = 290.dp)
                .hoverable(interactionSource = popupHoverSource)
                .border(1.dp, GlassHairline, shape),
            shape = shape,
            color = SurfaceModalOled,
            shadowElevation = 18.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AVAILABLE DRIVES",
                        color = TextTertiary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "Ctrl+2",
                        color = TextTertiary,
                        fontSize = 9.5.sp,
                        fontFamily = JetBrainsMono
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(0.75.dp)
                        .background(GlassDividerSubtle)
                )

                when {
                    entries.isNotEmpty() -> {
                        entries.forEach { entry ->
                            val rawFrac = if (entry.usagePercentage.isNaN()) 0.0 else entry.usagePercentage / 100.0
                            val tint = when {
                                rawFrac >= 0.90 -> AaxionDanger
                                rawFrac >= 0.75 -> AaxionWarning
                                entry.isExternal -> StreamerOrange
                                else -> accent
                            }
                            DrivePopupRow(
                                entry = entry,
                                icon = if (entry.isExternal) Icons.Rounded.Usb else Icons.Rounded.Dns,
                                tint = tint,
                                onClick = { onSelectMount(entry.mountPoint) }
                            )
                        }
                    }
                    isLoading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(color = accent, strokeWidth = 1.5.dp, modifier = Modifier.size(14.dp))
                            Text("Loading drives...", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    else -> {
                        DrivePopupRow(
                            entry = DrivePopupEntry(
                                title = "Root Directory",
                                badge = "HOST",
                                mountPoint = "/",
                                availableBytes = 0L,
                                usagePercentage = 0.0,
                                isExternal = false
                            ),
                            icon = Icons.Rounded.Dns,
                            tint = accent,
                            onClick = { onSelectMount("/") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrivePopupRow(
    entry: DrivePopupEntry,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isRowHovered by hoverSource.collectIsHoveredAsState()
    val safePct = if (entry.usagePercentage.isNaN()) 0.0 else entry.usagePercentage

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interactionSource = hoverSource)
            .background(if (isRowHovered) GlassSurfaceTint else Color.Transparent)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(Surface2)
                .border(0.75.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusSmall)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = entry.title,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CornerRadiusTiny))
                        .background(tint.copy(alpha = 0.16f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(text = entry.badge, color = tint, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            val sub = buildString {
                append(entry.mountPoint)
                if (entry.availableBytes > 0L) {
                    append(" • ")
                    append(StringFormatters.formatFileSize(entry.availableBytes))
                    append(" free")
                }
            }
            Text(
                text = sub,
                color = TextSecondary,
                fontSize = 10.sp,
                fontFamily = JetBrainsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (safePct > 0.0) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = String.format(Locale.US, "%.0f%%", safePct),
                color = tint,
                fontSize = 10.5.sp,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(14.dp))
    }
}

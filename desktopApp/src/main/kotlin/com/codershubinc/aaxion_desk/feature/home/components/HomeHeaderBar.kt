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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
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
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.AccentPrimary
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import java.util.Locale
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCompact

@Composable
fun HomeHeaderBar(
    greeting: String,
    displayHost: String,
    isServerOnline: Boolean?,
    serverLatencyMs: Long?,
    pingErrorMessage: String? = null,
    isLan: Boolean,
    accentColor: Color,
    onOpenDrive: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (isServerOnline) {
        true -> AccentEmerald
        false -> AaxionDanger
        null -> AccentAmber
    }
    val latencyLabel = when (isServerOnline) {
        true -> if (serverLatencyMs != null) "${serverLatencyMs} ms" else "online"
        false -> if (!pingErrorMessage.isNullOrBlank()) "offline • $pingErrorMessage" else "offline"
        null -> "checking..."
    }
    val statusTooltip = when (isServerOnline) {
        true -> "Connected (${latencyLabel}) • Click to refresh"
        false -> "Server unreachable (${pingErrorMessage ?: "offline"}) • Click to retry ping"
        null -> "Checking server connectivity..."
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = greeting.uppercase(Locale.US),
                color = TextTertiary,
                fontSize = 11.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Aaxion Hub",
                color = TextPrimary,
                fontSize = 24.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            AaxionTooltip(text = statusTooltip) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CornerRadiusPill))
                        .background(Surface2)
                        .border(1.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill))
                        .pointerHand()
                        .clickable(onClick = onRefresh)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = displayHost,
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        fontFamily = JetBrainsMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusCompact))
                            .background((if (isLan) AccentEmerald else accentColor).copy(alpha = 0.16f))
                            .border(0.5.dp, (if (isLan) AccentEmerald else accentColor).copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusCompact))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = if (isLan) "LAN • $latencyLabel" else "TUNNEL • $latencyLabel",
                            color = if (isLan) AccentEmerald else accentColor,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassTonalButton(
                text = "My Drive",
                icon = Icons.Default.Folder,
                accentColor = accentColor,
                isPrimary = true,
                onClick = onOpenDrive
            )
            GlassTonalButton(
                text = "Music",
                icon = Icons.Default.LibraryMusic,
                accentColor = AccentEmerald,
                onClick = onOpenMusic
            )
            GlassPillIconButton(
                onClick = onRefresh,
                icon = Icons.Default.Refresh,
                contentDescription = "Refresh Telemetry",
                size = 36.dp,
                iconSize = 18.dp,
                tint = TextSecondary,
                accentHighlight = accentColor
            )
            GlassPillIconButton(
                onClick = onOpenSettings,
                icon = Icons.Default.Settings,
                contentDescription = "Settings",
                size = 36.dp,
                iconSize = 18.dp,
                tint = TextSecondary,
                accentHighlight = accentColor
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    accentColor: Color = AccentPrimary,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = TextTertiary,
            fontSize = 11.sp,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp
        )
        if (actionText != null && onActionClick != null) {
            Text(
                text = actionText,
                color = accentColor,
                fontSize = 12.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(CornerRadiusCompact))
                    .pointerHand()
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

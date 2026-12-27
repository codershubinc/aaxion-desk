package com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.PlaybackSpeed
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.*

/**
 * Modal dialog for selecting video playback rate / speed, styled with Aaxion's glass theme.
 */
@Composable
fun PlaybackSpeedDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
    accentColor: Color = LocalAccentColor.current
) {
    val dialogShape = RoundedCornerShape(CornerRadiusModal)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 380.dp)
                .clip(dialogShape)
                .background(SurfaceModalOled)
                .border(1.dp, GlassBrushes.specularBorder(accentColor), dialogShape)
                .padding(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(accentColor.copy(alpha = 0.14f))
                                .border(0.8.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusSmall)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "Playback Speed",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontFamily = ModernSans,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    GlassPillIconButton(
                        onClick = onDismiss,
                        icon = Icons.Default.Close,
                        contentDescription = "Close dialog",
                        size = 28.dp,
                        iconSize = 14.dp,
                        tint = TextSlateLight
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Speeds Grid (2 columns)
                val speeds = PlaybackSpeed.entries
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in speeds.indices step 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val speed1 = speeds[i]
                            val isSelected1 = Math.abs(speed1.speed - currentSpeed) < 0.05f
                            SpeedChip(
                                label = speed1.label,
                                isSelected = isSelected1,
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onSelectSpeed(speed1.speed)
                                    onDismiss()
                                }
                            )

                            if (i + 1 < speeds.size) {
                                val speed2 = speeds[i + 1]
                                val isSelected2 = Math.abs(speed2.speed - currentSpeed) < 0.05f
                                SpeedChip(
                                    label = speed2.label,
                                    isSelected = isSelected2,
                                    accentColor = accentColor,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onSelectSpeed(speed2.speed)
                                        onDismiss()
                                    }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedChip(
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusMedium)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (isSelected) accentColor.copy(alpha = 0.16f)
                else GlassSurfaceTint
            )
            .border(
                width = 1.dp,
                brush = GlassBrushes.specularBorder(if (isSelected) accentColor else null),
                shape = shape
            )
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isSelected) accentColor else TextSlateLight,
            fontSize = 13.sp,
            fontFamily = JetBrainsMono,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

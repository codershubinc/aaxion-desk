package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono

@Composable
internal fun ImmersiveAudioTopHeader(
    state: MusicPlayerState,
    primaryAccent: Color,
    isFullscreen: Boolean,
    showQueue: Boolean,
    isQueueSearchOpen: Boolean,
    onCycleSpeed: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onCollapse: () -> Unit,
    onStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TinySpectrumPulseIcon(isPlaying = state.isPlaying, tint = primaryAccent)
            Text(
                text = "AAXIONDESK // IMMERSIVE AUDIO",
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.9.sp,
                color = Color.White.copy(alpha = 0.85f)
            )
            if (state.isBuffering) {
                CircularProgressIndicator(
                    color = primaryAccent,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AaxionTooltip(text = "Cycle playback speed") {
                Surface(
                    onClick = onCycleSpeed,
                    shape = RoundedCornerShape(CornerRadiusMedium),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.pointerHand()
                ) {
                    Text(
                        text = "${state.playbackSpeed}x",
                        color = Color.White.copy(alpha = 0.85f),
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (state.queue.isNotEmpty()) {
                AaxionTooltip(text = "Toggle playing queue (Q)") {
                    Surface(
                        onClick = onToggleQueue,
                        shape = RoundedCornerShape(CornerRadiusMedium),
                        color = if (showQueue) AccentEmerald.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(
                            1.dp,
                            if (showQueue) AccentEmerald.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier.pointerHand()
                    ) {
                        Text(
                            text = "QUEUE (${state.queue.size})",
                            style = TextStyle(
                                color = if (showQueue) AccentEmerald else Color.White.copy(alpha = 0.85f),
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            StageTopIconButton(
                icon = Icons.Default.Search,
                contentDescription = "Search queue",
                tooltip = "Filter playing queue",
                tint = if (isQueueSearchOpen) primaryAccent else Color.White.copy(alpha = 0.70f),
                highlight = if (isQueueSearchOpen) primaryAccent.copy(alpha = 0.14f) else null,
                onClick = onToggleSearch
            )
            StageTopIconButton(
                icon = Icons.Default.KeyboardArrowDown,
                contentDescription = "Minimize to mini-bar",
                tooltip = "Minimize to player bar (Esc / I)",
                tint = Color.White.copy(alpha = 0.70f),
                onClick = onCollapse
            )
            StageTopIconButton(
                icon = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                contentDescription = if (isFullscreen) "Exit Fullscreen" else "Maximize Fullscreen",
                tooltip = "Toggle fullscreen (F / F11)",
                tint = Color.White.copy(alpha = 0.70f),
                onClick = onToggleFullscreen
            )
            StageTopIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Close playback",
                tooltip = "Stop & close player",
                tint = Color.White.copy(alpha = 0.70f),
                onClick = onStop
            )
        }
    }
}

@Composable
private fun StageTopIconButton(
    icon: ImageVector,
    contentDescription: String,
    tooltip: String,
    tint: Color = Color.White.copy(alpha = 0.70f),
    highlight: Color? = null,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()

    AaxionTooltip(text = tooltip) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .hoverable(hoverSource)
                .background(
                    when {
                        highlight != null -> highlight
                        isHovered -> Color.White.copy(alpha = 0.09f)
                        else -> Color.Transparent
                    }
                )
                .pointerHand()
                .clickable(
                    interactionSource = hoverSource,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isHovered && highlight == null) Color.White else tint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun TinySpectrumPulseIcon(isPlaying: Boolean, tint: Color) {
    val barFactors = if (isPlaying) listOf(0.55f, 1.0f, 0.72f) else listOf(0.35f, 0.35f, 0.35f)
    val barTint = if (isPlaying) tint else tint.copy(alpha = 0.50f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(14.dp)
    ) {
        barFactors.forEach { factor ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(13.dp * factor)
                    .clip(RoundedCornerShape(CornerRadiusSmall))
                    .background(barTint)
            )
        }
    }
}

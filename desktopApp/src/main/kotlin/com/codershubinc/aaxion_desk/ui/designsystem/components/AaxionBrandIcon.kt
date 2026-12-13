package com.codershubinc.aaxion_desk.ui.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codershubinc.aaxion_desk.ui.theme.AaxionBorderLight
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2

/**
 * Adaptive vector Aaxion brand badge rendered with Obsidian Glass tokens and the active [accent].
 */
@Composable
fun AaxionBrandIcon(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    cornerRadius: Dp = CornerRadiusPill,
    accent: Color = AaxionTheme.accent
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Surface2, Surface1)
                )
            )
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(AaxionBorderLight, accent.copy(alpha = 0.35f))
                ),
                shape = shape
            )
            .padding((size.value * 0.16f).dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height

            val leftPillar = Path().apply {
                moveTo(w * 0.46f, h * 0.08f)
                lineTo(w * 0.12f, h * 0.90f)
                lineTo(w * 0.30f, h * 0.90f)
                lineTo(w * 0.54f, h * 0.30f)
                close()
            }
            val rightPillar = Path().apply {
                moveTo(w * 0.54f, h * 0.08f)
                lineTo(w * 0.88f, h * 0.90f)
                lineTo(w * 0.70f, h * 0.90f)
                lineTo(w * 0.46f, h * 0.30f)
                close()
            }
            val crossbar = Path().apply {
                moveTo(w * 0.25f, h * 0.62f)
                lineTo(w * 0.75f, h * 0.62f)
                lineTo(w * 0.70f, h * 0.74f)
                lineTo(w * 0.30f, h * 0.74f)
                close()
            }
            val apexCap = Path().apply {
                moveTo(w * 0.50f, h * 0.04f)
                lineTo(w * 0.59f, h * 0.22f)
                lineTo(w * 0.50f, h * 0.17f)
                lineTo(w * 0.41f, h * 0.22f)
                close()
            }

            drawPath(
                path = leftPillar,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.92f), accent),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            drawPath(
                path = rightPillar,
                brush = Brush.linearGradient(
                    colors = listOf(accent, accent.copy(alpha = 0.75f)),
                    start = Offset(w * 0.5f, 0f),
                    end = Offset(w, h)
                )
            )
            drawPath(
                path = crossbar,
                brush = Brush.horizontalGradient(
                    colors = listOf(accent, Color.White.copy(alpha = 0.9f), AccentViolet)
                )
            )
            drawPath(
                path = apexCap,
                color = Color.White.copy(alpha = 0.95f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.95f),
                radius = w * 0.048f,
                center = Offset(w * 0.50f, h * 0.45f)
            )
        }
    }
}

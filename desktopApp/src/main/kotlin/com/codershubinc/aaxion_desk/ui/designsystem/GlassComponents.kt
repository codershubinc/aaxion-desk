package com.codershubinc.aaxion_desk.ui.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.codershubinc.aaxion_desk.ui.theme.AccentPrimary
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight

/**
 * Applies a pointing hand cursor on desktop hover when [enabled] is true.
 */
fun Modifier.pointerHand(enabled: Boolean = true): Modifier =
    if (enabled) pointerHoverIcon(PointerIcon.Hand) else this

/**
 * Desktop hover tooltip styled with Aaxion Obsidian Glass tokens.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AaxionTooltip(
    text: String?,
    delayMillis: Int = 400,
    content: @Composable () -> Unit
) {
    if (text.isNullOrBlank()) {
        content()
        return
    }
    TooltipArea(
        tooltip = {
            val shape = RoundedCornerShape(CornerRadiusSmall)
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(SurfaceModalOled)
                    .border(1.dp, GlassHairline, shape)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = text,
                    color = TextPrimary,
                    style = MonoSmall
                )
            }
        },
        delayMillis = delayMillis,
        content = content
    )
}

@Composable
fun AaxionCard(
    modifier: Modifier = Modifier,
    accent: Color = Color.Transparent,
    isHighlighted: Boolean = false,
    cornerRadius: Dp = CornerRadiusCard,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .clip(shape)
            .background(GlassBrushes.glassSurface(accent = accent, isHighlighted = isHighlighted))
            .border(1.dp, GlassBrushes.specularBorder(if (isHighlighted) accent else null), shape),
        content = content
    )
}

@Composable
fun ActionSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusMedium)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GlassSurfaceTint)
            .border(1.dp, GlassHairline, shape),
        content = content
    )
}

@Composable
fun ActionCardDivider(startIndent: Dp = 56.dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.75.dp)
            .background(GlassDividerSubtle)
    )
}

@Composable
fun GlassTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = AccentPrimary,
    isPrimary: Boolean = false,
    tooltip: String? = null
) {
    AaxionTooltip(text = tooltip) {
        val shape = RoundedCornerShape(CornerRadiusPill)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = modifier
                .clip(shape)
                .background(if (isPrimary) accentColor.copy(alpha = 0.20f) else GlassTonalFill)
                .border(
                    width = 1.dp,
                    color = if (isPrimary) accentColor.copy(alpha = 0.50f) else GlassTonalBorder,
                    shape = shape
                )
                .pointerHand()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isPrimary) accentColor else TextSlateLight,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = if (isPrimary) accentColor else TextPrimary,
                fontSize = 12.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = false,
    cornerRadius: Dp = CornerRadiusPill,
    accentColor: Color = AccentPrimary
) {
    val shape = RoundedCornerShape(cornerRadius)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(shape)
            .background(if (isPrimary) accentColor.copy(alpha = 0.22f) else GlassTonalFill)
            .border(
                width = 1.dp,
                color = if (isPrimary) accentColor.copy(alpha = 0.55f) else GlassTonalBorder,
                shape = shape
            )
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isPrimary) accentColor else TextSlateLight,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = if (isPrimary) accentColor else TextPrimary,
            fontSize = 12.5.sp,
            fontFamily = ModernSans,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun GlassPillIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    tint: Color = TextSecondary,
    accentHighlight: Color? = null,
    tooltip: String? = contentDescription
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pill_icon_btn_scale"
    )

    val shape = RoundedCornerShape(CornerRadiusPill)
    AaxionTooltip(text = tooltip) {
        Box(
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(
                    if (accentHighlight != null) accentHighlight.copy(alpha = 0.16f) else GlassTonalFill
                )
                .border(
                    width = 1.dp,
                    color = if (accentHighlight != null) accentHighlight.copy(alpha = 0.45f) else GlassTonalBorder,
                    shape = shape
                )
                .pointerHand()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accentHighlight ?: tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

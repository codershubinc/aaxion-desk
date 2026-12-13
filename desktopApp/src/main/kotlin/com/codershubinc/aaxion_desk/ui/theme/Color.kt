package com.codershubinc.aaxion_desk.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// =========================================================================
// Aaxion Obsidian Flagship Design System - AMOLED Palette
// =========================================================================

val AaxionBg = Color(0xFF000000)

val Surface1 = Color(0xFF0A0D12)
val Surface2 = Color(0xFF121721)
val Surface3 = Color(0xFF121721).copy(alpha = 0.88f)
val SurfaceSheetSolid = Color(0xFF0F141C)
val SurfaceModalOled = Color(0xFF0D1017)

val GlassSurfaceLow = Surface1
val GlassSurfaceMedium = Surface2
val GlassSurfaceHigh = Color(0xFF181F2C)
val AaxionSurface = AaxionBg
val AaxionSurfaceVariant = Surface1
val AaxionSurfaceHigh = Surface2

val GlassHairline = Color.White.copy(alpha = 0.07f)
val HairlineBorder = GlassHairline
val AaxionBorder = Color.White.copy(alpha = 0.07f)
val AaxionBorderLight = Color.White.copy(alpha = 0.14f)
val GlassSurfaceTint = Color.White.copy(alpha = 0.04f)
val GlassTonalFill = Color.White.copy(alpha = 0.07f)
val GlassTonalBorder = Color.White.copy(alpha = 0.10f)
val GlassDividerSubtle = Color.White.copy(alpha = 0.06f)
val AaxionBorderNeon = Color(0xFF3B82F6).copy(alpha = 0.35f)
val ScrimDark = Color(0xFF000000).copy(alpha = 0.75f)

val AccentPrimary = Color(0xFF3B82F6)
val AccentEmerald = Color(0xFF10B981)
val AccentAmber = Color(0xFFF59E0B)
val AccentViolet = Color(0xFF8B5CF6)

val AaxionPrimary = AccentPrimary
val StreamerOrange = AccentAmber
val StreamerGreen = AccentEmerald
val StreamerPurple = AccentViolet
val StreamerPink = Color(0xFFEC4899)
val AaxionIndigo = AccentPrimary

val AaxionSuccess = AccentEmerald
val AaxionWarning = AccentAmber
val AaxionDanger = Color(0xFFEF4444)

val TextPrimary = Color(0xFFFFFFFF)
val TextSlateLight = Color(0xFFCBD5E1)
val TextSecondary = Color(0xFF94A3B8)
val TextTertiary = Color(0xFF64748B)
val TextMuted = Color(0xFF334155)

val StageTealFallback = Color(0xFF0D9488)
val StageSkyTealFallback = Color(0xFF0EA5E9)
val StageDeepBlueFallback = Color(0xFF0369A1)
val StageMintAccent = Color(0xFF34D399)
val StageQueueGlass = Color(0xFF09090B)
val StageOrbitalQueueGlass = Color(0xFF070709)

object GlassBrushes {
    fun glassSurface(accent: Color = Color.Transparent, isHighlighted: Boolean = false): Brush {
        val startColor = if (isHighlighted && accent != Color.Transparent) {
            accent.copy(alpha = 0.12f)
        } else {
            Surface1
        }
        return Brush.verticalGradient(colors = listOf(startColor, Color(0xFF06080B)))
    }

    fun elevatedPopupSurface(accent: Color = Color.Transparent): Brush {
        val startColor = if (accent != Color.Transparent) {
            accent.copy(alpha = 0.10f)
        } else {
            Surface2
        }
        return Brush.verticalGradient(colors = listOf(startColor, Surface1))
    }

    fun specularBorder(accent: Color? = null): Brush {
        val topHighlight = if (accent != null && accent != Color.Transparent) {
            accent.copy(alpha = 0.40f)
        } else {
            Color.White.copy(alpha = 0.12f)
        }
        return Brush.verticalGradient(colors = listOf(topHighlight, Color.White.copy(alpha = 0.04f)))
    }

    fun modalTopLitBorder(): Brush =
        Brush.verticalGradient(colors = listOf(AaxionBorderLight, Color.White.copy(alpha = 0.04f)))

    fun brushForTint(tint: Color): Brush = Brush.linearGradient(
        colors = listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0.06f)),
        start = Offset.Zero,
        end = Offset.Infinite
    )
}

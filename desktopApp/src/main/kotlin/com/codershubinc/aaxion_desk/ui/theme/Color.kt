package com.codershubinc.aaxion_desk.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// =========================================================================
// Aaxion Obsidian Flagship Design System - AMOLED Palette
// =========================================================================

// A. Surface & Canvas Hierarchy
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

val MiniPlayerBg = Color(0xFF0E1014)
val MusicSpotlightDark = Color(0xFF121417)
val MusicQuickCardBg = Color(0xFF0E1013)
val MusicCardContainerBg = Color(0xFF0B0D10)
val MusicSplitTrayBg = Color(0xFF0C0E12)
val MediaPosterBg = Color(0xFF131722)
val MediaPosterDark = Color(0xFF0E1118)
val MediaScrimBase = Color(0xFF080A0F)
val MediaCardScrim = Color(0xFF090912)
val MediaCardScrimMid = Color(0x90090B11)
val MediaScrimOverlay = Color(0xCC080A0F)
val MediaScrimDeep = Color(0xEC080A0F)
val MediaScrimBottom = Color(0xEE080A0F)
val ViewerSurfaceDark = Color(0xFF0D1117)
val VideoHudBg = Color(0xFF0E121B)
val VideoHudOverlayBg = VideoHudBg.copy(alpha = 0.92f)
val FileIconBadgeDark = Color(0xFF0B0B0F)
val FileGridSurface = Color(0xFF0E0E14)
val FileGridGradMid = Color(0xFF131520)
val FileGridGradEnd = Color(0xFF0A0C12)
val GenericFileBadgeTint = Color(0xFF22222E)
val ScrimDark = Color(0xFF000000).copy(alpha = 0.75f)

// B. Hairline Borders, Fills & Dividers
val GlassHairline = Color.White.copy(alpha = 0.07f)
val HairlineBorder = GlassHairline
val AaxionBorder = Color.White.copy(alpha = 0.07f)
val AaxionBorderLight = Color.White.copy(alpha = 0.14f)
val GlassSurfaceTint = Color.White.copy(alpha = 0.04f)
val GlassTonalFill = Color.White.copy(alpha = 0.07f)
val GlassTonalBorder = Color.White.copy(alpha = 0.10f)
val GlassDividerSubtle = Color.White.copy(alpha = 0.06f)
val MusicSearchFill = Color.White.copy(alpha = 0.06f)
val MusicCardBorder = Color.White.copy(alpha = 0.08f)
val MusicBorderSubtle = Color.White.copy(alpha = 0.10f)
val MiniPlayerBorder = Color.White.copy(alpha = 0.12f)
val AaxionBorderNeon = Color(0xFF3B82F6).copy(alpha = 0.35f)

// C. Semantic Status & Badge Tokens
val AccentPrimary = Color(0xFF3B82F6)
val AccentEmerald = Color(0xFF10B981)
val AccentEmeraldDark = Color(0xFF059669)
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

val ImdbGold = Color(0xFFF5C518)
val MediaRatingGold = Color(0xFFFBBF24)
val BadgePurpleText = Color(0xFFD4BFFF)
val InfoBlueSoft = Color(0xFF90CAF9)
val SuccessGreenSoft = Color(0xFF81C784)
val ToastWarmCoral = Color(0xFFFF8A65)

// D. Text Hierarchy
val TextPrimary = Color(0xFFFFFFFF)
val TextSlateLight = Color(0xFFCBD5E1)
val TextOverviewLight = Color(0xFFD6DCE5)
val TextSecondary = Color(0xFF94A3B8)
val TextTertiary = Color(0xFF64748B)
val TextMuted = Color(0xFF334155)
val MusicTextMuted = Color.White.copy(alpha = 0.55f)
val MusicTextSecondary = Color.White.copy(alpha = 0.60f)

// E. Immersive Audio Stage Ambient Fallbacks
val StageTealFallback = Color(0xFF0D9488)
val StageSkyTealFallback = Color(0xFF0EA5E9)
val StageDeepBlueFallback = Color(0xFF0369A1)
val StageMintAccent = Color(0xFF34D399)
val StageQueueGlass = Color(0xFF09090B)
val StageOrbitalQueueGlass = Color(0xFF070709)

// F. File Icon & Folder Classifier Palette (centralized outside ui/components/)
object FilePalette {
    val VideoNeon = Color(0xFFFF5252)
    val AudioNeon = Color(0xFF00E676)
    val ImageNeon = Color(0xFFFF4081)
    val ApkGreen = Color(0xFF30D158)
    val Cyan = Color(0xFF06B6D4)
    val CyanNeon = Color(0xFF00E5FF)
    val CyanBright = Color(0xFF00F0FF)
    val CyanGo = Color(0xFF00ADD8)
    val TealArduino = Color(0xFF00979D)
    val SkyBlue = Color(0xFF38BDF8)
    val BlueSoft = Color(0xFF60A5FA)
    val IndigoSoft = Color(0xFF818CF8)
    val VioletSoft = Color(0xFFA78BFA)
    val PurpleSoft = Color(0xFFC084FC)
    val PurpleVivid = Color(0xFFA855F7)
    val MagentaNeon = Color(0xFFD946EF)
    val Rose = Color(0xFFFB7185)
    val RoseDark = Color(0xFFE11D48)
    val RoseVivid = Color(0xFFF43F5E)
    val OrangeNeon = Color(0xFFFF9100)
    val OrangeSoft = Color(0xFFFB923C)
    val GreenBright = Color(0xFF4ADE80)
    val GreenStandard = Color(0xFF22C55E)
    val YellowBright = Color(0xFFFDE047)
    val YellowStandard = Color(0xFFEAB308)
}

// G. Code Viewer Syntax & Language Badge Palette (centralized outside feature/)
object SyntaxPalette {
    val Plain = Color(0xFFE2E8F0)
    val Keyword = Color(0xFFC792EA)
    val StringLiteral = Color(0xFFC3E88D)
    val NumberLiteral = Color(0xFFF78C6C)
    val Comment = Color(0xFF676E95)
    val Function = Color(0xFF82AAFF)
    val TypeOrClass = Color(0xFFFFCB6B)
    val Annotation = Color(0xFFFF5370)
    val Operator = Color(0xFF89DDFF)
    val Punctuation = Color(0xFF89DDFF)
    val PropertyKey = Color(0xFF7FDBCA)
    val Tag = Color(0xFFFF5370)
    val Attribute = Color(0xFF7FDBCA)
    val SearchHighlightBg = Color(0x66FFD600)

    val LangTypeScript = Color(0xFF3178C6)
    val LangJavaScript = Color(0xFFE5A00D)
    val LangKotlin = Color(0xFF7F52FF)
    val LangJava = Color(0xFFED8B00)
    val LangPython = Color(0xFF3776AB)
    val LangRust = Color(0xFFDEA584)
    val LangGo = Color(0xFF00ADD8)
    val LangCpp = Color(0xFF00599C)
    val LangCSharp = Color(0xFF239120)
    val LangHtml = Color(0xFFE34F26)
    val LangCss = Color(0xFF1572B6)
    val LangJson = Color(0xFF4CAF50)
    val LangSql = Color(0xFFE38C00)
    val LangShell = Color(0xFF4EAA25)
    val LangYaml = Color(0xFFCB171E)
    val LangXml = Color(0xFF005F9E)
    val LangGeneric = Color(0xFF818CF8)
}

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

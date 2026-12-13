package com.codershubinc.aaxion_desk.ui.theme

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.codershubinc.aaxion_desk.core.model.AccentTheme
import com.codershubinc.aaxion_desk.core.model.IconPackTheme

val LocalAccentColor = compositionLocalOf { AaxionPrimary }
val LocalIconPack = compositionLocalOf { IconPackTheme.MINIMAL_ROUNDED }

object AaxionTheme {
    val accent: Color
        @Composable
        @ReadOnlyComposable
        get() = LocalAccentColor.current

    val iconPack: IconPackTheme
        @Composable
        @ReadOnlyComposable
        get() = LocalIconPack.current
}

fun getAaxionColorScheme(accentColor: Color = AaxionPrimary): ColorScheme {
    return darkColorScheme(
        primary = accentColor,
        onPrimary = Color.White,
        primaryContainer = accentColor.copy(alpha = 0.25f),
        onPrimaryContainer = accentColor,
        secondary = accentColor,
        onSecondary = Color.White,
        secondaryContainer = AaxionIndigo.copy(alpha = 0.2f),
        onSecondaryContainer = Color.White,
        tertiary = StreamerOrange,
        onTertiary = Color.White,
        background = AaxionBg,
        onBackground = TextPrimary,
        surface = AaxionSurface,
        onSurface = TextPrimary,
        surfaceVariant = AaxionSurfaceVariant,
        onSurfaceVariant = TextSecondary,
        outline = AaxionBorder,
        error = AaxionDanger,
        onError = Color.White
    )
}

@Composable
fun AaxionDeskTheme(
    accentTheme: AccentTheme = AccentTheme.SAPPHIRE_BLUE,
    iconPackTheme: IconPackTheme = IconPackTheme.MINIMAL_ROUNDED,
    content: @Composable () -> Unit
) {
    val accentColor = Color(accentTheme.colorHex)
    val colorScheme = getAaxionColorScheme(accentColor)
    val selectionColors = TextSelectionColors(
        handleColor = accentColor,
        backgroundColor = accentColor.copy(alpha = 0.42f)
    )

    CompositionLocalProvider(
        LocalAccentColor provides accentColor,
        LocalIconPack provides iconPackTheme,
        LocalTextSelectionColors provides selectionColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}

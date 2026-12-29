package com.codershubinc.aaxion_desk.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import org.jetbrains.skia.Image as SkiaImage
import java.util.concurrent.ConcurrentHashMap

enum class AaxionBrandIconAsset(val resourcePath: String) {
    LOGO("icons/aaxion_logo.png"),
    MUSIC_LOGO("icons/aaxion_music_logo.png")
}

/**
 * Dynamic icon + page brand suffix for the active navigation destination.
 */
data class AaxionPageBranding(
    val iconAsset: AaxionBrandIconAsset,
    val suffix: String? = null,
    val suffixColor: Color = TextSecondary
)

/**
 * Resolves the custom Aaxion brand icon and page suffix (`drive`, `music`, `hub`, etc.)
 * from the active navigation destination index (`0` = Home renders plain `AAXION`).
 */
fun resolveAaxionPageBranding(
    currentTab: Int,
    accentColor: Color
): AaxionPageBranding = when (currentTab) {
    1 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "drive",
        suffixColor = accentColor
    )
    2 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.MUSIC_LOGO,
        suffix = "music",
        suffixColor = AccentEmerald
    )
    3 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "hub",
        suffixColor = AccentViolet
    )
    4 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "prefs",
        suffixColor = accentColor
    )
    5 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "watch",
        suffixColor = AccentAmber
    )
    6 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "about",
        suffixColor = TextSecondary
    )
    7 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "net",
        suffixColor = accentColor
    )
    8 -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = "account",
        suffixColor = accentColor
    )
    else -> AaxionPageBranding(
        iconAsset = AaxionBrandIconAsset.LOGO,
        suffix = null,
        suffixColor = accentColor
    )
}

object AaxionBrandResourceCache {
    private val bitmaps = ConcurrentHashMap<String, ImageBitmap>()

    fun loadBitmap(asset: AaxionBrandIconAsset): ImageBitmap? {
        bitmaps[asset.resourcePath]?.let { return it }
        val loaded = runCatching {
            val stream = AaxionBrandResourceCache::class.java.classLoader
                ?.getResourceAsStream(asset.resourcePath)
                ?: Thread.currentThread().contextClassLoader?.getResourceAsStream(asset.resourcePath)
                ?: return@runCatching null
            val bytes = stream.use { it.readBytes() }
            SkiaImage.makeFromEncoded(bytes).use { skia ->
                skia.toComposeImageBitmap()
            }
        }.getOrNull()
        if (loaded != null) {
            bitmaps.putIfAbsent(asset.resourcePath, loaded)
        }
        return loaded
    }
}

/**
 * Renders the custom crystal-A or Music PNG asset without tinting over raster pixels.
 */
@Composable
fun AaxionBrandArtwork(
    asset: AaxionBrandIconAsset,
    contentDescription: String? = "Aaxion logo",
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(asset) { AaxionBrandResourceCache.loadBitmap(asset) }
    val painter = remember(bitmap) { bitmap?.let(::BitmapPainter) }
    if (painter != null) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

/**
 * Pulsing crystal-A brand spinner rendered safely with alpha animation (no solid tint).
 */
@Composable
fun AaxionPulsingBrandSpinner(
    modifier: Modifier = Modifier,
    asset: AaxionBrandIconAsset = AaxionBrandIconAsset.LOGO,
    contentDescription: String? = "Loading"
) {
    val transition = rememberInfiniteTransition(label = "aaxion_brand_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aaxion_brand_pulse_alpha"
    )
    AaxionBrandArtwork(
        asset = asset,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.graphicsLayer { this.alpha = alpha }
    )
}

/**
 * Renders `"AAXION"` in heavy geometric sans followed by an optional page-specific
 * suffix rendered in an editorial contrasting serif-italic font.
 */
@Composable
fun AaxionDynamicBrandWordmark(
    suffix: String? = null,
    suffixColor: Color = TextSecondary,
    primaryFontSize: TextUnit = 14.sp,
    suffixFontSize: TextUnit = 13.sp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = "AAXION",
            color = TextPrimary,
            fontSize = primaryFontSize,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.1.sp,
            maxLines = 1
        )
        if (!suffix.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = suffix,
                color = suffixColor,
                fontSize = suffixFontSize,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

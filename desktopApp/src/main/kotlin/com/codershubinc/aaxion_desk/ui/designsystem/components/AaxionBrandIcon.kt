package com.codershubinc.aaxion_desk.ui.designsystem.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill

/**
 * Custom Aaxion brand badge backed by `aaxion_logo.png` / `aaxion_music_logo.png`.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AaxionBrandIcon(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    cornerRadius: Dp = CornerRadiusPill,
    accent: Color = AaxionTheme.accent,
    asset: AaxionBrandIconAsset = AaxionBrandIconAsset.LOGO
) {
    AaxionBrandArtwork(
        asset = asset,
        contentDescription = "Aaxion logo",
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
    )
}

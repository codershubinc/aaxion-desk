package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageMintAccent
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary

@Composable
internal fun OrbitalVinylArtwork(
    artworkUrl: String?,
    title: String,
    primaryAccent: Color,
    artSize: Dp,
    vinylPeek: Dp
) {
    val vinylSize = artSize * 0.90f
    val ringDiameter = artSize + 60.dp

    Box(
        modifier = Modifier
            .width(artSize + vinylPeek)
            .height(artSize + 24.dp)
            .drawBehind {
                // Crisp 1.5.dp Orbital Ring framing cover art + vinyl disc cleanly without clipping
                val ringCenter = Offset(artSize.toPx() * 0.56f, size.height * 0.5f)
                val ringRadius = ringDiameter.toPx() * 0.5f
                drawCircle(
                    color = primaryAccent.copy(alpha = 0.45f),
                    radius = ringRadius,
                    center = ringCenter,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Dark vinyl disc peeking out behind the right edge of the cover art (static subtle angle)
        Box(
            modifier = Modifier
                .offset(x = artSize - vinylSize + vinylPeek)
                .size(vinylSize)
                .graphicsLayer {
                    rotationZ = -18f
                }
                .clip(CircleShape)
                .background(Surface1)
                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                .drawBehind {
                    val r = size.minDimension / 2f
                    listOf(0.90f, 0.80f, 0.70f, 0.60f, 0.50f, 0.40f).forEach { ratio ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.06f),
                            radius = r * ratio,
                            style = Stroke(width = 0.85.dp.toPx())
                        )
                    }
                    // Soft specular highlight arc on the vinyl grooves
                    drawArc(
                        color = Color.White.copy(alpha = 0.14f),
                        startAngle = -52f,
                        sweepAngle = 46f,
                        useCenter = false,
                        topLeft = Offset(r * 0.22f, r * 0.22f),
                        size = Size(r * 1.56f, r * 1.56f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = primaryAccent.copy(alpha = 0.40f),
                        radius = r * 0.26f
                    )
                    drawCircle(
                        color = AaxionBg,
                        radius = r * 0.07f
                    )
                }
        )

        // Hero rounded square album artwork
        Box(
            modifier = Modifier
                .size(artSize)
                .clip(RoundedCornerShape(CornerRadiusModal))
                .background(Surface2)
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(CornerRadiusModal)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!artworkUrl.isNullOrBlank()) {
                RemoteImage(
                    url = artworkUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    svgMaxSizePx = 768,
                    modifier = Modifier.fillMaxSize(),
                    placeholder = {
                        AaxionBrandArtwork(
                            asset = AaxionBrandIconAsset.MUSIC_LOGO,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                )
            } else {
                AaxionBrandArtwork(
                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
internal fun VerticalTechnicalSpecRail(
    specText: String,
    maxHeight: Dp
) {
    Layout(
        modifier = Modifier.heightIn(max = maxHeight),
        content = {
            Text(
                text = specText,
                fontFamily = JetBrainsMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.2.sp,
                color = Color.White.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    ) { measurables, constraints ->
        val rotatedConstraints = Constraints(
            minWidth = 0,
            maxWidth = constraints.maxHeight,
            minHeight = 0,
            maxHeight = constraints.maxWidth
        )
        val placeable = measurables.first().measure(rotatedConstraints)
        layout(placeable.height, placeable.width) {
            placeable.placeWithLayer(
                x = (placeable.height - placeable.width) / 2,
                y = (placeable.width - placeable.height) / 2
            ) {
                rotationZ = -90f
            }
        }
    }
}

@Composable
internal fun EditorialTrackTypographyStack(
    state: MusicPlayerState,
    displayArtist: String,
    displayAlbum: String?,
    primaryAccent: Color,
    positionMsProvider: () -> Long,
    isCompact: Boolean,
    serverUri: String = "",
    modifier: Modifier = Modifier
) {
    val editorial = remember(state.title, displayArtist, displayAlbum, state.subtitle, state.codecLabel, state.rawPath) {
        formatEditorialTrackParts(
            title = state.title,
            artist = displayArtist,
            album = displayAlbum,
            subtitle = state.subtitle,
            codecLabel = state.codecLabel,
            rawPath = state.rawPath
        )
    }
    val resolvedBase = remember(serverUri, state.artworkUrl, state.streamUrl) {
        serverUri.ifBlank {
            extractServerBaseUrl(state.artworkUrl) ?: extractServerBaseUrl(state.streamUrl).orEmpty()
        }
    }
    val primaryArtist = remember(displayArtist) {
        SongKeyHelper.splitArtists(displayArtist).firstOrNull().orEmpty()
    }
    val artistImageUrl = remember(resolvedBase, primaryArtist) {
        AaxionUrlBuilder.buildArtistImageUrl(resolvedBase, primaryArtist).takeIf { it.isNotBlank() }
    }

    EditorialTrackTypographyContent(
        badgeText = "• NOW PLAYING",
        badgeAccent = AccentEmerald,
        editorial = editorial,
        durationMs = state.durationMs,
        primaryAccent = primaryAccent,
        positionMsProvider = positionMsProvider,
        isCompact = isCompact,
        artistImageUrl = artistImageUrl,
        artistContentDescription = primaryArtist,
        modifier = modifier
    )
}

private fun extractServerBaseUrl(url: String?): String? {
    val clean = url?.trim().orEmpty()
    if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
        return null
    }
    val apiIdx = clean.indexOf("/api/")
    return if (apiIdx > 8) clean.substring(0, apiIdx) else null
}

@Composable
internal fun EditorialTrackTypographyContent(
    badgeText: String,
    badgeAccent: Color,
    editorial: EditorialTrackParts,
    durationMs: Long,
    primaryAccent: Color,
    positionMsProvider: () -> Long,
    isCompact: Boolean,
    artistImageUrl: String? = null,
    artistContentDescription: String = "",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(CornerRadiusPill))
                .background(badgeAccent.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = badgeText,
                color = badgeAccent,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            )
        }

        // Primary Headline: ONLY clean track title (40-46sp Black White, maxLines = 2)
        Text(
            text = editorial.titleHeadline,
            color = TextPrimary,
            fontFamily = ModernSans,
            fontWeight = FontWeight.Black,
            fontSize = if (isCompact) 32.sp else 42.sp,
            lineHeight = if (isCompact) 36.sp else 46.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        // Subtitle: artist avatar (when available) + remaining tags/performers joined with " • "
        val subtitleTint = if (primaryAccent.luminance() > 0.18f) primaryAccent else StageMintAccent
        var artistImgFailed by remember(artistImageUrl) { mutableStateOf(false) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!artistImageUrl.isNullOrBlank() && !artistImgFailed) {
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 22.dp else 24.dp)
                        .clip(CircleShape)
                        .background(Surface2)
                        .border(0.8.dp, subtitleTint.copy(alpha = 0.45f), CircleShape)
                ) {
                    RemoteImage(
                        url = artistImageUrl,
                        contentDescription = artistContentDescription,
                        contentScale = ContentScale.Crop,
                        svgMaxSizePx = 128,
                        onError = { artistImgFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Text(
                text = editorial.subtitleLine,
                color = subtitleTint,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Medium,
                fontSize = if (isCompact) 14.sp else 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Secondary Line: Label / Source / Album
        if (editorial.secondaryLine.isNotBlank()) {
            Text(
                text = editorial.secondaryLine,
                color = Color.White.copy(alpha = 0.50f),
                fontFamily = ModernSans,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(if (isCompact) 2.dp else 4.dp))

        // Isolated leaf timestamp composable recomposes only when displayed second changes
        EditorialTimestampReadout(
            positionMsProvider = positionMsProvider,
            durationMs = durationMs,
            isCompact = isCompact
        )
    }
}

@Composable
private fun EditorialTimestampReadout(
    positionMsProvider: () -> Long,
    durationMs: Long,
    isCompact: Boolean
) {
    val safeDur = durationMs.coerceAtLeast(1L)
    val displaySecond by remember(safeDur) {
        derivedStateOf { positionMsProvider().coerceIn(0L, safeDur) / 1000L }
    }
    val currentText = remember(displaySecond) { TimeFormatHelper.formatDuration(displaySecond * 1000L) }
    val totalText = remember(durationMs) {
        if (durationMs > 0L) TimeFormatHelper.formatDuration(durationMs) else "--:--"
    }
    val currentFontSize = if (isCompact) 21.sp else 26.sp
    val totalFontSize = if (isCompact) 15.sp else 18.sp

    Text(
        text = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = currentFontSize,
                    fontFeatureSettings = "tnum"
                )
            ) {
                append(currentText)
            }
            withStyle(
                SpanStyle(
                    color = Color.White.copy(alpha = 0.45f),
                    fontWeight = FontWeight.Medium,
                    fontSize = totalFontSize,
                    fontFeatureSettings = "tnum"
                )
            ) {
                append(" / $totalText")
            }
        },
        fontFamily = JetBrainsMono
    )
}

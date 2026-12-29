package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.loadRemoteImageBitmap
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageDeepBlueFallback
import com.codershubinc.aaxion_desk.ui.theme.StageQueueGlass
import com.codershubinc.aaxion_desk.ui.theme.StageSkyTealFallback
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlin.math.roundToLong

@Composable
fun MusicMiniPlayerIsland(
    musicState: MusicPlayerState,
    controller: MusicPlayerController,
    onOpenImmersive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeAccent = AaxionTheme.accent
    val paletteKey = musicState.artworkUrl?.takeIf { it.isNotBlank() } ?: musicState.rawPath
    var extractedPalette by remember(paletteKey, themeAccent) {
        mutableStateOf(
            ArtworkColorExtractor.getCachedPalette(paletteKey) ?: ExtractedArtworkPalette(
                dominantColor = themeAccent,
                vibrantColor = StageSkyTealFallback,
                darkMutedColor = StageDeepBlueFallback
            )
        )
    }
    LaunchedEffect(paletteKey, themeAccent) {
        ArtworkColorExtractor.getCachedPalette(paletteKey)?.let { cached ->
            extractedPalette = cached
            return@LaunchedEffect
        }
        val bitmap = loadRemoteImageBitmap(musicState.artworkUrl, svgMaxSizePx = 160)
        extractedPalette = ArtworkColorExtractor.extractFromBitmap(
            bitmap = bitmap,
            cacheKey = paletteKey,
            defaultDominant = themeAccent,
            defaultVibrant = StageSkyTealFallback,
            defaultDarkMuted = StageDeepBlueFallback
        )
    }

    val islandAccent by animateColorAsState(
        targetValue = extractedPalette.dominantColor,
        animationSpec = tween(durationMillis = 700)
    )

    val dur = musicState.durationMs.coerceAtLeast(1L)
    val livePos = musicState.currentPositionMs.coerceIn(0L, dur)
    val liveFraction = if (musicState.durationMs > 0L) (livePos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
    var dragSeekFraction by remember(musicState.rawPath) { mutableStateOf<Float?>(null) }
    val activeFraction = dragSeekFraction ?: liveFraction
    val displayPosMs = if (dragSeekFraction != null) (activeFraction * dur).roundToLong() else livePos

    var dragVolumeFraction by remember { mutableStateOf<Float?>(null) }
    val volumeFraction = dragVolumeFraction ?: (musicState.volumePercent / 150f).coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp),
        shape = RoundedCornerShape(CornerRadiusPill),
        color = StageQueueGlass.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.dp,
            color = if (musicState.isPlaying) islandAccent.copy(alpha = 0.22f) else GlassHairline
        )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useFullExpandLabel = maxWidth >= 1060.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Zone: 44.dp Artwork thumbnail + Title/Artist + codec micro-badge
                Box(modifier = Modifier.weight(1f)) {
                    AaxionTooltip(text = "Open Immersive Audio (I / Ctrl+I)") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .pointerHand()
                                .clickable(onClick = onOpenImmersive)
                                .padding(vertical = 1.dp, horizontal = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(CornerRadiusSmall))
                                    .background(Surface2)
                                    .border(
                                        width = 0.9.dp,
                                        color = if (musicState.isPlaying) islandAccent.copy(alpha = 0.45f) else GlassHairline,
                                        shape = RoundedCornerShape(CornerRadiusSmall)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!musicState.artworkUrl.isNullOrBlank()) {
                                    RemoteImage(
                                        url = musicState.artworkUrl,
                                        contentDescription = musicState.title,
                                        contentScale = ContentScale.Crop,
                                        svgMaxSizePx = 160,
                                        modifier = Modifier.fillMaxSize(),
                                        placeholder = {
                                            AaxionBrandArtwork(
                                                asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                                contentDescription = musicState.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    )
                                } else {
                                    AaxionBrandArtwork(
                                        asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                        contentDescription = musicState.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = musicState.title,
                                        color = TextPrimary,
                                        fontFamily = ModernSans,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val badge = buildDockAudioBadge(musicState)
                                    if (badge.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                        ) {
                                            Text(
                                                text = badge,
                                                color = Color.White.copy(alpha = 0.62f),
                                                fontFamily = JetBrainsMono,
                                                fontSize = 9.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                val artistLine = buildList {
                                    val artistOrSub = musicState.artist.ifBlank { musicState.subtitle }
                                    if (artistOrSub.isNotBlank()) add(artistOrSub)
                                    if (musicState.queue.size > 1 && musicState.queueIndex >= 0) {
                                        add("${musicState.queueIndex + 1}/${musicState.queue.size}")
                                    }
                                }.joinToString(" • ")
                                if (artistLine.isNotBlank()) {
                                    Text(
                                        text = artistLine,
                                        style = TextStyle(
                                            color = TextSecondary,
                                            fontFamily = ModernSans,
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Center Zone: Playback controls + interactive timeline + tabular timestamps
                Column(
                    modifier = Modifier.weight(1.25f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IslandIconButton(
                        onClick = { controller.toggleShuffle() },
                        icon = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tooltip = if (musicState.isShuffle) "Shuffle On (S)" else "Shuffle Off (S)",
                        tint = if (musicState.isShuffle) islandAccent else TextSecondary,
                        activeHighlight = if (musicState.isShuffle) islandAccent else null
                    )

                    if (musicState.queue.size > 1) {
                        IslandIconButton(
                            onClick = { controller.playPrevious() },
                            icon = Icons.Default.SkipPrevious,
                            contentDescription = "Previous Track",
                            tooltip = "Previous Track (P)",
                            tint = TextPrimary.copy(alpha = 0.85f)
                        )
                    }

                    val fabTint = if (islandAccent.luminance() > 0.45f) Color.Black else Color.White
                    AaxionTooltip(text = if (musicState.isPlaying) "Pause (Space)" else "Play (Space)") {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(islandAccent)
                                .pointerHand()
                                .clickable { controller.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (musicState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = fabTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (musicState.queue.size > 1) {
                        IslandIconButton(
                            onClick = { controller.playNext() },
                            icon = Icons.Default.SkipNext,
                            contentDescription = "Next Track",
                            tooltip = "Next Track (N)",
                            tint = TextPrimary.copy(alpha = 0.85f)
                        )
                    }

                    IslandIconButton(
                        onClick = { controller.toggleRepeat() },
                        icon = Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tooltip = if (musicState.isRepeat) "Repeat On (R)" else "Repeat Off (R)",
                        tint = if (musicState.isRepeat) islandAccent else TextSecondary,
                        activeHighlight = if (musicState.isRepeat) islandAccent else null
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = TimeFormatHelper.formatDuration(displayPosMs),
                        style = TextStyle(
                            color = TextSecondary,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    SlimSeekBar(
                        fraction = activeFraction,
                        bufferedFraction = musicState.bufferedFraction,
                        enabled = musicState.durationMs > 0L,
                        activeColor = islandAccent,
                        onPreviewFraction = { frac -> dragSeekFraction = frac },
                        onCommitFraction = { frac ->
                            controller.seekTo((frac * dur).toLong())
                            dragSeekFraction = null
                        },
                        modifier = Modifier.weight(1f).height(14.dp)
                    )
                    Text(
                        text = if (musicState.durationMs > 0L) TimeFormatHelper.formatDuration(musicState.durationMs) else "--:--",
                        style = TextStyle(
                            color = TextTertiary,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            // Right Zone: Volume + percentage + Expand Immersive Player pill + Stop
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IslandIconButton(
                    onClick = { controller.toggleMute() },
                    icon = if (musicState.isMuted || musicState.volumePercent == 0) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = "Mute/Unmute",
                    tooltip = "Mute (${musicState.volumePercent}%)",
                    tint = TextSecondary
                )

                SlimSeekBar(
                    fraction = volumeFraction,
                    enabled = true,
                    activeColor = islandAccent,
                    onPreviewFraction = { frac ->
                        dragVolumeFraction = frac
                        controller.setVolume((frac * 150f).toInt())
                    },
                    onCommitFraction = { frac ->
                        controller.setVolume((frac * 150f).toInt())
                        dragVolumeFraction = null
                    },
                    modifier = Modifier.width(64.dp).height(14.dp)
                )

                Text(
                    text = "${musicState.volumePercent}%",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.55f),
                        fontFamily = JetBrainsMono,
                        fontSize = 10.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1
                )

                AaxionTooltip(text = "Expand Immersive Player (I / Ctrl+I)") {
                    Surface(
                        onClick = onOpenImmersive,
                        shape = RoundedCornerShape(CornerRadiusMedium),
                        color = islandAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, islandAccent.copy(alpha = 0.36f)),
                        modifier = Modifier.pointerHand()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = "Immersive Mode",
                                tint = islandAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (useFullExpandLabel) "Expand Immersive Player" else "Expand",
                                color = islandAccent,
                                fontSize = 11.sp,
                                fontFamily = ModernSans,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }

                IslandIconButton(
                    onClick = { controller.stop() },
                    icon = Icons.Default.Close,
                    contentDescription = "Stop",
                    tooltip = "Stop playback",
                    tint = TextSecondary
                )
            }
            }
        }
    }
}

private fun buildDockAudioBadge(state: MusicPlayerState): String {
    val codec = state.codecLabel.trim().uppercase()
    if (codec.isBlank()) return ""
    val rate = if (state.sampleRateHz > 0) {
        val khz = state.sampleRateHz / 1000.0
        val rateText = if (state.sampleRateHz % 1000 == 0) "${khz.toInt()}kHz" else String.format(java.util.Locale.US, "%.1fkHz", khz)
        if (codec in setOf("FLAC", "WAV", "ALAC") && state.sampleRateHz >= 48000) "24-bit / $rateText" else rateText
    } else ""
    return listOf(codec, rate).filter { it.isNotBlank() }.joinToString(" • ")
}

@Composable
internal fun IslandIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    tooltip: String,
    tint: Color,
    activeHighlight: Color? = null,
    size: Dp = 28.dp
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()

    AaxionTooltip(text = tooltip) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .hoverable(hoverSource)
                .background(
                    when {
                        activeHighlight != null -> activeHighlight.copy(alpha = 0.16f)
                        isHovered -> Color.White.copy(alpha = 0.08f)
                        else -> Color.Transparent
                    }
                )
                .then(
                    if (activeHighlight != null) {
                        Modifier.border(0.9.dp, activeHighlight.copy(alpha = 0.45f), CircleShape)
                    } else {
                        Modifier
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
                tint = if (isHovered && activeHighlight == null) TextPrimary else tint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun SlimSeekBar(
    fraction: Float,
    bufferedFraction: Float = 0f,
    enabled: Boolean,
    activeColor: Color,
    onPreviewFraction: (Float) -> Unit,
    onCommitFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()

    Canvas(
        modifier = modifier
            .hoverable(hoverSource)
            .then(if (enabled) Modifier.pointerHand() else Modifier)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onCommitFraction(frac)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var latest = fraction
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        latest = (startOffset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onPreviewFraction(latest)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latest = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onPreviewFraction(latest)
                    },
                    onDragEnd = { onCommitFraction(latest) },
                    onDragCancel = { onCommitFraction(latest) }
                )
            }
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val clampedBuffered = bufferedFraction.coerceIn(clamped, 1f)
        val trackHeight = 3.5.dp.toPx()
        val cy = size.height / 2f
        val radius = trackHeight / 2f
        val bufferedWidth = size.width * clampedBuffered
        val fillWidth = size.width * clamped

        drawRoundRect(
            color = Color.White.copy(alpha = 0.12f),
            topLeft = Offset(0f, cy - radius),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius)
        )
        if (bufferedWidth > fillWidth) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.34f),
                topLeft = Offset(0f, cy - radius),
                size = Size(bufferedWidth, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        if (fillWidth > 0f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, cy - radius),
                size = Size(fillWidth, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        val thumbRadius = (if (isHovered) 5.5.dp else 4.dp).toPx()
        if (isHovered) {
            drawCircle(
                color = activeColor.copy(alpha = 0.25f),
                radius = 9.dp.toPx(),
                center = Offset(fillWidth, cy)
            )
        }
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(fillWidth, cy)
        )
    }
}

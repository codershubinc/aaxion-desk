package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusIsland
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun LowerSymmetricStage(
    state: MusicPlayerState,
    positionMsProvider: () -> Long,
    dragFractionProvider: () -> Float?,
    primaryAccent: Color,
    controller: MusicPlayerController,
    wideEnoughForCenterLock: Boolean,
    onPreviewFraction: (Float) -> Unit,
    onCommitFraction: (Float) -> Unit
) {
    val waveformSeed = remember(state.rawPath, state.title) { "${state.rawPath}|${state.title}" }
    val bars = remember(waveformSeed) { WaveformProfileGenerator.generateBars(waveformSeed, barCount = 68) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SymmetricWaveformScrubberCanvas(
            bars = bars,
            rawPath = state.rawPath,
            durationMs = state.durationMs,
            bufferedFraction = state.bufferedFraction,
            positionMsProvider = positionMsProvider,
            dragFractionProvider = dragFractionProvider,
            enabled = state.durationMs > 0L,
            primaryAccent = primaryAccent,
            onPreviewFraction = onPreviewFraction,
            onCommitFraction = onCommitFraction,
            modifier = Modifier.fillMaxWidth(0.78f)
        )

        // Centered Transport Cluster + Right-Aligned Volume & Channel Readout
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 28.dp)
        ) {
            val channelLabel = formatChannelLabel(state.channels).uppercase()

            if (wideEnoughForCenterLock) {
                TransportControlsRow(
                    state = state,
                    primaryAccent = primaryAccent,
                    controller = controller,
                    modifier = Modifier.align(Alignment.Center)
                )
                VolumeUtilityColumn(
                    state = state,
                    primaryAccent = primaryAccent,
                    channelLabel = channelLabel,
                    controller = controller,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TransportControlsRow(
                        state = state,
                        primaryAccent = primaryAccent,
                        controller = controller
                    )
                    VolumeUtilityColumn(
                        state = state,
                        primaryAccent = primaryAccent,
                        channelLabel = channelLabel,
                        controller = controller,
                        sliderWidth = 96.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun ScrubberPositionTooltip(
    positionMsProvider: () -> Long,
    dragFractionProvider: () -> Float?,
    durationMs: Long
) {
    val dur = durationMs.coerceAtLeast(1L)
    val displaySec by remember(dur) {
        derivedStateOf {
            val dragging = dragFractionProvider()
            val ms = if (dragging != null) {
                (dragging.coerceIn(0f, 1f) * dur).roundToInt().toLong()
            } else {
                positionMsProvider().coerceIn(0L, dur)
            }
            ms / 1000L
        }
    }
    val formatted = remember(displaySec) { TimeFormatHelper.formatDuration(displaySec * 1000L) }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(CornerRadiusSmall))
            .background(SurfaceModalOled.copy(alpha = 0.92f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(CornerRadiusSmall))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = formatted,
            style = TextStyle(
                color = TextPrimary,
                fontFamily = JetBrainsMono,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
internal fun SymmetricWaveformScrubberCanvas(
    bars: List<Float>,
    rawPath: String,
    durationMs: Long,
    bufferedFraction: Float = 0f,
    positionMsProvider: () -> Long,
    dragFractionProvider: () -> Float?,
    enabled: Boolean,
    primaryAccent: Color,
    onPreviewFraction: (Float) -> Unit,
    onCommitFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val haloRadiusDp by animateDpAsState(
        targetValue = if (isHovered) 16.dp else 13.dp,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
    )
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isHovered) 7.5.dp else 6.dp,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
    )

    val dur = durationMs.coerceAtLeast(1L)
    val seekAnim = remember(rawPath) {
        val initFrac = if (durationMs > 0L) (positionMsProvider().coerceIn(0L, dur).toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
        Animatable(initFrac)
    }
    LaunchedEffect(rawPath, durationMs) {
        snapshotFlow {
            val dragging = dragFractionProvider()
            if (dragging != null) {
                dragging.coerceIn(0f, 1f) to true
            } else {
                val liveFrac = if (durationMs > 0L) (positionMsProvider().coerceIn(0L, dur).toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                liveFrac to false
            }
        }.distinctUntilChanged().collect { (target, isDragging) ->
            if (isDragging) {
                seekAnim.snapTo(target)
            } else {
                val delta = target - seekAnim.value
                if (abs(delta) > 0.035f) {
                    seekAnim.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                    )
                } else if (delta != 0f) {
                    seekAnim.snapTo(target)
                }
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Floating dark pill tooltip positioned in the Layout pass (zero extra recompositions)
        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                ScrubberPositionTooltip(
                    positionMsProvider = positionMsProvider,
                    dragFractionProvider = dragFractionProvider,
                    durationMs = durationMs
                )
            }
        ) { measurables, constraints ->
            val pill = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            val width = constraints.maxWidth
            layout(width, pill.height) {
                val frac = (dragFractionProvider() ?: seekAnim.value).coerceIn(0f, 1f)
                val thumbPx = (width * frac).roundToInt()
                val maxLeft = (width - pill.width).coerceAtLeast(0)
                val pillX = (thumbPx - pill.width / 2).coerceIn(0, maxLeft)
                pill.placeRelative(x = pillX, y = 0)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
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
                    var latestFrac = (dragFractionProvider() ?: seekAnim.value).coerceIn(0f, 1f)
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            latestFrac = (startOffset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onPreviewFraction(latestFrac)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            latestFrac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onPreviewFraction(latestFrac)
                        },
                        onDragEnd = { onCommitFraction(latestFrac) },
                        onDragCancel = { onCommitFraction(latestFrac) }
                    )
                }
                .drawWithCache {
                    val barSpacingPx = 8.dp.toPx()
                    val barWidthPx = 3.dp.toPx()
                    val visibleCount = (size.width / barSpacingPx).toInt().coerceAtLeast(16)
                    val totalSpanWidth = visibleCount * barSpacingPx - (barSpacingPx - barWidthPx)
                    val startX = ((size.width - totalSpanWidth) / 2f).coerceAtLeast(0f)
                    val centerY = size.height / 2f
                    val maxBarHeight = size.height * 0.82f
                    val minBarH = 3.5.dp.toPx()
                    val cornerPx = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                    val unplayedBarColor = Color.White.copy(alpha = 0.16f)
                    val bufferedBarColor = Color.White.copy(alpha = 0.42f)
                    val haloColor = primaryAccent.copy(alpha = 0.28f)
                    val haloRadiusPx = haloRadiusDp.toPx()
                    val thumbRadiusPx = thumbRadiusDp.toPx()

                    val barXs = FloatArray(visibleCount)
                    val barTops = FloatArray(visibleCount)
                    val barSizes = Array(visibleCount) { Size.Zero }
                    for (i in 0 until visibleCount) {
                        val sampleIdx = ((i.toFloat() / (visibleCount - 1).coerceAtLeast(1)) * (bars.size - 1))
                            .roundToInt()
                            .coerceIn(0, bars.lastIndex)
                        val barH = (maxBarHeight * bars[sampleIdx]).coerceAtLeast(minBarH)
                        barXs[i] = startX + i * barSpacingPx
                        barTops[i] = centerY - barH / 2f
                        barSizes[i] = Size(barWidthPx, barH)
                    }

                    onDrawBehind {
                        val frac = (dragFractionProvider() ?: seekAnim.value).coerceIn(0f, 1f)
                        val clampedBuffered = bufferedFraction.coerceIn(frac, 1f)
                        val thumbX = size.width * frac
                        val bufferX = size.width * clampedBuffered
                        for (i in 0 until visibleCount) {
                            val x = barXs[i]
                            val barMidX = x + barWidthPx / 2f
                            val barSweep = ((thumbX - (x - barWidthPx)) / (barWidthPx * 2f)).coerceIn(0f, 1f)
                            val baseColor = if (barMidX <= bufferX) bufferedBarColor else unplayedBarColor
                            drawRoundRect(
                                color = lerp(baseColor, primaryAccent, barSweep),
                                topLeft = Offset(x, barTops[i]),
                                size = barSizes[i],
                                cornerRadius = cornerPx
                            )
                        }
                        val thumbCenter = Offset(thumbX, centerY)
                        drawCircle(
                            color = haloColor,
                            radius = haloRadiusPx,
                            center = thumbCenter
                        )
                        drawCircle(
                            color = primaryAccent,
                            radius = thumbRadiusPx,
                            center = thumbCenter
                        )
                    }
                }
        )
    }
}

@Composable
private fun TransportControlsRow(
    state: MusicPlayerState,
    primaryAccent: Color,
    controller: MusicPlayerController,
    modifier: Modifier = Modifier
) {
    val fabTint = primaryAccent
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StageActionIcon(
            icon = Icons.Default.Shuffle,
            contentDescription = "Shuffle",
            tooltip = if (state.isShuffle) "Shuffle On (S)" else "Shuffle Off (S)",
            tint = if (state.isShuffle) primaryAccent else Color.White.copy(alpha = 0.55f),
            isActive = state.isShuffle,
            activeColor = primaryAccent,
            size = 36.dp,
            iconSize = 18.dp,
            onClick = { controller.toggleShuffle() }
        )

        StageActionIcon(
            icon = Icons.Default.SkipPrevious,
            contentDescription = "Previous Track",
            tooltip = "Previous Track (P)",
            tint = Color.White.copy(alpha = 0.85f),
            size = 40.dp,
            iconSize = 23.dp,
            onClick = { controller.playPrevious() }
        )

        StageActionIcon(
            icon = Icons.Default.Replay10,
            contentDescription = "Seek -10s",
            tooltip = "Rewind 10s (←)",
            tint = Color.White.copy(alpha = 0.65f),
            size = 38.dp,
            iconSize = 20.dp,
            onClick = { controller.seekBy(-10_000L) }
        )

        Spacer(modifier = Modifier.width(2.dp))

        ImmersivePlayPauseFab(
            isPlaying = state.isPlaying,
            accentColor = fabTint,
            tooltip = if (state.isPlaying) "Pause (Space)" else "Play (Space)",
            onClick = { controller.togglePlayPause() }
        )

        Spacer(modifier = Modifier.width(2.dp))

        StageActionIcon(
            icon = Icons.Default.Forward10,
            contentDescription = "Seek +10s",
            tooltip = "Forward 10s (→)",
            tint = Color.White.copy(alpha = 0.65f),
            size = 38.dp,
            iconSize = 20.dp,
            onClick = { controller.seekBy(10_000L) }
        )

        StageActionIcon(
            icon = Icons.Default.SkipNext,
            contentDescription = "Next Track",
            tooltip = "Next Track (N)",
            tint = Color.White.copy(alpha = 0.85f),
            size = 40.dp,
            iconSize = 23.dp,
            onClick = { controller.playNext() }
        )

        StageActionIcon(
            icon = Icons.Default.Repeat,
            contentDescription = "Repeat",
            tooltip = if (state.isRepeat) "Repeat On (R)" else "Repeat Off (R)",
            tint = if (state.isRepeat) primaryAccent else Color.White.copy(alpha = 0.55f),
            isActive = state.isRepeat,
            activeColor = primaryAccent,
            size = 36.dp,
            iconSize = 18.dp,
            onClick = { controller.toggleRepeat() }
        )
    }
}

@Composable
private fun VolumeUtilityColumn(
    state: MusicPlayerState,
    primaryAccent: Color,
    channelLabel: String,
    controller: MusicPlayerController,
    modifier: Modifier = Modifier,
    sliderWidth: Dp = 128.dp
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StageActionIcon(
                icon = if (state.isMuted || state.volumePercent == 0) {
                    Icons.AutoMirrored.Filled.VolumeOff
                } else {
                    Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = "Mute",
                tooltip = "Mute (M)",
                tint = Color.White.copy(alpha = 0.55f),
                size = 28.dp,
                iconSize = 16.dp,
                onClick = { controller.toggleMute() }
            )
            Slider(
                value = (state.volumePercent / 150f).coerceIn(0f, 1f),
                onValueChange = { frac -> controller.setVolume((frac * 150f).toInt()) },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = primaryAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier.width(sliderWidth).height(24.dp)
            )
        }
        Text(
            text = "${state.volumePercent}% • $channelLabel",
            style = TextStyle(
                color = Color.White.copy(alpha = 0.55f),
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
    }
}

@Composable
internal fun ImmersivePlayPauseFab(
    isPlaying: Boolean,
    accentColor: Color,
    tooltip: String,
    onClick: () -> Unit
) {
    val fabIconTint = if (accentColor.luminance() > 0.45f) Color.Black else Color.White
    val fabCorner by animateDpAsState(
        targetValue = if (isPlaying) CornerRadiusIsland else CornerRadiusMedium,
        animationSpec = tween(durationMillis = 220),
        label = "immersive_play_fab_corner"
    )
    val fabShape = RoundedCornerShape(fabCorner)
    AaxionTooltip(text = tooltip) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .drawBehind {
                    val bloomRadius = size.maxDimension * 0.92f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.36f), Color.Transparent),
                            center = center,
                            radius = bloomRadius
                        ),
                        radius = bloomRadius
                    )
                }
                .clip(fabShape)
                .background(accentColor)
                .pointerHand()
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = fabIconTint,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
internal fun StageActionIcon(
    icon: ImageVector,
    contentDescription: String,
    tooltip: String,
    tint: Color,
    size: Dp,
    iconSize: Dp,
    isActive: Boolean = false,
    activeColor: Color = tint,
    onClick: () -> Unit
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
                        isActive -> activeColor.copy(alpha = 0.16f)
                        isHovered -> Color.White.copy(alpha = 0.08f)
                        else -> Color.Transparent
                    }
                )
                .then(
                    if (isActive) {
                        Modifier.border(1.dp, activeColor.copy(alpha = 0.45f), CircleShape)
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
                tint = if (isHovered && !isActive) Color.White else tint,
                modifier = Modifier.size(iconSize)
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .size(3.5.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                )
            }
        }
    }
}

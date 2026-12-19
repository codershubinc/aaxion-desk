package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.media.music.LyricsWindow
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitleParser
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitlesState
import com.codershubinc.aaxion_desk.core.media.music.SubtitleCue
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val LyricsEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Pure borderless 3-line Apple Music-style synced lyrics slot anchored at the bottom center of
 * the upper hero stage. Occupies a fixed height with zero cards/borders/boxes so surrounding
 * artwork and waveform geometry never shift.
 */
@Composable
internal fun ImmersiveLyricsStrip(
    subtitlesState: MusicSubtitlesState,
    positionMsFlow: Flow<Long>,
    initialPositionMs: Long,
    primaryAccent: Color,
    isCompact: Boolean,
    onSeekToMs: (Long) -> Unit,
    onTryAutoCaptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(84.dp),
        contentAlignment = Alignment.Center
    ) {
        when (subtitlesState) {
            is MusicSubtitlesState.Idle -> Unit

            is MusicSubtitlesState.Loading -> {
                Text(
                    text = if (subtitlesState.isAutoSearch) {
                        "SEARCHING YOUTUBE AUTO-CAPTIONS..."
                    } else {
                        "LOADING LYRICS..."
                    },
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    letterSpacing = 1.0.sp,
                    color = TextTertiary
                )
            }

            is MusicSubtitlesState.NotFound -> {
                val clickInteraction = remember { MutableInteractionSource() }
                if (!subtitlesState.isAutoAttempted) {
                    Text(
                        text = "No synced lyrics • Try auto-captions",
                        fontFamily = ModernSans,
                        fontSize = 12.sp,
                        color = TextTertiary,
                        modifier = Modifier
                            .pointerHand()
                            .clickable(
                                interactionSource = clickInteraction,
                                indication = null,
                                onClick = onTryAutoCaptions
                            )
                    )
                } else {
                    Text(
                        text = "No synced lyrics available",
                        fontFamily = ModernSans,
                        fontSize = 12.sp,
                        color = TextTertiary.copy(alpha = 0.78f)
                    )
                }
            }

            is MusicSubtitlesState.Error -> {
                Text(
                    text = subtitlesState.message,
                    fontFamily = ModernSans,
                    fontSize = 12.sp,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 560.dp)
                )
            }

            is MusicSubtitlesState.Loaded -> {
                SyncedThreeLineLyricsLeaf(
                    cues = subtitlesState.cues,
                    cacheKey = subtitlesState.key,
                    positionMsFlow = positionMsFlow,
                    initialPositionMs = initialPositionMs,
                    primaryAccent = primaryAccent,
                    isCompact = isCompact,
                    onSeekToMs = onSeekToMs
                )
            }
        }
    }
}

@Composable
private fun SyncedThreeLineLyricsLeaf(
    cues: List<SubtitleCue>,
    cacheKey: String,
    positionMsFlow: Flow<Long>,
    initialPositionMs: Long,
    primaryAccent: Color,
    isCompact: Boolean,
    onSeekToMs: (Long) -> Unit
) {
    val window by remember(cacheKey, cues) {
        positionMsFlow
            .map { posMs -> MusicSubtitleParser.computeLyricsWindow(cues, posMs) }
            .distinctUntilChanged()
    }.collectAsState(initial = MusicSubtitleParser.computeLyricsWindow(cues, initialPositionMs))

    AnimatedContent(
        targetState = window,
        transitionSpec = {
            (slideInVertically(animationSpec = tween(360, easing = LyricsEase)) { it / 3 } +
                fadeIn(animationSpec = tween(320, easing = LyricsEase)))
                .togetherWith(
                    slideOutVertically(animationSpec = tween(360, easing = LyricsEase)) { -it / 3 } +
                        fadeOut(animationSpec = tween(240, easing = LyricsEase))
                )
        },
        label = "ImmersiveLyricsThreeLineTransition"
    ) { w: LyricsWindow ->
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            val prev = w.previousCue
            if (prev != null) {
                val prevInteraction = remember(prev.startMs) { MutableInteractionSource() }
                Text(
                    text = prev.text.replace('\n', ' '),
                    fontFamily = ModernSans,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.34f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .pointerHand()
                        .clickable(
                            interactionSource = prevInteraction,
                            indication = null
                        ) { onSeekToMs(prev.startMs) }
                )
            }

            val current = w.currentCue
            if (current != null) {
                Text(
                    text = current.text.replace('\n', ' '),
                    fontFamily = ModernSans,
                    fontSize = if (isCompact) 16.sp else 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    lineHeight = if (isCompact) 20.sp else 23.sp
                )
            } else if (w.isInstrumentalBreak) {
                Text(
                    text = "•   •   •",
                    fontFamily = JetBrainsMono,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 3.sp,
                    color = primaryAccent.copy(alpha = 0.70f),
                    textAlign = TextAlign.Center
                )
            }

            val next = w.nextCue
            if (next != null) {
                val nextInteraction = remember(next.startMs) { MutableInteractionSource() }
                Text(
                    text = next.text.replace('\n', ' '),
                    fontFamily = ModernSans,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.42f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .pointerHand()
                        .clickable(
                            interactionSource = nextInteraction,
                            indication = null
                        ) { onSeekToMs(next.startMs) }
                )
            }
        }
    }
}

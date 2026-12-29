package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitlesRepository
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitlesState
import com.codershubinc.aaxion_desk.ui.components.loadRemoteImageBitmap
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.StageDeepBlueFallback
import com.codershubinc.aaxion_desk.ui.theme.StageSkyTealFallback
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

private val MUSIC_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f)

@Composable
fun MusicImmersiveOverlay(
    controller: MusicPlayerController,
    subtitlesRepository: MusicSubtitlesRepository? = null,
    serverUri: String = "",
    isFullscreen: Boolean,
    showQueue: Boolean,
    onToggleQueue: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onCollapse: () -> Unit,
    onStop: () -> Unit,
    onQueueSearchFocusChanged: (Boolean) -> Unit = {},
    onSubsPathUpdated: (Long, String) -> Unit = { _, _ -> }
) {
    // Separate static stage metadata from frequent currentPositionMs emissions so ticks only update
    // leaf timestamp text nodes and cached Draw-phase waveform geometry.
    val state by remember(controller) {
        controller.uiState.map { it.copy(currentPositionMs = 0L) }.distinctUntilChanged()
    }.collectAsState(initial = controller.uiState.value.copy(currentPositionMs = 0L))
    val livePositionMsState = remember(controller) {
        controller.uiState.map { it.currentPositionMs }.distinctUntilChanged()
    }.collectAsState(initial = controller.uiState.value.currentPositionMs)
    val activeTrack = state.activeTrack
    val displayArtist = activeTrack?.artist?.takeIf { it.isNotBlank() } ?: state.artist.ifBlank { state.subtitle }
    val displayAlbum = activeTrack?.album?.takeIf { it.isNotBlank() } ?: state.album.takeIf { it.isNotBlank() }
    val stageFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val paletteKey = state.artworkUrl?.takeIf { it.isNotBlank() } ?: state.rawPath
    var extractedPalette by remember(paletteKey) {
        mutableStateOf(
            ArtworkColorExtractor.getCachedPalette(paletteKey) ?: ExtractedArtworkPalette(
                dominantColor = AccentEmerald,
                vibrantColor = StageSkyTealFallback,
                darkMutedColor = StageDeepBlueFallback
            )
        )
    }
    LaunchedEffect(paletteKey) {
        ArtworkColorExtractor.getCachedPalette(paletteKey)?.let { cached ->
            extractedPalette = cached
            return@LaunchedEffect
        }
        val bitmap = loadRemoteImageBitmap(state.artworkUrl, svgMaxSizePx = 160)
        extractedPalette = ArtworkColorExtractor.extractFromBitmap(
            bitmap = bitmap,
            cacheKey = paletteKey,
            defaultDominant = AccentEmerald,
            defaultVibrant = StageSkyTealFallback,
            defaultDarkMuted = StageDeepBlueFallback
        )
    }

    val primaryAccent by animateColorAsState(
        targetValue = extractedPalette.dominantColor,
        animationSpec = tween(durationMillis = 900)
    )
    val secondaryAccent by animateColorAsState(
        targetValue = extractedPalette.vibrantColor,
        animationSpec = tween(durationMillis = 900)
    )

    var isQueueSearchOpen by remember { mutableStateOf(false) }
    var queueSearchQuery by remember { mutableStateOf("") }
    var isQueueSearchFocused by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(true) }
    var subtitlesState by remember { mutableStateOf<MusicSubtitlesState>(MusicSubtitlesState.Idle) }
    var activeSubFetchJob by remember { mutableStateOf<Job?>(null) }
    val lyricsScope = rememberCoroutineScope()

    val activeTrackId = activeTrack?.id ?: state.trackId
    val activeYtUri = activeTrack?.ytUri?.takeIf { it.isNotBlank() } ?: state.ytUri
    val activeSubsPath = activeTrack?.subsPath?.takeIf { it.isNotBlank() } ?: state.subsPath
    val lyricsTrackKey = remember(activeTrackId, activeYtUri, state.rawPath) {
        subtitlesRepository?.buildTrackKey(activeTrackId, activeYtUri, state.rawPath).orEmpty()
    }

    fun triggerLyricsLoad(auto: Boolean = false, force: Boolean = false) {
        val repo = subtitlesRepository ?: return
        if (!state.isActive || state.rawPath.isBlank()) {
            subtitlesState = MusicSubtitlesState.Idle
            return
        }
        val key = lyricsTrackKey
        if (!force && !auto) {
            val cached = repo.peekCached(activeTrackId, activeYtUri, state.rawPath)
            if (cached != null) {
                subtitlesState = cached
                return
            }
        }
        activeSubFetchJob?.cancel()
        subtitlesState = MusicSubtitlesState.Loading(isAutoSearch = auto)
        activeSubFetchJob = lyricsScope.launch {
            val resolved = repo.resolveSubtitles(
                trackId = activeTrackId,
                rawPath = state.rawPath,
                ytUri = activeYtUri,
                subsPath = activeSubsPath,
                auto = auto,
                force = force,
                onSubsPathUpdated = onSubsPathUpdated
            )
            if (lyricsTrackKey == key) {
                subtitlesState = resolved
            }
        }
    }

    LaunchedEffect(lyricsTrackKey, showLyrics, subtitlesRepository, state.isActive) {
        if (subtitlesRepository == null || !state.isActive || state.rawPath.isBlank()) {
            activeSubFetchJob?.cancel()
            subtitlesState = MusicSubtitlesState.Idle
            return@LaunchedEffect
        }
        if (showLyrics) {
            triggerLyricsLoad(auto = false, force = false)
        }
    }

    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        runCatching { stageFocusRequester.requestFocus() }
    }

    LaunchedEffect(isFullscreen) {
        kotlinx.coroutines.delay(120L)
        if (!isQueueSearchFocused) {
            focusManager.clearFocus(force = true)
            runCatching { stageFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(showQueue) {
        if (!showQueue) {
            isQueueSearchOpen = false
            queueSearchQuery = ""
            isQueueSearchFocused = false
            onQueueSearchFocusChanged(false)
            runCatching { stageFocusRequester.requestFocus() }
        }
    }

    fun handleStageKeyEvent(keyEvent: KeyEvent): Boolean {
        if (keyEvent.type != KeyEventType.KeyDown) return false
        if (keyEvent.key == Key.F11) return false
        if (isQueueSearchFocused) {
            if (keyEvent.key == Key.Escape) {
                isQueueSearchOpen = false
                queueSearchQuery = ""
                isQueueSearchFocused = false
                onQueueSearchFocusChanged(false)
                focusManager.clearFocus(force = true)
                runCatching { stageFocusRequester.requestFocus() }
                return true
            }
            return false
        }
        val hasModifier = keyEvent.isCtrlPressed || keyEvent.isAltPressed || keyEvent.isMetaPressed
        if (hasModifier) return false
        return when (keyEvent.key) {
            Key.Escape -> {
                if (isFullscreen) onToggleFullscreen() else onCollapse()
                true
            }
            Key.I -> {
                onCollapse()
                true
            }
            Key.Spacebar -> {
                controller.togglePlayPause()
                true
            }
            Key.DirectionLeft -> {
                controller.seekBy(-10_000L)
                true
            }
            Key.DirectionRight -> {
                controller.seekBy(10_000L)
                true
            }
            Key.DirectionUp -> {
                controller.setVolume(controller.uiState.value.volumePercent + 5)
                true
            }
            Key.DirectionDown -> {
                controller.setVolume(controller.uiState.value.volumePercent - 5)
                true
            }
            Key.N -> {
                controller.playNext()
                true
            }
            Key.P -> {
                controller.playPrevious()
                true
            }
            Key.S -> {
                controller.toggleShuffle()
                true
            }
            Key.R -> {
                controller.toggleRepeat()
                true
            }
            Key.Q -> {
                onToggleQueue()
                true
            }
            Key.M -> {
                controller.toggleMute()
                true
            }
            Key.L -> {
                showLyrics = !showLyrics
                true
            }
            Key.F -> {
                onToggleFullscreen()
                true
            }
            else -> false
        }
    }

    val dur = state.durationMs.coerceAtLeast(1L)
    var dragFraction by remember(state.rawPath) { mutableStateOf<Float?>(null) }
    val positionMsProvider: () -> Long = {
        dragFraction?.let { (it.coerceIn(0f, 1f) * dur).toLong() } ?: livePositionMsState.value
    }
    val dragFractionProvider: () -> Float? = { dragFraction }

    // GPU-only subtle hero lift when entering Immersive Stage from the bottom dock
    val stageIntro = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        stageIntro.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 440, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
        )
    }

    // Pure AMOLED black root; single outer BoxWithConstraints prevents per-frame subcomposition lag
    // while stage padding smoothly glides to recenter artwork & waveform in lockstep with the queue drawer.
    val hasQueueDrawer = showQueue && state.queue.isNotEmpty()
    val queueOpenProgress by animateFloatAsState(
        targetValue = if (hasQueueDrawer) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
    )
    val stageEndPadding = 326.dp * queueOpenProgress

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AaxionBg)
            .focusRequester(stageFocusRequester)
            .focusable()
            .onPreviewKeyEvent(::handleStageKeyEvent)
    ) {
        val targetStageWidth = maxWidth - (if (hasQueueDrawer) 326.dp else 0.dp)
        val estimatedUpperHeight = (maxHeight - 210.dp).coerceAtLeast(240.dp)
        val isCompact = targetStageWidth < 840.dp || estimatedUpperHeight < 370.dp
        val targetArtSize = when {
            estimatedUpperHeight < 290.dp -> 236.dp
            targetStageWidth < 800.dp || estimatedUpperHeight < 370.dp -> 296.dp
            estimatedUpperHeight > 500.dp && targetStageWidth > 980.dp -> 384.dp
            else -> 344.dp
        }
        val artSize by animateDpAsState(
            targetValue = targetArtSize,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        val vinylPeek = artSize * 0.15f
        val horizontalPad = if (isCompact) 24.dp else 44.dp
        val railGap = if (isCompact) 20.dp else 36.dp
        val wideEnoughForCenterLock = (maxWidth - stageEndPadding - 72.dp) >= 820.dp

        // Cached 2-point Screen-blend ambient aura (rebuilds shaders only when accents, size, or queue change)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
                .drawWithCache {
                    val stageWidth = (size.width - 326.dp.toPx() * queueOpenProgress)
                        .coerceAtLeast(size.width * 0.50f)
                    val primaryCenter = Offset(stageWidth * 0.28f, size.height * 0.42f)
                    val primaryRadius = (stageWidth * 0.36f).coerceAtMost(size.height * 0.44f)
                    val primaryBrush = Brush.radialGradient(
                        colors = listOf(primaryAccent.copy(alpha = 0.22f), Color.Transparent),
                        center = primaryCenter,
                        radius = primaryRadius
                    )

                    val secondaryCenter = Offset(stageWidth * 0.44f, size.height * 0.48f)
                    val secondaryRadius = (stageWidth * 0.30f).coerceAtMost(size.height * 0.40f)
                    val secondaryBrush = Brush.radialGradient(
                        colors = listOf(secondaryAccent.copy(alpha = 0.16f), Color.Transparent),
                        center = secondaryCenter,
                        radius = secondaryRadius
                    )

                    onDrawBehind {
                        drawCircle(
                            brush = primaryBrush,
                            center = primaryCenter,
                            radius = primaryRadius,
                            blendMode = BlendMode.Screen
                        )
                        drawCircle(
                            brush = secondaryBrush,
                            center = secondaryCenter,
                            radius = secondaryRadius,
                            blendMode = BlendMode.Screen
                        )
                    }
                }
        )

        // Borderless Main Stage Area (smoothly reserves right-hand queue space as drawer slides)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = stageEndPadding)
        ) {
            ImmersiveAudioTopHeader(
                state = state,
                primaryAccent = primaryAccent,
                isFullscreen = isFullscreen,
                showQueue = showQueue,
                showLyrics = showLyrics,
                subtitlesState = subtitlesState,
                hasLyricsControls = subtitlesRepository != null,
                isQueueSearchOpen = isQueueSearchOpen,
                onCycleSpeed = {
                    val idx = MUSIC_SPEEDS.indexOfFirst { abs(it - state.playbackSpeed) < 0.05f }
                    val next = MUSIC_SPEEDS[(idx + 1) % MUSIC_SPEEDS.size]
                    controller.setPlaybackSpeed(next)
                },
                onToggleLyrics = { showLyrics = !showLyrics },
                onTryAutoCaptions = {
                    showLyrics = true
                    triggerLyricsLoad(auto = true, force = false)
                },
                onForceRefreshLyrics = {
                    showLyrics = true
                    triggerLyricsLoad(auto = false, force = true)
                },
                onToggleQueue = onToggleQueue,
                onToggleSearch = {
                    if (!showQueue) {
                        onToggleQueue()
                        isQueueSearchOpen = true
                    } else {
                        isQueueSearchOpen = !isQueueSearchOpen
                        if (!isQueueSearchOpen) {
                            queueSearchQuery = ""
                            isQueueSearchFocused = false
                            onQueueSearchFocusChanged(false)
                        }
                    }
                },
                onToggleFullscreen = onToggleFullscreen,
                onCollapse = onCollapse,
                onStop = onStop
            )

            // Upper Stage: Orbital Artwork + Vinyl Peek | Vertical Spec Rail | Editorial Typography
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = if (isCompact) 8.dp else 16.dp)
                        .graphicsLayer {
                            val t = stageIntro.value
                            translationY = (1f - t) * 14.dp.toPx()
                            val heroScale = 0.96f + 0.04f * t
                            scaleX = heroScale
                            scaleY = heroScale
                            alpha = 0.25f + 0.75f * t
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(railGap, Alignment.CenterHorizontally)
                ) {
                    OrbitalVinylArtwork(
                        artworkUrl = state.artworkUrl,
                        title = state.title,
                        primaryAccent = primaryAccent,
                        artSize = artSize,
                        vinylPeek = vinylPeek
                    )

                    VerticalTechnicalSpecRail(
                        specText = formatVerticalSpecRailLine(state),
                        maxHeight = artSize + 24.dp
                    )

                    EditorialTrackTypographyStack(
                        state = state,
                        displayArtist = displayArtist,
                        displayAlbum = displayAlbum,
                        primaryAccent = primaryAccent,
                        positionMsProvider = positionMsProvider,
                        isCompact = isCompact,
                        serverUri = serverUri,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (showLyrics && subtitlesRepository != null && subtitlesState !is MusicSubtitlesState.Idle) {
                    ImmersiveLyricsStrip(
                        subtitlesState = subtitlesState,
                        positionMsFlow = remember(controller) {
                            controller.uiState.map { it.currentPositionMs }.distinctUntilChanged()
                        },
                        initialPositionMs = controller.uiState.value.currentPositionMs,
                        primaryAccent = primaryAccent,
                        isCompact = isCompact,
                        onSeekToMs = { targetMs -> controller.seekTo(targetMs) },
                        onTryAutoCaptions = {
                            showLyrics = true
                            triggerLyricsLoad(auto = true, force = false)
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = horizontalPad, vertical = 4.dp)
                    )
                }
            }

            // Lower Stage: Constrained Waveform + Floating Pill Tooltip + Transport Controls
            LowerSymmetricStage(
                state = state,
                positionMsProvider = positionMsProvider,
                dragFractionProvider = dragFractionProvider,
                primaryAccent = primaryAccent,
                controller = controller,
                wideEnoughForCenterLock = wideEnoughForCenterLock,
                onPreviewFraction = { frac -> dragFraction = frac },
                onCommitFraction = { frac ->
                    controller.seekTo((frac * dur).toLong())
                    dragFraction = null
                }
            )
        }

        // Right-Side Floating Glass Playing Queue Drawer overlaid smoothly without per-frame re-measurement
        AnimatedVisibility(
            visible = hasQueueDrawer,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                initialOffsetX = { it }
            ) + fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)),
            exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                targetOffsetX = { it }
            ) + fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
        ) {
            TranslucentQueuePanel(
                queue = state.queue,
                currentIndex = state.queueIndex,
                isPlaying = state.isPlaying,
                isShuffled = state.isShuffle,
                primaryAccent = primaryAccent,
                isSearchOpen = isQueueSearchOpen,
                searchQuery = queueSearchQuery,
                onSearchQueryChange = { queueSearchQuery = it },
                onSearchFocusChanged = { focused ->
                    isQueueSearchFocused = focused
                    onQueueSearchFocusChanged(focused)
                },
                onCloseSearch = {
                    isQueueSearchOpen = false
                    queueSearchQuery = ""
                    isQueueSearchFocused = false
                    onQueueSearchFocusChanged(false)
                    focusManager.clearFocus(force = true)
                    runCatching { stageFocusRequester.requestFocus() }
                },
                onSelectTrack = { idx ->
                    controller.playQueue(
                        items = state.queue,
                        startIndex = idx,
                        shuffle = state.isShuffle,
                        allowInitialShuffle = false
                    )
                },
                onPlayNext = { idx -> controller.playQueueItemNext(idx) },
                onMoveTrack = { fromIdx, toIdx -> controller.moveQueueItem(fromIdx, toIdx) },
                onRemoveTrack = { idx -> controller.removeQueueItem(idx) }
            )
        }
    }
}

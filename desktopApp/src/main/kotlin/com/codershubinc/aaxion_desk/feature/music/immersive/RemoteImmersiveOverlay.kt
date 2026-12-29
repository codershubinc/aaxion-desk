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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.media.music.AudioQueueItem
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitlesRepository
import com.codershubinc.aaxion_desk.core.media.music.MusicSubtitlesState
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.core.model.RemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.model.SyncedAudioQueueDto
import com.codershubinc.aaxion_desk.core.model.listRemoteNowPlayingStates
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.GlassContextMenu
import com.codershubinc.aaxion_desk.ui.components.GlassMenuDivider
import com.codershubinc.aaxion_desk.ui.components.loadRemoteImageBitmap
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.StageDeepBlueFallback
import com.codershubinc.aaxion_desk.ui.theme.StageSkyTealFallback
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-window AMOLED Remote Player Stage reusing AaxionDesk's Immersive Audio stage components
 * ([OrbitalVinylArtwork], [VerticalTechnicalSpecRail], [EditorialTrackTypographyContent],
 * [ImmersiveLyricsStrip], [SymmetricWaveformScrubberCanvas], and [TranslucentQueuePanel])
 * to view and control playback on another connected Aaxion device over WebSocket.
 */
@Composable
fun RemoteImmersiveOverlay(
    initialDeviceId: String?,
    serverUri: String,
    token: String,
    preferencesStore: PreferencesStore,
    liveStatsWsClient: LiveStatsWsClient,
    statsSyncManager: StatsSyncManager,
    subtitlesRepository: MusicSubtitlesRepository? = null,
    musicLibraryRepository: MusicLibraryRepository = MusicLibraryRepository.instance,
    isFullscreen: Boolean,
    showQueue: Boolean,
    onToggleQueue: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onCollapse: () -> Unit,
    onQueueSearchFocusChanged: (Boolean) -> Unit = {}
) {
    val uiAccent = AaxionTheme.accent
    val localDeviceId = remember(preferencesStore) { preferencesStore.getOrCreateStatsDeviceId() }
    val activeNowPlaying by liveStatsWsClient.activeNowPlaying.collectAsState()
    val deviceStates by liveStatsWsClient.deviceStates.collectAsState()
    val remoteQueueMeta by statsSyncManager.remoteQueuePrompt.collectAsState()

    var selectedDeviceId by remember(initialDeviceId) { mutableStateOf(initialDeviceId) }
    val remoteDevices = remember(activeNowPlaying, deviceStates, localDeviceId) {
        listRemoteNowPlayingStates(activeNowPlaying, deviceStates, localDeviceId)
    }

    val liveRemote = remember(remoteDevices, selectedDeviceId) {
        val targetId = selectedDeviceId
        (if (!targetId.isNullOrBlank()) remoteDevices.firstOrNull { it.deviceId == targetId } else null)
            ?: remoteDevices.firstOrNull()
    }

    LaunchedEffect(remoteDevices.isEmpty()) {
        if (remoteDevices.isEmpty()) {
            onCollapse()
        }
    }
    val activeRemote = liveRemote ?: return

    val isPlaying = activeRemote.playbackStatus.equals("Playing", ignoreCase = true)
    var interpolatedPosMs by remember(activeRemote.sessionId, activeRemote.positionMs, isPlaying) {
        mutableLongStateOf(activeRemote.positionMs.coerceAtLeast(0L))
    }
    LaunchedEffect(activeRemote.sessionId, activeRemote.positionMs, activeRemote.updatedAtMs, isPlaying) {
        interpolatedPosMs = activeRemote.positionMs.coerceAtLeast(0L)
        if (!isPlaying) return@LaunchedEffect
        val anchorWall = System.currentTimeMillis()
        while (isActive) {
            delay(400L)
            val next = activeRemote.positionMs + (System.currentTimeMillis() - anchorWall).coerceAtLeast(0L)
            interpolatedPosMs = if (activeRemote.durationMs > 0L) next.coerceAtMost(activeRemote.durationMs) else next
        }
    }

    val librarySnapshot by musicLibraryRepository.snapshot.collectAsState()
    val matchedTrack = remember(activeRemote.trackId, activeRemote.title, librarySnapshot.tracks) {
        if (activeRemote.trackId > 0L) {
            librarySnapshot.tracks.firstOrNull { it.id == activeRemote.trackId }
        } else {
            val cleanRemote = cleanMusicTitle(activeRemote.title)
            librarySnapshot.tracks.firstOrNull { cleanMusicTitle(it.displayTitle).equals(cleanRemote, ignoreCase = true) }
        }
    }
    val artworkUrl = remember(activeRemote.songKey, activeRemote.trackId, activeRemote.title, matchedTrack?.imagePath, serverUri, token) {
        resolveRemoteArtworkUrl(activeRemote, musicLibraryRepository, serverUri, token)
    }

    val paletteKey = artworkUrl?.takeIf { it.isNotBlank() } ?: "${activeRemote.deviceId}|${activeRemote.title}"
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
        val bitmap = loadRemoteImageBitmap(artworkUrl, svgMaxSizePx = 160)
        extractedPalette = ArtworkColorExtractor.extractFromBitmap(
            bitmap = bitmap,
            cacheKey = paletteKey,
            defaultDominant = AccentEmerald,
            defaultVibrant = StageSkyTealFallback,
            defaultDarkMuted = StageDeepBlueFallback
        )
    }
    val auraPrimary by animateColorAsState(
        targetValue = extractedPalette.dominantColor,
        animationSpec = tween(durationMillis = 900)
    )
    val auraSecondary by animateColorAsState(
        targetValue = extractedPalette.vibrantColor,
        animationSpec = tween(durationMillis = 900)
    )

    var showLyrics by remember { mutableStateOf(true) }
    var subtitlesState by remember { mutableStateOf<MusicSubtitlesState>(MusicSubtitlesState.Idle) }
    var activeSubFetchJob by remember { mutableStateOf<Job?>(null) }
    val overlayScope = rememberCoroutineScope()

    val lyricsTrackId = matchedTrack?.id ?: activeRemote.trackId.takeIf { it > 0L }
    val lyricsYtUri = matchedTrack?.ytUri.orEmpty()
    val lyricsRawPath = matchedTrack?.filePath.orEmpty()
    val lyricsSubsPath = matchedTrack?.subsPath.orEmpty()
    val lyricsKey = remember(lyricsTrackId, lyricsYtUri, lyricsRawPath, activeRemote.title) {
        subtitlesRepository?.buildTrackKey(lyricsTrackId, lyricsYtUri, lyricsRawPath.ifBlank { activeRemote.title }).orEmpty()
    }

    fun triggerLyricsLoad(auto: Boolean = false, force: Boolean = false) {
        val repo = subtitlesRepository ?: return
        if (lyricsTrackId == null && lyricsYtUri.isBlank()) {
            subtitlesState = MusicSubtitlesState.Idle
            return
        }
        val targetKey = lyricsKey
        if (!force && !auto) {
            val cached = repo.peekCached(lyricsTrackId, lyricsYtUri, lyricsRawPath)
            if (cached != null) {
                subtitlesState = cached
                return
            }
        }
        activeSubFetchJob?.cancel()
        subtitlesState = MusicSubtitlesState.Loading(isAutoSearch = auto)
        activeSubFetchJob = overlayScope.launch {
            val resolved = repo.resolveSubtitles(
                trackId = lyricsTrackId,
                rawPath = lyricsRawPath,
                ytUri = lyricsYtUri,
                subsPath = lyricsSubsPath,
                auto = auto,
                force = force
            )
            if (lyricsKey == targetKey) {
                subtitlesState = resolved
            }
        }
    }

    LaunchedEffect(lyricsKey, showLyrics, subtitlesRepository) {
        if (subtitlesRepository == null || (lyricsTrackId == null && lyricsYtUri.isBlank())) {
            activeSubFetchJob?.cancel()
            subtitlesState = MusicSubtitlesState.Idle
            return@LaunchedEffect
        }
        if (showLyrics) {
            triggerLyricsLoad(auto = false, force = false)
        }
    }

    var remoteQueue by remember { mutableStateOf<SyncedAudioQueueDto?>(null) }
    var isRemoteShuffle by remember { mutableStateOf(false) }
    var isRemoteLooping by remember { mutableStateOf(false) }
    var remoteVolume by remember(activeRemote.deviceId) { mutableFloatStateOf(0.8f) }
    var isRemoteMuted by remember(activeRemote.deviceId) { mutableStateOf(false) }

    val queueRevision = remoteQueueMeta?.revision ?: 0L
    LaunchedEffect(showQueue, activeRemote.deviceId, queueRevision, serverUri, token) {
        if (serverUri.isBlank() || token.isBlank()) return@LaunchedEffect
        if (!showQueue && remoteQueue != null && queueRevision <= (remoteQueue?.revision ?: 0L)) {
            return@LaunchedEffect
        }
        val knownRev = if (showQueue && remoteQueue == null) 0L else (remoteQueue?.revision ?: 0L)
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                AaxionRetrofitFactory.getApiService(serverUri).getSyncedAudioQueue(
                    sinceRevision = knownRev,
                    token = "Bearer $token"
                )
            }.getOrNull()
        }
        if (fetched?.isSuccessful == true) {
            val body = fetched.body()
            val fetchedQueue = body?.queue
            if (body != null && !body.unchanged && fetchedQueue != null) {
                remoteQueue = fetchedQueue
                isRemoteShuffle = fetchedQueue.isShuffled
            }
        }
    }

    val queueEntries = remember(remoteQueue?.items, serverUri, token) {
        remoteQueue?.items.orEmpty().map { item ->
            val thumb = if (item.imagePath.isNotBlank() && serverUri.isNotBlank()) {
                AaxionUrlBuilder.buildMusicArtworkUrl(serverUri, item.imagePath, token).takeIf { it.isNotBlank() }
            } else null
            AudioQueueItem(
                id = item.id,
                title = item.title,
                subtitle = "${item.artist} • ${item.album.ifBlank { "Single" }}".trim(' ', '•'),
                streamUrl = "",
                rawPath = item.rawPath,
                artworkUrl = thumb,
                durationMs = item.durationMs,
                artist = item.artist,
                album = item.album,
                fileSize = item.size,
                imagePath = item.imagePath,
                subsPath = item.subsPath,
                ytUri = item.ytUri,
                isLibraryTrack = item.isLibraryTrack
            )
        }
    }
    val activeQueueIndex = (remoteQueue?.currentIndex ?: -1).let { idx ->
        if (idx in queueEntries.indices) idx else {
            val cleanTitle = cleanMusicTitle(activeRemote.title)
            queueEntries.indexOfFirst { cleanMusicTitle(it.title).equals(cleanTitle, ignoreCase = true) }
        }
    }

    var isQueueSearchOpen by remember { mutableStateOf(false) }
    var queueSearchQuery by remember { mutableStateOf("") }
    var isQueueSearchFocused by remember { mutableStateOf(false) }

    val stageFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        runCatching { stageFocusRequester.requestFocus() }
    }
    LaunchedEffect(isFullscreen) {
        delay(120L)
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

    val sendRemoteCommand: (String, Long) -> Unit = { action, posMs ->
        liveStatsWsClient.sendCommand(
            targetDeviceId = activeRemote.deviceId,
            action = action,
            positionMs = posMs.coerceAtLeast(0L)
        )
    }

    val dur = activeRemote.durationMs.coerceAtLeast(1L)
    var dragFraction by remember(activeRemote.sessionId) { mutableStateOf<Float?>(null) }
    val positionMsProvider: () -> Long = {
        dragFraction?.let { (it.coerceIn(0f, 1f) * dur).toLong() } ?: interpolatedPosMs
    }
    val dragFractionProvider: () -> Float? = { dragFraction }

    val stageIntro = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        stageIntro.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 440, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
        )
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
                when {
                    showQueue -> onToggleQueue()
                    isFullscreen -> onToggleFullscreen()
                    else -> onCollapse()
                }
                true
            }
            Key.I -> {
                onCollapse()
                true
            }
            Key.Spacebar -> {
                sendRemoteCommand("playpause", 0L)
                true
            }
            Key.DirectionLeft -> {
                val target = (interpolatedPosMs - 10_000L).coerceAtLeast(0L)
                interpolatedPosMs = target
                sendRemoteCommand("seek", target)
                true
            }
            Key.DirectionRight -> {
                val target = (interpolatedPosMs + 10_000L).let {
                    if (activeRemote.durationMs > 0L) it.coerceAtMost(activeRemote.durationMs) else it
                }
                interpolatedPosMs = target
                sendRemoteCommand("seek", target)
                true
            }
            Key.N -> {
                sendRemoteCommand("next", 0L)
                true
            }
            Key.P -> {
                sendRemoteCommand("previous", 0L)
                true
            }
            Key.Q -> {
                onToggleQueue()
                true
            }
            Key.L -> {
                showLyrics = !showLyrics
                true
            }
            Key.S -> {
                isRemoteShuffle = !isRemoteShuffle
                liveStatsWsClient.sendQueueAction(
                    action = "queue_shuffle",
                    payload = mapOf("enabled" to isRemoteShuffle),
                    targetDeviceId = activeRemote.deviceId
                )
                true
            }
            Key.R -> {
                isRemoteLooping = !isRemoteLooping
                liveStatsWsClient.sendQueueAction(
                    action = "queue_repeat",
                    payload = mapOf("mode" to if (isRemoteLooping) "one" else "off"),
                    targetDeviceId = activeRemote.deviceId
                )
                true
            }
            Key.M -> {
                isRemoteMuted = !isRemoteMuted
                liveStatsWsClient.sendVolumeSync(
                    action = if (isRemoteMuted) "mute" else "set",
                    volume = if (isRemoteMuted) null else remoteVolume,
                    muted = isRemoteMuted,
                    targetDeviceId = activeRemote.deviceId
                )
                true
            }
            Key.F -> {
                onToggleFullscreen()
                true
            }
            else -> false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AaxionBg)
            .focusRequester(stageFocusRequester)
            .focusable()
            .onPreviewKeyEvent(::handleStageKeyEvent)
    ) {
        val isWideQueueLayout = maxWidth >= 880.dp && queueEntries.isNotEmpty()
        val hasSideQueueDrawer = showQueue && isWideQueueLayout
        val hasCompactQueueSheet = showQueue && !isWideQueueLayout && queueEntries.isNotEmpty()
        val queueOpenProgress by animateFloatAsState(
            targetValue = if (hasSideQueueDrawer) 1f else 0f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        val stageEndPadding = 326.dp * queueOpenProgress
        val targetStageWidth = maxWidth - (if (hasSideQueueDrawer) 326.dp else 0.dp)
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

        // Cached 2-point Screen-blend ambient aura (artwork palette strictly for passive glow)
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
                        colors = listOf(auraPrimary.copy(alpha = 0.22f), Color.Transparent),
                        center = primaryCenter,
                        radius = primaryRadius
                    )

                    val secondaryCenter = Offset(stageWidth * 0.44f, size.height * 0.48f)
                    val secondaryRadius = (stageWidth * 0.30f).coerceAtMost(size.height * 0.40f)
                    val secondaryBrush = Brush.radialGradient(
                        colors = listOf(auraSecondary.copy(alpha = 0.16f), Color.Transparent),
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = stageEndPadding)
        ) {
            RemoteImmersiveTopBar(
                activeRemote = activeRemote,
                remoteDevices = remoteDevices,
                uiAccent = uiAccent,
                queueCount = queueEntries.size.coerceAtLeast(remoteQueueMeta?.itemCount ?: 0),
                isPlaying = isPlaying,
                isFullscreen = isFullscreen,
                showQueue = showQueue,
                showLyrics = showLyrics,
                subtitlesState = subtitlesState,
                hasLyricsControls = subtitlesRepository != null && (lyricsTrackId != null || lyricsYtUri.isNotBlank()),
                isQueueSearchOpen = isQueueSearchOpen,
                onSelectDevice = { selectedDeviceId = it },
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
                onCollapse = onCollapse
            )

            // Upper Stage: Artwork + Spec Rail + Editorial Track Stack + Fixed Pure-Text Lyrics Strip
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val artistsText = activeRemote.artists.joinToString(", ")
                val editorial = remember(activeRemote.title, artistsText, activeRemote.album, activeRemote.sourceApp) {
                    formatEditorialTrackParts(
                        title = activeRemote.title,
                        artist = artistsText,
                        album = activeRemote.album,
                        subtitle = activeRemote.sourceApp
                    )
                }
                val deviceLabel = activeRemote.deviceName.ifBlank { activeRemote.platform.ifBlank { "Remote" } }
                val specText = buildString {
                    append("REMOTE")
                    if (activeRemote.platform.isNotBlank()) {
                        append("  •  ")
                        append(activeRemote.platform.uppercase())
                    }
                    if (activeRemote.sourceApp.isNotBlank()) {
                        append("  •  ")
                        append(activeRemote.sourceApp.uppercase().take(18))
                    }
                }

                val heroScrollModifier = if (isCompact) {
                    Modifier.verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }

                Row(
                    modifier = heroScrollModifier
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
                        artworkUrl = artworkUrl,
                        title = activeRemote.title,
                        primaryAccent = auraPrimary,
                        artSize = artSize,
                        vinylPeek = vinylPeek
                    )

                    VerticalTechnicalSpecRail(
                        specText = specText,
                        maxHeight = artSize + 24.dp
                    )

                    val primaryRemoteArtist = remember(artistsText) {
                        SongKeyHelper.splitArtists(artistsText).firstOrNull().orEmpty()
                    }
                    val remoteArtistImgUrl = remember(serverUri, primaryRemoteArtist) {
                        AaxionUrlBuilder.buildArtistImageUrl(serverUri, primaryRemoteArtist).takeIf { it.isNotBlank() }
                    }
                    EditorialTrackTypographyContent(
                        badgeText = if (isPlaying) {
                            "• PLAYING ON ${deviceLabel.uppercase()}"
                        } else {
                            "• ${activeRemote.playbackStatus.uppercase()} ON ${deviceLabel.uppercase()}"
                        },
                        badgeAccent = uiAccent,
                        editorial = editorial,
                        durationMs = activeRemote.durationMs,
                        primaryAccent = uiAccent,
                        positionMsProvider = positionMsProvider,
                        isCompact = isCompact,
                        artistImageUrl = remoteArtistImgUrl,
                        artistContentDescription = primaryRemoteArtist,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (showLyrics && subtitlesRepository != null && subtitlesState !is MusicSubtitlesState.Idle) {
                    ImmersiveLyricsStrip(
                        subtitlesState = subtitlesState,
                        positionMsFlow = snapshotFlow { interpolatedPosMs }.distinctUntilChanged(),
                        initialPositionMs = interpolatedPosMs,
                        primaryAccent = uiAccent,
                        isCompact = isCompact,
                        onSeekToMs = { targetMs ->
                            interpolatedPosMs = targetMs
                            sendRemoteCommand("seek", targetMs)
                        },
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

            RemoteLowerSymmetricStage(
                activeRemote = activeRemote,
                isPlaying = isPlaying,
                isShuffled = isRemoteShuffle,
                isLooping = isRemoteLooping,
                volume = remoteVolume,
                isMuted = isRemoteMuted,
                uiAccent = uiAccent,
                positionMsProvider = positionMsProvider,
                dragFractionProvider = dragFractionProvider,
                wideEnoughForCenterLock = wideEnoughForCenterLock,
                onPreviewFraction = { frac -> dragFraction = frac },
                onCommitFraction = { frac ->
                    val target = (frac * dur).toLong().coerceAtLeast(0L)
                    interpolatedPosMs = target
                    sendRemoteCommand("seek", target)
                    dragFraction = null
                },
                onToggleShuffle = {
                    isRemoteShuffle = !isRemoteShuffle
                    liveStatsWsClient.sendQueueAction(
                        action = "queue_shuffle",
                        payload = mapOf("enabled" to isRemoteShuffle),
                        targetDeviceId = activeRemote.deviceId
                    )
                },
                onPrevious = { sendRemoteCommand("previous", 0L) },
                onRewind10 = {
                    val target = (interpolatedPosMs - 10_000L).coerceAtLeast(0L)
                    interpolatedPosMs = target
                    sendRemoteCommand("seek", target)
                },
                onPlayPause = { sendRemoteCommand("playpause", 0L) },
                onForward10 = {
                    val target = (interpolatedPosMs + 10_000L).let {
                        if (activeRemote.durationMs > 0L) it.coerceAtMost(activeRemote.durationMs) else it
                    }
                    interpolatedPosMs = target
                    sendRemoteCommand("seek", target)
                },
                onNext = { sendRemoteCommand("next", 0L) },
                onToggleRepeat = {
                    isRemoteLooping = !isRemoteLooping
                    liveStatsWsClient.sendQueueAction(
                        action = "queue_repeat",
                        payload = mapOf("mode" to if (isRemoteLooping) "one" else "off"),
                        targetDeviceId = activeRemote.deviceId
                    )
                },
                onToggleMute = {
                    isRemoteMuted = !isRemoteMuted
                    liveStatsWsClient.sendVolumeSync(
                        action = if (isRemoteMuted) "mute" else "set",
                        volume = if (isRemoteMuted) null else remoteVolume,
                        muted = isRemoteMuted,
                        targetDeviceId = activeRemote.deviceId
                    )
                },
                onVolumeChange = { newVol ->
                    remoteVolume = newVol.coerceIn(0f, 1f)
                    if (isRemoteMuted && remoteVolume > 0f) isRemoteMuted = false
                    liveStatsWsClient.sendVolumeSync(
                        action = "set",
                        volume = remoteVolume,
                        targetDeviceId = activeRemote.deviceId
                    )
                }
            )
        }

        // Desktop Wide Layout: Right-side Queue Drawer
        AnimatedVisibility(
            visible = hasSideQueueDrawer,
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
                queue = queueEntries,
                currentIndex = activeQueueIndex,
                isPlaying = isPlaying,
                isShuffled = isRemoteShuffle,
                primaryAccent = uiAccent,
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
                    remoteQueue = remoteQueue?.copy(currentIndex = idx)
                    liveStatsWsClient.sendQueueAction(
                        action = "queue_jump",
                        payload = mapOf("index" to idx),
                        targetDeviceId = activeRemote.deviceId
                    )
                },
                onPlayNext = { idx ->
                    liveStatsWsClient.sendQueueAction(
                        action = "queue_move_next",
                        payload = mapOf("index" to idx),
                        targetDeviceId = activeRemote.deviceId
                    )
                },
                onMoveTrack = { _, _ -> },
                onRemoveTrack = { idx ->
                    liveStatsWsClient.sendQueueAction(
                        action = "queue_remove",
                        payload = mapOf("index" to idx),
                        targetDeviceId = activeRemote.deviceId
                    )
                }
            )
        }

        // Compact Narrow Window Layout: Slide-up Sheet Queue Overlay
        AnimatedVisibility(
            visible = hasCompactQueueSheet,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AaxionBg.copy(alpha = 0.65f))
                    .clickable { onToggleQueue() },
                contentAlignment = Alignment.BottomCenter
            ) {
                AnimatedVisibility(
                    visible = hasCompactQueueSheet,
                    enter = slideInVertically(animationSpec = tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(),
                    exit = slideOutVertically(animationSpec = tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                            .clickable(enabled = false) {}
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TranslucentQueuePanel(
                            queue = queueEntries,
                            currentIndex = activeQueueIndex,
                            isPlaying = isPlaying,
                            isShuffled = isRemoteShuffle,
                            primaryAccent = uiAccent,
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
                                remoteQueue = remoteQueue?.copy(currentIndex = idx)
                                liveStatsWsClient.sendQueueAction(
                                    action = "queue_jump",
                                    payload = mapOf("index" to idx),
                                    targetDeviceId = activeRemote.deviceId
                                )
                            },
                            onPlayNext = { idx ->
                                liveStatsWsClient.sendQueueAction(
                                    action = "queue_move_next",
                                    payload = mapOf("index" to idx),
                                    targetDeviceId = activeRemote.deviceId
                                )
                            },
                            onMoveTrack = { _, _ -> },
                            onRemoveTrack = { idx ->
                                liveStatsWsClient.sendQueueAction(
                                    action = "queue_remove",
                                    payload = mapOf("index" to idx),
                                    targetDeviceId = activeRemote.deviceId
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteImmersiveTopBar(
    activeRemote: RemoteNowPlayingState,
    remoteDevices: List<RemoteNowPlayingState>,
    uiAccent: Color,
    queueCount: Int,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    showQueue: Boolean,
    showLyrics: Boolean,
    subtitlesState: MusicSubtitlesState,
    hasLyricsControls: Boolean,
    isQueueSearchOpen: Boolean,
    onSelectDevice: (String) -> Unit,
    onToggleLyrics: () -> Unit,
    onTryAutoCaptions: () -> Unit,
    onForceRefreshLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onCollapse: () -> Unit
) {
    var deviceMenuExpanded by remember { mutableStateOf(false) }
    val deviceLabel = activeRemote.deviceName.ifBlank { activeRemote.platform.ifBlank { "Remote" } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TinySpectrumPulseIcon(isPlaying = isPlaying, tint = uiAccent)
            Text(
                text = "AAXIONDESK // REMOTE AUDIO",
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.9.sp,
                color = Color.White.copy(alpha = 0.85f)
            )

            Box {
                AaxionTooltip(text = if (remoteDevices.size > 1) "Switch controlled remote device" else "Controlled remote device") {
                    Surface(
                        onClick = { if (remoteDevices.isNotEmpty()) deviceMenuExpanded = true },
                        shape = RoundedCornerShape(CornerRadiusMedium),
                        color = uiAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, uiAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.pointerHand()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Devices,
                                contentDescription = null,
                                tint = uiAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = deviceLabel.uppercase(),
                                color = uiAccent,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                GlassContextMenu(
                    expanded = deviceMenuExpanded,
                    onDismissRequest = { deviceMenuExpanded = false },
                    accentColor = uiAccent
                ) {
                    Text(
                        text = "CONTROL DEVICE",
                        fontFamily = JetBrainsMono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        color = TextTertiary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    GlassMenuDivider()
                    remoteDevices.forEach { dev ->
                        val isSelected = dev.deviceId == activeRemote.deviceId
                        val devName = dev.deviceName.ifBlank { dev.platform.ifBlank { "Remote" } }
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = devName,
                                            fontFamily = ModernSans,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) uiAccent else TextPrimary
                                        )
                                        Text(
                                            text = "${dev.playbackStatus} • ${cleanMusicTitle(dev.title)}",
                                            fontFamily = ModernSans,
                                            fontSize = 11.sp,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = uiAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                deviceMenuExpanded = false
                                onSelectDevice(dev.deviceId)
                            },
                            modifier = Modifier.pointerHand()
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasLyricsControls) {
                LyricsTopPillControl(
                    showLyrics = showLyrics,
                    subtitlesState = subtitlesState,
                    primaryAccent = uiAccent,
                    onToggleLyrics = onToggleLyrics,
                    onTryAutoCaptions = onTryAutoCaptions,
                    onForceRefreshLyrics = onForceRefreshLyrics
                )
            }

            if (queueCount > 0) {
                AaxionTooltip(text = "Toggle remote playing queue (Q)") {
                    Surface(
                        onClick = onToggleQueue,
                        shape = RoundedCornerShape(CornerRadiusMedium),
                        color = if (showQueue) uiAccent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(
                            1.dp,
                            if (showQueue) uiAccent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier.pointerHand()
                    ) {
                        Text(
                            text = "QUEUE ($queueCount)",
                            style = TextStyle(
                                color = if (showQueue) uiAccent else Color.White.copy(alpha = 0.85f),
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                StageTopIconButton(
                    icon = Icons.Default.Search,
                    contentDescription = "Search queue",
                    tooltip = "Filter remote queue",
                    tint = if (isQueueSearchOpen) uiAccent else Color.White.copy(alpha = 0.70f),
                    highlight = if (isQueueSearchOpen) uiAccent.copy(alpha = 0.14f) else null,
                    onClick = onToggleSearch
                )
            }

            StageTopIconButton(
                icon = Icons.Default.KeyboardArrowDown,
                contentDescription = "Minimize remote player",
                tooltip = "Minimize remote viewer (Esc / I)",
                tint = Color.White.copy(alpha = 0.70f),
                onClick = onCollapse
            )
            StageTopIconButton(
                icon = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                contentDescription = if (isFullscreen) "Exit Fullscreen" else "Maximize Fullscreen",
                tooltip = "Toggle fullscreen (F / F11)",
                tint = Color.White.copy(alpha = 0.70f),
                onClick = onToggleFullscreen
            )
        }
    }
}

@Composable
private fun RemoteLowerSymmetricStage(
    activeRemote: RemoteNowPlayingState,
    isPlaying: Boolean,
    isShuffled: Boolean,
    isLooping: Boolean,
    volume: Float,
    isMuted: Boolean,
    uiAccent: Color,
    positionMsProvider: () -> Long,
    dragFractionProvider: () -> Float?,
    wideEnoughForCenterLock: Boolean,
    onPreviewFraction: (Float) -> Unit,
    onCommitFraction: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onRewind10: () -> Unit,
    onPlayPause: () -> Unit,
    onForward10: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    val waveformSeed = remember(activeRemote.songKey, activeRemote.title) {
        "${activeRemote.songKey}|${activeRemote.title}"
    }
    val bars = remember(waveformSeed) { WaveformProfileGenerator.generateBars(waveformSeed, barCount = 68) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SymmetricWaveformScrubberCanvas(
            bars = bars,
            rawPath = activeRemote.sessionId.ifBlank { activeRemote.title },
            durationMs = activeRemote.durationMs,
            positionMsProvider = positionMsProvider,
            dragFractionProvider = dragFractionProvider,
            enabled = activeRemote.durationMs > 0L,
            primaryAccent = uiAccent,
            onPreviewFraction = onPreviewFraction,
            onCommitFraction = onCommitFraction,
            modifier = Modifier.fillMaxWidth(0.78f)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 28.dp)
        ) {
            if (wideEnoughForCenterLock) {
                RemoteTransportControlsRow(
                    isPlaying = isPlaying,
                    isShuffled = isShuffled,
                    isLooping = isLooping,
                    uiAccent = uiAccent,
                    onToggleShuffle = onToggleShuffle,
                    onPrevious = onPrevious,
                    onRewind10 = onRewind10,
                    onPlayPause = onPlayPause,
                    onForward10 = onForward10,
                    onNext = onNext,
                    onToggleRepeat = onToggleRepeat,
                    modifier = Modifier.align(Alignment.Center)
                )
                RemoteVolumeColumn(
                    volume = volume,
                    isMuted = isMuted,
                    uiAccent = uiAccent,
                    onToggleMute = onToggleMute,
                    onVolumeChange = onVolumeChange,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    RemoteTransportControlsRow(
                        isPlaying = isPlaying,
                        isShuffled = isShuffled,
                        isLooping = isLooping,
                        uiAccent = uiAccent,
                        onToggleShuffle = onToggleShuffle,
                        onPrevious = onPrevious,
                        onRewind10 = onRewind10,
                        onPlayPause = onPlayPause,
                        onForward10 = onForward10,
                        onNext = onNext,
                        onToggleRepeat = onToggleRepeat
                    )
                    RemoteVolumeColumn(
                        volume = volume,
                        isMuted = isMuted,
                        uiAccent = uiAccent,
                        onToggleMute = onToggleMute,
                        onVolumeChange = onVolumeChange,
                        sliderWidth = 96.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteTransportControlsRow(
    isPlaying: Boolean,
    isShuffled: Boolean,
    isLooping: Boolean,
    uiAccent: Color,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onRewind10: () -> Unit,
    onPlayPause: () -> Unit,
    onForward10: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StageActionIcon(
            icon = Icons.Default.Shuffle,
            contentDescription = "Remote Shuffle",
            tooltip = if (isShuffled) "Remote Shuffle On (S)" else "Remote Shuffle Off (S)",
            tint = if (isShuffled) uiAccent else Color.White.copy(alpha = 0.55f),
            isActive = isShuffled,
            activeColor = uiAccent,
            size = 36.dp,
            iconSize = 18.dp,
            onClick = onToggleShuffle
        )
        StageActionIcon(
            icon = Icons.Default.SkipPrevious,
            contentDescription = "Previous Track",
            tooltip = "Previous Track (P)",
            tint = Color.White.copy(alpha = 0.85f),
            size = 40.dp,
            iconSize = 23.dp,
            onClick = onPrevious
        )
        StageActionIcon(
            icon = Icons.Default.Replay10,
            contentDescription = "Seek -10s",
            tooltip = "Rewind 10s (←)",
            tint = Color.White.copy(alpha = 0.65f),
            size = 38.dp,
            iconSize = 20.dp,
            onClick = onRewind10
        )

        Spacer(modifier = Modifier.width(2.dp))

        ImmersivePlayPauseFab(
            isPlaying = isPlaying,
            accentColor = uiAccent,
            tooltip = if (isPlaying) "Pause Remote (Space)" else "Play Remote (Space)",
            onClick = onPlayPause
        )

        Spacer(modifier = Modifier.width(2.dp))

        StageActionIcon(
            icon = Icons.Default.Forward10,
            contentDescription = "Seek +10s",
            tooltip = "Forward 10s (→)",
            tint = Color.White.copy(alpha = 0.65f),
            size = 38.dp,
            iconSize = 20.dp,
            onClick = onForward10
        )
        StageActionIcon(
            icon = Icons.Default.SkipNext,
            contentDescription = "Next Track",
            tooltip = "Next Track (N)",
            tint = Color.White.copy(alpha = 0.85f),
            size = 40.dp,
            iconSize = 23.dp,
            onClick = onNext
        )
        StageActionIcon(
            icon = Icons.Default.Repeat,
            contentDescription = "Remote Repeat",
            tooltip = if (isLooping) "Remote Repeat On (R)" else "Remote Repeat Off (R)",
            tint = if (isLooping) uiAccent else Color.White.copy(alpha = 0.55f),
            isActive = isLooping,
            activeColor = uiAccent,
            size = 36.dp,
            iconSize = 18.dp,
            onClick = onToggleRepeat
        )
    }
}

@Composable
private fun RemoteVolumeColumn(
    volume: Float,
    isMuted: Boolean,
    uiAccent: Color,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    sliderWidth: androidx.compose.ui.unit.Dp = 128.dp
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
                icon = if (isMuted || volume <= 0f) {
                    Icons.AutoMirrored.Filled.VolumeOff
                } else {
                    Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = "Mute Remote",
                tooltip = "Mute Remote (M)",
                tint = Color.White.copy(alpha = 0.55f),
                size = 28.dp,
                iconSize = 16.dp,
                onClick = onToggleMute
            )
            Slider(
                value = if (isMuted) 0f else volume.coerceIn(0f, 1f),
                onValueChange = onVolumeChange,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = uiAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier.width(sliderWidth).height(24.dp)
            )
        }
        val pct = if (isMuted) 0 else (volume.coerceIn(0f, 1f) * 100f).toInt()
        Text(
            text = "$pct% • REMOTE VOLUME",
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

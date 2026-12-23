package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.model.RemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.model.selectRemoteNowPlayingState
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.LiveStatsWsClient
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.TimeFormatHelper
import com.codershubinc.aaxion_desk.platform.media.music.MusicPlayerController
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandArtwork
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIconAsset
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.loadRemoteImageBitmap
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Resolves the best artwork URL for a remote playback state:
 * library track cover first, then server stats artwork endpoint (`/api/v1/music/stats/artwork/{songKey}`).
 */
fun resolveRemoteArtworkUrl(
    state: RemoteNowPlayingState,
    libraryRepository: MusicLibraryRepository?,
    serverUri: String,
    token: String
): String? {
    val tracks = libraryRepository?.snapshot?.value?.tracks.orEmpty()
    val libTrack = if (state.trackId > 0L) {
        tracks.firstOrNull { it.id == state.trackId }
    } else {
        val cleanRemoteTitle = cleanMusicTitle(state.title)
        tracks.firstOrNull { cleanMusicTitle(it.displayTitle).equals(cleanRemoteTitle, ignoreCase = true) }
    }
    val libArt = libTrack?.imagePath?.takeIf { it.isNotBlank() }
    if (libArt != null && serverUri.isNotBlank()) {
        return AaxionUrlBuilder.buildMusicArtworkUrl(serverUri, libArt, token).takeIf { it.isNotBlank() }
    }
    if (state.songKey.isNotBlank() && serverUri.isNotBlank()) {
        return AaxionUrlBuilder.buildMusicStatsArtworkUrl(serverUri, state.songKey, token).takeIf { it.isNotBlank() }
    }
    return null
}

/**
 * Responsive slot placing [ContinueMusicCard] and [RemoteNowPlayingCard] side-by-side
 * on wide desktop screens when both exist, or stacked/full-width otherwise.
 */
@Composable
fun MusicContinueAndRemoteSlot(
    serverUri: String,
    token: String,
    recentPlaybackManager: RecentPlaybackManager,
    musicController: MusicPlayerController,
    preferencesStore: PreferencesStore?,
    statsSyncManager: StatsSyncManager?,
    liveStatsWsClient: LiveStatsWsClient?,
    musicLibraryRepository: MusicLibraryRepository? = MusicLibraryRepository.instance,
    onOpenMusicLibrary: () -> Unit,
    onOpenImmersiveMusic: (() -> Unit)? = null,
    onOpenRemoteImmersive: ((deviceId: String) -> Unit)? = null,
    showEmptyContinueCard: Boolean = true,
    showContinueCard: Boolean = true,
    showQueuePromptBanner: Boolean = false,
    modifier: Modifier = Modifier
) {
    val localDeviceId = remember(preferencesStore) { preferencesStore?.getOrCreateStatsDeviceId().orEmpty() }
    val activeNowPlaying = liveStatsWsClient?.activeNowPlaying?.collectAsState()?.value
    val deviceStates = liveStatsWsClient?.deviceStates?.collectAsState()?.value.orEmpty()
    val remoteState = remember(activeNowPlaying, deviceStates, localDeviceId) {
        selectRemoteNowPlayingState(activeNowPlaying, deviceStates, localDeviceId)
    }

    val savedQueue by recentPlaybackManager.savedAudioQueue.collectAsState()
    val musicState by musicController.uiState.collectAsState()
    val hasLocalContinue = showContinueCard &&
        (showEmptyContinueCard || savedQueue?.activeTrack != null || musicState.isActive)
    val remoteQueuePrompt = statsSyncManager?.remoteQueuePrompt?.collectAsState()?.value
    val scope = rememberCoroutineScope()
    val accent = AaxionTheme.accent

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 900.dp
            if (isWide && hasLocalContinue && remoteState != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    ContinueMusicCard(
                        serverUri = serverUri,
                        token = token,
                        recentPlaybackManager = recentPlaybackManager,
                        musicController = musicController,
                        onOpenMusicLibrary = onOpenMusicLibrary,
                        onOpenImmersiveMusic = onOpenImmersiveMusic,
                        showWhenEmpty = showEmptyContinueCard,
                        sectionTitle = "CONTINUE YOUR MUSIC",
                        modifier = Modifier.weight(1f)
                    )
                    RemoteNowPlayingCard(
                        remoteState = remoteState,
                        serverUri = serverUri,
                        token = token,
                        liveStatsWsClient = liveStatsWsClient,
                        musicLibraryRepository = musicLibraryRepository,
                        onOpenRemoteImmersive = onOpenRemoteImmersive,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (hasLocalContinue) {
                        ContinueMusicCard(
                            serverUri = serverUri,
                            token = token,
                            recentPlaybackManager = recentPlaybackManager,
                            musicController = musicController,
                            onOpenMusicLibrary = onOpenMusicLibrary,
                            onOpenImmersiveMusic = onOpenImmersiveMusic,
                            showWhenEmpty = showEmptyContinueCard,
                            sectionTitle = "CONTINUE YOUR MUSIC"
                        )
                    }
                    AnimatedVisibility(
                        visible = remoteState != null,
                        enter = expandVertically(animationSpec = tween(240)) + fadeIn(animationSpec = tween(200)),
                        exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(160))
                    ) {
                        if (remoteState != null) {
                            RemoteNowPlayingCard(
                                remoteState = remoteState,
                                serverUri = serverUri,
                                token = token,
                                liveStatsWsClient = liveStatsWsClient,
                                musicLibraryRepository = musicLibraryRepository,
                                onOpenRemoteImmersive = onOpenRemoteImmersive
                            )
                        }
                    }
                }
            }
        }

        val activePrompt = remoteQueuePrompt
        if (showQueuePromptBanner && activePrompt != null && showEmptyContinueCard) {
            val fromDevice = activePrompt.lastDeviceName.ifBlank { "another device" }
            ActionSectionCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Resume queue from $fromDevice",
                            color = TextPrimary,
                            fontFamily = ModernSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activePrompt.queueLabel.ifBlank { "Music Queue" }} • ${activePrompt.itemCount} tracks",
                            color = TextSecondary,
                            fontFamily = ModernSans,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassTonalButton(
                        text = "Resume",
                        isPrimary = true,
                        accentColor = accent,
                        onClick = {
                            statsSyncManager.dismissRemoteQueuePrompt()
                            scope.launch {
                                val pulled = statsSyncManager.pullSyncedQueueIfNeeded(
                                    force = true,
                                    saveToLocalWhenIdle = false
                                )
                                if (pulled != null && pulled.items.isNotEmpty()) {
                                    musicController.resumeSavedQueue(
                                        session = pulled,
                                        serverUri = serverUri,
                                        token = token
                                    )
                                } else {
                                    AaxionToast.show("No remote queue available")
                                }
                            }
                        }
                    )
                    GlassTonalButton(
                        text = "Dismiss",
                        accentColor = accent,
                        onClick = { statsSyncManager.dismissRemoteQueuePrompt() }
                    )
                }
            }
        }
    }
}

/**
 * Compact Remote Playback card shown next to [ContinueMusicCard] when another Aaxion device
 * is actively playing or paused. Clicking opens the full Remote Immersive Stage.
 */
@Composable
fun RemoteNowPlayingCard(
    remoteState: RemoteNowPlayingState,
    serverUri: String,
    token: String,
    liveStatsWsClient: LiveStatsWsClient?,
    musicLibraryRepository: MusicLibraryRepository? = MusicLibraryRepository.instance,
    onOpenRemoteImmersive: ((deviceId: String) -> Unit)? = null,
    sectionTitle: String = "REMOTE PLAYER",
    modifier: Modifier = Modifier
) {
    val accent = AaxionTheme.accent
    val isPlaying = remoteState.playbackStatus.equals("Playing", ignoreCase = true)
    val deviceLabel = remoteState.deviceName.ifBlank { remoteState.platform.ifBlank { "Remote Device" } }
    val songTitle = cleanMusicTitle(remoteState.title)
    val artistsText = remoteState.artists.joinToString(", ").ifBlank { "Unknown Artist" }
    val subtitleLine = buildString {
        append(artistsText)
        val alb = remoteState.album.trim()
            .takeUnless { it.isBlank() || it.equals("Single", ignoreCase = true) }
        if (alb != null) append(" • $alb")
    }
    val artworkUrl = remember(remoteState.songKey, remoteState.trackId, remoteState.title, serverUri, token) {
        resolveRemoteArtworkUrl(remoteState, musicLibraryRepository, serverUri, token)
    }

    var interpolatedPosMs by remember(remoteState.sessionId, remoteState.positionMs, isPlaying) {
        mutableLongStateOf(remoteState.positionMs.coerceAtLeast(0L))
    }
    LaunchedEffect(remoteState.sessionId, remoteState.positionMs, remoteState.updatedAtMs, isPlaying) {
        interpolatedPosMs = remoteState.positionMs.coerceAtLeast(0L)
        if (!isPlaying) return@LaunchedEffect
        val anchorWall = System.currentTimeMillis()
        while (isActive) {
            delay(500L)
            val next = remoteState.positionMs + (System.currentTimeMillis() - anchorWall).coerceAtLeast(0L)
            interpolatedPosMs = if (remoteState.durationMs > 0L) next.coerceAtMost(remoteState.durationMs) else next
        }
    }

    val progress = if (remoteState.durationMs > 0L) {
        (interpolatedPosMs.toFloat() / remoteState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val posText = TimeFormatHelper.formatDuration(interpolatedPosMs)
    val durText = if (remoteState.durationMs > 0L) TimeFormatHelper.formatDuration(remoteState.durationMs) else "--:--"
    val fabTint = if (accent.luminance() > 0.45f) Color.Black else Color.White

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sectionTitle.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = sectionTitle,
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = deviceLabel.uppercase(),
                    fontFamily = JetBrainsMono,
                    color = TextTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ActionSectionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onOpenRemoteImmersive != null) {
                            Modifier
                                .pointerHand()
                                .clickable { onOpenRemoteImmersive(remoteState.deviceId) }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(CornerRadiusMedium))
                            .background(Surface2)
                            .border(1.dp, GlassHairline, RoundedCornerShape(CornerRadiusMedium)),
                        contentAlignment = Alignment.Center
                    ) {
                        RemoteImage(
                            url = artworkUrl,
                            contentDescription = songTitle,
                            contentScale = ContentScale.Crop,
                            svgMaxSizePx = 128,
                            modifier = Modifier.fillMaxSize(),
                            placeholder = {
                                AaxionBrandArtwork(
                                    asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                    contentDescription = songTitle,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(CornerRadiusPill),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.34f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Devices,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "${if (isPlaying) "PLAYING" else remoteState.playbackStatus.uppercase()} ON $deviceLabel",
                                    style = TextStyle(
                                        color = accent,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Text(
                            text = songTitle,
                            fontFamily = ModernSans,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = subtitleLine,
                            fontFamily = ModernSans,
                            fontSize = 12.5.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "$posText / $durText",
                            style = TextStyle(
                                color = TextTertiary,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { liveStatsWsClient?.sendCommand(remoteState.deviceId, "playpause") },
                            shape = RoundedCornerShape(CornerRadiusPill),
                            color = accent,
                            modifier = Modifier.pointerHand()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause remote" else "Play remote",
                                    tint = fabTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isPlaying) "Pause" else "Play",
                                    color = fabTint,
                                    fontFamily = ModernSans,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        AaxionTooltip(text = "Next Track on $deviceLabel") {
                            Surface(
                                onClick = { liveStatsWsClient?.sendCommand(remoteState.deviceId, "next") },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, GlassHairline),
                                modifier = Modifier.pointerHand()
                            ) {
                                Box(
                                    modifier = Modifier.padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Next remote track",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        if (onOpenRemoteImmersive != null) {
                            AaxionTooltip(text = "Open Remote Immersive Stage") {
                                Surface(
                                    onClick = { onOpenRemoteImmersive(remoteState.deviceId) },
                                    shape = RoundedCornerShape(CornerRadiusMedium),
                                    color = Color.White.copy(alpha = 0.06f),
                                    border = BorderStroke(1.dp, GlassHairline),
                                    modifier = Modifier.pointerHand()
                                ) {
                                    Box(
                                        modifier = Modifier.padding(8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInFull,
                                            contentDescription = "Open Remote Immersive Stage",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.06f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(accent)
                    )
                }
            }
        }
    }
}

/**
 * Floating bottom mini-player island rendered in the desktop dock when no local audio/video
 * is active and a remote Aaxion device is currently playing or paused.
 */
@Composable
fun RemoteMiniPlayerIsland(
    remoteState: RemoteNowPlayingState,
    serverUri: String,
    token: String,
    liveStatsWsClient: LiveStatsWsClient?,
    musicLibraryRepository: MusicLibraryRepository? = MusicLibraryRepository.instance,
    onOpenRemoteImmersive: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiAccent = AaxionTheme.accent
    val isPlaying = remoteState.playbackStatus.equals("Playing", ignoreCase = true)
    val songTitle = cleanMusicTitle(remoteState.title)
    val deviceLabel = remoteState.deviceName.ifBlank { remoteState.platform.ifBlank { "Remote" } }
    val artworkUrl = remember(remoteState.songKey, remoteState.trackId, remoteState.title, serverUri, token) {
        resolveRemoteArtworkUrl(remoteState, musicLibraryRepository, serverUri, token)
    }

    val paletteKey = artworkUrl?.takeIf { it.isNotBlank() } ?: "${remoteState.deviceId}|${remoteState.title}"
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
    val artRingColor by animateColorAsState(
        targetValue = extractedPalette.dominantColor,
        animationSpec = tween(durationMillis = 700)
    )

    var interpolatedPosMs by remember(remoteState.sessionId, remoteState.positionMs, isPlaying) {
        mutableLongStateOf(remoteState.positionMs.coerceAtLeast(0L))
    }
    LaunchedEffect(remoteState.sessionId, remoteState.positionMs, remoteState.updatedAtMs, isPlaying) {
        interpolatedPosMs = remoteState.positionMs.coerceAtLeast(0L)
        if (!isPlaying) return@LaunchedEffect
        val anchorWall = System.currentTimeMillis()
        while (isActive) {
            delay(400L)
            val next = remoteState.positionMs + (System.currentTimeMillis() - anchorWall).coerceAtLeast(0L)
            interpolatedPosMs = if (remoteState.durationMs > 0L) next.coerceAtMost(remoteState.durationMs) else next
        }
    }

    val dur = remoteState.durationMs.coerceAtLeast(1L)
    var dragSeekFraction by remember(remoteState.sessionId) { mutableStateOf<Float?>(null) }
    val liveFrac = if (remoteState.durationMs > 0L) (interpolatedPosMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
    val activeFraction = dragSeekFraction ?: liveFrac
    val displayPosMs = if (dragSeekFraction != null) (activeFraction * dur).toLong() else interpolatedPosMs
    val fabTint = if (uiAccent.luminance() > 0.45f) Color.Black else Color.White

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp),
        shape = RoundedCornerShape(CornerRadiusPill),
        color = StageQueueGlass.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) uiAccent.copy(alpha = 0.28f) else GlassHairline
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
                Box(modifier = Modifier.weight(1f)) {
                    AaxionTooltip(text = "Open Remote Immersive Player (I / Ctrl+I)") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .pointerHand()
                                .clickable(onClick = onOpenRemoteImmersive)
                                .padding(vertical = 1.dp, horizontal = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(CornerRadiusSmall))
                                    .background(Surface2)
                                    .border(
                                        width = 0.9.dp,
                                        color = if (isPlaying) artRingColor.copy(alpha = 0.45f) else GlassHairline,
                                        shape = RoundedCornerShape(CornerRadiusSmall)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!artworkUrl.isNullOrBlank()) {
                                    RemoteImage(
                                        url = artworkUrl,
                                        contentDescription = songTitle,
                                        contentScale = ContentScale.Crop,
                                        svgMaxSizePx = 160,
                                        modifier = Modifier.fillMaxSize(),
                                        placeholder = {
                                            AaxionBrandArtwork(
                                                asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                                contentDescription = songTitle,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    )
                                } else {
                                    AaxionBrandArtwork(
                                        asset = AaxionBrandIconAsset.MUSIC_LOGO,
                                        contentDescription = songTitle,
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
                                        text = songTitle,
                                        color = TextPrimary,
                                        fontFamily = ModernSans,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(CornerRadiusSmall))
                                            .background(uiAccent.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    ) {
                                        Text(
                                            text = "REMOTE • ${deviceLabel.uppercase()}",
                                            color = uiAccent,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                val artistLine = remoteState.artists.joinToString(", ").ifBlank {
                                    remoteState.album.ifBlank { deviceLabel }
                                }
                                Text(
                                    text = artistLine,
                                    style = TextStyle(
                                        color = TextSecondary,
                                        fontFamily = ModernSans,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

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
                            onClick = { liveStatsWsClient?.sendCommand(remoteState.deviceId, "previous") },
                            icon = Icons.Default.SkipPrevious,
                            contentDescription = "Previous Remote Track",
                            tooltip = "Previous Track (P)",
                            tint = TextPrimary.copy(alpha = 0.85f)
                        )

                        AaxionTooltip(text = if (isPlaying) "Pause Remote (Space)" else "Play Remote (Space)") {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(uiAccent)
                                    .pointerHand()
                                    .clickable { liveStatsWsClient?.sendCommand(remoteState.deviceId, "playpause") },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause Remote",
                                    tint = fabTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        IslandIconButton(
                            onClick = { liveStatsWsClient?.sendCommand(remoteState.deviceId, "next") },
                            icon = Icons.Default.SkipNext,
                            contentDescription = "Next Remote Track",
                            tooltip = "Next Track (N)",
                            tint = TextPrimary.copy(alpha = 0.85f)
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
                            enabled = remoteState.durationMs > 0L,
                            activeColor = uiAccent,
                            onPreviewFraction = { frac -> dragSeekFraction = frac },
                            onCommitFraction = { frac ->
                                val target = (frac * dur).toLong().coerceAtLeast(0L)
                                liveStatsWsClient?.sendCommand(remoteState.deviceId, "seek", target)
                                dragSeekFraction = null
                            },
                            modifier = Modifier.weight(1f).height(14.dp)
                        )
                        Text(
                            text = if (remoteState.durationMs > 0L) TimeFormatHelper.formatDuration(remoteState.durationMs) else "--:--",
                            style = TextStyle(
                                color = TextTertiary,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AaxionTooltip(text = "Expand Remote Immersive Player (I / Ctrl+I)") {
                        Surface(
                            onClick = onOpenRemoteImmersive,
                            shape = RoundedCornerShape(CornerRadiusMedium),
                            color = uiAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, uiAccent.copy(alpha = 0.36f)),
                            modifier = Modifier.pointerHand()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInFull,
                                    contentDescription = "Remote Immersive Mode",
                                    tint = uiAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (useFullExpandLabel) "Remote Player" else "Remote",
                                    color = uiAccent,
                                    fontSize = 11.sp,
                                    fontFamily = ModernSans,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    IslandIconButton(
                        onClick = onDismiss,
                        icon = Icons.Default.Close,
                        contentDescription = "Hide Remote Bar",
                        tooltip = "Hide remote bar",
                        tint = TextSecondary
                    )
                }
            }
        }
    }
}

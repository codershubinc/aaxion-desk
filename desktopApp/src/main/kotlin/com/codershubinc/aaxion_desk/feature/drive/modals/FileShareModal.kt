package com.codershubinc.aaxion_desk.feature.drive.modals

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codershubinc.aaxion_desk.core.data.SavedServerProfile
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.ShareLinkType
import com.codershubinc.aaxion_desk.core.model.ShareRouteMode
import com.codershubinc.aaxion_desk.core.model.TempShareResponse
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.core.network.CheckedServerEndpoint
import com.codershubinc.aaxion_desk.core.network.DiscoveredServer
import com.codershubinc.aaxion_desk.core.network.buildDownloadUrl
import com.codershubinc.aaxion_desk.core.util.QrCodeMatrixEncoder
import com.codershubinc.aaxion_desk.core.util.QrMatrix
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.ActionCardDivider
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.FileVisualIcon
import com.codershubinc.aaxion_desk.ui.components.resolveFileStyle
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor

@Composable
fun FileShareModal(
    file: FileItem,
    activeServerUri: String,
    token: String,
    configuredTunnelUri: String,
    checkedEndpoints: List<CheckedServerEndpoint> = emptyList(),
    discoveredServers: List<DiscoveredServer> = emptyList(),
    savedServers: List<SavedServerProfile> = emptyList(),
    onSaveTunnelUri: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = AaxionTheme.accent
    val fileStyle = resolveFileStyle(file)

    val resolvedBases = remember(
        activeServerUri,
        configuredTunnelUri,
        checkedEndpoints,
        discoveredServers,
        savedServers
    ) {
        AaxionUrlBuilder.resolveShareBaseUrls(
            activeServerUri = activeServerUri,
            configuredTunnelUri = configuredTunnelUri,
            checkedEndpoints = checkedEndpoints,
            discoveredServers = discoveredServers,
            savedServers = savedServers
        )
    }

    var routeMode by remember(file.rawPath) {
        mutableStateOf(
            if (resolvedBases.localBaseUrl != null) ShareRouteMode.LOCAL else ShareRouteMode.TUNNEL
        )
    }
    var linkType by remember(file.rawPath) { mutableStateOf(ShareLinkType.ONE_TIME_PUBLIC) }
    var tunnelDraftInput by remember(configuredTunnelUri) { mutableStateOf(configuredTunnelUri) }
    var tempShareResponse by remember(file.rawPath) { mutableStateOf<TempShareResponse?>(null) }
    var isRequestingTemp by remember(file.rawPath) { mutableStateOf(false) }
    var tempError by remember(file.rawPath) { mutableStateOf<String?>(null) }
    var regenerateSeq by remember(file.rawPath) { mutableIntStateOf(0) }

    val selectedBaseUrl = when (routeMode) {
        ShareRouteMode.LOCAL -> resolvedBases.localBaseUrl
        ShareRouteMode.TUNNEL -> resolvedBases.tunnelBaseUrl
    }

    LaunchedEffect(file.rawPath, activeServerUri, token, regenerateSeq, linkType) {
        if (linkType != ShareLinkType.ONE_TIME_PUBLIC) return@LaunchedEffect
        val apiBase = AaxionRetrofitFactory.normalizeBaseUrl(activeServerUri)
            .ifBlank { resolvedBases.localBaseUrl.orEmpty() }
            .ifBlank { resolvedBases.tunnelBaseUrl.orEmpty() }
        if (apiBase.isBlank()) {
            tempError = "No active server connection available"
            return@LaunchedEffect
        }
        isRequestingTemp = true
        tempError = null
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                val bearer = if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"
                val resp = AaxionRetrofitFactory.getApiService(apiBase).requestTempShare(
                    filePath = file.rawPath,
                    token = bearer
                )
                if (resp.isSuccessful && resp.body() != null) {
                    Result.success(resp.body()!!)
                } else {
                    Result.failure(
                        IllegalStateException(
                            com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter.formatRetrofitError(
                                response = resp,
                                fallbackAction = "share",
                                fallbackMessage = "Unable to generate share link"
                            )
                        )
                    )
                }
            }.getOrElse { Result.failure(it) }
        }
        isRequestingTemp = false
        outcome
            .onSuccess { tempShareResponse = it }
            .onFailure { err -> tempError = err.message ?: "Unable to generate share link" }
    }

    val activeShareUrl = remember(
        selectedBaseUrl,
        linkType,
        tempShareResponse,
        file.rawPath,
        token
    ) {
        val base = selectedBaseUrl.orEmpty()
        if (base.isBlank()) return@remember ""
        when (linkType) {
            ShareLinkType.ONE_TIME_PUBLIC -> {
                val resp = tempShareResponse ?: return@remember ""
                AaxionUrlBuilder.buildTempShareUrl(
                    baseUrl = base,
                    shareToken = resp.token,
                    shareLink = resp.shareLink
                )
            }
            ShareLinkType.DIRECT_AUTHENTICATED -> file.buildDownloadUrl(base, token)
        }
    }

    val qrMatrix = remember(activeShareUrl) {
        if (activeShareUrl.isBlank()) null else QrCodeMatrixEncoder.encode(activeShareUrl, marginModules = 1)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val modalShape = RoundedCornerShape(CornerRadiusModal)
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .clip(modalShape)
                        .background(SurfaceModalOled)
                        .border(1.dp, GlassBrushes.modalTopLitBorder(), modalShape)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Modal Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(CornerRadiusSmall))
                                    .background(fileStyle.tint.copy(alpha = 0.14f))
                                    .border(0.75.dp, fileStyle.tint.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusSmall)),
                                contentAlignment = Alignment.Center
                            ) {
                                FileVisualIcon(fileStyle = fileStyle, iconSize = 22.dp)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Share File",
                                    color = accent,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = file.name,
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = ModernSans,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.MiddleEllipsis
                                )
                                Text(
                                    text = StringFormatters.formatFileSize(file.size),
                                    color = TextTertiary,
                                    style = MonoSmall
                                )
                            }
                            GlassPillIconButton(
                                onClick = onDismiss,
                                icon = Icons.Default.Close,
                                contentDescription = "Close Share dialog",
                                size = 32.dp,
                                iconSize = 16.dp
                            )
                        }

                        // Route Selector: Local (LAN) vs Tunnel (Remote)
                        ActionSectionCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "SHARE ROUTE (LOCAL / TUNNEL)",
                                    color = TextTertiary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShareOptionPill(
                                        title = "Local (LAN)",
                                        subtitle = resolvedBases.localBaseUrl ?: "Not detected",
                                        icon = Icons.Default.Wifi,
                                        selected = routeMode == ShareRouteMode.LOCAL,
                                        tint = AccentEmerald,
                                        onClick = { routeMode = ShareRouteMode.LOCAL },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ShareOptionPill(
                                        title = "Tunnel (Remote)",
                                        subtitle = resolvedBases.tunnelBaseUrl ?: "Configure URL below",
                                        icon = Icons.Default.Public,
                                        selected = routeMode == ShareRouteMode.TUNNEL,
                                        tint = accent,
                                        onClick = { routeMode = ShareRouteMode.TUNNEL },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (routeMode == ShareRouteMode.TUNNEL && resolvedBases.tunnelBaseUrl.isNullOrBlank()) {
                                    ActionCardDivider()
                                    Text(
                                        text = "Enter your fallback Tunnel URL to share files remotely:",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(CornerRadiusPill))
                                                .background(Surface2)
                                                .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill))
                                                .padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (tunnelDraftInput.isEmpty()) {
                                                Text(
                                                    text = "https://your-server.trycloudflare.com",
                                                    color = TextTertiary,
                                                    style = MonoSmall
                                                )
                                            }
                                            BasicTextField(
                                                value = tunnelDraftInput,
                                                onValueChange = { tunnelDraftInput = it },
                                                singleLine = true,
                                                textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = JetBrainsMono),
                                                cursorBrush = SolidColor(accent),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        GlassTonalButton(
                                            text = "Save",
                                            icon = Icons.Default.Save,
                                            accentColor = accent,
                                            isPrimary = true,
                                            onClick = {
                                                if (tunnelDraftInput.isNotBlank()) {
                                                    onSaveTunnelUri(tunnelDraftInput)
                                                    AaxionToast.success("Saved fallback tunnel URI")
                                                }
                                            }
                                        )
                                    }
                                }

                                ActionCardDivider()

                                // Link Mode Toggle
                                Text(
                                    text = "LINK TYPE",
                                    color = TextTertiary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShareTypeChip(
                                        label = "One-Time Public",
                                        selected = linkType == ShareLinkType.ONE_TIME_PUBLIC,
                                        accent = accent,
                                        onClick = { linkType = ShareLinkType.ONE_TIME_PUBLIC },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ShareTypeChip(
                                        label = "Direct Download (Auth)",
                                        selected = linkType == ShareLinkType.DIRECT_AUTHENTICATED,
                                        accent = AccentAmber,
                                        onClick = { linkType = ShareLinkType.DIRECT_AUTHENTICATED },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = if (linkType == ShareLinkType.ONE_TIME_PUBLIC) {
                                        "No login required • Single-use download token consumed on first download."
                                    } else {
                                        "Includes your current session token • Reusable until access token expires."
                                    },
                                    color = TextTertiary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // QR Code & Generated Link Card
                        ActionSectionCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                when {
                                    selectedBaseUrl.isNullOrBlank() -> {
                                        Icon(Icons.Default.QrCode2, null, tint = TextTertiary, modifier = Modifier.size(44.dp))
                                        Text(
                                            text = if (routeMode == ShareRouteMode.TUNNEL) {
                                                "Save a Tunnel URI above to generate a remote share link & QR code."
                                            } else {
                                                "No Local LAN server URI available. Switch to Tunnel or run LAN discovery."
                                            },
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    linkType == ShareLinkType.ONE_TIME_PUBLIC && isRequestingTemp -> {
                                        Box(
                                            modifier = Modifier.size(188.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = accent, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                        }
                                        Text(
                                            text = "Generating one-time share token...",
                                            color = TextSecondary,
                                            style = MonoSmall
                                        )
                                    }
                                    linkType == ShareLinkType.ONE_TIME_PUBLIC && tempError != null -> {
                                        Text(
                                            text = tempError ?: "Failed to generate temp link",
                                            color = AaxionDanger,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        GlassTonalButton(
                                            text = "Retry",
                                            icon = Icons.Default.Refresh,
                                            accentColor = accent,
                                            isPrimary = true,
                                            onClick = { regenerateSeq++ }
                                        )
                                    }
                                    activeShareUrl.isNotBlank() -> {
                                        if (qrMatrix != null) {
                                            QrCodeCard(matrix = qrMatrix, modifier = Modifier.size(192.dp))
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                                .background(Surface2)
                                                .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = activeShareUrl,
                                                color = TextPrimary,
                                                style = MonoSmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.MiddleEllipsis
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            GlassTonalButton(
                                                text = "Copy Link",
                                                icon = Icons.Default.ContentCopy,
                                                accentColor = accent,
                                                isPrimary = true,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    DesktopPlatformActions.copyToClipboard(activeShareUrl)
                                                    AaxionToast.success("Share link copied to clipboard")
                                                }
                                            )
                                            GlassTonalButton(
                                                text = "Open",
                                                icon = Icons.AutoMirrored.Filled.Launch,
                                                onClick = {
                                                    DesktopPlatformActions.openUrl(activeShareUrl)
                                                }
                                            )
                                            if (linkType == ShareLinkType.ONE_TIME_PUBLIC) {
                                                GlassTonalButton(
                                                    text = "New",
                                                    icon = Icons.Default.Refresh,
                                                    tooltip = "Generate a fresh one-time link",
                                                    onClick = { regenerateSeq++ }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                GlassButton(text = "Close", isPrimary = false, onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ShareOptionPill(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) tint.copy(alpha = 0.14f) else Surface2.copy(alpha = 0.7f))
            .border(1.dp, if (selected) tint.copy(alpha = 0.55f) else GlassHairline, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (selected) tint.copy(alpha = 0.2f) else GlassTonalFill),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = if (selected) tint else TextSecondary, modifier = Modifier.size(15.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = subtitle,
                color = if (selected) tint else TextTertiary,
                style = MonoSmall,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
        }
    }
}

@Composable
private fun ShareTypeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(CornerRadiusSmall)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else Surface2.copy(alpha = 0.7f))
            .border(0.85.dp, if (selected) accent.copy(alpha = 0.55f) else GlassHairline, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) TextPrimary else TextSecondary,
            fontSize = 11.5.sp,
            fontFamily = ModernSans,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QrCodeCard(
    matrix: QrMatrix,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(CornerRadiusMedium)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color.White.copy(alpha = 0.85f), shape)
            .padding(10.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val modulesCount = matrix.size
            if (modulesCount <= 0) return@Canvas
            val cellSize = minOf(size.width, size.height) / modulesCount.toFloat()
            val offsetX = (size.width - cellSize * modulesCount) / 2f
            val offsetY = (size.height - cellSize * modulesCount) / 2f
            for (y in 0 until modulesCount) {
                for (x in 0 until modulesCount) {
                    if (matrix.isDark(x, y)) {
                        val left = floor(offsetX + x * cellSize)
                        val top = floor(offsetY + y * cellSize)
                        val right = floor(offsetX + (x + 1) * cellSize)
                        val bottom = floor(offsetY + (y + 1) * cellSize)
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(left, top),
                            size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f))
                        )
                    }
                }
            }
        }
    }
}

package com.codershubinc.aaxion_desk.feature.network

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.NetworkGlobalState
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionToast
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.designsystem.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassSurfaceTint
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.delay

/**
 * Minimal sidebar footer displaying only a themed Sign Out button at rest,
 * revealing connection status, active endpoint, server metadata, and quick actions on hover.
 */
@Composable
fun SidebarSignOutFooter(
    session: AuthSession,
    networkState: NetworkGlobalState,
    onDiscoverLanServer: () -> Unit,
    onRefreshPing: () -> Unit,
    onOpenNetworkManager: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = AaxionTheme.accent
    val pingStatus = networkState.pingStatus
    val isLan = NetworkRouting.isLocalConnection(session.serverUri)

    val (statusColor, statusText) = when {
        pingStatus == null -> AccentAmber to "Checking"
        pingStatus.isReachable -> AccentEmerald to "${pingStatus.latencyMs ?: 1} ms"
        else -> AaxionDanger to "Offline"
    }

    val buttonHoverSource = remember { MutableInteractionSource() }
    val isButtonHovered by buttonHoverSource.collectIsHoveredAsState()
    var isPopupHovered by remember { mutableStateOf(false) }
    var showHoverCard by remember { mutableStateOf(false) }

    LaunchedEffect(isButtonHovered, isPopupHovered) {
        if (isButtonHovered || isPopupHovered) {
            showHoverCard = true
        } else {
            delay(220)
            showHoverCard = false
        }
    }

    val buttonShape = RoundedCornerShape(CornerRadiusPill)

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(buttonShape)
                .hoverable(interactionSource = buttonHoverSource)
                .background(if (isButtonHovered) GlassSurfaceTint else GlassTonalFill)
                .border(
                    width = 1.dp,
                    color = if (isButtonHovered) accent.copy(alpha = 0.35f) else GlassTonalBorder,
                    shape = buttonShape
                )
                .pointerHand()
                .clickable(onClick = onLogout)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                tint = TextSlateLight,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "Sign Out",
                color = TextPrimary,
                fontSize = 12.5.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(modifier = Modifier.weight(1f))
        }

        SidebarConnectionHoverPopup(
            expanded = showHoverCard,
            session = session,
            networkState = networkState,
            isLan = isLan,
            statusColor = statusColor,
            statusText = statusText,
            accent = accent,
            onHoverChanged = { isPopupHovered = it },
            onDiscoverLanServer = onDiscoverLanServer,
            onRefreshPing = onRefreshPing,
            onOpenNetworkManager = {
                showHoverCard = false
                onOpenNetworkManager()
            },
            onDismissRequest = {
                isPopupHovered = false
                showHoverCard = false
            }
        )
    }
}

@Composable
private fun SidebarConnectionHoverPopup(
    expanded: Boolean,
    session: AuthSession,
    networkState: NetworkGlobalState,
    isLan: Boolean,
    statusColor: Color,
    statusText: String,
    accent: Color,
    onHoverChanged: (Boolean) -> Unit,
    onDiscoverLanServer: () -> Unit,
    onRefreshPing: () -> Unit,
    onOpenNetworkManager: () -> Unit,
    onDismissRequest: () -> Unit
) {
    if (!expanded) return

    val pingStatus = networkState.pingStatus
    val isDiscovering = networkState.isScanningLan
    val normalizedCurrent = remember(networkState.serverUri, session.serverUri) {
        AaxionRetrofitFactory.normalizeBaseUrl(networkState.serverUri.ifBlank { session.serverUri })
    }
    val activeEndpoint = remember(networkState.checkedEndpoints, normalizedCurrent) {
        networkState.checkedEndpoints.firstOrNull { it.uri.equals(normalizedCurrent, ignoreCase = true) }
    }
    val routeInfo = remember(activeEndpoint, networkState.serverInfo, networkState.serverTxtMetadata) {
        val route = listOfNotNull(
            activeEndpoint?.interfaceName?.takeIf { it.isNotBlank() },
            activeEndpoint?.interfaceType?.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
        val ver = networkState.serverInfo?.version?.takeIf { it.isNotBlank() }
            ?: networkState.serverTxtMetadata["version"]?.takeIf { it.isNotBlank() }
        listOfNotNull(route.takeIf { it.isNotBlank() }, ver).joinToString("  •  ")
    }
    val serverIdentity = remember(session.deviceName, session.username, networkState.deviceName) {
        val name = session.deviceName.ifBlank { networkState.deviceName }
        listOfNotNull(
            name.takeIf { it.isNotBlank() },
            session.username.takeIf { it.isNotBlank() }?.let { "@$it" }
        ).joinToString("  •  ")
    }

    val positionProvider = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val spaceRight = windowSize.width - anchorBounds.right
                val x = if (spaceRight >= popupContentSize.width) {
                    anchorBounds.right + 6
                } else {
                    (anchorBounds.left - popupContentSize.width - 6).coerceAtLeast(0)
                }
                val y = (anchorBounds.bottom - popupContentSize.height)
                    .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
                return IntOffset(x, y)
            }
        }
    }

    val popupHoverSource = remember { MutableInteractionSource() }
    val isPopupHovered by popupHoverSource.collectIsHoveredAsState()
    LaunchedEffect(isPopupHovered) {
        onHoverChanged(isPopupHovered)
    }
    DisposableEffect(Unit) {
        onDispose { onHoverChanged(false) }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = false, dismissOnClickOutside = true)
    ) {
        val shape = RoundedCornerShape(CornerRadiusMedium)
        Surface(
            modifier = Modifier
                .widthIn(min = 258.dp, max = 310.dp)
                .hoverable(interactionSource = popupHoverSource)
                .border(1.dp, GlassHairline, shape),
            shape = shape,
            color = SurfaceModalOled,
            shadowElevation = 18.dp
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header: Latency + LAN/TUNNEL + Scan/Ping controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                        Text(statusText, color = statusColor, style = MonoSmall, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background((if (isLan) AccentEmerald else accent).copy(alpha = 0.15f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (isLan) "LAN" else "TUNNEL",
                                color = if (isLan) AccentEmerald else accent,
                                fontSize = 9.sp,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AaxionTooltip(text = if (isDiscovering) "Scanning _aaxion._tcp..." else "Scan & Switch Best IP") {
                            Icon(
                                imageVector = Icons.Default.Radar,
                                contentDescription = "Discover LAN server",
                                tint = if (isDiscovering) accent else TextSecondary,
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .pointerHand()
                                    .clickable { if (!isDiscovering) onDiscoverLanServer() }
                            )
                        }
                        AaxionTooltip(text = "Refresh server status") {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Ping server",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .pointerHand()
                                    .clickable(onClick = onRefreshPing)
                            )
                        }
                    }
                }

                // Active endpoint + Copy
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerRadiusSmall))
                        .background(Surface2.copy(alpha = 0.75f))
                        .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = session.serverUri,
                        color = TextPrimary,
                        style = MonoSmall,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy server URL",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(13.dp)
                            .pointerHand()
                            .clickable {
                                DesktopPlatformActions.copyToClipboard(session.serverUri)
                                AaxionToast.show("Copied ${session.serverUri}")
                            }
                    )
                }

                // Minimal server & session info
                if (serverIdentity.isNotBlank()) {
                    Text(
                        text = serverIdentity,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = ModernSans,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (routeInfo.isNotBlank()) {
                    Text(
                        text = routeInfo,
                        color = TextTertiary,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (networkState.tunnelUri.isNotBlank() && isLan) {
                    Text(
                        text = "Fallback: ${networkState.tunnelUri}",
                        color = TextTertiary,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMono,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                }

                if (isDiscovering) {
                    Text(
                        text = "Scanning _aaxion._tcp.local.",
                        color = accent,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (pingStatus != null && !pingStatus.isReachable && !pingStatus.errorMessage.isNullOrBlank()) {
                    Text(
                        text = pingStatus.errorMessage.orEmpty(),
                        color = AaxionDanger,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMono,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(GlassDividerSubtle)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerRadiusSmall))
                        .pointerHand()
                        .clickable(onClick = onOpenNetworkManager)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Network Manager",
                        color = accent,
                        fontSize = 11.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

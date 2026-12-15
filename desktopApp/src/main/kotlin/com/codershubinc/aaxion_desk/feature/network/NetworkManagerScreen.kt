package com.codershubinc.aaxion_desk.feature.network

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.CheckedServerEndpoint
import com.codershubinc.aaxion_desk.core.network.DiscoveredServer
import com.codershubinc.aaxion_desk.core.network.NetworkGlobalState
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionToast
import com.codershubinc.aaxion_desk.ui.designsystem.ActionCardDivider
import com.codershubinc.aaxion_desk.ui.designsystem.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionTooltip
import com.codershubinc.aaxion_desk.ui.designsystem.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.designsystem.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

@Composable
fun NetworkManagerScreen(
    session: AuthSession,
    networkState: NetworkGlobalState,
    preferencesStore: PreferencesStore,
    onRefreshPing: () -> Unit,
    onDiscoverLanServer: () -> Unit,
    onCheckAllIps: () -> Unit,
    onSwitchServerUri: (String, String) -> Unit,
    onTypingFocusChanged: (Boolean) -> Unit,
    onSaveTunnelUri: (String) -> Unit = { raw -> preferencesStore.setTunnelServerUri(raw) }
) {
    val accent = AaxionTheme.accent
    val prefs by preferencesStore.preferences.collectAsState()
    val pingStatus = networkState.pingStatus
    val isLan = networkState.isLan
    val isDiscoveringLanServer = networkState.isScanningLan
    val isCheckingEndpoints = networkState.isCheckingEndpoints
    val isSwitchingServer = networkState.isSwitchingServer
    val discoveredServers = networkState.discoveredServers
    val checkedEndpoints = networkState.checkedEndpoints
    val normalizedCurrent = remember(networkState.serverUri, session.serverUri) {
        AaxionRetrofitFactory.normalizeBaseUrl(networkState.serverUri.ifBlank { session.serverUri })
    }

    var manualUriInput by remember(normalizedCurrent) { mutableStateOf(normalizedCurrent) }
    val savedTunnelUri = prefs.tunnelServerUri.ifBlank { networkState.tunnelUri }
    var tunnelUriInput by remember(savedTunnelUri) { mutableStateOf(savedTunnelUri) }

    // Combine ranked checked endpoints with any discovered LAN servers not yet probed.
    val uncheckedDiscovered = remember(checkedEndpoints, discoveredServers) {
        val checkedUris = checkedEndpoints.mapTo(HashSet()) { it.uri.lowercase() }
        discoveredServers.filter {
            AaxionRetrofitFactory.normalizeBaseUrl(it.uri).lowercase() !in checkedUris
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Network Manager",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Manage active connection, fallback tunnel, and LAN endpoints",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTonalButton(
                    text = "Ping",
                    icon = Icons.Default.Refresh,
                    tooltip = "Test active server latency",
                    onClick = onRefreshPing
                )
                GlassTonalButton(
                    text = if (isCheckingEndpoints) "Checking..." else "Check All IPs",
                    icon = Icons.Default.SwapHoriz,
                    tooltip = "Ping and rank every discovered & saved IP",
                    onClick = { if (!isCheckingEndpoints) onCheckAllIps() }
                )
                GlassTonalButton(
                    text = if (isDiscoveringLanServer) "Scanning..." else "Scan & Failover",
                    icon = Icons.Default.Radar,
                    accentColor = accent,
                    isPrimary = true,
                    tooltip = "Scan _aaxion._tcp.local. and connect to the best working IP",
                    onClick = { if (!isDiscoveringLanServer) onDiscoverLanServer() }
                )
            }
        }

        // Clean Two-Column Bento Layout
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left Column: Active Connection + Fallback Tunnel
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ActionSectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "ACTIVE CONNECTION",
                                color = TextTertiary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            val (statusColor, statusText) = when (networkState.isReachable) {
                                null -> AccentAmber to "CHECKING"
                                true -> AccentEmerald to "ONLINE • ${networkState.latencyMs ?: 1} ms"
                                false -> AaxionDanger to "OFFLINE"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TagBadge(
                                    text = if (isLan) "LAN" else "TUNNEL",
                                    color = if (isLan) AccentEmerald else accent
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(CornerRadiusSmall))
                                        .background(statusColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                                    Text(
                                        text = statusText,
                                        color = statusColor,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(Surface2.copy(alpha = 0.75f))
                                .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = session.serverUri,
                                color = TextPrimary,
                                style = MonoSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            AaxionTooltip(text = "Copy active server URL") {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy server URL",
                                    tint = TextSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .pointerHand()
                                        .clickable {
                                            DesktopPlatformActions.copyToClipboard(session.serverUri)
                                            AaxionToast.show("Copied ${session.serverUri}")
                                        }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetadataPillColumn(
                                label = "USER",
                                value = session.username.ifBlank { "-" },
                                modifier = Modifier.weight(1f)
                            )
                            MetadataPillColumn(
                                label = "SERVER DEVICE",
                                value = session.deviceName.ifBlank { "-" },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (pingStatus != null && !pingStatus.isReachable && !pingStatus.errorMessage.isNullOrBlank()) {
                            Text(
                                text = "Last error: ${pingStatus.errorMessage}",
                                color = AaxionDanger,
                                style = MonoSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        ActionCardDivider()

                        Text(
                            text = "SWITCH SERVER URL",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NetworkTextInput(
                                value = manualUriInput,
                                onValueChange = { manualUriInput = it },
                                placeholder = "http://192.168.1.150:8080",
                                accent = accent,
                                onTypingFocusChanged = onTypingFocusChanged,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTonalButton(
                                text = if (isSwitchingServer) "Verifying..." else "Connect",
                                icon = Icons.Default.SwapHoriz,
                                accentColor = accent,
                                isPrimary = true,
                                onClick = {
                                    if (!isSwitchingServer && manualUriInput.isNotBlank()) {
                                        onSwitchServerUri(manualUriInput, "")
                                    }
                                }
                            )
                        }
                    }
                }

                // Fallback Tunnel Card
                ActionSectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "FALLBACK TUNNEL URI",
                                color = TextTertiary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            val tunnelEndpoint = remember(checkedEndpoints, savedTunnelUri) {
                                if (savedTunnelUri.isBlank()) null
                                else checkedEndpoints.firstOrNull {
                                    it.uri.equals(savedTunnelUri, ignoreCase = true)
                                }
                            }
                            if (savedTunnelUri.isNotBlank()) {
                                val (tunnelBadgeText, tunnelBadgeColor) = when {
                                    tunnelEndpoint?.isReachable == true -> "ONLINE • ${tunnelEndpoint.latencyMs ?: 1} ms" to AccentEmerald
                                    tunnelEndpoint != null -> "OFFLINE" to AaxionDanger
                                    else -> "CONFIGURED" to accent
                                }
                                TagBadge(text = tunnelBadgeText, color = tunnelBadgeColor)
                            } else {
                                TagBadge(text = "NOT SET", color = TextTertiary)
                            }
                        }

                        Text(
                            text = "Used automatically when LAN is unreachable and as the Remote option when sharing files.",
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NetworkTextInput(
                                value = tunnelUriInput,
                                onValueChange = { tunnelUriInput = it },
                                placeholder = "https://your-server.trycloudflare.com",
                                accent = accent,
                                onTypingFocusChanged = onTypingFocusChanged,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTonalButton(
                                text = "Save",
                                icon = Icons.Default.Save,
                                accentColor = accent,
                                isPrimary = true,
                                tooltip = "Save fallback tunnel URI",
                                onClick = {
                                    onSaveTunnelUri(tunnelUriInput)
                                    if (tunnelUriInput.isBlank()) {
                                        AaxionToast.show("Cleared fallback tunnel URI")
                                    } else {
                                        AaxionToast.success("Saved fallback tunnel URI")
                                    }
                                }
                            )
                            if (savedTunnelUri.isNotBlank() && !savedTunnelUri.equals(normalizedCurrent, ignoreCase = true)) {
                                GlassTonalButton(
                                    text = "Use",
                                    icon = Icons.Default.SwapHoriz,
                                    tooltip = "Switch active connection to tunnel URI",
                                    onClick = {
                                        if (!isSwitchingServer) {
                                            manualUriInput = savedTunnelUri
                                            onSwitchServerUri(savedTunnelUri, "Fallback Tunnel")
                                        }
                                    }
                                )
                            }
                            if (savedTunnelUri.isNotBlank()) {
                                GlassTonalButton(
                                    text = "Clear",
                                    icon = Icons.Default.Close,
                                    tooltip = "Remove fallback tunnel URI",
                                    onClick = {
                                        tunnelUriInput = ""
                                        onSaveTunnelUri("")
                                        AaxionToast.show("Cleared fallback tunnel URI")
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Right Column: Available Endpoints (_aaxion._tcp + Ranked) & Saved Profiles
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ActionSectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val totalEndpoints = checkedEndpoints.size + uncheckedDiscovered.size
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Wifi, null, tint = AccentEmerald, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "DISCOVERED & CHECKED IPS ($totalEndpoints)",
                                    color = TextTertiary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            Text(
                                text = when {
                                    isCheckingEndpoints -> "Probing..."
                                    isDiscoveringLanServer -> "Scanning..."
                                    else -> "Auto-watch"
                                },
                                color = if (isCheckingEndpoints || isDiscoveringLanServer) accent else AccentEmerald,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp
                            )
                        }

                        if (totalEndpoints == 0) {
                            Text(
                                text = "Listening on _aaxion._tcp.local. Click 'Check All IPs' or 'Scan & Failover' to probe reachable addresses.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            checkedEndpoints.forEachIndexed { idx, ep ->
                                CheckedEndpointRow(
                                    rank = idx + 1,
                                    endpoint = ep,
                                    isActive = ep.uri.equals(normalizedCurrent, ignoreCase = true),
                                    accent = accent,
                                    onUseEndpoint = {
                                        if (!isSwitchingServer) {
                                            manualUriInput = ep.uri
                                            onSwitchServerUri(ep.uri, ep.name)
                                        }
                                    }
                                )
                            }
                            uncheckedDiscovered.forEach { srv ->
                                DiscoveredUncheckedRow(
                                    server = srv,
                                    isActive = AaxionRetrofitFactory.normalizeBaseUrl(srv.uri)
                                        .equals(normalizedCurrent, ignoreCase = true),
                                    accent = accent,
                                    onSelect = {
                                        if (!isSwitchingServer) {
                                            manualUriInput = srv.uri
                                            onSwitchServerUri(srv.uri, srv.name)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Server Info Card (name, persisted ID verification, version, OS/arch)
                val activeEndpoint = remember(checkedEndpoints, normalizedCurrent) {
                    checkedEndpoints.firstOrNull { it.uri.equals(normalizedCurrent, ignoreCase = true) }
                }
                val matchingDiscovered = remember(discoveredServers, normalizedCurrent, session.deviceId) {
                    discoveredServers.firstOrNull {
                        AaxionRetrofitFactory.normalizeBaseUrl(it.uri).equals(normalizedCurrent, ignoreCase = true)
                    } ?: discoveredServers.firstOrNull {
                        session.deviceId.isNotBlank() && it.deviceId == session.deviceId
                    } ?: discoveredServers.firstOrNull()
                }
                val storedServerId = session.deviceId.ifBlank { networkState.deviceId }
                val discoveredServerId = activeEndpoint?.deviceId?.ifBlank { null }
                    ?: matchingDiscovered?.deviceId?.ifBlank { null }
                    ?: networkState.serverTxtMetadata["device_id"].orEmpty().ifBlank { null }
                val resolvedServerName = session.deviceName.ifBlank {
                    matchingDiscovered?.deviceName.orEmpty().ifBlank {
                        networkState.serverTxtMetadata["device_name"].orEmpty().ifBlank { "-" }
                    }
                }
                val (idBadgeText, idBadgeColor) = when {
                    storedServerId.isNotBlank() && discoveredServerId != null && storedServerId == discoveredServerId ->
                        "ID VERIFIED" to AccentEmerald
                    storedServerId.isNotBlank() && discoveredServerId != null && storedServerId != discoveredServerId ->
                        "ID MISMATCH" to AaxionDanger
                    storedServerId.isNotBlank() ->
                        "ID SAVED" to accent
                    else ->
                        "NO ID" to AccentAmber
                }
                val txt = networkState.serverTxtMetadata
                val sysInfo = networkState.serverInfo
                val versionSummary = remember(sysInfo, txt) {
                    val ver = sysInfo?.version?.takeIf { it.isNotBlank() } ?: txt["version"].orEmpty()
                    val codename = sysInfo?.codename?.takeIf { it.isNotBlank() } ?: txt["codename"].orEmpty()
                    val channel = sysInfo?.channel?.takeIf { it.isNotBlank() } ?: txt["channel"].orEmpty()
                    val buildNum = sysInfo?.buildNumber?.takeIf { it.isNotBlank() } ?: txt["build_number"].orEmpty()
                    listOfNotNull(
                        ver.takeIf { it.isNotBlank() },
                        codename.takeIf { it.isNotBlank() },
                        channel.takeIf { it.isNotBlank() },
                        buildNum.takeIf { it.isNotBlank() }?.let { "build $it" }
                    ).joinToString(" • ").ifBlank { "-" }
                }
                val platformSummary = remember(sysInfo) {
                    val os = sysInfo?.os.orEmpty()
                    val arch = sysInfo?.arch.orEmpty()
                    listOfNotNull(os.takeIf { it.isNotBlank() }, arch.takeIf { it.isNotBlank() })
                        .joinToString(" / ")
                        .ifBlank { "-" }
                }
                val routeSummary = remember(activeEndpoint, matchingDiscovered) {
                    val iface = activeEndpoint?.interfaceName?.ifBlank { null }
                        ?: matchingDiscovered?.interfaceName?.ifBlank { null }
                    val ifaceType = activeEndpoint?.interfaceType?.ifBlank { null }
                        ?: matchingDiscovered?.interfaceType?.ifBlank { null }
                    listOfNotNull(iface, ifaceType).joinToString(" • ").ifBlank { "-" }
                }

                ActionSectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.VerifiedUser, null, tint = idBadgeColor, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "SERVER INFO",
                                    color = TextTertiary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            TagBadge(text = idBadgeText, color = idBadgeColor)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetadataPillColumn(
                                label = "SERVER NAME",
                                value = resolvedServerName,
                                modifier = Modifier.weight(1f)
                            )
                            MetadataPillColumn(
                                label = "ACTIVE ROUTE",
                                value = routeSummary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                .background(Surface2.copy(alpha = 0.6f))
                                .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "SERVER ID (auth_session.json)",
                                    color = TextTertiary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp
                                )
                                Text(
                                    text = storedServerId.ifBlank { "-" },
                                    color = TextPrimary,
                                    style = MonoSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.MiddleEllipsis
                                )
                            }
                            if (storedServerId.isNotBlank()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                AaxionTooltip(text = "Copy Server ID") {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy Server ID",
                                        tint = TextSecondary,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .pointerHand()
                                            .clickable {
                                                DesktopPlatformActions.copyToClipboard(storedServerId)
                                                AaxionToast.show("Copied Server ID")
                                            }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetadataPillColumn(
                                label = "VERSION / BUILD",
                                value = versionSummary,
                                modifier = Modifier.weight(1.4f)
                            )
                            MetadataPillColumn(
                                label = "HOST PLATFORM",
                                value = platformSummary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!txt["description"].isNullOrBlank()) {
                            Text(
                                text = txt["description"].orEmpty(),
                                color = TextSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accent: Color,
    onTypingFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(CornerRadiusPill))
            .background(Surface2)
            .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusPill))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = TextTertiary,
                style = MonoSmall
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = JetBrainsMono),
            cursorBrush = SolidColor(accent),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTypingFocusChanged(it.isFocused) }
        )
    }
}

@Composable
private fun TagBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(CornerRadiusSmall))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontFamily = JetBrainsMono,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MetadataPillColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CornerRadiusSmall))
            .background(Surface2.copy(alpha = 0.6f))
            .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = TextTertiary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp
        )
        Text(
            text = value,
            color = TextPrimary,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis
        )
    }
}

@Composable
private fun EndpointItemRow(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    isActive: Boolean,
    accent: Color,
    actionLabel: String,
    onAction: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerRadiusPill))
            .background(if (isActive) AccentEmerald.copy(alpha = 0.08f) else Surface2.copy(alpha = 0.7f))
            .border(
                width = if (isActive) 1.dp else 0.75.dp,
                color = if (isActive) AccentEmerald.copy(alpha = 0.45f) else GlassHairline,
                shape = RoundedCornerShape(CornerRadiusPill)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isActive) Icons.Default.Check else Icons.Default.Dns,
            contentDescription = null,
            tint = if (isActive) AccentEmerald else TextSecondary,
            modifier = Modifier.size(15.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                TagBadge(text = badge, color = badgeColor)
            }
            Text(
                text = subtitle,
                color = TextSecondary,
                style = MonoSmall,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
        }
        GlassTonalButton(
            text = actionLabel,
            accentColor = if (isActive) AccentEmerald else accent,
            isPrimary = !isActive,
            onClick = onAction
        )
        if (onRemove != null) {
            AaxionTooltip(text = "Remove saved profile") {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove profile",
                    tint = TextTertiary,
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .pointerHand()
                        .clickable(onClick = onRemove)
                )
            }
        }
    }
}

@Composable
private fun CheckedEndpointRow(
    rank: Int,
    endpoint: CheckedServerEndpoint,
    isActive: Boolean,
    accent: Color,
    onUseEndpoint: () -> Unit
) {
    val badgeColor = when {
        endpoint.isReachable && endpoint.authVerified -> AccentEmerald
        endpoint.isReachable -> AccentAmber
        else -> AaxionDanger
    }
    val statusBadge = when {
        endpoint.isReachable && endpoint.authVerified -> "#$rank • ${endpoint.latencyMs ?: 1}ms"
        endpoint.isReachable -> "#$rank AUTH FAIL"
        else -> "#$rank OFFLINE"
    }
    val ifaceLabel = buildList {
        add(endpoint.interfaceName.ifBlank { "lan" })
        if (endpoint.interfaceType.isNotBlank()) add(endpoint.interfaceType)
    }.joinToString(" • ")
    EndpointItemRow(
        title = "${endpoint.name.ifBlank { endpoint.host }}  ($ifaceLabel)",
        subtitle = buildString {
            append(endpoint.uri)
            if (!endpoint.isReachable && !endpoint.errorMessage.isNullOrBlank()) {
                append("  •  ")
                append(endpoint.errorMessage)
            }
        },
        badge = statusBadge,
        badgeColor = badgeColor,
        isActive = isActive,
        accent = accent,
        actionLabel = if (isActive) "Connected" else if (endpoint.isReachable) "Use" else "Test",
        onAction = onUseEndpoint
    )
}

@Composable
private fun DiscoveredUncheckedRow(
    server: DiscoveredServer,
    isActive: Boolean,
    accent: Color,
    onSelect: () -> Unit
) {
    EndpointItemRow(
        title = server.name,
        subtitle = buildString {
            append(server.uri)
            val meta = listOfNotNull(
                server.interfaceName.takeIf { it.isNotBlank() },
                server.interfaceType.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                append("  •  ")
                append(meta)
            }
        },
        badge = if (isActive) "ACTIVE" else "FOUND",
        badgeColor = if (isActive) AccentEmerald else accent,
        isActive = isActive,
        accent = accent,
        actionLabel = if (isActive) "Connected" else "Use",
        onAction = onSelect
    )
}

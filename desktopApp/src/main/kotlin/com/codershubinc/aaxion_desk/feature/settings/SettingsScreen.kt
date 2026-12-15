package com.codershubinc.aaxion_desk.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.model.AccentTheme
import com.codershubinc.aaxion_desk.core.model.IconPackTheme
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionDynamicBrandWordmark
import com.codershubinc.aaxion_desk.ui.designsystem.AaxionToast
import com.codershubinc.aaxion_desk.ui.designsystem.ActionCardDivider
import com.codershubinc.aaxion_desk.ui.designsystem.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.designsystem.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.designsystem.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.designsystem.components.AaxionBrandIcon
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import java.nio.file.Path

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferencesStore: PreferencesStore,
    currentServerUri: String = "",
    isServerReachable: Boolean? = null,
    isDiscoveringLanServer: Boolean = false,
    onDiscoverLanServer: (() -> Unit)? = null,
    onSaveTunnelUri: ((String) -> Unit)? = null
) {
    val prefs by preferencesStore.preferences.collectAsState()
    val accent = AaxionTheme.accent

    var omdbInput by remember(prefs.omdbApiKey) { mutableStateOf(prefs.omdbApiKey) }
    var wlUrlInput by remember(prefs.watchLibraryBaseUrl) { mutableStateOf(prefs.watchLibraryBaseUrl) }
    var wlKeyInput by remember(prefs.watchLibraryApiKey) { mutableStateOf(prefs.watchLibraryApiKey) }
    var tunnelInput by remember(prefs.tunnelServerUri) { mutableStateOf(prefs.tunnelServerUri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Settings",
                color = TextPrimary,
                fontSize = 20.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Customize appearance, metadata integrations, and local desktop directories",
                color = TextSecondary,
                fontSize = 12.5.sp
            )
        }

        // Desktop 2-column Bento layout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left Column: Appearance + About & Local Paths
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ActionSectionCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("ACCENT THEME", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccentTheme.entries.forEach { preset ->
                                val color = Color(preset.colorHex)
                                val selected = prefs.accentTheme == preset
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(CornerRadiusPill))
                                        .background(if (selected) color.copy(alpha = 0.16f) else Surface2)
                                        .border(1.dp, if (selected) color.copy(alpha = 0.6f) else GlassHairline, RoundedCornerShape(CornerRadiusPill))
                                        .pointerHand()
                                        .clickable { preferencesStore.setAccentTheme(preset) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(color))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(preset.title, color = if (selected) TextPrimary else TextSecondary, fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    ActionCardDivider(startIndent = 16.dp)

                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ICON PACK THEME", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconPackTheme.entries.forEach { pack ->
                                val selected = prefs.iconPackTheme == pack
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(CornerRadiusPill))
                                        .background(if (selected) accent.copy(alpha = 0.16f) else Surface2)
                                        .border(1.dp, if (selected) accent.copy(alpha = 0.6f) else GlassHairline, RoundedCornerShape(CornerRadiusPill))
                                        .pointerHand()
                                        .clickable { preferencesStore.setIconPackTheme(pack) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    if (selected) {
                                        Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(pack.title, color = if (selected) TextPrimary else TextSecondary, fontSize = 11.5.sp)
                                }
                            }
                        }
                        Text(
                            text = prefs.iconPackTheme.description,
                            color = TextTertiary,
                            fontSize = 11.5.sp
                        )
                    }
                }

                ActionSectionCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("DRIVE INTERACTION", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        Text(
                            text = "Choose how items in My Drive open when clicked.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                true to "Double-click to open",
                                false to "Single-click to open"
                            ).forEach { (isDoubleClick, title) ->
                                val selected = prefs.doubleClickToOpen == isDoubleClick
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(CornerRadiusPill))
                                        .background(if (selected) accent.copy(alpha = 0.16f) else Surface2)
                                        .border(1.dp, if (selected) accent.copy(alpha = 0.6f) else GlassHairline, RoundedCornerShape(CornerRadiusPill))
                                        .pointerHand()
                                        .clickable {
                                            preferencesStore.setDoubleClickToOpen(isDoubleClick)
                                            AaxionToast.show(
                                                if (isDoubleClick) "Drive set to double-click to open" else "Drive set to single-click to open"
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    if (selected) {
                                        Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = title,
                                        color = if (selected) TextPrimary else TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (prefs.doubleClickToOpen) {
                                "Default: Single click selects an item, double-click or Enter opens it. Drag with mouse, hold Ctrl/Shift, or use Select mode to multi-select."
                            } else {
                                "Single click opens files and folders immediately. Drag with mouse, hold Ctrl/Shift, or use Select mode to multi-select."
                            },
                            color = TextTertiary,
                            fontSize = 11.5.sp
                        )
                    }
                }

                ActionSectionCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ABOUT & DESKTOP DIRECTORIES", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AaxionBrandIcon(size = 44.dp, accent = accent)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                AaxionDynamicBrandWordmark(
                                    suffix = "about",
                                    suffixColor = TextSecondary,
                                    primaryFontSize = 15.sp,
                                    suffixFontSize = 14.sp
                                )
                                Text(
                                    text = "v${AppConstants.VERSION_NAME} • Build ${AppConstants.VERSION_CODE} • ${AppConstants.VERSION_CODENAME} • ${AppConstants.MAINTAINER}",
                                    color = accent,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        DesktopPathRow(label = "Config", path = DesktopAppPaths.configDir)
                        DesktopPathRow(label = "Cache", path = DesktopAppPaths.cacheDir)
                        DesktopPathRow(label = "Data", path = DesktopAppPaths.dataDir)
                    }
                }
            }

            // Right Column: Server Discovery + OMDB + Watch Library + Keyboard Shortcuts
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (currentServerUri.isNotBlank() && onDiscoverLanServer != null) {
                    val isLan = NetworkRouting.isLocalConnection(currentServerUri)
                    ActionSectionCard {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("SERVER DISCOVERY (_aaxion._tcp)", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                val (statusText, statusColor) = when (isServerReachable) {
                                    true -> "ONLINE" to AccentEmerald
                                    false -> "OFFLINE" to AaxionDanger
                                    null -> "CHECKING" to AccentAmber
                                }
                                Text(
                                    text = "$statusText • ${if (isLan) "LAN" else "TUNNEL"}",
                                    color = statusColor,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = currentServerUri,
                                color = TextPrimary,
                                style = MonoSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Automatically resolves updated LAN IP addresses via _aaxion._tcp.local. when unreachable.",
                                color = TextSecondary,
                                fontSize = 11.5.sp
                            )
                            GlassTonalButton(
                                text = if (isDiscoveringLanServer) "Scanning _aaxion._tcp..." else "Discover Server IP (_aaxion._tcp)",
                                icon = Icons.Default.Radar,
                                accentColor = accent,
                                isPrimary = true,
                                onClick = { if (!isDiscoveringLanServer) onDiscoverLanServer() }
                            )
                            ActionCardDivider()
                            Text("FALLBACK TUNNEL URI", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                            Text(
                                "Fallback remote URL (e.g. Cloudflare Tunnel) used when LAN is unreachable and for remote file sharing.",
                                color = TextSecondary,
                                fontSize = 11.5.sp
                            )
                            SettingsTextField(
                                value = tunnelInput,
                                onValueChange = { tunnelInput = it },
                                placeholder = "https://your-server.trycloudflare.com",
                                accentColor = accent
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassTonalButton(
                                    text = "Save Tunnel URI",
                                    icon = Icons.Default.Save,
                                    accentColor = accent,
                                    isPrimary = true,
                                    onClick = {
                                        if (onSaveTunnelUri != null) {
                                            onSaveTunnelUri(tunnelInput)
                                        } else {
                                            preferencesStore.setTunnelServerUri(tunnelInput)
                                        }
                                        if (tunnelInput.isBlank()) {
                                            AaxionToast.show("Cleared fallback tunnel URI")
                                        } else {
                                            AaxionToast.success("Fallback tunnel URI saved")
                                        }
                                    }
                                )
                                if (prefs.tunnelServerUri.isNotBlank()) {
                                    GlassTonalButton(
                                        text = "Clear",
                                        icon = Icons.Default.DeleteSweep,
                                        onClick = {
                                            tunnelInput = ""
                                            if (onSaveTunnelUri != null) {
                                                onSaveTunnelUri("")
                                            } else {
                                                preferencesStore.setTunnelServerUri("")
                                            }
                                            AaxionToast.show("Cleared fallback tunnel URI")
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                ActionSectionCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("OMDB METADATA API", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        Text(
                            "Leave blank to use default community key (${OmdbClient.DEFAULT_OMDB_KEY}).",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        SettingsTextField(
                            value = omdbInput,
                            onValueChange = { omdbInput = it },
                            placeholder = "OMDB API Key (optional)",
                            accentColor = accent
                        )
                        GlassTonalButton(
                            text = "Save OMDB Key",
                            icon = Icons.Default.Save,
                            accentColor = accent,
                            isPrimary = true,
                            onClick = {
                                preferencesStore.setOmdbApiKey(omdbInput)
                                AaxionToast.success("OMDB API key saved")
                            }
                        )
                    }
                }

                ActionSectionCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("WATCH LIBRARY INTEGRATION", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        SettingsTextField(
                            value = wlUrlInput,
                            onValueChange = { wlUrlInput = it },
                            placeholder = "Server URL (default ${ApiEndpoints.WATCH_LIBRARY.DEFAULT_BASE_URL})",
                            accentColor = AccentAmber
                        )
                        SettingsTextField(
                            value = wlKeyInput,
                            onValueChange = { wlKeyInput = it },
                            placeholder = "Watch Library API Key / Bearer token",
                            accentColor = AccentAmber
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassTonalButton(
                                text = "Save Watch Library",
                                icon = Icons.Default.Save,
                                accentColor = AccentAmber,
                                isPrimary = true,
                                onClick = {
                                    preferencesStore.setWatchLibraryConfig(wlUrlInput, wlKeyInput)
                                    AaxionToast.success("Watch Library configuration saved")
                                }
                            )
                            val ignoredTotal = prefs.watchLibraryBlocklistIds.size + prefs.watchLibraryBlocklistTitles.size
                            if (ignoredTotal > 0) {
                                GlassTonalButton(
                                    text = "Clear Blocked ($ignoredTotal)",
                                    icon = Icons.Default.DeleteSweep,
                                    onClick = {
                                        preferencesStore.clearWatchLibraryBlocklist()
                                        AaxionToast.show("Cleared Watch Library blocklist")
                                    }
                                )
                            }
                        }
                    }
                }

                ActionSectionCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("KEYBOARD & MOUSE SHORTCUTS", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        ShortcutHintRow("F11", "Toggle fullscreen window (without titlebar)")
                        ShortcutHintRow("Ctrl + 1..7", "Switch workspace tabs")
                        ShortcutHintRow("Double Click / Enter", "Open selected item (Double-click mode)")
                        ShortcutHintRow("Ctrl+Click / Shift+Click / Drag", "Toggle, range, or marquee-select")
                        ShortcutHintRow("Arrows / Shift + Arrows", "Move focus or extend range selection")
                        ShortcutHintRow("Ctrl + A  •  Esc", "Select all  •  Clear selection")
                        ShortcutHintRow("Alt + ← / → / Mouse 4,5", "Drive history back / forward")
                        ShortcutHintRow("Backspace / Alt + ↑", "Previous / parent folder")
                        ShortcutHintRow("Ctrl + G  •  Ctrl + F", "Go to path  •  Focus search")
                        ShortcutHintRow("Ctrl + R / F5", "Refresh Drive")
                        ShortcutHintRow("Space • ←/→ • ↑/↓ • M • F", "Player play/pause, seek, vol, mute, fullscreen")
                        ShortcutHintRow("I / Ctrl+I  •  N/P • S • R • Q", "Immersive Music mode, next/prev, shuffle, repeat, queue")
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopPathRow(label: String, path: Path) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerRadiusSmall))
            .background(Surface2.copy(alpha = 0.7f))
            .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
            .pointerHand()
            .clickable {
                if (!DesktopPlatformActions.openLocalFile(path)) {
                    DesktopPlatformActions.copyToClipboard(path.toString())
                    AaxionToast.show("Copied $label path")
                }
            }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$label: $path",
            color = TextSecondary,
            style = MonoSmall,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Default.FolderOpen,
            contentDescription = "Open $label directory",
            tint = TextTertiary,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun ShortcutHintRow(keys: String, action: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = action, color = TextSecondary, fontSize = 11.5.sp)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(GlassTonalFill)
                .border(0.75.dp, GlassHairline, RoundedCornerShape(CornerRadiusSmall))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(text = keys, color = TextPrimary, style = MonoSmall)
        }
    }
}

@Composable
private fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accentColor: Color
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(shape)
            .background(Surface2)
            .border(0.8.dp, GlassHairline, shape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = TextTertiary, fontSize = 12.sp, fontFamily = JetBrainsMono)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 12.5.sp, fontFamily = JetBrainsMono),
            cursorBrush = SolidColor(accentColor),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

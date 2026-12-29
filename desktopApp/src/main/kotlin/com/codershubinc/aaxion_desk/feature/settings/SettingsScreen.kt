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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import com.codershubinc.aaxion_desk.feature.account.AccountBadgePill
import com.codershubinc.aaxion_desk.feature.account.resolveUserMediaUrl
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import androidx.compose.ui.layout.ContentScale
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PosterCacheManager
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.StatsBackupManager
import com.codershubinc.aaxion_desk.core.media.music.MusicOfflineCacheManager
import com.codershubinc.aaxion_desk.core.model.AccentTheme
import com.codershubinc.aaxion_desk.core.model.IconPackTheme
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.network.ServerImdbStatus
import com.codershubinc.aaxion_desk.core.network.ServerSyncSupport
import com.codershubinc.aaxion_desk.core.network.StatsSyncManager
import com.codershubinc.aaxion_desk.core.update.AppUpdateManager
import com.codershubinc.aaxion_desk.core.update.AppUpdateStatus
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.AaxionDynamicBrandWordmark
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.ActionCardDivider
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIcon
import com.codershubinc.aaxion_desk.ui.components.pointerHand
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferencesStore: PreferencesStore,
    currentServerUri: String = "",
    isServerReachable: Boolean? = null,
    isDiscoveringLanServer: Boolean = false,
    onDiscoverLanServer: (() -> Unit)? = null,
    onSaveTunnelUri: ((String) -> Unit)? = null,
    updateManager: AppUpdateManager = remember { AppUpdateManager() },
    musicStatsDb: MusicStatsDb? = null,
    statsSyncManager: StatsSyncManager? = null,
    statsBackupManager: StatsBackupManager? = null,
    omdbCacheDb: OmdbMetadataCacheDb? = null,
    omdbClient: OmdbClient? = null,
    onSyncNow: (() -> Unit)? = null,
    session: AuthSession? = null,
    onOpenAccount: (() -> Unit)? = null
) {
    val prefs by preferencesStore.preferences.collectAsState()
    val accent = AaxionTheme.accent
    val cachedOmdbMap = omdbCacheDb?.cachedItems?.collectAsState()?.value.orEmpty()
    val serverImdbStatus = omdbClient?.serverStatus?.collectAsState()?.value ?: ServerImdbStatus.UNKNOWN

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

        // Account quick entry card
        if (session != null && onOpenAccount != null) {
            val avatarUrl = resolveUserMediaUrl(session.serverUri, session.avatarUrl, session.accessToken)
            ActionSectionCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerHand()
                        .clickable(onClick = onOpenAccount)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Surface2)
                                .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarUrl.isNotBlank()) {
                                RemoteImage(
                                    url = avatarUrl,
                                    contentDescription = session.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    placeholder = {
                                        Icon(Icons.Default.Person, null, tint = accent, modifier = Modifier.size(22.dp))
                                    }
                                )
                            } else {
                                Icon(Icons.Default.Person, null, tint = accent, modifier = Modifier.size(22.dp))
                            }
                        }
                        Column {
                            Text(
                                text = session.displayName.ifBlank { session.username.ifBlank { "Account" } },
                                color = TextPrimary,
                                fontSize = 14.5.sp,
                                fontFamily = ModernSans,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (session.username.isNotBlank()) "@${session.username} • Profile, avatars, devices & sessions" else "Manage profile, avatars, devices & sessions",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                fontFamily = JetBrainsMono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccountBadgePill(
                            text = session.role.uppercase(),
                            color = if (session.isAdmin) AccentAmber else accent
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open Account",
                            tint = TextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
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
                        ActionCardDivider()
                        AboutUpdaterSection(
                            updateManager = updateManager,
                            accentColor = accent
                        )
                    }
                }

                if (musicStatsDb != null) {
                    PlaybackTelemetryBackupCard(
                        musicStatsDb = musicStatsDb,
                        statsSyncManager = statsSyncManager,
                        statsBackupManager = statsBackupManager,
                        onSyncNow = onSyncNow,
                        accentColor = accent
                    )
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
                        val (imdbStatusLabel, imdbStatusColor, imdbStatusDetail) = when (serverImdbStatus) {
                            ServerImdbStatus.KEY_NOT_CONFIGURED -> Triple(
                                "NO KEY",
                                AccentAmber,
                                "Set OMDB_API_KEY in the Aaxion Server environment to fetch cache misses and custom IDs."
                            )
                            ServerImdbStatus.AUTH_REQUIRED -> Triple(
                                "AUTH",
                                AaxionDanger,
                                "Full-access authentication required for /api/v1/imdb/cache."
                            )
                            ServerImdbStatus.ACTIVE -> Triple(
                                "LIVE",
                                AccentEmerald,
                                "Synced via Aaxion Server (/api/v1/imdb/cache & /cache/custom)."
                            )
                            ServerImdbStatus.ERROR -> Triple(
                                "ERROR",
                                AaxionDanger,
                                "Last server IMDb lookup failed • verify connection or OMDb quota."
                            )
                            ServerImdbStatus.UNKNOWN -> Triple(
                                "SERVER",
                                accent,
                                "Managed by Aaxion Server (/api/v1/imdb/cache & /cache/custom)."
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("IMDb / OMDb METADATA CACHE", color = TextTertiary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(imdbStatusColor.copy(alpha = 0.16f))
                                    .border(0.8.dp, imdbStatusColor.copy(alpha = 0.45f), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(imdbStatusLabel, color = imdbStatusColor, style = MonoSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            imdbStatusDetail,
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        if (omdbCacheDb != null) {
                            val uniqueImdbCount = remember(cachedOmdbMap) {
                                cachedOmdbMap.values.distinctBy { "${it.rawPath}|${it.imdbId}|${it.title}" }.size
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "$uniqueImdbCount cached entries locally",
                                    color = TextTertiary,
                                    style = MonoSmall
                                )
                                if (uniqueImdbCount > 0) {
                                    GlassTonalButton(
                                        text = "Clear Cache",
                                        icon = Icons.Default.DeleteSweep,
                                        accentColor = accent,
                                        onClick = {
                                            omdbCacheDb.clear()
                                            omdbClient?.clearLocalAttemptTracking()
                                            AaxionToast.show("Local IMDb cache cleared")
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                ActionSectionCard {
                    val offlineRecords by MusicOfflineCacheManager.instance.offlineRecords.collectAsState()
                    var artworkCacheBytes by remember { mutableStateOf(PosterCacheManager.shared.getCacheSizeBytes()) }
                    var offlineMusicBytes by remember(offlineRecords) {
                        mutableStateOf(MusicOfflineCacheManager.instance.getCacheSizeBytes())
                    }
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "OFFLINE MUSIC & ARTWORK CACHES",
                            color = TextTertiary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Offline Music: ${offlineRecords.size} track(s) • ${StringFormatters.formatFileSize(offlineMusicBytes)}",
                                color = TextSecondary,
                                style = MonoSmall
                            )
                            if (offlineRecords.isNotEmpty() || offlineMusicBytes > 0L) {
                                GlassTonalButton(
                                    text = "Clear Music",
                                    icon = Icons.Default.DeleteSweep,
                                    accentColor = accent,
                                    onClick = {
                                        MusicOfflineCacheManager.instance.clearAllOfflineCache()
                                        offlineMusicBytes = 0L
                                        AaxionToast.show("Cleared offline music cache")
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Artwork & Poster Disk Cache: ${StringFormatters.formatFileSize(artworkCacheBytes)}",
                                color = TextSecondary,
                                style = MonoSmall
                            )
                            if (artworkCacheBytes > 0L) {
                                GlassTonalButton(
                                    text = "Clear Artwork",
                                    icon = Icons.Default.DeleteSweep,
                                    accentColor = accent,
                                    onClick = {
                                        PosterCacheManager.shared.clearCache()
                                        artworkCacheBytes = 0L
                                        AaxionToast.show("Cleared artwork disk cache")
                                    }
                                )
                            }
                        }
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

@Composable
private fun AboutUpdaterSection(
    updateManager: AppUpdateManager,
    accentColor: Color
) {
    val status by updateManager.status.collectAsState()
    val updaterScope = rememberCoroutineScope()

    val (badgeText, badgeColor) = when (val s = status) {
        is AppUpdateStatus.Idle -> "v${AppConstants.VERSION_NAME}" to TextTertiary
        is AppUpdateStatus.Checking -> "CHECKING" to AccentAmber
        is AppUpdateStatus.UpToDate -> "UP TO DATE" to AccentEmerald
        is AppUpdateStatus.UpdateAvailable -> "v${s.latestVersion} READY" to AccentEmerald
        is AppUpdateStatus.Downloading -> "${(s.progressFraction * 100f).roundToInt()}%" to accentColor
        is AppUpdateStatus.ReadyToInstall -> "DOWNLOADED" to AccentEmerald
        is AppUpdateStatus.Error -> "ERROR" to AaxionDanger
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "APP UPDATER",
                color = TextTertiary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = badgeText,
                color = badgeColor,
                fontFamily = JetBrainsMono,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        when (val s = status) {
            is AppUpdateStatus.Idle -> {
                Text(
                    text = "Check GitHub Releases (${ApiEndpoints.GITHUB.OWNER}/${ApiEndpoints.GITHUB.REPO}) for newer desktop installers.",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTonalButton(
                        text = "Check for Updates",
                        icon = Icons.Default.SystemUpdateAlt,
                        accentColor = accentColor,
                        isPrimary = true,
                        onClick = { updaterScope.launch { updateManager.checkForUpdates() } }
                    )
                    GlassTonalButton(
                        text = "Releases",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = { DesktopPlatformActions.openUrl(ApiEndpoints.GITHUB.RELEASES_PAGE_URL) }
                    )
                }
            }

            is AppUpdateStatus.Checking -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Checking for updates...",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            is AppUpdateStatus.UpToDate -> {
                Text(
                    text = "AaxionDesk v${s.currentVersion} is up to date (${s.latestTag}).",
                    color = AccentEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTonalButton(
                        text = "Check Again",
                        icon = Icons.Default.Refresh,
                        accentColor = accentColor,
                        onClick = { updaterScope.launch { updateManager.checkForUpdates() } }
                    )
                    GlassTonalButton(
                        text = "Releases",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = { DesktopPlatformActions.openUrl(ApiEndpoints.GITHUB.RELEASES_PAGE_URL) }
                    )
                }
            }

            is AppUpdateStatus.UpdateAvailable -> {
                Text(
                    text = "${s.releaseName} is available (installed: v${s.currentVersion}).",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (s.releaseNotes.isNotBlank()) {
                    Text(
                        text = s.releaseNotes,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.downloadUrl.isNotBlank()) {
                        val sizeTag = s.assetSizeBytes.takeIf { it > 0L }
                            ?.let { " (${StringFormatters.formatFileSize(it)})" }
                            .orEmpty()
                        GlassTonalButton(
                            text = "Download Update$sizeTag",
                            icon = Icons.Default.Download,
                            accentColor = AccentEmerald,
                            isPrimary = true,
                            onClick = { updaterScope.launch { updateManager.downloadUpdate(s) } }
                        )
                    }
                    GlassTonalButton(
                        text = "Release Notes",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = { DesktopPlatformActions.openUrl(s.releasePageUrl) }
                    )
                }
            }

            is AppUpdateStatus.Downloading -> {
                Text(
                    text = "Downloading ${s.assetName}...",
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { s.progressFraction },
                    color = accentColor,
                    trackColor = Surface2,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(CornerRadiusPill))
                )
                val progressText = buildString {
                    append(StringFormatters.formatFileSize(s.bytesDownloaded))
                    if (s.totalBytes > 0L) {
                        append(" / ")
                        append(StringFormatters.formatFileSize(s.totalBytes))
                    }
                }
                Text(
                    text = progressText,
                    color = TextTertiary,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.5.sp
                )
            }

            is AppUpdateStatus.ReadyToInstall -> {
                Text(
                    text = "Update v${s.version} downloaded: ${s.downloadedFile.fileName}",
                    color = AccentEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTonalButton(
                        text = "Open Installer",
                        icon = Icons.Default.SystemUpdateAlt,
                        accentColor = AccentEmerald,
                        isPrimary = true,
                        onClick = {
                            if (!DesktopPlatformActions.openLocalFile(s.downloadedFile)) {
                                AaxionToast.error("Unable to open ${s.downloadedFile.fileName}")
                            }
                        }
                    )
                    GlassTonalButton(
                        text = "Open Folder",
                        icon = Icons.Default.FolderOpen,
                        onClick = {
                            val dir = s.downloadedFile.parent ?: s.downloadedFile
                            DesktopPlatformActions.openLocalFile(dir)
                        }
                    )
                }
            }

            is AppUpdateStatus.Error -> {
                Text(
                    text = s.message,
                    color = AaxionDanger,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTonalButton(
                        text = "Retry",
                        icon = Icons.Default.Refresh,
                        accentColor = accentColor,
                        onClick = { updaterScope.launch { updateManager.checkForUpdates() } }
                    )
                    GlassTonalButton(
                        text = "Releases Page",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = { DesktopPlatformActions.openUrl(s.releasePageUrl) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackTelemetryBackupCard(
    musicStatsDb: MusicStatsDb,
    statsSyncManager: StatsSyncManager?,
    statsBackupManager: StatsBackupManager?,
    onSyncNow: (() -> Unit)?,
    accentColor: Color
) {
    val summary by musicStatsDb.summary.collectAsState()
    val syncStatus = statsSyncManager?.status?.collectAsState()?.value
    val scope = rememberCoroutineScope()
    var confirmWipe by remember { mutableStateOf(false) }

    ActionSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "PLAYBACK SYNC & LOCAL BACKUPS",
                    color = TextTertiary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                val badgeText = when (syncStatus?.serverSupport) {
                    ServerSyncSupport.SUPPORTED -> "SYNC READY"
                    ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE -> "LOCAL ONLY"
                    else -> "LOCAL FIRST"
                }
                val badgeColor = when (syncStatus?.serverSupport) {
                    ServerSyncSupport.SUPPORTED -> AccentEmerald
                    ServerSyncSupport.UNSUPPORTED_PRE_UPGRADE -> AccentAmber
                    else -> accentColor
                }
                Text(
                    text = badgeText,
                    color = badgeColor,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Plays: ${summary.totalPlays} (${summary.todayPlays} today) • Listen: ${StringFormatters.formatDurationMs(summary.totalListenMs)} • Pending Sync: ${summary.unsyncedCount}",
                color = TextPrimary,
                style = MonoSmall
            )
            if (syncStatus != null) {
                Text(
                    text = syncStatus.statusNote,
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (statsSyncManager != null) {
                    GlassTonalButton(
                        text = if (syncStatus?.isSyncing == true) "Syncing..." else "Sync Now",
                        icon = Icons.Default.Refresh,
                        accentColor = accentColor,
                        isPrimary = true,
                        onClick = {
                            if (syncStatus?.isSyncing != true) {
                                if (onSyncNow != null) {
                                    onSyncNow()
                                } else {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = statsSyncManager.onLoggedIn()
                                        withContext(Dispatchers.Main) {
                                            if (ok) AaxionToast.success("Playback stats & resume synced")
                                            else AaxionToast.show("Saved locally; server sync unavailable")
                                        }
                                    }
                                }
                            }
                        }
                    )
                }

                if (statsBackupManager != null) {
                    GlassTonalButton(
                        text = "Export Backup",
                        icon = Icons.Default.Save,
                        accentColor = accentColor,
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val dialog = withContext(Dispatchers.Main) {
                                    FileDialog(null as Frame?, "Export Playback Backup", FileDialog.SAVE).apply {
                                        file = "aaxion_playback_backup.json.gz"
                                        isVisible = true
                                    }
                                }
                                val dir = dialog.directory
                                val name = dialog.file
                                if (!dir.isNullOrBlank() && !name.isNullOrBlank()) {
                                    val dest = Paths.get(dir, name)
                                    runCatching { statsBackupManager.exportBackupToFile(dest) }
                                        .onSuccess { AaxionToast.success("Backup saved to ${it.fileName}") }
                                        .onFailure { AaxionToast.error("Export failed: ${it.message}") }
                                }
                            }
                        }
                    )
                    GlassTonalButton(
                        text = "Import & Merge",
                        icon = Icons.Default.Download,
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val dialog = withContext(Dispatchers.Main) {
                                    FileDialog(null as Frame?, "Import Playback Backup", FileDialog.LOAD).apply {
                                        isVisible = true
                                    }
                                }
                                val dir = dialog.directory
                                val name = dialog.file
                                if (!dir.isNullOrBlank() && !name.isNullOrBlank()) {
                                    val src = Paths.get(dir, name)
                                    runCatching { statsBackupManager.importBackupFromFile(src) }
                                        .onSuccess { res ->
                                            AaxionToast.success("Merged ${res.musicSessionsMerged} plays & ${res.playbackItemsMerged} video states")
                                        }
                                        .onFailure { AaxionToast.error("Import failed: ${it.message}") }
                                }
                            }
                        }
                    )
                }

                GlassTonalButton(
                    text = if (confirmWipe) "Click Again to Wipe History" else "Wipe Local Stats",
                    icon = Icons.Default.DeleteSweep,
                    accentColor = AaxionDanger,
                    onClick = {
                        if (!confirmWipe) {
                            confirmWipe = true
                        } else {
                            confirmWipe = false
                            scope.launch(Dispatchers.IO) {
                                musicStatsDb.wipeAllData()
                                AaxionToast.show("Local music stats wiped")
                            }
                        }
                    }
                )
            }

            if (statsBackupManager != null) {
                val backupDir = DesktopAppPaths.dataDir.resolve("backups")
                DesktopPathRow(label = "Backups (7d rolling)", path = backupDir)
            }
        }
    }
}

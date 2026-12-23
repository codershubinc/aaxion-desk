package com.codershubinc.aaxion_desk.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.network.ServerPingStatus
import com.codershubinc.aaxion_desk.ui.components.AaxionCard
import com.codershubinc.aaxion_desk.ui.components.AaxionDynamicBrandWordmark
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.AaxionBrandIcon
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBg
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassDividerSubtle
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalBorder
import com.codershubinc.aaxion_desk.ui.theme.GlassTonalFill
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.MonoMedium
import com.codershubinc.aaxion_desk.ui.theme.MonoSmall
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextSlateLight
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary

private object LoginSpacing {
    val outerPadding = 24.dp
    val cardPadding = 24.dp
    val columnGap = 24.dp
    val leftColumnWidth = 340.dp
    val sectionGap = 16.dp
    val fieldGap = 14.dp
    val labelGap = 6.dp
    val subCardPadding = 14.dp
    val rowGap = 10.dp
    val compactGap = 8.dp
    val pillPaddingH = 10.dp
    val pillPaddingV = 8.dp
    val inputPaddingH = 12.dp
    val inputPaddingV = 11.dp
}

@Composable
fun LoginScreen(viewModel: AuthViewModel) {
    val state by viewModel.uiState.collectAsState()
    val accent = AaxionTheme.accent

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AaxionBg)
            .padding(LoginSpacing.outerPadding),
        contentAlignment = Alignment.Center
    ) {
        AaxionCard(
            modifier = Modifier
                .widthIn(max = 940.dp)
                .fillMaxWidth(),
            accent = accent,
            isHighlighted = true,
            cornerRadius = CornerRadiusCard
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(LoginSpacing.cardPadding),
                horizontalArrangement = Arrangement.spacedBy(LoginSpacing.columnGap)
            ) {
                // Left column: Branding, LAN mDNS Discovery, and Saved Servers
                Column(
                    modifier = Modifier
                        .width(LoginSpacing.leftColumnWidth)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(LoginSpacing.sectionGap)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AaxionBrandIcon(size = 46.dp, accent = accent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AaxionDynamicBrandWordmark(
                                primaryFontSize = 18.sp
                            )
                            Text(
                                text = "v${AppConstants.VERSION_NAME} • ${AppConstants.VERSION_CODENAME}",
                                color = TextTertiary,
                                style = MonoSmall
                            )
                        }
                    }

                    Text(
                        text = AppConstants.APP_TAGLINE,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontFamily = ModernSans
                    )

                    // LAN Discovery Card
                    ActionSectionCard {
                        Column(
                            modifier = Modifier.padding(LoginSpacing.subCardPadding),
                            verticalArrangement = Arrangement.spacedBy(LoginSpacing.rowGap)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Radar,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(LoginSpacing.labelGap))
                                    Text(
                                        text = "LAN DISCOVERY",
                                        color = TextTertiary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                                GlassTonalButton(
                                    text = if (state.isScanningLan) "Scanning..." else "Scan LAN",
                                    icon = Icons.Default.Refresh,
                                    accentColor = accent,
                                    onClick = { if (!state.isScanningLan) viewModel.scanLan(allowReplaceUnreachableLan = true) }
                                )
                            }

                            AnimatedVisibility(
                                visible = state.isScanningLan && state.discoveredServers.isEmpty(),
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(LoginSpacing.compactGap),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = accent
                                    )
                                    Text(
                                        text = "Listening for _aaxion._tcp.local.",
                                        color = TextSecondary,
                                        style = MonoSmall
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = !state.isScanningLan && state.discoveredServers.isEmpty(),
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Text(
                                    text = "No Aaxion servers announced on LAN yet. Enter a server URL manually or retry scan.",
                                    color = TextTertiary,
                                    fontSize = 12.sp,
                                    fontFamily = ModernSans
                                )
                            }

                            AnimatedVisibility(
                                visible = state.discoveredServers.isNotEmpty(),
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(LoginSpacing.compactGap)) {
                                    state.discoveredServers.forEach { srv ->
                                        val selected = state.serverUri.trimEnd('/') == srv.uri
                                        ServerChoiceRow(
                                            title = srv.name,
                                            subtitle = srv.uri,
                                            badge = "LAN",
                                            badgeColor = AccentEmerald,
                                            icon = Icons.Default.Wifi,
                                            selected = selected,
                                            accent = accent,
                                            onClick = { viewModel.selectServer(srv.uri) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Saved Servers Card
                    AnimatedVisibility(
                        visible = state.savedServers.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        ActionSectionCard {
                            Column(
                                modifier = Modifier.padding(LoginSpacing.subCardPadding),
                                verticalArrangement = Arrangement.spacedBy(LoginSpacing.compactGap)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = null,
                                        tint = TextSlateLight,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(LoginSpacing.labelGap))
                                    Text(
                                        text = "SAVED SERVERS",
                                        color = TextTertiary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }

                                state.savedServers.forEach { profile ->
                                    val isLan = NetworkRouting.isLocalConnection(profile.uri)
                                    val selected = state.serverUri.trimEnd('/') == profile.uri
                                    ServerChoiceRow(
                                        title = profile.name.ifBlank { profile.uri },
                                        subtitle = profile.uri,
                                        badge = if (isLan) "LAN" else "REMOTE",
                                        badgeColor = if (isLan) AccentEmerald else accent,
                                        icon = Icons.Default.Dns,
                                        selected = selected,
                                        accent = accent,
                                        onClick = { viewModel.selectServer(profile.uri) },
                                        onRemove = { viewModel.removeSavedServer(profile.uri) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Vertical hairline separator
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(420.dp)
                        .background(GlassDividerSubtle)
                )

                // Right column: Server URL + Live Ping + Credentials
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                viewModel.submitLogin()
                                true
                            } else {
                                false
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(LoginSpacing.fieldGap)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Sign in to Aaxion Server",
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontFamily = ModernSans,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Connect over LAN or a remote tunnel URL. Session tokens refresh automatically.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            fontFamily = ModernSans
                        )
                    }

                    // Server URL + Live Ping Status
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "SERVER URL",
                                color = TextTertiary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            PingBadge(
                                pingStatus = state.pingStatus,
                                isPinging = state.isPinging,
                                onPingClick = { viewModel.checkServerPing(debounceMs = 0L) }
                            )
                        }

                        GlassInputField(
                            value = state.serverUri,
                            onValueChange = viewModel::updateServerUri,
                            placeholder = "http://192.168.1.10:8080 or https://drive.example.com",
                            leadingIcon = Icons.Default.Dns,
                            accent = accent,
                            textStyle = MonoMedium.copy(color = TextPrimary)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "USERNAME",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        GlassInputField(
                            value = state.username,
                            onValueChange = viewModel::updateUsername,
                            placeholder = "Enter username",
                            leadingIcon = Icons.Default.Person,
                            accent = accent
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "PASSWORD",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        GlassInputField(
                            value = state.password,
                            onValueChange = viewModel::updatePassword,
                            placeholder = "Enter password",
                            leadingIcon = Icons.Default.Lock,
                            accent = accent,
                            visualTransformation = if (state.isPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingContent = {
                                Icon(
                                    imageVector = if (state.isPasswordVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = "Toggle password visibility",
                                    tint = TextSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .pointerHand()
                                        .clickable { viewModel.togglePasswordVisibility() }
                                )
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = !state.errorMessage.isNullOrBlank(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val errShape = RoundedCornerShape(CornerRadiusPill)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LoginSpacing.compactGap),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(errShape)
                                .background(AaxionDanger.copy(alpha = 0.12f))
                                .border(1.dp, AaxionDanger.copy(alpha = 0.35f), errShape)
                                .padding(horizontal = LoginSpacing.inputPaddingH, vertical = LoginSpacing.rowGap)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = AaxionDanger,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontFamily = ModernSans
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val btnShape = RoundedCornerShape(CornerRadiusPill)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(btnShape)
                            .background(accent.copy(alpha = if (state.isLoggingIn) 0.14f else 0.24f))
                            .border(1.dp, accent.copy(alpha = 0.6f), btnShape)
                            .pointerHand(enabled = !state.isLoggingIn)
                            .clickable(enabled = !state.isLoggingIn) { viewModel.submitLogin() }
                            .padding(vertical = 12.dp)
                    ) {
                        if (state.isLoggingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accent
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Authenticating...",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontFamily = ModernSans,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Login,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Connect & Sign In (Enter)",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontFamily = ModernSans,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerChoiceRow(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else GlassTonalFill)
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.45f) else GlassHairline,
                shape = shape
            )
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = LoginSpacing.pillPaddingH, vertical = LoginSpacing.pillPaddingV)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else TextSlateLight,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = ModernSans,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                style = MonoSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(CornerRadiusSmall))
                .background(badgeColor.copy(alpha = 0.16f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = badge,
                color = badgeColor,
                fontSize = 9.sp,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold
            )
        }
        if (onRemove != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove server",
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

@Composable
private fun PingBadge(
    pingStatus: ServerPingStatus?,
    isPinging: Boolean,
    onPingClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusSmall)
    val (dotColor, label) = when {
        isPinging -> TextSecondary to "Pinging..."
        pingStatus == null -> TextTertiary to "Ping"
        pingStatus.isReachable -> AccentEmerald to "${pingStatus.latencyMs ?: 1} ms"
        else -> AaxionDanger to (pingStatus.errorMessage ?: "Offline")
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shape)
            .background(GlassTonalFill)
            .border(1.dp, GlassTonalBorder, shape)
            .pointerHand()
            .clickable(onClick = onPingClick)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            color = dotColor,
            style = MonoSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GlassInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    accent: Color,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    textStyle: TextStyle = TextStyle(
        color = TextPrimary,
        fontSize = 13.sp,
        fontFamily = ModernSans
    ),
    trailingContent: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(1.dp, GlassHairline, shape)
            .padding(horizontal = LoginSpacing.inputPaddingH, vertical = LoginSpacing.inputPaddingV)
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = accent.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = TextTertiary,
                    style = textStyle.copy(color = TextTertiary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(accent),
                visualTransformation = visualTransformation,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}

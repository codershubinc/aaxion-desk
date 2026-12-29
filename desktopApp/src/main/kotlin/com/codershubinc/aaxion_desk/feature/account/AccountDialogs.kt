package com.codershubinc.aaxion_desk.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.model.AdminCreateUserRequest
import com.codershubinc.aaxion_desk.core.model.AdminUpdateUserRequest
import com.codershubinc.aaxion_desk.core.model.AdminUserSummaryDto
import com.codershubinc.aaxion_desk.core.model.PermissionRequestDto
import com.codershubinc.aaxion_desk.core.model.ScopeInfoDto
import com.codershubinc.aaxion_desk.core.model.UpdateMeRequest
import com.codershubinc.aaxion_desk.core.model.UserProfileDto
import com.codershubinc.aaxion_desk.platform.DesktopPlatformActions
import com.codershubinc.aaxion_desk.ui.components.GlassButton
import com.codershubinc.aaxion_desk.ui.components.GlassDialog
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object DeskAccountSpacing {
    val ScreenGap = 16.dp
    val CardPadding = 16.dp
    val RowHorizontal = 14.dp
    val RowVertical = 11.dp
    val ItemGap = 12.dp
    val CompactGap = 8.dp
    val MicroGap = 4.dp
    val AvatarHeroSize = 72.dp
    val AvatarListSize = 38.dp
    val BannerHeight = 110.dp
    val BadgeSize = 32.dp
    val BadgeIconSize = 17.dp
    val DividerIndent = 58.dp
    val InputHeight = 36.dp
    val ModalListMaxHeight = 340.dp
}

internal fun resolveUserMediaUrl(baseUrl: String, pathOrUrl: String, token: String): String {
    val raw = pathOrUrl.trim()
    if (raw.isBlank()) return ""
    val full = when {
        raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
        baseUrl.isBlank() -> return ""
        else -> "${baseUrl.trimEnd('/')}${if (raw.startsWith("/")) raw else "/$raw"}"
    }
    if (token.isBlank() || full.contains("tkn=")) return full
    val enc = runCatching { URLEncoder.encode(token, StandardCharsets.UTF_8.name()) }.getOrDefault(token)
    val sep = if (full.contains("?")) "&" else "?"
    return "$full${sep}tkn=$enc"
}

internal fun formatAccountTime(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    return runCatching {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))
    }.getOrDefault("—")
}

@Composable
internal fun AccountBadgePill(
    text: String,
    color: Color,
    showDot: Boolean = false
) {
    val shape = RoundedCornerShape(CornerRadiusSmall)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun AccountField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    accentColor: Color,
    isMono: Boolean = false,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    val shape = RoundedCornerShape(if (singleLine) CornerRadiusPill else CornerRadiusSmall)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label.uppercase(),
            color = TextTertiary,
            fontSize = 10.sp,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (singleLine) Modifier.height(DeskAccountSpacing.InputHeight)
                    else Modifier.heightIn(min = 68.dp, max = 110.dp)
                )
                .clip(shape)
                .background(Surface2)
                .border(0.8.dp, GlassHairline, shape)
                .padding(horizontal = 12.dp, vertical = if (singleLine) 0.dp else 8.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    color = TextTertiary,
                    fontSize = 12.sp,
                    fontFamily = if (isMono) JetBrainsMono else ModernSans
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = TextStyle(
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontFamily = if (isMono) JetBrainsMono else ModernSans
                ),
                cursorBrush = SolidColor(accentColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChanged(it.isFocused) }
            )
        }
    }
}

@Composable
internal fun SelectableScopePill(
    label: String,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(CornerRadiusPill)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shape)
            .background(if (selected) color.copy(alpha = 0.16f) else Surface2)
            .border(1.dp, if (selected) color.copy(alpha = 0.55f) else GlassHairline, shape)
            .pointerHand()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        if (selected) {
            Icon(Icons.Default.Check, null, tint = color, modifier = Modifier.size(12.dp))
        }
        Text(
            text = label,
            color = if (selected) TextPrimary else TextSecondary,
            fontSize = 11.sp,
            fontFamily = JetBrainsMono,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
internal fun EditProfileDialog(
    profile: UserProfileDto,
    accentColor: Color,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (UpdateMeRequest) -> Unit
) {
    var displayName by remember(profile) { mutableStateOf(profile.displayName.ifBlank { profile.username }) }
    var email by remember(profile) { mutableStateOf(profile.email) }
    var bio by remember(profile) { mutableStateOf(profile.bio) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Edit Profile",
        subtitle = "Update your display details or account password.",
        actions = {
            GlassButton(text = "Cancel", onClick = onDismiss, accentColor = accentColor)
            GlassButton(
                text = if (isSaving) "Saving..." else "Save Profile",
                isPrimary = true,
                accentColor = accentColor,
                onClick = {
                    if (!isSaving) {
                        onSave(
                            UpdateMeRequest(
                                displayName = displayName.trim(),
                                email = email.trim(),
                                bio = bio.trim(),
                                currentPassword = currentPassword.takeIf { newPassword.isNotBlank() },
                                newPassword = newPassword.takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AccountField("Display Name", displayName, { displayName = it }, "Your name", accentColor)
            AccountField("Email", email, { email = it }, "name@example.com", accentColor, isMono = true)
            AccountField("Bio", bio, { bio = it }, "Short bio", accentColor)
            AccountField("Current Password", currentPassword, { currentPassword = it }, "Required only if changing password", accentColor, isPassword = true)
            AccountField("New Password", newPassword, { newPassword = it }, "Leave blank to keep current", accentColor, isPassword = true)
        }
    }
}

@Composable
internal fun UserImageEditDialog(
    title: String,
    subtitle: String,
    currentImageUrl: String,
    isCircular: Boolean,
    accentColor: Color,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPickFile: (File) -> Unit,
    onSaveUrl: (String) -> Unit,
    onDelete: () -> Unit
) {
    var urlInput by remember { mutableStateOf("") }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        subtitle = subtitle,
        actions = {
            if (currentImageUrl.isNotBlank()) {
                GlassTonalButton(
                    text = "Remove",
                    icon = Icons.Default.Delete,
                    accentColor = AaxionDanger,
                    onClick = { if (!isBusy) onDelete() }
                )
            }
            GlassButton(text = "Close", onClick = onDismiss, accentColor = accentColor)
            GlassButton(
                text = if (isBusy) "Saving..." else "Use URL",
                isPrimary = true,
                accentColor = accentColor,
                onClick = {
                    if (!isBusy && urlInput.trim().isNotBlank()) onSaveUrl(urlInput.trim())
                }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCircular) 118.dp else 124.dp),
            contentAlignment = Alignment.Center
        ) {
            val shape = if (isCircular) CircleShape else RoundedCornerShape(CornerRadiusMedium)
            Box(
                modifier = Modifier
                    .then(
                        if (isCircular) Modifier.size(106.dp)
                        else Modifier.fillMaxWidth().height(114.dp)
                    )
                    .clip(shape)
                    .background(Surface2)
                    .border(1.dp, GlassHairline, shape),
                contentAlignment = Alignment.Center
            ) {
                if (currentImageUrl.isNotBlank()) {
                    RemoteImage(
                        url = currentImageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        placeholder = {
                            Icon(Icons.Default.Image, null, tint = TextTertiary, modifier = Modifier.size(28.dp))
                        }
                    )
                } else {
                    Icon(Icons.Default.Image, null, tint = TextTertiary, modifier = Modifier.size(28.dp))
                }
            }
        }

        GlassTonalButton(
            text = if (isBusy) "Uploading..." else "Choose Image File...",
            icon = Icons.Default.Upload,
            accentColor = accentColor,
            isPrimary = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (isBusy) return@GlassTonalButton
                val chosen = DesktopPlatformActions.pickImageFile()
                if (chosen != null) onPickFile(chosen)
            }
        )

        AccountField(
            label = "Or Image URL",
            value = urlInput,
            onValueChange = { urlInput = it },
            placeholder = "https://example.com/avatar.jpg",
            accentColor = accentColor,
            isMono = true
        )
    }
}

@Composable
internal fun RenameDeviceDialog(
    initialName: String,
    accentColor: Color,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Rename Device",
        subtitle = "Set a friendly name for this registered device.",
        actions = {
            GlassButton(text = "Cancel", onClick = onDismiss, accentColor = accentColor)
            GlassButton(
                text = if (isSaving) "Saving..." else "Save",
                isPrimary = true,
                accentColor = accentColor,
                onClick = { if (!isSaving && name.trim().isNotBlank()) onSave(name.trim()) }
            )
        }
    ) {
        AccountField("Device Name", name, { name = it }, "Workstation", accentColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminUserFormDialog(
    editingUser: AdminUserSummaryDto?,
    catalog: List<ScopeInfoDto>,
    accentColor: Color,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onEditAvatar: ((AdminUserSummaryDto) -> Unit)? = null,
    onCreate: (AdminCreateUserRequest) -> Unit,
    onUpdate: (Long, AdminUpdateUserRequest) -> Unit
) {
    val isCreate = editingUser == null
    var username by remember(editingUser) { mutableStateOf(editingUser?.username.orEmpty()) }
    var displayName by remember(editingUser) { mutableStateOf(editingUser?.displayName.orEmpty()) }
    var email by remember(editingUser) { mutableStateOf(editingUser?.email.orEmpty()) }
    var bio by remember(editingUser) { mutableStateOf(editingUser?.bio.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var role by remember(editingUser) { mutableStateOf(editingUser?.role ?: "user") }
    var status by remember(editingUser) { mutableStateOf(editingUser?.status ?: "active") }
    var maxDevices by remember(editingUser) { mutableStateOf((editingUser?.maxDevices ?: 10).toString()) }
    var rootPath by remember(editingUser) { mutableStateOf(editingUser?.rootPath.orEmpty()) }
    var allowedPathsText by remember(editingUser) { mutableStateOf(editingUser?.allowedPaths?.joinToString("\n").orEmpty()) }
    var selectedScopes by remember(editingUser) {
        mutableStateOf(
            if (editingUser != null) editingUser.scopes.toSet()
            else setOf("READ_MEDIA", "READ_FILES", "READ_SHARE", "READ_STATS", "WRITE_STATS")
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isCreate) "Create User" else "Edit @${editingUser?.username}",
        actions = {
            if (editingUser != null && onEditAvatar != null) {
                GlassTonalButton(
                    text = "Avatar",
                    icon = Icons.Default.Image,
                    accentColor = accentColor,
                    onClick = { onEditAvatar(editingUser) }
                )
            }
            GlassButton(text = "Cancel", onClick = onDismiss, accentColor = accentColor)
            GlassButton(
                text = if (isSaving) "Saving..." else if (isCreate) "Create" else "Save",
                isPrimary = true,
                accentColor = accentColor,
                onClick = {
                    if (isSaving) return@GlassButton
                    if (isCreate && (username.trim().isBlank() || password.isBlank())) return@GlassButton
                    val md = maxDevices.toIntOrNull() ?: when (role) {
                        "admin" -> 0
                        "guest" -> 3
                        else -> 10
                    }
                    val scopeList = if (role == "admin") listOf("*") else selectedScopes.toList()
                    val allowedPathsList = if (role == "admin") {
                        emptyList()
                    } else {
                        allowedPathsText.lines().map { it.trim() }.filter { it.isNotBlank() }
                    }
                    if (isCreate) {
                        onCreate(
                            AdminCreateUserRequest(
                                username = username.trim(),
                                password = password,
                                displayName = displayName.trim(),
                                email = email.trim(),
                                bio = bio.trim(),
                                role = role,
                                status = status,
                                scopes = scopeList,
                                rootPath = rootPath.trim(),
                                allowedPaths = allowedPathsList,
                                maxDevices = md
                            )
                        )
                    } else {
                        onUpdate(
                            editingUser!!.id,
                            AdminUpdateUserRequest(
                                displayName = displayName.trim(),
                                email = email.trim(),
                                bio = bio.trim(),
                                role = role,
                                status = status,
                                isActive = status == "active",
                                scopes = scopeList,
                                rootPath = rootPath.trim(),
                                allowedPaths = allowedPathsList,
                                maxDevices = md,
                                newPassword = password.takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = DeskAccountSpacing.ModalListMaxHeight)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (isCreate) {
                AccountField("Username", username, { username = it }, "alice", accentColor, isMono = true)
            }
            AccountField("Display Name", displayName, { displayName = it }, "Alice", accentColor)
            AccountField("Email", email, { email = it }, "alice@example.com", accentColor, isMono = true)
            AccountField("Bio", bio, { bio = it }, "Short bio", accentColor)
            AccountField(
                label = if (isCreate) "Password" else "Reset Password (optional)",
                value = password,
                onValueChange = { password = it },
                placeholder = "••••••••",
                accentColor = accentColor,
                isPassword = true
            )
            AccountField("Root Path", rootPath, { rootPath = it }, "Blank = default", accentColor, isMono = true)
            if (role != "admin") {
                AccountField(
                    label = if (role == "guest") "Allowed Directories (required for guests)" else "Allowed Directories (one per line)",
                    value = allowedPathsText,
                    onValueChange = { allowedPathsText = it },
                    placeholder = "/run/media/swap/HDD/Music\n/home/swap/Shared",
                    accentColor = accentColor,
                    isMono = true,
                    singleLine = false
                )
                if (role == "guest") {
                    Text(
                        "Guests can only access directories listed above (no default system roots).",
                        color = TextTertiary,
                        fontSize = 10.5.sp
                    )
                }
            }
            AccountField("Max Devices", maxDevices, { maxDevices = it.filter(Char::isDigit) }, "0 = unlimited", accentColor, isMono = true)

            Text("ROLE", color = TextTertiary, fontSize = 10.sp, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectableScopePill("USER", role == "user", accentColor) { role = "user" }
                SelectableScopePill("GUEST", role == "guest", TextSecondary) {
                    role = "guest"
                    if (isCreate) {
                        selectedScopes = setOf("READ_MEDIA", "READ_FILES")
                        if (maxDevices == "10") maxDevices = "3"
                    }
                }
                SelectableScopePill("ADMIN", role == "admin", AccentAmber) { role = "admin" }
            }

            Text("STATUS", color = TextTertiary, fontSize = 10.sp, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("active" to AccentEmerald, "pending" to AccentAmber, "suspended" to AaxionDanger).forEach { (st, color) ->
                    SelectableScopePill(st.uppercase(), status == st, color) { status = st }
                }
            }

            if (role != "admin") {
                Text("SCOPES", color = TextTertiary, fontSize = 10.sp, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                catalog.filter { !it.adminOnly }.forEach { sc ->
                    val checked = sc.scope in selectedScopes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CornerRadiusSmall))
                            .pointerHand()
                            .clickable {
                                selectedScopes = if (checked) selectedScopes - sc.scope else selectedScopes + sc.scope
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                selectedScopes = if (on) selectedScopes + sc.scope else selectedScopes - sc.scope
                            },
                            colors = CheckboxDefaults.colors(checkedColor = accentColor, uncheckedColor = TextTertiary)
                        )
                        Column {
                            Text(sc.scope, color = TextPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMono, fontWeight = FontWeight.SemiBold)
                            Text(sc.description, color = TextTertiary, fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminReviewRequestDialog(
    req: PermissionRequestDto,
    approve: Boolean,
    accentColor: Color,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (approvedScopes: List<String>, reviewNote: String) -> Unit
) {
    var note by remember { mutableStateOf("") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (approve) "Approve Request" else "Reject Request",
        subtitle = "${req.displayName.ifBlank { req.username }} • ${req.requestedScopes.joinToString(", ")}",
        actions = {
            GlassButton(text = "Cancel", onClick = onDismiss, accentColor = accentColor)
            GlassButton(
                text = if (isSaving) "Saving..." else if (approve) "Approve" else "Reject",
                isPrimary = true,
                accentColor = if (approve) AccentEmerald else AaxionDanger,
                onClick = { if (!isSaving) onConfirm(req.requestedScopes, note.trim()) }
            )
        }
    ) {
        if (req.reason.isNotBlank()) {
            Text("Reason: ${req.reason}", color = TextSecondary, fontSize = 12.sp)
        }
        AccountField("Review Note (optional)", note, { note = it }, "Optional message", accentColor)
    }
}

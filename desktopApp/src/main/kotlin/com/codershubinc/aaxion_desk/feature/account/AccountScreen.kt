package com.codershubinc.aaxion_desk.feature.account

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.data.AuthSession
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.model.AccessibleDirsResponse
import com.codershubinc.aaxion_desk.core.model.AdminReviewRequestBody
import com.codershubinc.aaxion_desk.core.model.AdminUserSummaryDto
import com.codershubinc.aaxion_desk.core.model.NotificationDto
import com.codershubinc.aaxion_desk.core.model.PermissionRequestBody
import com.codershubinc.aaxion_desk.core.model.PermissionRequestDto
import com.codershubinc.aaxion_desk.core.model.RenameDeviceRequest
import com.codershubinc.aaxion_desk.core.model.ScopeInfoDto
import com.codershubinc.aaxion_desk.core.model.UserDeviceDto
import com.codershubinc.aaxion_desk.core.model.UserProfileDto
import com.codershubinc.aaxion_desk.core.model.UserSessionDto
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.ui.components.AaxionToast
import com.codershubinc.aaxion_desk.ui.components.ActionCardDivider
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.components.GlassPillIconButton
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.SectionHeader
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusSmall
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.nio.file.Files

private fun extractServerErrorMessage(res: retrofit2.Response<*>, fallback: String): String =
    com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter.formatRetrofitError(
        response = res,
        fallbackMessage = fallback
    )

private data class DeskAccountState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val profile: UserProfileDto? = null,
    val effectiveScopes: List<String> = emptyList(),
    val devices: List<UserDeviceDto> = emptyList(),
    val sessions: List<UserSessionDto> = emptyList(),
    val catalog: List<ScopeInfoDto> = emptyList(),
    val myRequests: List<PermissionRequestDto> = emptyList(),
    val notifications: List<NotificationDto> = emptyList(),
    val unreadCount: Int = 0,
    val adminUsers: List<AdminUserSummaryDto> = emptyList(),
    val adminRequests: List<PermissionRequestDto> = emptyList(),
    val accessibleDirs: AccessibleDirsResponse? = null
)

private data class DeskMediaTarget(
    val userId: Long,
    val kind: String,
    val currentUrl: String,
    val label: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(
    session: AuthSession,
    tokenManager: TokenManager,
    onTypingFocusChanged: (Boolean) -> Unit = {}
) {
    val accent = AaxionTheme.accent
    val scope = rememberCoroutineScope()
    val serverUri = session.serverUri
    val bearer = "Bearer ${session.accessToken}"

    var ui by remember { mutableStateOf(DeskAccountState()) }
    var isMutating by remember { mutableStateOf(false) }

    var showEditProfile by remember { mutableStateOf(false) }
    var mediaTarget by remember { mutableStateOf<DeskMediaTarget?>(null) }
    var renameDeviceTarget by remember { mutableStateOf<UserDeviceDto?>(null) }
    var selectedReqScopes by remember { mutableStateOf(setOf<String>()) }
    var reqReason by remember { mutableStateOf("") }

    var showCreateUser by remember { mutableStateOf(false) }
    var editingAdminUser by remember { mutableStateOf<AdminUserSummaryDto?>(null) }
    var reviewingReq by remember { mutableStateOf<Pair<PermissionRequestDto, Boolean>?>(null) }
    var sessionsExpanded by remember { mutableStateOf(false) }

    val anyModalOpen = showEditProfile || mediaTarget != null || renameDeviceTarget != null ||
        showCreateUser || editingAdminUser != null || reviewingReq != null
    LaunchedEffect(anyModalOpen) {
        if (anyModalOpen) onTypingFocusChanged(true) else onTypingFocusChanged(false)
    }

    fun loadAll(showSpinner: Boolean = false) {
        scope.launch {
            if (showSpinner) ui = ui.copy(isLoading = true, error = null)
            try {
                val next = withContext(Dispatchers.IO) {
                    val api = AaxionRetrofitFactory.getApiService(serverUri)
                    coroutineScope {
                        val meDef = async { api.getMe(bearer) }
                        val devDef = async { api.getDevices(bearer) }
                        val sessDef = async { api.getSessions(bearer) }
                        val catDef = async { api.getPermissionsCatalog(bearer) }
                        val reqDef = async { api.getMyPermissionRequests(bearer) }
                        val notifDef = async { api.getNotifications(bearer) }
                        val dirsDef = async { runCatching { api.getAccessibleDirs(bearer).body() }.getOrNull() }

                        val meRes = meDef.await()
                        val meBody = meRes.body()
                        val user = meBody?.user
                        val effScopes = meBody?.effectiveScopes?.ifEmpty { user?.scopes.orEmpty() }.orEmpty()
                        if (meRes.isSuccessful && user != null) {
                            tokenManager.updateUserProfile(
                                userId = user.id,
                                username = user.username,
                                displayName = user.displayName,
                                role = user.role,
                                scopes = effScopes,
                                avatarUrl = user.avatarUrl,
                                artworkUrl = user.artworkUrl,
                                sessionId = meBody.session?.id.orEmpty(),
                                email = user.email,
                                bio = user.bio
                            )
                        }
                        val isAdmin = user?.role.equals("admin", ignoreCase = true) ||
                            "*" in effScopes || "SYSTEM_ADMIN" in effScopes

                        val adminUsers = if (isAdmin) {
                            runCatching { api.getAdminUsers(bearer).body()?.users.orEmpty() }.getOrDefault(emptyList())
                        } else emptyList()
                        val adminReqs = if (isAdmin) {
                            runCatching { api.getAdminPermissionRequests(null, bearer).body()?.requests.orEmpty() }.getOrDefault(emptyList())
                        } else emptyList()

                        val notifBody = notifDef.await().body()
                        DeskAccountState(
                            isLoading = false,
                            error = if (!meRes.isSuccessful) extractServerErrorMessage(meRes, "Unable to load account.") else null,
                            profile = user,
                            effectiveScopes = effScopes,
                            devices = devDef.await().body()?.devices.orEmpty(),
                            sessions = sessDef.await().body()?.sessions.orEmpty(),
                            catalog = catDef.await().body()?.scopes.orEmpty(),
                            myRequests = reqDef.await().body()?.requests.orEmpty(),
                            notifications = notifBody?.notifications.orEmpty(),
                            unreadCount = notifBody?.unreadCount ?: meBody?.unreadNotificationCount ?: 0,
                            adminUsers = adminUsers,
                            adminRequests = adminReqs,
                            accessibleDirs = dirsDef.await()
                        )
                    }
                }
                ui = next
            } catch (e: Exception) {
                ui = ui.copy(isLoading = false, error = e.message ?: "Failed to load account.")
            }
        }
    }

    LaunchedEffect(serverUri, session.accessToken) {
        loadAll(showSpinner = ui.profile == null)
    }

    fun uploadUserImageFile(target: DeskMediaTarget, file: File) {
        scope.launch {
            isMutating = true
            try {
                val res = withContext(Dispatchers.IO) {
                    val mime = runCatching { Files.probeContentType(file.toPath()) }.getOrNull() ?: "image/jpeg"
                    val part = MultipartBody.Part.createFormData(
                        "file",
                        file.name,
                        file.asRequestBody(mime.toMediaTypeOrNull())
                    )
                    AaxionRetrofitFactory.getApiService(serverUri)
                        .uploadUserMediaMultipart(target.userId, target.kind, part, bearer)
                }
                if (res.isSuccessful) {
                    val nextUrl = res.body()?.url.orEmpty()
                    if (target.userId == ui.profile?.id && nextUrl.isNotBlank()) {
                        tokenManager.updateUserMediaUrl(target.kind, nextUrl)
                    }
                    AaxionToast.success("${target.label} updated")
                    mediaTarget = null
                    loadAll(false)
                } else AaxionToast.error(extractServerErrorMessage(res, "Upload failed"))
            } catch (e: Exception) {
                AaxionToast.error(e.message ?: "Upload failed")
            } finally {
                isMutating = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(DeskAccountSpacing.ScreenGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Account & Access",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Profile, avatars, scopes, registered devices, sessions, and approvals",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )
            }
            GlassTonalButton(
                text = "Refresh",
                icon = Icons.Default.Refresh,
                accentColor = accent,
                onClick = { loadAll(false) }
            )
        }

        val profile = ui.profile
        if (ui.isLoading && profile == null) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = accent, strokeWidth = 2.dp)
            }
        } else if (ui.error != null && profile == null) {
            ActionSectionCard {
                Column(
                    modifier = Modifier.padding(DeskAccountSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(ui.error.orEmpty(), color = AaxionDanger, fontSize = 13.sp)
                    GlassTonalButton("Retry", onClick = { loadAll(true) }, icon = Icons.Default.Refresh, accentColor = accent, isPrimary = true)
                }
            }
        } else if (profile != null) {
            val effScopes = ui.effectiveScopes.ifEmpty { profile.scopes }
            val isAdmin = profile.role.equals("admin", ignoreCase = true) ||
                "*" in effScopes || "SYSTEM_ADMIN" in effScopes
            val avatarFullUrl = resolveUserMediaUrl(serverUri, profile.avatarUrl, session.accessToken)
            val artworkFullUrl = resolveUserMediaUrl(serverUri, profile.artworkUrl, session.accessToken)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DeskAccountSpacing.ScreenGap),
                verticalAlignment = Alignment.Top
            ) {
                // LEFT COLUMN: Profile Hero, Notifications, Accessible Directories, Scopes
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DeskAccountSpacing.ScreenGap)
                ) {
                    ActionSectionCard {
                        if (artworkFullUrl.isNotBlank()) {
                            RemoteImage(
                                url = artworkFullUrl,
                                contentDescription = "Cover artwork",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(DeskAccountSpacing.BannerHeight)
                            )
                        }
                        Column(
                            modifier = Modifier.padding(DeskAccountSpacing.CardPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(DeskAccountSpacing.AvatarHeroSize)
                                        .pointerHand()
                                        .clickable {
                                            mediaTarget = DeskMediaTarget(profile.id, "avatar", avatarFullUrl, "Avatar")
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(Surface2)
                                            .border(1.5.dp, accent.copy(alpha = 0.55f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (avatarFullUrl.isNotBlank()) {
                                            RemoteImage(
                                                url = avatarFullUrl,
                                                contentDescription = profile.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                                placeholder = {
                                                    Text(
                                                        (profile.displayName.ifBlank { profile.username }).take(1).uppercase(),
                                                        color = TextPrimary,
                                                        fontSize = 24.sp,
                                                        fontFamily = JetBrainsMono,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            )
                                        } else {
                                            Text(
                                                (profile.displayName.ifBlank { profile.username }).take(1).uppercase(),
                                                color = TextPrimary,
                                                fontSize = 24.sp,
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.CameraAlt, null, tint = TextPrimary, modifier = Modifier.size(12.dp))
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = profile.displayName.ifBlank { profile.username },
                                        color = TextPrimary,
                                        fontSize = 18.sp,
                                        fontFamily = ModernSans,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${profile.username}${if (profile.email.isNotBlank()) " · ${profile.email}" else ""}",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontFamily = JetBrainsMono,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        AccountBadgePill(profile.role.uppercase(), if (isAdmin) AccentAmber else accent)
                                        AccountBadgePill(profile.status.uppercase(), if (profile.isActive) AccentEmerald else AaxionDanger)
                                    }
                                }
                            }

                            if (profile.bio.isNotBlank()) {
                                Text(profile.bio, color = TextSecondary, fontSize = 12.5.sp)
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassTonalButton(
                                    text = "Edit Profile",
                                    icon = Icons.Default.Edit,
                                    accentColor = accent,
                                    isPrimary = true,
                                    onClick = { showEditProfile = true }
                                )
                                GlassTonalButton(
                                    text = "Edit Avatar",
                                    icon = Icons.Default.CameraAlt,
                                    accentColor = accent,
                                    onClick = { mediaTarget = DeskMediaTarget(profile.id, "avatar", avatarFullUrl, "Avatar") }
                                )
                                GlassTonalButton(
                                    text = "Cover Art",
                                    icon = Icons.Default.Image,
                                    accentColor = accent,
                                    onClick = { mediaTarget = DeskMediaTarget(profile.id, "artwork", artworkFullUrl, "Cover Artwork") }
                                )
                            }
                        }
                    }

                    // Notifications
                    ActionSectionCard {
                        Column(
                            modifier = Modifier.padding(DeskAccountSpacing.CardPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SectionHeader(
                                title = if (ui.unreadCount > 0) "Notifications (${ui.unreadCount} unread)" else "Notifications",
                                trailing = {
                                    if (ui.unreadCount > 0) {
                                        GlassTonalButton(
                                            text = "Mark All Read",
                                            icon = Icons.Default.DoneAll,
                                            accentColor = accent,
                                            onClick = {
                                                scope.launch {
                                                    val res = withContext(Dispatchers.IO) {
                                                        AaxionRetrofitFactory.getApiService(serverUri).markAllNotificationsRead(bearer)
                                                    }
                                                    if (res.isSuccessful) loadAll(false)
                                                }
                                            }
                                        )
                                    }
                                }
                            )
                            if (ui.notifications.isEmpty()) {
                                Text("You're all caught up.", color = TextTertiary, fontSize = 12.sp)
                            } else {
                                ui.notifications.take(15).forEachIndexed { idx, n ->
                                    if (idx > 0) ActionCardDivider(startIndent = 44.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(CornerRadiusSmall))
                                            .pointerHand(!n.isRead)
                                            .clickable {
                                                if (!n.isRead) {
                                                    scope.launch {
                                                        withContext(Dispatchers.IO) {
                                                            AaxionRetrofitFactory.getApiService(serverUri).markNotificationRead(n.id, bearer)
                                                        }
                                                        loadAll(false)
                                                    }
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(DeskAccountSpacing.BadgeSize)
                                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                                .background((if (!n.isRead) accent else TextTertiary).copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Notifications,
                                                null,
                                                tint = if (!n.isRead) accent else TextTertiary,
                                                modifier = Modifier.size(DeskAccountSpacing.BadgeIconSize)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                n.title,
                                                color = if (!n.isRead) TextPrimary else TextSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (!n.isRead) FontWeight.Bold else FontWeight.Medium
                                            )
                                            Text(
                                                "${n.message} · ${formatAccountTime(n.createdAtMs)}",
                                                color = TextTertiary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (!n.isRead) {
                                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accent))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Accessible Directories
                    ui.accessibleDirs?.let { dirInfo ->
                        ActionSectionCard {
                            Column(
                                modifier = Modifier.padding(DeskAccountSpacing.CardPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeader(
                                    title = "Accessible Directories",
                                    trailing = {
                                        AccountBadgePill(
                                            when {
                                                !dirInfo.canReadFiles -> "NO READ_FILES"
                                                dirInfo.restricted -> "RESTRICTED"
                                                else -> "DEFAULT ROOTS"
                                            },
                                            when {
                                                !dirInfo.canReadFiles -> AaxionDanger
                                                dirInfo.restricted -> AccentAmber
                                                else -> AccentEmerald
                                            }
                                        )
                                    }
                                )
                                when {
                                    !dirInfo.canReadFiles -> {
                                        Text(
                                            "You don't have permission to browse directories.",
                                            color = TextTertiary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    dirInfo.directories.isEmpty() -> {
                                        Text(
                                            "No accessible directories configured.",
                                            color = TextTertiary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    else -> {
                                        dirInfo.directories.forEachIndexed { idx, d ->
                                            if (idx > 0) ActionCardDivider(startIndent = 0.dp)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        d.name.ifBlank { d.path },
                                                        color = TextPrimary,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        d.path,
                                                        color = TextTertiary,
                                                        fontSize = 10.5.sp,
                                                        fontFamily = JetBrainsMono,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (!d.exists) AccountBadgePill("MISSING", AaxionDanger)
                                                    if (d.canRead) AccountBadgePill("READ", accent)
                                                    if (d.canWrite) AccountBadgePill("WRITE", AccentEmerald)
                                                    if (d.canReadHidden) AccountBadgePill("HIDDEN", AccentAmber)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Permissions & Scopes
                    ActionSectionCard {
                        Column(
                            modifier = Modifier.padding(DeskAccountSpacing.CardPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(
                                title = "Permissions & Scopes",
                                trailing = {
                                    AccountBadgePill("${effScopes.size} ACTIVE", accent)
                                }
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                effScopes.forEach { s ->
                                    AccountBadgePill(if (s == "*") "ALL (*)" else s, AccentEmerald)
                                }
                            }

                            if (!isAdmin) {
                                val requestable = ui.catalog.filter { !it.adminOnly && it.scope !in effScopes }
                                if (requestable.isNotEmpty()) {
                                    ActionCardDivider(startIndent = 0.dp)
                                    Text("Request Additional Scopes", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    requestable.forEach { sc ->
                                        val checked = sc.scope in selectedReqScopes
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(CornerRadiusSmall))
                                                .pointerHand()
                                                .clickable {
                                                    selectedReqScopes = if (checked) selectedReqScopes - sc.scope else selectedReqScopes + sc.scope
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { on ->
                                                    selectedReqScopes = if (on) selectedReqScopes + sc.scope else selectedReqScopes - sc.scope
                                                },
                                                colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = TextTertiary)
                                            )
                                            Column {
                                                Text(sc.scope, color = TextPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMono, fontWeight = FontWeight.SemiBold)
                                                Text(sc.description, color = TextTertiary, fontSize = 10.5.sp)
                                            }
                                        }
                                    }
                                    AccountField(
                                        label = "Reason (optional)",
                                        value = reqReason,
                                        onValueChange = { reqReason = it },
                                        placeholder = "Why do you need these scopes?",
                                        accentColor = accent,
                                        onFocusChanged = onTypingFocusChanged
                                    )
                                    GlassTonalButton(
                                        text = "Request Admin Approval",
                                        icon = Icons.Default.Shield,
                                        accentColor = accent,
                                        isPrimary = true,
                                        onClick = {
                                            if (selectedReqScopes.isEmpty()) {
                                                AaxionToast.warning("Select at least one permission scope")
                                                return@GlassTonalButton
                                            }
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    AaxionRetrofitFactory.getApiService(serverUri)
                                                        .requestPermission(PermissionRequestBody(selectedReqScopes.toList(), reqReason.trim()), bearer)
                                                }
                                                if (res.isSuccessful) {
                                                    selectedReqScopes = emptySet()
                                                    reqReason = ""
                                                    AaxionToast.success("Permission request submitted")
                                                    loadAll(false)
                                                } else AaxionToast.error(extractServerErrorMessage(res, "Request failed"))
                                            }
                                        }
                                    )
                                }

                                if (ui.myRequests.isNotEmpty()) {
                                    ActionCardDivider(startIndent = 0.dp)
                                    ui.myRequests.forEach { r ->
                                        val color = when (r.status) {
                                            "approved" -> AccentEmerald
                                            "rejected" -> AaxionDanger
                                            else -> AccentAmber
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(r.requestedScopes.joinToString(", "), color = TextPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMono)
                                                Text(
                                                    "${formatAccountTime(r.createdAtMs)}${if (r.reviewNote.isNotBlank()) " · ${r.reviewNote}" else ""}",
                                                    color = TextTertiary,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                AccountBadgePill(r.status.uppercase(), color)
                                                if (r.status == "pending") {
                                                    GlassPillIconButton(
                                                        icon = Icons.Default.Close,
                                                        contentDescription = "Cancel request",
                                                        size = 28.dp,
                                                        iconSize = 14.dp,
                                                        tint = TextSecondary,
                                                        onClick = {
                                                            scope.launch {
                                                                val res = withContext(Dispatchers.IO) {
                                                                    AaxionRetrofitFactory.getApiService(serverUri).cancelPermissionRequest(r.id, bearer)
                                                                }
                                                                if (res.isSuccessful) loadAll(false)
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // RIGHT COLUMN: Users/Approvals, Registered Devices, Active Sessions (collapsible, last)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DeskAccountSpacing.ScreenGap)
                ) {
                    // Admin: Pending Approvals & Users Directory (top of right column)
                    if (isAdmin) {
                        val pendingReqs = ui.adminRequests.filter { it.status == "pending" }
                        if (pendingReqs.isNotEmpty()) {
                            ActionSectionCard {
                                Column(modifier = Modifier.padding(DeskAccountSpacing.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(
                                        title = "Pending Approvals",
                                        trailing = { AccountBadgePill("${pendingReqs.size}", AccentAmber) }
                                    )
                                    pendingReqs.forEachIndexed { idx, r ->
                                        if (idx > 0) ActionCardDivider(startIndent = 0.dp)
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                "${r.displayName.ifBlank { r.username }} (@${r.username})",
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "Requested: ${r.requestedScopes.joinToString(", ")}${if (r.reason.isNotBlank()) " — ${r.reason}" else ""}",
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                fontFamily = JetBrainsMono
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                GlassTonalButton("Approve", icon = Icons.Default.Check, accentColor = AccentEmerald, isPrimary = true, onClick = { reviewingReq = r to true })
                                                GlassTonalButton("Reject", icon = Icons.Default.Close, accentColor = AaxionDanger, onClick = { reviewingReq = r to false })
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ActionSectionCard {
                            Column(modifier = Modifier.padding(DeskAccountSpacing.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Users (${ui.adminUsers.size})",
                                    trailing = {
                                        GlassTonalButton(
                                            text = "New User",
                                            icon = Icons.Default.Add,
                                            accentColor = accent,
                                            isPrimary = true,
                                            onClick = { showCreateUser = true }
                                        )
                                    }
                                )
                                ui.adminUsers.forEachIndexed { idx, u ->
                                    if (idx > 0) ActionCardDivider(startIndent = 48.dp)
                                    val uAvatarUrl = resolveUserMediaUrl(serverUri, u.avatarUrl, session.accessToken)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(CornerRadiusSmall))
                                            .pointerHand()
                                            .clickable { editingAdminUser = u }
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(DeskAccountSpacing.AvatarListSize)
                                                    .clip(CircleShape)
                                                    .background(Surface2)
                                                    .border(0.75.dp, GlassHairline, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (uAvatarUrl.isNotBlank()) {
                                                    RemoteImage(
                                                        url = uAvatarUrl,
                                                        contentDescription = u.displayName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                        placeholder = {
                                                            Icon(Icons.Default.Person, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                                                        }
                                                    )
                                                } else {
                                                    Icon(Icons.Default.Person, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Column {
                                                Text(
                                                    u.displayName.ifBlank { u.username },
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val dirNote = when {
                                                    u.role == "admin" -> "all dirs"
                                                    u.rootPath.isNotBlank() || u.allowedPaths.isNotEmpty() -> {
                                                        val cnt = u.allowedPaths.size + if (u.rootPath.isNotBlank()) 1 else 0
                                                        "$cnt dir(s)"
                                                    }
                                                    u.role == "guest" -> "no dirs"
                                                    else -> "default dirs"
                                                }
                                                Text(
                                                    "@${u.username} · ${u.deviceCount} dev · ${u.activeSessions} sess · $dirNote · ${u.playCount} plays",
                                                    color = TextTertiary,
                                                    fontSize = 10.5.sp,
                                                    fontFamily = JetBrainsMono,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AccountBadgePill(
                                                if (u.isActive) u.role.uppercase() else u.status.uppercase(),
                                                when {
                                                    !u.isActive -> AaxionDanger
                                                    u.role == "admin" -> AccentAmber
                                                    u.role == "guest" -> TextSecondary
                                                    else -> accent
                                                }
                                            )
                                            if (u.id != profile.id) {
                                                GlassPillIconButton(
                                                    icon = Icons.Default.Delete,
                                                    contentDescription = "Delete user",
                                                    size = 28.dp,
                                                    iconSize = 14.dp,
                                                    tint = AaxionDanger,
                                                    onClick = {
                                                        scope.launch {
                                                            val res = withContext(Dispatchers.IO) {
                                                                AaxionRetrofitFactory.getApiService(serverUri).deleteAdminUser(u.id, bearer)
                                                            }
                                                            if (res.isSuccessful) {
                                                                AaxionToast.success("Deleted @${u.username}")
                                                                loadAll(false)
                                                            } else AaxionToast.error(extractServerErrorMessage(res, "Delete failed"))
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Registered Devices
                    ActionSectionCard {
                        Column(modifier = Modifier.padding(DeskAccountSpacing.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Registered Devices",
                                trailing = { AccountBadgePill("${ui.devices.size} TOTAL", accent) }
                            )
                            if (ui.devices.isEmpty()) {
                                Text("No devices registered yet.", color = TextTertiary, fontSize = 12.sp)
                            } else {
                                ui.devices.forEachIndexed { idx, d ->
                                    if (idx > 0) ActionCardDivider(startIndent = 44.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            val tint = if (d.isRevoked) AaxionDanger else accent
                                            Box(
                                                modifier = Modifier
                                                    .size(DeskAccountSpacing.BadgeSize)
                                                    .clip(RoundedCornerShape(CornerRadiusSmall))
                                                    .background(tint.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Default.Devices, null, tint = tint, modifier = Modifier.size(DeskAccountSpacing.BadgeIconSize))
                                            }
                                            Column {
                                                Text(
                                                    d.deviceName.ifBlank { d.deviceId },
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${d.platform.ifBlank { "client" }} · ${d.lastIp.ifBlank { "—" }} · ${formatAccountTime(d.lastSeenMs)}",
                                                    color = TextTertiary,
                                                    fontSize = 10.5.sp,
                                                    fontFamily = JetBrainsMono,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AccountBadgePill(
                                                if (d.isRevoked) "REVOKED" else "${d.activeSessions} SESS",
                                                if (d.isRevoked) AaxionDanger else AccentEmerald
                                            )
                                            if (!d.isRevoked) {
                                                GlassPillIconButton(
                                                    icon = Icons.Default.Edit,
                                                    contentDescription = "Rename device",
                                                    size = 28.dp,
                                                    iconSize = 14.dp,
                                                    tint = TextSecondary,
                                                    onClick = { renameDeviceTarget = d }
                                                )
                                                GlassPillIconButton(
                                                    icon = Icons.Default.Delete,
                                                    contentDescription = "Revoke device",
                                                    size = 28.dp,
                                                    iconSize = 14.dp,
                                                    tint = AaxionDanger,
                                                    onClick = {
                                                        scope.launch {
                                                            val res = withContext(Dispatchers.IO) {
                                                                AaxionRetrofitFactory.getApiService(serverUri).revokeDevice(d.deviceId, bearer)
                                                            }
                                                            if (res.isSuccessful) {
                                                                AaxionToast.success("Device revoked")
                                                                loadAll(false)
                                                            } else AaxionToast.error(extractServerErrorMessage(res, "Revoke failed"))
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Sessions (collapsible, moved to last)
                    val activeSessCount = ui.sessions.count { it.isActive }
                    ActionSectionCard {
                        Column(modifier = Modifier.padding(DeskAccountSpacing.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(CornerRadiusSmall))
                                    .pointerHand()
                                    .clickable { sessionsExpanded = !sessionsExpanded }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Active Sessions",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    AccountBadgePill("$activeSessCount/${ui.sessions.size}", if (activeSessCount > 0) AccentEmerald else TextSecondary)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (sessionsExpanded && ui.sessions.any { it.isActive && !it.isCurrent }) {
                                        GlassTonalButton(
                                            text = "Sign Out Others",
                                            accentColor = accent,
                                            onClick = {
                                                scope.launch {
                                                    val res = withContext(Dispatchers.IO) {
                                                        AaxionRetrofitFactory.getApiService(serverUri).revokeOtherSessions(bearer)
                                                    }
                                                    if (res.isSuccessful) {
                                                        AaxionToast.success("Signed out other devices")
                                                        loadAll(false)
                                                    } else AaxionToast.error(extractServerErrorMessage(res, "Failed to sign out others"))
                                                }
                                            }
                                        )
                                    }
                                    Icon(
                                        imageVector = if (sessionsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (sessionsExpanded) "Collapse sessions" else "Expand sessions",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            AnimatedVisibility(visible = sessionsExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (ui.sessions.isEmpty()) {
                                        Text("No active sessions.", color = TextTertiary, fontSize = 12.sp)
                                    } else {
                                        ui.sessions.forEachIndexed { idx, s ->
                                            if (idx > 0) ActionCardDivider(startIndent = 44.dp)
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    val tint = if (s.isActive) AccentEmerald else AaxionDanger
                                                    Box(
                                                        modifier = Modifier
                                                            .size(DeskAccountSpacing.BadgeSize)
                                                            .clip(RoundedCornerShape(CornerRadiusSmall))
                                                            .background(tint.copy(alpha = 0.14f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Default.Security, null, tint = tint, modifier = Modifier.size(DeskAccountSpacing.BadgeIconSize))
                                                    }
                                                    Column {
                                                        Text(
                                                            "${s.deviceName.ifBlank { s.clientType.ifBlank { "Session" } }}${if (s.isCurrent) " (Current)" else ""}",
                                                            color = TextPrimary,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            "${s.ipAddress.ifBlank { "—" }} · ${s.platform.ifBlank { "client" }} · ${formatAccountTime(s.lastSeenMs)}",
                                                            color = TextTertiary,
                                                            fontSize = 10.5.sp,
                                                            fontFamily = JetBrainsMono,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    AccountBadgePill(
                                                        if (s.isActive) "ACTIVE" else s.revokedReason.ifBlank { "REVOKED" }.uppercase(),
                                                        if (s.isActive) AccentEmerald else AaxionDanger
                                                    )
                                                    if (s.isActive && !s.isCurrent) {
                                                        GlassPillIconButton(
                                                            icon = Icons.Default.Close,
                                                            contentDescription = "Revoke session",
                                                            size = 28.dp,
                                                            iconSize = 14.dp,
                                                            tint = AaxionDanger,
                                                            onClick = {
                                                                scope.launch {
                                                                    val res = withContext(Dispatchers.IO) {
                                                                        AaxionRetrofitFactory.getApiService(serverUri).revokeSession(s.id, bearer)
                                                                    }
                                                                    if (res.isSuccessful) {
                                                                        AaxionToast.success("Session revoked")
                                                                        loadAll(false)
                                                                    }
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditProfile && ui.profile != null) {
        EditProfileDialog(
            profile = ui.profile!!,
            accentColor = accent,
            isSaving = isMutating,
            onDismiss = { showEditProfile = false },
            onSave = { req ->
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri).updateMe(req, bearer)
                        }
                        val updated = res.body()?.user
                        if (res.isSuccessful && updated != null) {
                            tokenManager.updateUserProfile(
                                userId = updated.id,
                                username = updated.username,
                                displayName = updated.displayName,
                                role = updated.role,
                                scopes = res.body()?.effectiveScopes?.ifEmpty { updated.scopes } ?: updated.scopes,
                                avatarUrl = updated.avatarUrl,
                                artworkUrl = updated.artworkUrl,
                                email = updated.email,
                                bio = updated.bio
                            )
                            AaxionToast.success("Profile updated")
                            showEditProfile = false
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Update failed"))
                    } finally {
                        isMutating = false
                    }
                }
            }
        )
    }

    mediaTarget?.let { target ->
        UserImageEditDialog(
            title = "Update ${target.label}",
            subtitle = if (target.kind == "avatar") "Auto-cropped 1:1 profile picture." else "Banner artwork shown on your profile.",
            currentImageUrl = target.currentUrl,
            isCircular = target.kind == "avatar",
            accentColor = accent,
            isBusy = isMutating,
            onDismiss = { mediaTarget = null },
            onPickFile = { file -> uploadUserImageFile(target, file) },
            onSaveUrl = { url ->
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri)
                                .uploadUserMediaUrl(target.userId, target.kind, mapOf("imageUrl" to url), bearer)
                        }
                        if (res.isSuccessful) {
                            val nextUrl = res.body()?.url.orEmpty()
                            if (target.userId == ui.profile?.id && nextUrl.isNotBlank()) {
                                tokenManager.updateUserMediaUrl(target.kind, nextUrl)
                            }
                            AaxionToast.success("${target.label} updated")
                            mediaTarget = null
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Save failed"))
                    } finally {
                        isMutating = false
                    }
                }
            },
            onDelete = {
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri).deleteUserMedia(target.userId, target.kind, bearer)
                        }
                        if (res.isSuccessful) {
                            if (target.userId == ui.profile?.id) tokenManager.updateUserMediaUrl(target.kind, "")
                            AaxionToast.success("${target.label} removed")
                            mediaTarget = null
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Delete failed"))
                    } finally {
                        isMutating = false
                    }
                }
            }
        )
    }

    renameDeviceTarget?.let { dev ->
        RenameDeviceDialog(
            initialName = dev.deviceName.ifBlank { dev.deviceId },
            accentColor = accent,
            isSaving = isMutating,
            onDismiss = { renameDeviceTarget = null },
            onSave = { newName ->
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri)
                                .renameDevice(dev.deviceId, RenameDeviceRequest(newName), bearer)
                        }
                        if (res.isSuccessful) {
                            AaxionToast.success("Device renamed")
                            renameDeviceTarget = null
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Rename failed"))
                    } finally {
                        isMutating = false
                    }
                }
            }
        )
    }

    if (showCreateUser || editingAdminUser != null) {
        AdminUserFormDialog(
            editingUser = editingAdminUser,
            catalog = ui.catalog,
            accentColor = accent,
            isSaving = isMutating,
            onDismiss = {
                showCreateUser = false
                editingAdminUser = null
            },
            onEditAvatar = { u ->
                editingAdminUser = null
                mediaTarget = DeskMediaTarget(
                    userId = u.id,
                    kind = "avatar",
                    currentUrl = resolveUserMediaUrl(serverUri, u.avatarUrl, session.accessToken),
                    label = "@${u.username} Avatar"
                )
            },
            onCreate = { req ->
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri).createAdminUser(req, bearer)
                        }
                        if (res.isSuccessful) {
                            AaxionToast.success("Created @${req.username}")
                            showCreateUser = false
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Create failed"))
                    } finally {
                        isMutating = false
                    }
                }
            },
            onUpdate = { uid, req ->
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri).updateAdminUser(uid, req, bearer)
                        }
                        if (res.isSuccessful) {
                            AaxionToast.success("User updated")
                            editingAdminUser = null
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Update failed"))
                    } finally {
                        isMutating = false
                    }
                }
            }
        )
    }

    reviewingReq?.let { (req, approve) ->
        AdminReviewRequestDialog(
            req = req,
            approve = approve,
            accentColor = accent,
            isSaving = isMutating,
            onDismiss = { reviewingReq = null },
            onConfirm = { approvedScopes, note ->
                scope.launch {
                    isMutating = true
                    try {
                        val res = withContext(Dispatchers.IO) {
                            AaxionRetrofitFactory.getApiService(serverUri).reviewAdminPermissionRequest(
                                id = req.id,
                                decision = if (approve) "approve" else "reject",
                                body = AdminReviewRequestBody(approvedScopes, note),
                                token = bearer
                            )
                        }
                        if (res.isSuccessful) {
                            AaxionToast.success(if (approve) "Request approved" else "Request rejected")
                            reviewingReq = null
                            loadAll(false)
                        } else AaxionToast.error(extractServerErrorMessage(res, "Action failed"))
                    } finally {
                        isMutating = false
                    }
                }
            }
        )
    }
}

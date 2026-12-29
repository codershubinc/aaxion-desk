package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.model.TokenGenerateResponse
import com.codershubinc.aaxion_desk.core.network.AaxionRetrofitFactory
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import com.codershubinc.aaxion_desk.core.network.ApiService
import com.codershubinc.aaxion_desk.core.network.HttpClientFactory
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

sealed interface AuthResult<out T> {
    data class Success<out T>(val data: T) : AuthResult<T>
    data class Error(val message: String, val code: Int? = null) : AuthResult<Nothing>
}

/**
 * Handles Aaxion Server authentication, token persistence, synchronous 401 refresh,
 * and scheduled proactive access token renewal.
 */
class AuthRepository(
    private val tokenManager: TokenManager,
    private val preferencesStore: PreferencesStore,
    private val apiServiceProvider: (String) -> ApiService = { uri -> AaxionRetrofitFactory.getApiService(uri) },
    private val refreshHttpClient: OkHttpClient = HttpClientFactory.baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val gson = Gson()
    private val refreshLock = Any()

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    var onAccountSwitched: ((previousUserId: Long, nextUserId: Long) -> Unit)? = null

    val session: StateFlow<AuthSession?>
        get() = tokenManager.session

    suspend fun refreshUserProfile(): Boolean = withContext(Dispatchers.IO) {
        val uri = tokenManager.getServerUri() ?: return@withContext false
        val token = tokenManager.getAccessToken() ?: return@withContext false
        try {
            val res = apiServiceProvider(uri).getMe("Bearer $token")
            val body = res.body()
            val user = body?.user
            if (res.isSuccessful && user != null) {
                val eff = body.effectiveScopes.ifEmpty { user.scopes }
                tokenManager.updateUserProfile(
                    userId = user.id,
                    username = user.username,
                    displayName = user.displayName,
                    role = user.role,
                    scopes = eff,
                    avatarUrl = user.avatarUrl,
                    artworkUrl = user.artworkUrl,
                    sessionId = body.session?.id.orEmpty(),
                    email = user.email,
                    bio = user.bio
                )
                if (user.id > 0L) preferencesStore.setLastSyncedUserId(user.id)
                true
            } else false
        } catch (_: Exception) {
            false
        }
    }

    fun installHttpAuthHooks() {
        HttpClientFactory.currentTokenProvider = { tokenManager.getAccessToken() }
        HttpClientFactory.currentRefreshAction = { serverUri -> refreshAccessTokenBlocking(serverUri) }
    }

    suspend fun login(
        serverUri: String,
        username: String,
        password: String
    ): AuthResult<AuthSession> = withContext(Dispatchers.IO) {
        val cleanUri = AaxionRetrofitFactory.normalizeBaseUrl(serverUri)
        if (cleanUri.isBlank()) {
            return@withContext AuthResult.Error("Please enter a valid server URL.")
        }
        val cleanUser = username.trim()
        if (cleanUser.isBlank() || password.isBlank()) {
            return@withContext AuthResult.Error("Username and password are required.")
        }

        try {
            val api = apiServiceProvider(cleanUri)
            val statsDeviceId = preferencesStore.getOrCreateStatsDeviceId()
            val statsDeviceName = preferencesStore.getStatsDeviceName()
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            val platform = when {
                "win" in osName -> "windows"
                "mac" in osName -> "macos"
                else -> "linux"
            }
            val loginPayload = buildMap<String, String> {
                put("username", cleanUser)
                put("password", password)
                if (statsDeviceId.isNotBlank()) put("deviceId", statsDeviceId)
                if (statsDeviceName.isNotBlank()) put("deviceName", statsDeviceName)
                put("platform", platform)
                put("clientType", "aaxion_desk")
            }
            val response = api.login(loginPayload)
            if (!response.isSuccessful) {
                val rawErr = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
                val errMsg = when {
                    rawErr.contains("account_pending_approval") -> "Your account is awaiting admin approval."
                    rawErr.contains("account_disabled") -> "Your account is disabled or suspended."
                    rawErr.contains("max_devices_reached") -> "Maximum registered devices limit reached."
                    rawErr.contains("device_revoked") -> "This device has been revoked."
                    response.code() == 401 -> "Invalid username or password."
                    response.code() == 403 -> "Access denied (HTTP 403)."
                    response.code() == 404 -> "Login endpoint not found on server."
                    else -> "Server returned HTTP ${response.code()}."
                }
                return@withContext AuthResult.Error(errMsg, response.code())
            }

            val body = response.body()
                ?: return@withContext AuthResult.Error("Empty login response from server.")
            val masterToken = body.masterToken?.trim().orEmpty()
            val accessToken = body.accessToken?.trim().orEmpty()
            if (masterToken.isBlank() && accessToken.isBlank()) {
                return@withContext AuthResult.Error("Server did not return authentication tokens.")
            }

            val user = body.user
            val newUserId = user?.id ?: 0L
            val prevSyncedUserId = preferencesStore.current.lastSyncedUserId
            if (newUserId > 0L && prevSyncedUserId > 0L && newUserId != prevSyncedUserId) {
                onAccountSwitched?.invoke(prevSyncedUserId, newUserId)
            }
            if (newUserId > 0L) {
                preferencesStore.setLastSyncedUserId(newUserId)
            }

            val savedSession = tokenManager.saveSession(
                serverUri = cleanUri,
                masterToken = masterToken,
                accessToken = accessToken,
                username = user?.username?.ifBlank { null } ?: cleanUser,
                deviceInfo = body.deviceInfo,
                sessionId = body.sessionId.orEmpty(),
                userId = newUserId,
                displayName = user?.displayName.orEmpty(),
                role = user?.role.orEmpty().ifBlank { "user" },
                scopes = user?.scopes.orEmpty(),
                avatarUrl = user?.avatarUrl.orEmpty(),
                artworkUrl = user?.artworkUrl.orEmpty()
            ).also {
                if (user != null) {
                    tokenManager.updateUserProfile(
                        userId = newUserId,
                        username = user.username,
                        displayName = user.displayName,
                        role = user.role,
                        scopes = user.scopes,
                        avatarUrl = user.avatarUrl,
                        artworkUrl = user.artworkUrl,
                        sessionId = body.sessionId.orEmpty(),
                        email = user.email,
                        bio = user.bio
                    )
                }
            }
            _sessionExpired.value = false
            preferencesStore.saveServerProfile(
                uri = cleanUri,
                name = body.deviceInfo?.name.orEmpty()
            )
            AuthResult.Success(savedSession)
        } catch (e: Exception) {
            AuthResult.Error(e.message?.takeIf { it.isNotBlank() } ?: "Unable to connect to server.")
        }
    }

    /**
     * Synchronously exchanges the persisted master token for a fresh short-lived access token.
     * Safe to call directly from OkHttp's [com.codershubinc.aaxion_desk.core.network.TokenRefreshAuthenticator].
     */
    fun refreshAccessTokenBlocking(requestedServerUri: String? = null): Boolean {
        synchronized(refreshLock) {
            val masterToken = tokenManager.getMasterToken() ?: return false
            val targetUri = AaxionRetrofitFactory.normalizeBaseUrl(
                requestedServerUri?.takeIf { it.isNotBlank() } ?: tokenManager.getServerUri().orEmpty()
            )
            if (targetUri.isBlank()) return false

            val url = ApiEndpoints.url(targetUri, ApiEndpoints.AUTH.TOKEN_GENERATE)
            val request = Request.Builder()
                .url(url)
                .post("".toRequestBody(null))
                .header("Authorization", "Bearer $masterToken")
                .build()

            return try {
                refreshHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        if (response.code == 401 || response.code == 403) {
                            _sessionExpired.value = true
                        }
                        return false
                    }
                    val rawBody = response.body?.string().orEmpty()
                    val parsed = gson.fromJson(rawBody, TokenGenerateResponse::class.java)
                    val newAccessToken = parsed?.token?.trim().orEmpty()
                    if (newAccessToken.isBlank()) {
                        false
                    } else {
                        _sessionExpired.value = false
                        tokenManager.updateAccessToken(newAccessToken)
                    }
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun refreshAccessToken(serverUri: String? = null): Boolean = withContext(Dispatchers.IO) {
        refreshAccessTokenBlocking(serverUri)
    }

    suspend fun logout(): AuthResult<Unit> = withContext(Dispatchers.IO) {
        val currentUri = tokenManager.getServerUri()
        val accessToken = tokenManager.getAccessToken()
        if (!currentUri.isNullOrBlank() && !accessToken.isNullOrBlank()) {
            try {
                apiServiceProvider(currentUri).logout("Bearer $accessToken")
            } catch (_: Exception) {
                // Local logout always proceeds even if the server is unreachable
            }
        }
        tokenManager.clearSession()
        _sessionExpired.value = false
        AuthResult.Success(Unit)
    }

    fun startProactiveRefreshLoop(
        scope: CoroutineScope,
        checkIntervalMs: Long = PROACTIVE_CHECK_INTERVAL_MS
    ): Job {
        return scope.launch(Dispatchers.IO) {
            while (isActive) {
                if (tokenManager.isLoggedIn() && tokenManager.needsProactiveRefresh()) {
                    refreshAccessTokenBlocking()
                }
                delay(checkIntervalMs.coerceAtLeast(1_000L))
            }
        }
    }

    companion object {
        const val PROACTIVE_CHECK_INTERVAL_MS = 15 * 60 * 1000L
        const val REFRESH_INTERVAL_MS = TokenManager.TOKEN_REFRESH_INTERVAL_MS
    }
}

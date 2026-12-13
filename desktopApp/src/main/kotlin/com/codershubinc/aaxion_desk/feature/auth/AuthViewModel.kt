package com.codershubinc.aaxion_desk.feature.auth

import com.codershubinc.aaxion_desk.core.data.AuthRepository
import com.codershubinc.aaxion_desk.core.data.AuthResult
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.SavedServerProfile
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.network.DiscoveredServer
import com.codershubinc.aaxion_desk.core.network.JmDnsServerDiscovery
import com.codershubinc.aaxion_desk.core.network.ServerPingHelper
import com.codershubinc.aaxion_desk.core.network.ServerPingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val serverUri: String = "",
    val username: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoggingIn: Boolean = false,
    val errorMessage: String? = null,
    val isScanningLan: Boolean = false,
    val discoveredServers: List<DiscoveredServer> = emptyList(),
    val savedServers: List<SavedServerProfile> = emptyList(),
    val pingStatus: ServerPingStatus? = null,
    val isPinging: Boolean = false
)

class AuthViewModel(
    private val scope: CoroutineScope,
    private val authRepository: AuthRepository,
    private val preferencesStore: PreferencesStore,
    private val tokenManager: TokenManager,
    private val pingHelper: ServerPingHelper,
    private val serverDiscovery: JmDnsServerDiscovery
) {
    private val _uiState = MutableStateFlow(
        AuthUiState(
            serverUri = preferencesStore.current.serverUri
                .ifBlank { tokenManager.getServerUri().orEmpty() },
            username = tokenManager.currentSession?.username.orEmpty(),
            savedServers = preferencesStore.current.savedServers
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var pingDebounceJob: Job? = null

    init {
        scope.launch {
            preferencesStore.preferences.collect { prefs ->
                _uiState.update { it.copy(savedServers = prefs.savedServers) }
            }
        }
        scope.launch {
            authRepository.sessionExpired.collect { expired ->
                if (expired) {
                    _uiState.update {
                        it.copy(errorMessage = "Session expired. Please sign in again.")
                    }
                }
            }
        }
        if (_uiState.value.serverUri.isNotBlank()) {
            checkServerPing(debounceMs = 0L)
        }
        if (!tokenManager.isLoggedIn()) {
            scanLan()
        }
    }

    fun updateServerUri(value: String) {
        _uiState.update { it.copy(serverUri = value, errorMessage = null) }
        checkServerPing(debounceMs = 450L)
    }

    fun updateUsername(value: String) {
        _uiState.update { it.copy(username = value, errorMessage = null) }
    }

    fun updatePassword(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun selectServer(uri: String) {
        _uiState.update { it.copy(serverUri = uri, errorMessage = null) }
        checkServerPing(debounceMs = 0L)
    }

    fun removeSavedServer(uri: String) {
        preferencesStore.removeServerProfile(uri)
    }

    fun checkServerPing(debounceMs: Long = 0L) {
        pingDebounceJob?.cancel()
        val target = _uiState.value.serverUri.trim()
        if (target.isBlank()) {
            _uiState.update { it.copy(pingStatus = null, isPinging = false) }
            return
        }
        pingDebounceJob = scope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            _uiState.update { it.copy(isPinging = true) }
            val result = pingHelper.ping(target)
            // Only apply if serverUri hasn't changed while pinging
            if (_uiState.value.serverUri.trim() == target) {
                _uiState.update { it.copy(pingStatus = result, isPinging = false) }
            }
        }
    }

    fun scanLan() {
        scanJob?.cancel()
        scanJob = scope.launch {
            _uiState.update { it.copy(isScanningLan = true) }
            try {
                val results = serverDiscovery.scanOnce(timeoutMs = 3_500L)
                _uiState.update { state ->
                    val autoUri = if (state.serverUri.isBlank() && results.isNotEmpty()) {
                        results.first().uri
                    } else {
                        state.serverUri
                    }
                    state.copy(
                        isScanningLan = false,
                        discoveredServers = results,
                        serverUri = autoUri
                    )
                }
                if (_uiState.value.serverUri.isNotBlank() && _uiState.value.pingStatus == null) {
                    checkServerPing(debounceMs = 0L)
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isScanningLan = false) }
            }
        }
    }

    fun submitLogin() {
        val current = _uiState.value
        if (current.isLoggingIn) return

        scope.launch {
            _uiState.update { it.copy(isLoggingIn = true, errorMessage = null) }
            when (val result = authRepository.login(current.serverUri, current.username, current.password)) {
                is AuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoggingIn = false,
                            password = "",
                            errorMessage = null,
                            serverUri = result.data.serverUri
                        )
                    }
                }

                is AuthResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoggingIn = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun logout() {
        scope.launch {
            authRepository.logout()
            _uiState.update {
                it.copy(
                    password = "",
                    errorMessage = null
                )
            }
            checkServerPing(debounceMs = 0L)
            scanLan()
        }
    }
}

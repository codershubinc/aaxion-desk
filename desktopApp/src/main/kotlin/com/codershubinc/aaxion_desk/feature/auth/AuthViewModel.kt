package com.codershubinc.aaxion_desk.feature.auth

import com.codershubinc.aaxion_desk.core.data.AuthRepository
import com.codershubinc.aaxion_desk.core.data.AuthResult
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.SavedServerProfile
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.network.DiscoveredServer
import com.codershubinc.aaxion_desk.core.network.DiscoveryLog
import com.codershubinc.aaxion_desk.core.network.LanServerDiscovery
import com.codershubinc.aaxion_desk.core.network.LanServerResolver
import com.codershubinc.aaxion_desk.core.network.NetworkRouting
import com.codershubinc.aaxion_desk.core.network.ServerPingHelper
import com.codershubinc.aaxion_desk.core.network.ServerPingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    private val serverDiscovery: LanServerDiscovery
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
    private var backgroundWatchJob: Job? = null
    private var pingDebounceJob: Job? = null
    private var hasManualServerSelection: Boolean = false
    private val autoAttemptedDiscoveryUris = HashSet<String>()
    private val checkerResolver = LanServerResolver(
        serverDiscovery = serverDiscovery,
        pingHelper = pingHelper
    )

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
        hasManualServerSelection = true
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
        hasManualServerSelection = true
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
                if (!result.isReachable && _uiState.value.discoveredServers.isNotEmpty()) {
                    applyDiscoveredServers(
                        results = _uiState.value.discoveredServers,
                        allowReplaceUnreachableLan = false
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun scanLan(allowReplaceUnreachableLan: Boolean = false) {
        scanJob?.cancel()
        backgroundWatchJob?.cancel()
        if (allowReplaceUnreachableLan) {
            autoAttemptedDiscoveryUris.clear()
        }
        scanJob = scope.launch {
            DiscoveryLog.info("AuthDiscovery", "Started Login LAN scan (allowReplaceUnreachableLan=$allowReplaceUnreachableLan)")
            _uiState.update { it.copy(isScanningLan = true) }
            try {
                withTimeoutOrNull(3_500L) {
                    serverDiscovery.discoverServersFlow()
                        .conflate()
                        .collect { results ->
                            applyDiscoveredServers(
                                results = results,
                                allowReplaceUnreachableLan = allowReplaceUnreachableLan
                            )
                        }
                }
            } catch (_: Exception) {
                // Best-effort LAN discovery
            } finally {
                DiscoveryLog.info("AuthDiscovery", "Finished Login LAN scan (discovered=${_uiState.value.discoveredServers.size})")
                _uiState.update { it.copy(isScanningLan = false) }
            }
        }
        // Keep a lightweight background coroutine watching `_aaxion._tcp` while logged out
        // so server IP changes update automatically without needing another manual scan.
        backgroundWatchJob = scope.launch {
            delay(3_500L)
            if (tokenManager.isLoggedIn()) return@launch
            DiscoveryLog.info("AuthDiscovery", "Background _aaxion._tcp watcher started while logged out")
            try {
                serverDiscovery.discoverServersFlow()
                    .conflate()
                    .collect { results ->
                        applyDiscoveredServers(
                            results = results,
                            allowReplaceUnreachableLan = false
                        )
                    }
            } catch (_: Exception) {
                // Best-effort background listener
            } finally {
                DiscoveryLog.info("AuthDiscovery", "Background _aaxion._tcp watcher stopped")
            }
        }
    }

    private suspend fun applyDiscoveredServers(
        results: List<DiscoveredServer>,
        allowReplaceUnreachableLan: Boolean
    ) {
        _uiState.update { it.copy(discoveredServers = results) }
        val state = _uiState.value
        val currentUri = state.serverUri.trim()
        val shouldReplaceUnreachableLan =
            (allowReplaceUnreachableLan || !hasManualServerSelection) &&
                NetworkRouting.isLocalConnection(currentUri) &&
                state.pingStatus != null &&
                !state.pingStatus.isReachable &&
                !state.isPinging

        if (results.isEmpty() || (currentUri.isNotBlank() && !shouldReplaceUnreachableLan)) {
            if (currentUri.isNotBlank() && state.pingStatus == null && !state.isPinging) {
                checkServerPing(debounceMs = 0L)
            }
            return
        }

        // Probe and rank every discovered IP concurrently so dead aliases don't block live LAN IPs.
        val report = checkerResolver.checkAndRankServers(
            servers = results,
            currentServerUri = currentUri,
            requireAuthVerification = false
        )
        val best = report.bestWorking ?: report.checked.firstOrNull { ep ->
            !ep.uri.equals(currentUri.trimEnd('/'), ignoreCase = true) &&
                ep.uri.lowercase() !in autoAttemptedDiscoveryUris
        } ?: return

        if (best.uri.equals(currentUri.trimEnd('/'), ignoreCase = true)) return
        if (!best.isReachable && best.uri.lowercase() in autoAttemptedDiscoveryUris) return

        autoAttemptedDiscoveryUris.add(best.uri.lowercase())
        DiscoveryLog.info(
            "AuthDiscovery",
            "Auto-selected ranked serverUri=${best.uri} (reachable=${best.isReachable}, latency=${best.latencyMs ?: -1}ms)"
        )
        _uiState.update { current ->
            if (hasManualServerSelection && !allowReplaceUnreachableLan && current.serverUri.isNotBlank() && current.pingStatus?.isReachable == true) {
                current
            } else {
                current.copy(
                    serverUri = best.uri,
                    pingStatus = if (best.isReachable) best.toPingStatus() else current.pingStatus
                )
            }
        }
        if (!best.isReachable) {
            checkServerPing(debounceMs = 0L)
        }
    }

    fun submitLogin() {
        val current = _uiState.value
        if (current.isLoggingIn) return

        scope.launch {
            _uiState.update { it.copy(isLoggingIn = true, errorMessage = null) }
            when (val result = authRepository.login(current.serverUri, current.username, current.password)) {
                is AuthResult.Success -> {
                    scanJob?.cancel()
                    backgroundWatchJob?.cancel()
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
        hasManualServerSelection = false
        autoAttemptedDiscoveryUris.clear()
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

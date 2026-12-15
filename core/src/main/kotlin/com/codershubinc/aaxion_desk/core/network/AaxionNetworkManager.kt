package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.model.ServerInfoResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class NetworkGlobalState(
    val serverUri: String = "",
    val tunnelUri: String = "",
    val username: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val isLan: Boolean = false,
    val isReachable: Boolean? = null,
    val latencyMs: Long? = null,
    val pingStatus: ServerPingStatus? = null,
    val pingError: String? = null,
    val lastPingCheckedAtMs: Long = 0L,
    val isPinging: Boolean = false,
    val isScanningLan: Boolean = false,
    val isCheckingEndpoints: Boolean = false,
    val isSwitchingServer: Boolean = false,
    val discoveredServers: List<DiscoveredServer> = emptyList(),
    val checkedEndpoints: List<CheckedServerEndpoint> = emptyList(),
    val serverInfo: ServerInfoResponse? = null,
    val serverTxtMetadata: Map<String, String> = emptyMap()
)

/**
 * Global reactive Network Manager owning active server URI, live ping status, latencyMs,
 * continuous `_aaxion._tcp.local.` discovery, concurrent IP checker/ranker, and auto IP failover.
 */
class AaxionNetworkManager(
    private val tokenManager: TokenManager,
    private val preferencesStore: PreferencesStore,
    private val pingHelper: ServerPingHelper = ServerPingHelper(),
    private val serverDiscovery: LanServerDiscovery = JmDnsServerDiscovery(),
    private val lanServerResolver: LanServerResolver = LanServerResolver(
        serverDiscovery = serverDiscovery,
        pingHelper = pingHelper
    )
) {
    private val _state = MutableStateFlow(initialStateFromSession())
    val state: StateFlow<NetworkGlobalState> = _state.asStateFlow()

    private val manualPingTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val scopeLock = Any()
    private val priorityCheckMutex = Mutex()
    private var watcherJob: Job? = null
    private var pingLoopJob: Job? = null
    private var sessionJob: Job? = null
    private var prefsJob: Job? = null
    private var discoveryFeedJob: Job? = null
    private var serverInfoJob: Job? = null
    private var lastAutoFailoverMs: Long = 0L

    companion object {
        const val BACKGROUND_PRIORITY_INTERVAL_MS = 15_000L
    }

    private fun initialStateFromSession(): NetworkGlobalState {
        val current = tokenManager.currentSession
        val uri = current?.serverUri.orEmpty()
        return NetworkGlobalState(
            serverUri = uri,
            tunnelUri = preferencesStore.current.tunnelServerUri,
            username = current?.username.orEmpty(),
            deviceId = current?.deviceId.orEmpty(),
            deviceName = current?.deviceName.orEmpty(),
            isLan = uri.isNotBlank() && NetworkRouting.isLocalConnection(uri)
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        synchronized(scopeLock) {
            stopLocked()

            sessionJob = scope.launch {
                tokenManager.session.collect { session ->
                    val uri = session?.serverUri.orEmpty()
                    val isLan = uri.isNotBlank() && NetworkRouting.isLocalConnection(uri)
                    val uriChanged = !_state.value.serverUri.equals(uri, ignoreCase = true)
                    _state.update { prev ->
                        prev.copy(
                            serverUri = uri,
                            username = session?.username.orEmpty(),
                            deviceId = session?.deviceId.orEmpty(),
                            deviceName = session?.deviceName.orEmpty(),
                            isLan = isLan,
                            pingStatus = if (uriChanged && prev.pingStatus?.serverUri != uri) null else prev.pingStatus,
                            isReachable = if (uriChanged && prev.pingStatus?.serverUri != uri) null else prev.isReachable,
                            latencyMs = if (uriChanged && prev.pingStatus?.serverUri != uri) null else prev.latencyMs,
                            pingError = if (uriChanged && prev.pingStatus?.serverUri != uri) null else prev.pingError,
                            serverInfo = if (uri.isBlank() || uriChanged) null else prev.serverInfo
                        )
                    }
                    if (uri.isNotBlank() && (uriChanged || _state.value.serverInfo == null)) {
                        refreshServerInfo(scope, uri)
                    }
                }
            }

            prefsJob = scope.launch {
                preferencesStore.preferences
                    .map { it.tunnelServerUri }
                    .distinctUntilChanged()
                    .collect { tunnel ->
                        _state.update { it.copy(tunnelUri = tunnel) }
                    }
            }

            // Periodic + on-demand ping loop maintaining global latencyMs and reachability state
            pingLoopJob = scope.launch {
                val serverUriFlow = tokenManager.session.map { it?.serverUri }
                _state.update { it.copy(isPinging = tokenManager.currentSession != null) }
                pingHelper.observePing(
                    serverUriFlow = serverUriFlow,
                    intervalMs = AppConstants.DEFAULT_PING_INTERVAL_MS,
                    manualRefreshTrigger = manualPingTrigger
                ).collect { status ->
                    applyPingResult(status)
                    if (status != null && !status.isReachable) {
                        triggerAutoFailoverIfCooldownElapsed(scope)
                    }
                }
            }

            // Continuous `_aaxion._tcp.local.` stream + automatic IP prioritization while logged in
            discoveryFeedJob = scope.launch(Dispatchers.IO) {
                tokenManager.session
                    .map { it?.takeIf { s -> s.serverUri.isNotBlank() } }
                    .distinctUntilChangedBy { session ->
                        if (session == null) "" else "${session.serverUri}|${session.deviceId}"
                    }
                    .flatMapLatest { session ->
                        if (session == null) {
                            _state.update { it.copy(discoveredServers = emptyList(), checkedEndpoints = emptyList()) }
                            emptyFlow()
                        } else {
                            serverDiscovery.discoverServersFlow()
                                .conflate()
                                .map { servers ->
                                    val matchingSrv = servers.firstOrNull {
                                        AaxionRetrofitFactory.normalizeBaseUrl(it.uri)
                                            .equals(AaxionRetrofitFactory.normalizeBaseUrl(session.serverUri), ignoreCase = true) ||
                                            (session.deviceId.isNotBlank() && it.deviceId == session.deviceId)
                                    } ?: servers.firstOrNull()
                                    _state.update {
                                        it.copy(
                                            discoveredServers = servers,
                                            serverTxtMetadata = matchingSrv?.txtRecords ?: it.serverTxtMetadata
                                        )
                                    }
                                    if (servers.isEmpty()) return@map
                                    priorityCheckMutex.withLock {
                                        _state.update { it.copy(isCheckingEndpoints = true) }
                                        try {
                                            val extraCheckUris = if (NetworkRouting.isLocalConnection(session.serverUri)) {
                                                listOf(session.serverUri)
                                            } else {
                                                emptyList()
                                            }
                                            val report = lanServerResolver.checkAndRankServers(
                                                servers = servers,
                                                extraUris = extraCheckUris,
                                                currentServerUri = session.serverUri,
                                                expectedDeviceId = session.deviceId,
                                                requireAuthVerification = true
                                            )
                                            _state.update { it.copy(checkedEndpoints = report.checked) }
                                            autoSwitchIfBetterEndpoint(
                                                report = report,
                                                currentUri = tokenManager.getServerUri().orEmpty().ifBlank { session.serverUri },
                                                reason = "background-discovery"
                                            )
                                        } finally {
                                            _state.update { it.copy(isCheckingEndpoints = false) }
                                        }
                                    }
                                }
                        }
                    }
                    .collect {}
            }

            // Periodic background IP prioritization service (upgrades Tunnel -> LAN and Wi-Fi -> Ethernet)
            watcherJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    delay(BACKGROUND_PRIORITY_INTERVAL_MS)
                    if (tokenManager.currentSession != null && !_state.value.isScanningLan) {
                        runCatching {
                            checkAndRankAllIps(
                                requireAuthVerification = true,
                                autoSwitchIfNeeded = true
                            )
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        synchronized(scopeLock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        sessionJob?.cancel()
        sessionJob = null
        prefsJob?.cancel()
        prefsJob = null
        pingLoopJob?.cancel()
        pingLoopJob = null
        discoveryFeedJob?.cancel()
        discoveryFeedJob = null
        serverInfoJob?.cancel()
        serverInfoJob = null
        watcherJob?.cancel()
        watcherJob = null
    }

    private fun refreshServerInfo(scope: CoroutineScope, uri: String) {
        val cleanUri = AaxionRetrofitFactory.normalizeBaseUrl(uri)
        if (cleanUri.isBlank()) return
        serverInfoJob?.cancel()
        serverInfoJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val resp = AaxionRetrofitFactory.getApiService(cleanUri).getSystemInfo()
                if (resp.isSuccessful && resp.body() != null) {
                    _state.update { it.copy(serverInfo = resp.body()) }
                }
            }
        }
    }

    /**
     * Persists and normalizes the fallback tunnel URI (used when LAN is unreachable and for remote sharing).
     */
    fun setTunnelServerUri(rawUri: String): String {
        val normalized = preferencesStore.setTunnelServerUri(rawUri)
        _state.update { it.copy(tunnelUri = normalized) }
        DiscoveryLog.info(
            "NetworkManager",
            if (normalized.isBlank()) "Cleared fallback tunnel URI" else "Saved fallback tunnel URI: $normalized"
        )
        return normalized
    }

    /**
     * Pings the currently configured server IP and updates global `latencyMs` & `isReachable`.
     */
    suspend fun pingNow(): ServerPingStatus? {
        val uri = tokenManager.getServerUri().orEmpty()
        if (uri.isBlank()) return null
        _state.update { it.copy(isPinging = true) }
        val status = pingHelper.ping(uri)
        applyPingResult(status)
        return status
    }

    /**
     * Standalone reusable ping helper for any arbitrary URI.
     */
    suspend fun pingUri(uri: String): ServerPingStatus = pingHelper.ping(uri)

    /**
     * Requests a fresh ping cycle on the background observer.
     */
    fun requestPingRefresh() {
        _state.update { it.copy(isPinging = true) }
        manualPingTrigger.tryEmit(Unit)
    }

    /**
     * Pings every candidate IP (discovered + optional extras) concurrently, ranks them by
     * reachability, auth validity, device_id, subnet tier, and latencyMs, and returns the report.
     */
    suspend fun checkAndRankAllIps(
        extraUris: List<String> = emptyList(),
        requireAuthVerification: Boolean = true,
        autoSwitchIfNeeded: Boolean = false
    ): EndpointCheckReport = withContext(Dispatchers.IO) {
        val currentSession = tokenManager.currentSession
        val currentUri = currentSession?.serverUri.orEmpty()
        val deviceId = currentSession?.deviceId.orEmpty()
        val savedLanUris = preferencesStore.current.savedServers
            .map { it.uri }
            .filter { NetworkRouting.isLocalConnection(it) }
        val tunnelUri = preferencesStore.current.tunnelServerUri
        val discovered = _state.value.discoveredServers.ifEmpty {
            serverDiscovery.scanOnce(timeoutMs = 2_500L)
        }
        priorityCheckMutex.withLock {
            _state.update { it.copy(discoveredServers = discovered, isCheckingEndpoints = true) }
            try {
                val report = lanServerResolver.checkAndRankServers(
                    servers = discovered,
                    extraUris = (listOf(currentUri, tunnelUri) + savedLanUris + extraUris).filter { it.isNotBlank() },
                    currentServerUri = currentUri,
                    expectedDeviceId = deviceId,
                    requireAuthVerification = requireAuthVerification
                )
                _state.update { it.copy(checkedEndpoints = report.checked) }

                if (autoSwitchIfNeeded) {
                    autoSwitchIfBetterEndpoint(
                        report = report,
                        currentUri = currentUri,
                        reason = "endpoint-checker"
                    )
                }
                report
            } finally {
                _state.update { it.copy(isCheckingEndpoints = false) }
            }
        }
    }

    private fun autoSwitchIfBetterEndpoint(
        report: EndpointCheckReport,
        currentUri: String,
        reason: String
    ) {
        if (_state.value.isSwitchingServer) return
        val best = report.bestWorking ?: return
        val cleanCurrent = AaxionRetrofitFactory.normalizeBaseUrl(currentUri)
        if (cleanCurrent.isBlank() || best.uri.equals(cleanCurrent, ignoreCase = true)) return

        val currentEndpoint = report.checked.firstOrNull {
            it.uri.equals(cleanCurrent, ignoreCase = true)
        }
        val currentDown = currentEndpoint == null || !currentEndpoint.isReachable || !currentEndpoint.authVerified
        val upgradesFromTunnelToLan =
            !NetworkRouting.isLocalConnection(cleanCurrent) && NetworkRouting.isLocalConnection(best.uri)
        val currentPriority = currentEndpoint?.effectivePriority()
            ?: JmDnsServerDiscovery.hostPriority(NetworkRouting.extractHost(cleanCurrent))
        val upgradesTier = best.effectivePriority() < currentPriority

        if (currentDown || upgradesFromTunnelToLan || upgradesTier) {
            applyResolvedSwitch(
                ResolvedLanServer(best.toDiscoveredServer(), best.toPingStatus(), report),
                reason = reason
            )
        }
    }

    /**
     * Runs `_aaxion._tcp` mDNS discovery, probes all returned IPs concurrently, ranks them,
     * and connects to the highest-ranked working IP.
     */
    suspend fun discoverAndSwitchBestIp(manual: Boolean = true): ResolvedLanServer? {
        val currentSession = tokenManager.currentSession ?: return null
        if (_state.value.isScanningLan) return null
        DiscoveryLog.info(
            "MainDiscovery",
            "Starting _aaxion._tcp scan & multi-IP check (manual=$manual, current=${currentSession.serverUri})"
        )
        _state.update { it.copy(isScanningLan = true) }
        return try {
            val resolved = lanServerResolver.resolveAvailableServer(
                currentServerUri = currentSession.serverUri,
                expectedDeviceId = currentSession.deviceId,
                requireAuthVerification = true
            )
            if (resolved != null) {
                if (resolved.report.checked.isNotEmpty()) {
                    _state.update { it.copy(checkedEndpoints = resolved.report.checked) }
                }
                applyResolvedSwitch(resolved, reason = if (manual) "manual-scan" else "auto-scan")
                return resolved
            }

            val fallbackTunnel = preferencesStore.current.tunnelServerUri.trim()
            if (fallbackTunnel.isNotBlank() &&
                !fallbackTunnel.equals(AaxionRetrofitFactory.normalizeBaseUrl(currentSession.serverUri), ignoreCase = true)
            ) {
                DiscoveryLog.info(
                    "MainDiscovery",
                    "LAN unreachable; checking fallback tunnel URI -> $fallbackTunnel"
                )
                val tunnelPing = lanServerResolver.verifyCandidate(
                    candidateUri = fallbackTunnel,
                    requireAuthVerification = true
                )
                if (tunnelPing.isReachable) {
                    val tunnelHost = NetworkRouting.extractHost(tunnelPing.serverUri)
                    val fallbackResolved = ResolvedLanServer(
                        server = DiscoveredServer(
                            name = "Fallback Tunnel ($tunnelHost)",
                            host = tunnelHost,
                            port = 443,
                            uri = tunnelPing.serverUri
                        ),
                        pingStatus = tunnelPing
                    )
                    applyResolvedSwitch(
                        fallbackResolved,
                        reason = if (manual) "manual-tunnel-fallback" else "auto-tunnel-fallback"
                    )
                    return fallbackResolved
                }
            }
            null
        } finally {
            _state.update { it.copy(isScanningLan = false) }
        }
    }

    /**
     * Verifies and switches the active session server URI immediately.
     */
    suspend fun switchServerUri(
        targetUri: String,
        serverName: String = "",
        requireAuthVerification: Boolean = true
    ): ServerPingStatus {
        val cleanTarget = targetUri.trim()
        _state.update { it.copy(isSwitchingServer = true) }
        return try {
            val status = lanServerResolver.verifyCandidate(
                candidateUri = cleanTarget,
                requireAuthVerification = requireAuthVerification
            )
            if (status.isReachable) {
                tokenManager.updateServerUri(status.serverUri)
                preferencesStore.saveServerProfile(status.serverUri, serverName)
                applyPingResult(status)
            }
            status
        } finally {
            _state.update { it.copy(isSwitchingServer = false) }
        }
    }

    private fun triggerAutoFailoverIfCooldownElapsed(scope: CoroutineScope) {
        val now = System.currentTimeMillis()
        if (now - lastAutoFailoverMs < 15_000L || _state.value.isScanningLan) return
        lastAutoFailoverMs = now
        scope.launch {
            discoverAndSwitchBestIp(manual = false)
        }
    }

    private fun applyResolvedSwitch(resolved: ResolvedLanServer, reason: String) {
        val prevUri = tokenManager.getServerUri().orEmpty()
        val changed = tokenManager.updateServerUri(resolved.server.uri)
        if (tokenManager.currentSession?.deviceId.isNullOrBlank() && resolved.server.deviceId.isNotBlank()) {
            tokenManager.updateDeviceInfo(resolved.server.deviceId, resolved.server.deviceName)
        }
        preferencesStore.saveServerProfile(resolved.server.uri, resolved.server.name)
        applyPingResult(resolved.pingStatus)
        _state.update { prev ->
            prev.copy(
                checkedEndpoints = if (resolved.report.checked.isNotEmpty()) resolved.report.checked else prev.checkedEndpoints,
                serverTxtMetadata = if (resolved.server.txtRecords.isNotEmpty()) resolved.server.txtRecords else prev.serverTxtMetadata
            )
        }
        DiscoveryLog.info(
            "NetworkManager",
            "[$reason] Active server ${if (changed) "switched: $prevUri -> " else "verified: "}${resolved.server.uri} (latency=${resolved.pingStatus.latencyMs ?: -1}ms)"
        )
    }

    private fun applyPingResult(status: ServerPingStatus?) {
        _state.update { prev ->
            if (status == null) {
                prev.copy(isPinging = false)
            } else {
                prev.copy(
                    serverUri = status.serverUri.ifBlank { prev.serverUri },
                    isLan = NetworkRouting.isLocalConnection(status.serverUri.ifBlank { prev.serverUri }),
                    isReachable = status.isReachable,
                    latencyMs = if (status.isReachable) status.latencyMs else null,
                    pingStatus = status,
                    pingError = if (status.isReachable) null else status.errorMessage,
                    lastPingCheckedAtMs = status.checkedAtMs,
                    isPinging = false
                )
            }
        }
    }
}

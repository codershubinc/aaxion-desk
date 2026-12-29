package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.data.AuthSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

data class ResolvedLanServer(
    val server: DiscoveredServer,
    val pingStatus: ServerPingStatus,
    val report: EndpointCheckReport = EndpointCheckReport(emptyList(), null)
)

data class CheckedServerEndpoint(
    val uri: String,
    val name: String,
    val host: String,
    val port: Int,
    val interfaceName: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val isReachable: Boolean,
    val latencyMs: Long? = null,
    val authVerified: Boolean = false,
    val errorMessage: String? = null,
    val checkedAtMs: Long = System.currentTimeMillis(),
    val interfacePriority: Int? = null,
    val interfaceType: String = ""
) {
    fun effectivePriority(): Int = interfacePriority ?: JmDnsServerDiscovery.hostPriority(host)

    fun toDiscoveredServer(): DiscoveredServer = DiscoveredServer(
        name = name,
        host = host,
        port = port,
        uri = uri,
        addresses = listOf(host),
        deviceId = deviceId,
        deviceName = deviceName,
        interfaceName = interfaceName,
        interfacePriority = interfacePriority,
        interfaceType = interfaceType
    )

    fun toPingStatus(): ServerPingStatus = ServerPingStatus(
        serverUri = uri,
        isReachable = isReachable,
        latencyMs = latencyMs,
        errorMessage = errorMessage,
        checkedAtMs = checkedAtMs
    )
}

data class EndpointCheckReport(
    val checked: List<CheckedServerEndpoint>,
    val bestWorking: CheckedServerEndpoint?
)

/**
 * Concurrently pings, verifies authentication, and ranks discovered `_aaxion._tcp.local.` IPs,
 * plus resolves or watches server IP changes for active LAN sessions.
 */
class LanServerResolver(
    private val serverDiscovery: LanServerDiscovery,
    private val pingHelper: ServerPingHelper,
    private val probeClient: OkHttpClient = HttpClientFactory.pingClient,
    private val tokenProvider: () -> String? = { HttpClientFactory.currentTokenProvider?.invoke() },
    private val refreshTokenForServer: ((String) -> Boolean)? = { uri ->
        HttpClientFactory.currentRefreshAction?.invoke(uri) ?: false
    }
) {

    /**
     * Pings every candidate IP across [servers] (plus any [extraUris]) concurrently, verifies
     * auth when [requireAuthVerification] is true, and returns the full ranked report plus the
     * top working IP (`bestWorking`).
     */
    suspend fun checkAndRankServers(
        servers: List<DiscoveredServer>,
        extraUris: List<String> = emptyList(),
        currentServerUri: String = "",
        expectedDeviceId: String = "",
        requireAuthVerification: Boolean = true
    ): EndpointCheckReport = withContext(Dispatchers.IO) {
        val cleanCurrent = AaxionRetrofitFactory.normalizeBaseUrl(currentServerUri)
        val expectedPort = extractPort(cleanCurrent)
        val candidates = expandAndDeduplicateCandidates(servers, extraUris)
        if (candidates.isEmpty()) {
            return@withContext EndpointCheckReport(emptyList(), null)
        }

        val checked = coroutineScope {
            candidates.map { candidate ->
                async(Dispatchers.IO) {
                    probeSingleCandidate(candidate, requireAuthVerification)
                }
            }.awaitAll()
        }

        val ranked = rankCheckedEndpoints(
            endpoints = checked,
            currentServerUri = cleanCurrent,
            expectedPort = expectedPort,
            expectedDeviceId = expectedDeviceId,
            requireAuthVerification = requireAuthVerification
        )
        val bestWorking = ranked.firstOrNull { endpoint ->
            endpoint.isReachable &&
                (!requireAuthVerification || endpoint.authVerified) &&
                matchesExpectedDeviceId(endpoint.deviceId, expectedDeviceId)
        }

        ranked.forEachIndexed { idx, ep ->
            val stateLabel = when {
                ep.isReachable && (!requireAuthVerification || ep.authVerified) -> "WORKING"
                ep.isReachable -> "AUTH_FAILED"
                else -> "OFFLINE"
            }
            DiscoveryLog.info(
                "EndpointChecker",
                "#${idx + 1} $stateLabel uri=${ep.uri} latency=${ep.latencyMs ?: -1}ms auth=${ep.authVerified} iface=${ep.interfaceName.ifBlank { "-" }} err=${ep.errorMessage ?: "-"}"
            )
        }

        EndpointCheckReport(checked = ranked, bestWorking = bestWorking)
    }

    /**
     * Scans `_aaxion._tcp.local.` and launches non-blocking parallel probes for every unique IP
     * without cancelling in-flight checks when newer mDNS snapshots arrive.
     */
    suspend fun resolveAvailableServer(
        currentServerUri: String,
        expectedDeviceId: String = "",
        requireAuthVerification: Boolean = true,
        scanTimeoutMs: Long = 4_000L
    ): ResolvedLanServer? = withContext(Dispatchers.IO) {
        val cleanCurrent = AaxionRetrofitFactory.normalizeBaseUrl(currentServerUri)
        val expectedPort = extractPort(cleanCurrent)
        DiscoveryLog.info(
            "LanResolver",
            "Scanning _aaxion._tcp (current=$cleanCurrent, expectedDeviceId=${expectedDeviceId.ifBlank { "-" }}, timeoutMs=$scanTimeoutMs)"
        )
        val launchedUris = ConcurrentHashMap.newKeySet<String>()
        val probedEndpoints = ConcurrentHashMap<String, CheckedServerEndpoint>()
        val winner = CompletableDeferred<ResolvedLanServer?>()

        val foundDuringScan = withTimeoutOrNull(scanTimeoutMs) {
            coroutineScope {
                val collectorJob = launch {
                    serverDiscovery.discoverServersFlow().collect { servers ->
                        val expanded = expandAndDeduplicateCandidates(servers, emptyList())
                        val ordered = prioritizeCandidates(
                            servers = expanded,
                            currentServerUri = cleanCurrent,
                            expectedPort = expectedPort,
                            expectedDeviceId = expectedDeviceId
                        )
                        for (candidate in ordered) {
                            if (!launchedUris.add(candidate.uri)) continue
                            launch(Dispatchers.IO) {
                                val ep = probeSingleCandidate(candidate, requireAuthVerification)
                                probedEndpoints[ep.uri] = ep
                                DiscoveryLog.info(
                                    "EndpointChecker",
                                    "${if (ep.isReachable && (!requireAuthVerification || ep.authVerified)) "WORKING" else if (ep.isReachable) "AUTH_FAILED" else "OFFLINE"} uri=${ep.uri} latency=${ep.latencyMs ?: -1}ms auth=${ep.authVerified} err=${ep.errorMessage ?: "-"}"
                                )
                                if (ep.isReachable &&
                                    (!requireAuthVerification || ep.authVerified) &&
                                    matchesExpectedDeviceId(ep.deviceId, expectedDeviceId)
                                ) {
                                    // If a higher-priority candidate (e.g. Ethernet prio 0) is still probing,
                                    // allow a brief 120ms window so Ethernet can finish before locking Wi-Fi.
                                    val epPriority = ep.effectivePriority()
                                    val hasBetterInFlight = launchedUris.any { uri ->
                                        !probedEndpoints.containsKey(uri) &&
                                            (ordered.firstOrNull { it.uri == uri }?.effectivePriority() ?: Int.MAX_VALUE) < epPriority
                                    }
                                    if (hasBetterInFlight) {
                                        kotlinx.coroutines.delay(120L)
                                    }
                                    val ranked = rankCheckedEndpoints(
                                        endpoints = probedEndpoints.values.toList(),
                                        currentServerUri = cleanCurrent,
                                        expectedPort = expectedPort,
                                        expectedDeviceId = expectedDeviceId,
                                        requireAuthVerification = requireAuthVerification
                                    )
                                    val best = ranked.firstOrNull {
                                        it.isReachable &&
                                            (!requireAuthVerification || it.authVerified) &&
                                            matchesExpectedDeviceId(it.deviceId, expectedDeviceId)
                                    } ?: ep
                                    winner.complete(
                                        ResolvedLanServer(
                                            server = best.toDiscoveredServer(),
                                            pingStatus = best.toPingStatus(),
                                            report = EndpointCheckReport(ranked, best)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                val found = winner.await()
                collectorJob.cancel()
                found
            }
        }

        val resolved = foundDuringScan ?: run {
            val rankedFallback = rankCheckedEndpoints(
                endpoints = probedEndpoints.values.toList(),
                currentServerUri = cleanCurrent,
                expectedPort = expectedPort,
                expectedDeviceId = expectedDeviceId,
                requireAuthVerification = requireAuthVerification
            )
            val bestFallback = rankedFallback.firstOrNull {
                it.isReachable &&
                    (!requireAuthVerification || it.authVerified) &&
                    matchesExpectedDeviceId(it.deviceId, expectedDeviceId)
            }
            bestFallback?.let {
                ResolvedLanServer(
                    server = it.toDiscoveredServer(),
                    pingStatus = it.toPingStatus(),
                    report = EndpointCheckReport(rankedFallback, it)
                )
            }
        }

        if (resolved != null) {
            DiscoveryLog.info(
                "LanResolver",
                "Resolved best server -> ${resolved.server.uri} (latency=${resolved.pingStatus.latencyMs ?: -1}ms, probed=${probedEndpoints.size})"
            )
        } else {
            DiscoveryLog.info(
                "LanResolver",
                "No reachable/verified _aaxion._tcp server found within ${scanTimeoutMs}ms (probed=${probedEndpoints.size})"
            )
        }
        resolved
    }

    private suspend fun probeSingleCandidate(
        candidate: DiscoveredServer,
        requireAuthVerification: Boolean
    ): CheckedServerEndpoint {
        val ping = pingHelper.ping(candidate.uri)
        val authOk = if (ping.isReachable) {
            !requireAuthVerification || verifyServerAuth(candidate.uri)
        } else {
            false
        }
        return CheckedServerEndpoint(
            uri = candidate.uri,
            name = candidate.name,
            host = candidate.host,
            port = candidate.port,
            interfaceName = candidate.interfaceName,
            deviceId = candidate.deviceId,
            deviceName = candidate.deviceName,
            isReachable = ping.isReachable,
            latencyMs = ping.latencyMs,
            authVerified = authOk,
            errorMessage = when {
                !ping.isReachable -> ping.errorMessage
                requireAuthVerification && !authOk -> "Unauthorized on ${candidate.uri}"
                else -> null
            },
            checkedAtMs = ping.checkedAtMs,
            interfacePriority = candidate.interfacePriority,
            interfaceType = candidate.interfaceType
        )
    }

    /**
     * Continuously listens for `_aaxion._tcp.local.` announcements on a coroutine while logged in
     * (either on LAN or on a fallback tunnel URI) and emits whenever a working, token-verified
     * higher-priority LAN endpoint should become active (e.g. Tunnel -> LAN, Wi-Fi -> Ethernet,
     * or dead IP -> working IP).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun watchLanIpChanges(
        sessionFlow: Flow<AuthSession?>,
        isCurrentReachableFlow: Flow<Boolean?> = flowOf(null)
    ): Flow<ResolvedLanServer> {
        return sessionFlow
            .map { session ->
                session?.takeIf { it.serverUri.isNotBlank() }
            }
            .distinctUntilChangedBy { session ->
                if (session == null) "" else "${session.serverUri}|${session.deviceId}|${session.username}"
            }
            .flatMapLatest { session ->
                if (session == null) {
                    DiscoveryLog.info("LanResolver/Watch", "Watcher idle (not logged in)")
                    emptyFlow()
                } else {
                    DiscoveryLog.info(
                        "LanResolver/Watch",
                        "Watcher active for uri=${session.serverUri} deviceId=${session.deviceId.ifBlank { "-" }}"
                    )
                    combine(
                        serverDiscovery.discoverServersFlow(),
                        isCurrentReachableFlow
                    ) { servers, isCurrentReachable ->
                        servers to isCurrentReachable
                    }
                        .conflate()
                        .map { (servers, isCurrentReachable) ->
                            evaluateSessionIpUpdate(
                                currentServerUri = session.serverUri,
                                expectedDeviceId = session.deviceId,
                                servers = servers,
                                isCurrentReachable = isCurrentReachable
                            )
                        }
                        .filterNotNull()
                }
            }
            .flowOn(Dispatchers.IO)
    }

    private suspend fun evaluateSessionIpUpdate(
        currentServerUri: String,
        expectedDeviceId: String,
        servers: List<DiscoveredServer>,
        isCurrentReachable: Boolean?
    ): ResolvedLanServer? {
        if (servers.isEmpty()) return null
        val cleanCurrent = AaxionRetrofitFactory.normalizeBaseUrl(currentServerUri)
        val expanded = expandAndDeduplicateCandidates(servers, emptyList())
        val currentMatched = expanded.firstOrNull {
            it.uri.equals(cleanCurrent, ignoreCase = true)
        }
        val currentPriority = currentMatched?.effectivePriority()
            ?: JmDnsServerDiscovery.hostPriority(NetworkRouting.extractHost(cleanCurrent))
        val nonCurrentServers = expanded.filterNot {
            it.uri.equals(cleanCurrent, ignoreCase = true)
        }
        if (nonCurrentServers.isEmpty()) return null

        val report = checkAndRankServers(
            servers = nonCurrentServers,
            currentServerUri = cleanCurrent,
            expectedDeviceId = expectedDeviceId,
            requireAuthVerification = true
        )
        val best = report.bestWorking ?: return null

        val upgradesFromTunnelToLan =
            !NetworkRouting.isLocalConnection(cleanCurrent) && NetworkRouting.isLocalConnection(best.uri)
        val upgradesNetworkTier = best.effectivePriority() < currentPriority
        val currentDead = isCurrentReachable == false || !pingHelper.ping(cleanCurrent).isReachable
        if (!upgradesFromTunnelToLan && !upgradesNetworkTier && !currentDead) {
            DiscoveryLog.info(
                "LanResolver/Watch",
                "Keeping current=$cleanCurrent (reachable, priority=$currentPriority; best alternative=${best.uri} priority=${best.effectivePriority()})"
            )
            return null
        }

        DiscoveryLog.info(
            "LanResolver/Watch",
            "Auto-switching IP: current=$cleanCurrent (prio=$currentPriority) -> new=${best.uri} (prio=${best.effectivePriority()}, type=${best.interfaceType.ifBlank { "-" }}, latency=${best.latencyMs ?: -1}ms, tunnelToLan=$upgradesFromTunnelToLan, upgradesNetworkTier=$upgradesNetworkTier, currentDead=$currentDead)"
        )
        return ResolvedLanServer(
            server = best.toDiscoveredServer(),
            pingStatus = best.toPingStatus(),
            report = report
        )
    }

    suspend fun verifyCandidate(
        candidateUri: String,
        requireAuthVerification: Boolean = true
    ): ServerPingStatus = withContext(Dispatchers.IO) {
        val clean = AaxionRetrofitFactory.normalizeBaseUrl(candidateUri)
        val ping = pingHelper.ping(clean)
        DiscoveryLog.info(
            "LanResolver",
            "Manual verify ping uri=$clean reachable=${ping.isReachable} latency=${ping.latencyMs ?: -1}ms err=${ping.errorMessage ?: "-"}"
        )
        if (!ping.isReachable) return@withContext ping
        if (!requireAuthVerification || verifyServerAuth(clean)) {
            DiscoveryLog.info("LanResolver", "Manual verify auth succeeded for $clean")
            return@withContext ping.copy(serverUri = clean)
        }
        DiscoveryLog.warn("LanResolver", "Manual verify auth failed for $clean")
        ping.copy(
            serverUri = clean,
            isReachable = false,
            errorMessage = "Authentication failed on $clean"
        )
    }

    private fun expandAndDeduplicateCandidates(
        servers: List<DiscoveredServer>,
        extraUris: List<String>
    ): List<DiscoveredServer> {
        val byUri = LinkedHashMap<String, DiscoveredServer>()
        fun addOrEnrich(server: DiscoveredServer) {
            if (JmDnsServerDiscovery.isIgnoredInterfaceName(server.interfaceName)) return
            if (server.interfacePriority != null && server.interfacePriority < 0) return
            val normalizedUri = AaxionRetrofitFactory.normalizeBaseUrl(server.uri)
            if (normalizedUri.isBlank()) return
            val candidate = server.copy(uri = normalizedUri)
            val existing = byUri[normalizedUri]
            if (existing == null) {
                byUri[normalizedUri] = candidate
            } else {
                val betterDeviceId = existing.deviceId.isBlank() && candidate.deviceId.isNotBlank()
                val betterPriority = existing.interfacePriority == null && candidate.interfacePriority != null
                if (betterDeviceId || betterPriority) {
                    byUri[normalizedUri] = existing.copy(
                        deviceId = existing.deviceId.ifBlank { candidate.deviceId },
                        deviceName = existing.deviceName.ifBlank { candidate.deviceName },
                        interfaceName = candidate.interfaceName.ifBlank { existing.interfaceName },
                        interfacePriority = candidate.interfacePriority ?: existing.interfacePriority,
                        interfaceType = candidate.interfaceType.ifBlank { existing.interfaceType }
                    )
                }
            }
        }

        servers.forEach { server ->
            val allRoutes = JmDnsServerDiscovery.parseRoutesTxt(server.txtRecords["routes"])
            val rejectedRouteAddrs = allRoutes.filter { it.priority < 0 }.map { it.address.lowercase() }.toSet()
            if (server.host.lowercase() !in rejectedRouteAddrs) {
                addOrEnrich(server)
            }
            JmDnsServerDiscovery.filterBroadcastableRoutes(allRoutes).forEach { route ->
                if (server.port > 0) {
                    val uri = JmDnsServerDiscovery.buildServerUri(route.address, server.port)
                    addOrEnrich(
                        server.copy(
                            host = route.address,
                            uri = uri,
                            interfaceName = route.interfaceName.ifBlank { server.interfaceName },
                            interfacePriority = route.priority,
                            interfaceType = route.interfaceType
                        )
                    )
                }
            }
            server.addresses.forEach { rawAddr ->
                val cleanAddr = JmDnsServerDiscovery.cleanHost(rawAddr)
                if (cleanAddr.isNotBlank() &&
                    cleanAddr.lowercase() !in rejectedRouteAddrs &&
                    server.port > 0 &&
                    !cleanAddr.equals(server.host, ignoreCase = true)
                ) {
                    val uri = JmDnsServerDiscovery.buildServerUri(cleanAddr, server.port)
                    val matchedRoute = allRoutes.firstOrNull { it.address.equals(cleanAddr, ignoreCase = true) }
                    addOrEnrich(
                        server.copy(
                            host = cleanAddr,
                            uri = uri,
                            interfaceName = matchedRoute?.interfaceName?.ifBlank { server.interfaceName } ?: server.interfaceName,
                            interfacePriority = matchedRoute?.priority,
                            interfaceType = matchedRoute?.interfaceType.orEmpty()
                        )
                    )
                }
            }
        }
        extraUris.forEach { raw ->
            val norm = AaxionRetrofitFactory.normalizeBaseUrl(raw)
            if (norm.isNotBlank() && norm !in byUri) {
                val host = JmDnsServerDiscovery.cleanHost(NetworkRouting.extractHost(norm))
                val port = extractPort(norm) ?: 8080
                if (host.isNotBlank()) {
                    addOrEnrich(
                        DiscoveredServer(
                            name = host,
                            host = host,
                            port = port,
                            uri = norm
                        )
                    )
                }
            }
        }
        return byUri.values.toList()
    }

    private fun verifyServerAuth(candidateUri: String): Boolean {
        val currentToken = tokenProvider()?.trim()?.takeIf { it.isNotBlank() }
        if (currentToken != null) {
            val code = probeRootPathStatus(candidateUri, currentToken)
            if (code in 200..299) return true
            if (code == 403 && probeAuthMeStatus(candidateUri, currentToken) in 200..299) return true
            if (code !in setOf(401, 403)) return false
        }

        val refreshed = runCatching { refreshTokenForServer?.invoke(candidateUri) ?: false }.getOrDefault(false)
        if (!refreshed) return false

        val freshToken = tokenProvider()?.trim()?.takeIf { it.isNotBlank() } ?: return false
        val codeAfterRefresh = probeRootPathStatus(candidateUri, freshToken)
        return codeAfterRefresh in 200..299 ||
            (codeAfterRefresh == 403 && probeAuthMeStatus(candidateUri, freshToken) in 200..299)
    }

    private fun probeAuthMeStatus(serverUri: String, rawToken: String): Int {
        val bearer = if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken else "Bearer $rawToken"
        val url = ApiEndpoints.url(serverUri, ApiEndpoints.AUTH.ME)
        val req = runCatching {
            Request.Builder()
                .url(url)
                .header("Authorization", bearer)
                .get()
                .build()
        }.getOrNull() ?: return -1

        return try {
            probeClient.newCall(req).execute().use { it.code }
        } catch (_: Exception) {
            -1
        }
    }

    private fun probeRootPathStatus(serverUri: String, rawToken: String): Int {
        val bearer = if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken else "Bearer $rawToken"
        val url = ApiEndpoints.url(serverUri, ApiEndpoints.SYSTEM.GET_ROOT_PATH)
        val req = runCatching {
            Request.Builder()
                .url(url)
                .header("Authorization", bearer)
                .get()
                .build()
        }.getOrNull() ?: return -1

        return try {
            probeClient.newCall(req).execute().use { it.code }
        } catch (_: Exception) {
            -1
        }
    }

    companion object {
        fun matchesExpectedDeviceId(candidateDeviceId: String, expectedDeviceId: String): Boolean {
            val cleanExpected = expectedDeviceId.trim()
            val cleanCandidate = candidateDeviceId.trim()
            if (cleanExpected.isBlank() || cleanCandidate.isBlank()) return true
            return cleanCandidate == cleanExpected
        }

        fun extractPort(uri: String): Int? {
            if (uri.isBlank()) return null
            return runCatching {
                val parsed = URI(AaxionRetrofitFactory.normalizeBaseUrl(uri))
                if (parsed.port > 0) parsed.port else null
            }.getOrNull()
        }

        fun rankCheckedEndpoints(
            endpoints: List<CheckedServerEndpoint>,
            currentServerUri: String = "",
            expectedPort: Int? = extractPort(currentServerUri),
            expectedDeviceId: String = "",
            requireAuthVerification: Boolean = true
        ): List<CheckedServerEndpoint> {
            val cleanCurrent = AaxionRetrofitFactory.normalizeBaseUrl(currentServerUri)
            val cleanDeviceId = expectedDeviceId.trim()
            return endpoints.sortedWith(
                compareBy<CheckedServerEndpoint>(
                    // Working & auth-verified endpoints always rank first
                    { if (requireAuthVerification) !(it.isReachable && it.authVerified) else !it.isReachable },
                    { !it.isReachable },
                    // Prefer matching device_id when available
                    { cleanDeviceId.isNotBlank() && it.deviceId != cleanDeviceId },
                    // Prefer server-reported interface priority (0 Ethernet -> 1 6GHz -> 2 5GHz -> 3 2.4GHz),
                    // falling back to hostPriority(host) when `routes` TXT is absent.
                    { it.effectivePriority() },
                    // Prefer same port as configured session
                    { expectedPort != null && it.port != expectedPort },
                    // Fastest ping latency wins
                    { it.latencyMs ?: Long.MAX_VALUE },
                    // Stable tie-breaker preferring active URI when tied
                    { !it.uri.equals(cleanCurrent, ignoreCase = true) },
                    { it.uri }
                )
            )
        }

        fun prioritizeCandidates(
            servers: List<DiscoveredServer>,
            currentServerUri: String,
            expectedPort: Int?,
            expectedDeviceId: String = ""
        ): List<DiscoveredServer> {
            val cleanCurrent = AaxionRetrofitFactory.normalizeBaseUrl(currentServerUri)
            val cleanDeviceId = expectedDeviceId.trim()
            return servers.sortedWith(
                compareBy<DiscoveredServer>(
                    { cleanDeviceId.isNotBlank() && it.deviceId != cleanDeviceId },
                    { it.effectivePriority() },
                    { AaxionRetrofitFactory.normalizeBaseUrl(it.uri).equals(cleanCurrent, ignoreCase = true) },
                    { expectedPort != null && it.port != expectedPort },
                    { it.name.lowercase() }
                )
            )
        }
    }
}

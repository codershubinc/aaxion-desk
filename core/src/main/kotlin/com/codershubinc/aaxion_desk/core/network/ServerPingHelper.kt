package com.codershubinc.aaxion_desk.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.max

data class ServerPingStatus(
    val serverUri: String,
    val isReachable: Boolean,
    val latencyMs: Long? = null,
    val serverStatus: String? = null,
    val serverMessage: String? = null,
    val errorMessage: String? = null,
    val checkedAtMs: Long = System.currentTimeMillis()
)

/**
 * Fast server health & latency check hitting [ApiEndpoints.SYSTEM.GET_ROOT_PATH]
 * via [HttpClientFactory.pingClient] for LAN and [HttpClientFactory.remotePingClient]
 * for remote/tunnel URLs.
 */
class ServerPingHelper(
    private val pingClient: OkHttpClient = HttpClientFactory.pingClient,
    private val remotePingClient: OkHttpClient = HttpClientFactory.remotePingClient,
    private val tokenProvider: () -> String? = { HttpClientFactory.currentTokenProvider?.invoke() },
    private val refreshTokenForServer: ((String) -> Boolean)? = { uri ->
        HttpClientFactory.currentRefreshAction?.invoke(uri) ?: false
    }
) {

    suspend fun ping(serverUri: String): ServerPingStatus = withContext(Dispatchers.IO) {
        val cleanUri = AaxionRetrofitFactory.normalizeBaseUrl(serverUri)
        if (cleanUri.isBlank()) {
            return@withContext ServerPingStatus(
                serverUri = "",
                isReachable = false,
                errorMessage = "Server URL is empty"
            )
        }

        val client = if (NetworkRouting.isLocalConnection(cleanUri)) pingClient else remotePingClient
        val pingUrl = ApiEndpoints.pingUrl(cleanUri)
        val rawToken = tokenProvider()?.trim()?.takeIf { it.isNotBlank() }

        val firstAttempt = executeRootPing(client, cleanUri, pingUrl, rawToken)
        if (firstAttempt.httpCode == 403 && rawToken != null) {
            val meAttempt = executeRootPing(client, cleanUri, ApiEndpoints.url(cleanUri, ApiEndpoints.AUTH.ME), rawToken)
            if (meAttempt.status.isReachable) {
                return@withContext meAttempt.status
            }
        }
        if (firstAttempt.httpCode == 401 && rawToken != null) {
            val refreshed = runCatching { refreshTokenForServer?.invoke(cleanUri) ?: false }.getOrDefault(false)
            if (refreshed) {
                val freshToken = tokenProvider()?.trim()?.takeIf { it.isNotBlank() }
                return@withContext executeRootPing(client, cleanUri, pingUrl, freshToken).status
            }
        }
        firstAttempt.status
    }

    private data class PingAttempt(
        val status: ServerPingStatus,
        val httpCode: Int? = null
    )

    private fun executeRootPing(
        client: OkHttpClient,
        cleanUri: String,
        targetPingUrl: String,
        rawToken: String?
    ): PingAttempt {
        val request = try {
            val builder = Request.Builder().url(targetPingUrl).get()
            if (rawToken != null) {
                val bearer = if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken else "Bearer $rawToken"
                builder.header("Authorization", bearer)
            }
            builder.build()
        } catch (e: Exception) {
            return PingAttempt(
                status = ServerPingStatus(
                    serverUri = cleanUri,
                    isReachable = false,
                    errorMessage = e.message ?: "Invalid server URL"
                )
            )
        }

        val startNs = System.nanoTime()
        return try {
            client.newCall(request).execute().use { response ->
                val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
                if (response.isSuccessful) {
                    return PingAttempt(
                        status = ServerPingStatus(
                            serverUri = cleanUri,
                            isReachable = true,
                            latencyMs = elapsedMs,
                            serverStatus = "ok"
                        ),
                        httpCode = response.code
                    )
                }

                // Before login (no token yet), 401/403 from GET_ROOT_PATH proves an Aaxion Server is live.
                if (rawToken == null && response.code in setOf(401, 403)) {
                    return PingAttempt(
                        status = ServerPingStatus(
                            serverUri = cleanUri,
                            isReachable = true,
                            latencyMs = elapsedMs,
                            serverStatus = "ok",
                            serverMessage = "Authentication required"
                        ),
                        httpCode = response.code
                    )
                }

                DiscoveryLog.info("Ping", "GET $targetPingUrl -> HTTP ${response.code} (${elapsedMs}ms)")
                PingAttempt(
                    status = ServerPingStatus(
                        serverUri = cleanUri,
                        isReachable = false,
                        latencyMs = elapsedMs,
                        errorMessage = "HTTP ${response.code} ($targetPingUrl)"
                    ),
                    httpCode = response.code
                )
            }
        } catch (e: Exception) {
            val msg = e.message?.takeIf { it.isNotBlank() } ?: "Unreachable"
            DiscoveryLog.info("Ping", "GET $targetPingUrl -> ERR $msg")
            PingAttempt(
                status = ServerPingStatus(
                    serverUri = cleanUri,
                    isReachable = false,
                    errorMessage = msg
                )
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePing(
        serverUriFlow: Flow<String?>,
        intervalMs: Long = DEFAULT_PING_INTERVAL_MS,
        manualRefreshTrigger: Flow<Unit> = flowOf(Unit)
    ): Flow<ServerPingStatus?> {
        return combine(
            serverUriFlow.map { it?.trim().orEmpty() }.distinctUntilChanged(),
            manualRefreshTrigger.onStart { emit(Unit) }
        ) { uri, _ -> uri }
            .flatMapLatest { uri ->
                if (uri.isBlank()) {
                    flowOf(null)
                } else {
                    flow {
                        while (currentCoroutineContext().isActive) {
                            emit(ping(uri))
                            delay(intervalMs)
                        }
                    }
                }
            }
    }

    companion object {
        const val DEFAULT_PING_INTERVAL_MS = 30_000L
    }
}

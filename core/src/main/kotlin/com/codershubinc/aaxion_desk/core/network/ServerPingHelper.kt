package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.AppConstants
import com.codershubinc.aaxion_desk.core.model.PingResponse
import com.google.gson.Gson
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
 * Fast server health & latency check using [HttpClientFactory.pingClient] for LAN
 * and [HttpClientFactory.remotePingClient] for remote/tunnel URLs, with an authenticated
 * fallback probe to [ApiEndpoints.SYSTEM.GET_ROOT_PATH] if `/api/v1/ping` returns 401/403/404.
 */
class ServerPingHelper(
    private val pingClient: OkHttpClient = HttpClientFactory.pingClient,
    private val remotePingClient: OkHttpClient = HttpClientFactory.remotePingClient,
    private val tokenProvider: () -> String? = { HttpClientFactory.currentTokenProvider?.invoke() }
) {
    private val gson = Gson()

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
        val request = try {
            Request.Builder().url(pingUrl).get().build()
        } catch (e: Exception) {
            return@withContext ServerPingStatus(
                serverUri = cleanUri,
                isReachable = false,
                errorMessage = e.message ?: "Invalid server URL"
            )
        }

        val startNs = System.nanoTime()
        try {
            client.newCall(request).execute().use { response ->
                val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
                if (response.isSuccessful) {
                    val bodyStr = response.body?.string().orEmpty()
                    val parsed = try {
                        if (bodyStr.isNotBlank()) gson.fromJson(bodyStr, PingResponse::class.java) else null
                    } catch (_: Exception) {
                        null
                    }
                    return@withContext ServerPingStatus(
                        serverUri = cleanUri,
                        isReachable = true,
                        latencyMs = elapsedMs,
                        serverStatus = parsed?.status ?: "ok",
                        serverMessage = parsed?.message
                    )
                }

                // Fallback probe if /api/v1/ping is protected or absent on this server build
                if (response.code in setOf(401, 403, 404)) {
                    val fallback = tryAuthenticatedRootProbe(client, cleanUri)
                    if (fallback != null) {
                        return@withContext fallback
                    }
                }

                ServerPingStatus(
                    serverUri = cleanUri,
                    isReachable = false,
                    latencyMs = elapsedMs,
                    errorMessage = "HTTP ${response.code}"
                )
            }
        } catch (e: Exception) {
            ServerPingStatus(
                serverUri = cleanUri,
                isReachable = false,
                errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "Unreachable"
            )
        }
    }

    private fun tryAuthenticatedRootProbe(client: OkHttpClient, cleanUri: String): ServerPingStatus? {
        val rawToken = tokenProvider()?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val bearer = if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken else "Bearer $rawToken"
        val fallbackUrl = ApiEndpoints.url(cleanUri, ApiEndpoints.SYSTEM.GET_ROOT_PATH)
        val req = runCatching {
            Request.Builder()
                .url(fallbackUrl)
                .header("Authorization", bearer)
                .get()
                .build()
        }.getOrNull() ?: return null

        val startNs = System.nanoTime()
        return try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
                ServerPingStatus(
                    serverUri = cleanUri,
                    isReachable = true,
                    latencyMs = elapsedMs,
                    serverStatus = "ok"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePing(
        serverUriFlow: Flow<String?>,
        intervalMs: Long = AppConstants.DEFAULT_PING_INTERVAL_MS,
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
}

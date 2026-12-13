package com.codershubinc.aaxion_desk.core.network

import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Synchronized HTTP 401 authenticator that refreshes the short-lived access token
 * once and retries the failed request using [HEADER_RETRY_AUTH] to prevent loops.
 */
class TokenRefreshAuthenticator(
    private val tokenProvider: () -> String? = { HttpClientFactory.currentTokenProvider?.invoke() },
    private val refreshAction: (serverUri: String) -> Boolean = { serverUri ->
        HttpClientFactory.currentRefreshAction?.invoke(serverUri) ?: false
    }
) : Authenticator {

    companion object {
        const val HEADER_RETRY_AUTH = "X-Retry-Auth"
        private val refreshLock = Any()

        fun extractServerUri(request: Request): String {
            val url = request.url
            return if ((url.scheme == "http" && url.port == 80) || (url.scheme == "https" && url.port == 443)) {
                "${url.scheme}://${url.host}"
            } else {
                "${url.scheme}://${url.host}:${url.port}"
            }
        }
    }

    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        if (request.header(HEADER_RETRY_AUTH) != null || responseCount(response) >= 2) {
            return null
        }

        if (AuthInterceptor.isUnauthenticatedPath(request.url.encodedPath)) {
            return null
        }

        val originalToken = request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.removePrefix("bearer ")
            ?.trim()

        synchronized(refreshLock) {
            val currentToken = tokenProvider()
                ?.removePrefix("Bearer ")
                ?.removePrefix("bearer ")
                ?.trim()

            if (!currentToken.isNullOrBlank() && currentToken != originalToken) {
                return request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .header(HEADER_RETRY_AUTH, "true")
                    .build()
            }

            val serverUri = extractServerUri(request)
            if (refreshAction(serverUri)) {
                val newToken = tokenProvider()
                    ?.removePrefix("Bearer ")
                    ?.removePrefix("bearer ")
                    ?.trim()
                if (!newToken.isNullOrBlank()) {
                    return request.newBuilder()
                        .header("Authorization", "Bearer $newToken")
                        .header(HEADER_RETRY_AUTH, "true")
                        .build()
                }
            }
        }
        return null
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

package com.codershubinc.aaxion_desk.core

/**
 * Centralized application identity and network constants for AaxionDesk.
 */
object AppConstants {
    const val APP_NAME = "AaxionDesk"
    const val APP_TAGLINE = "Personal Cloud Drive & Media Streaming Client"
    const val MAINTAINER = "CodersHub Inc."
    const val APP_ID = "aaxion-desk"

    const val VERSION_NAME = "0.1.0"
    const val VERSION_CODE = 1
    const val VERSION_CODENAME = "Grey Matter"

    const val DEFAULT_PING_INTERVAL_MS = 30_000L
    const val TOKEN_REFRESH_INTERVAL_MS = 4 * 60 * 60 * 1000L
    const val CHUNK_SIZE_BYTES = 50 * 1024 * 1024L // 50 MB for remote/tunnel uploads
}

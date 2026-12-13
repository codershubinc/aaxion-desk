package com.codershubinc.aaxion_desk.core.network

/**
 * Pure JVM network routing helpers for distinguishing local LAN/loopback hosts
 * from remote/tunnel endpoints (which require 50 MB chunked uploads).
 */
object NetworkRouting {

    fun extractHost(uri: String): String {
        val withoutScheme = if (uri.contains("://")) uri.substringAfter("://") else uri
        val withoutPath = withoutScheme.substringBefore("/").substringBefore("?")
        return if (withoutPath.startsWith("[")) {
            withoutPath.substringBefore("]") + "]"
        } else {
            withoutPath.substringBefore(":")
        }
    }

    fun isLocalConnection(uri: String): Boolean {
        if (uri.isBlank()) return false
        val host = extractHost(uri).trim().lowercase()
        if (host == "localhost" || host == "127.0.0.1" || host == "[::1]") return true
        if (host.startsWith("192.168.")) return true
        if (host.startsWith("10.")) return true
        if (host.startsWith("172.")) {
            val parts = host.split(".")
            if (parts.size >= 2) {
                val second = parts[1].toIntOrNull()
                if (second != null && second in 16..31) return true
            }
        }
        return false
    }
}

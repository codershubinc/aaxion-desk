package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.model.DeviceInfo
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission

data class AuthSession(
    @SerializedName("server_uri") val serverUri: String,
    @SerializedName("master_token") val masterToken: String,
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("username") val username: String = "",
    @SerializedName("device_id") val deviceId: String = "",
    @SerializedName("device_name") val deviceName: String = "",
    @SerializedName("last_refresh_ms") val lastRefreshMs: Long = 0L
)

/**
 * Persists and manages Aaxion Server authentication tokens on desktop under [DesktopAppPaths.configDir].
 */
class TokenManager(
    private val configDir: Path = DesktopAppPaths.configDir
) {
    private val filePath: Path = configDir.resolve("auth_session.json")
    private val lock = Any()
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private val _session = MutableStateFlow(loadFromDisk())
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    val currentSession: AuthSession?
        get() = _session.value

    fun isLoggedIn(): Boolean {
        val current = _session.value ?: return false
        return current.serverUri.isNotBlank() &&
            (current.accessToken.isNotBlank() || current.masterToken.isNotBlank())
    }

    fun getServerUri(): String? = _session.value?.serverUri?.takeIf { it.isNotBlank() }

    fun getMasterToken(): String? = _session.value?.masterToken?.takeIf { it.isNotBlank() }

    fun getAccessToken(): String? = _session.value?.accessToken?.takeIf { it.isNotBlank() }

    fun saveSession(
        serverUri: String,
        masterToken: String,
        accessToken: String,
        username: String = "",
        deviceInfo: DeviceInfo? = null,
        nowMs: Long = System.currentTimeMillis()
    ): AuthSession {
        val newSession = AuthSession(
            serverUri = serverUri.trim().trimEnd('/'),
            masterToken = masterToken.trim(),
            accessToken = accessToken.trim(),
            username = username.trim(),
            deviceId = deviceInfo?.id.orEmpty(),
            deviceName = deviceInfo?.name.orEmpty(),
            lastRefreshMs = nowMs
        )
        synchronized(lock) {
            writeToDisk(newSession)
            _session.value = newSession
        }
        return newSession
    }

    fun updateAccessToken(accessToken: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cleanToken = accessToken.trim()
        if (cleanToken.isBlank()) return false
        synchronized(lock) {
            val current = _session.value ?: return false
            val updated = current.copy(accessToken = cleanToken, lastRefreshMs = nowMs)
            writeToDisk(updated)
            _session.value = updated
            return true
        }
    }

    /**
     * Updates the active session's base server URI (e.g. after `_aaxion._tcp` mDNS IP failover)
     * and persists the updated session atomically to disk.
     */
    fun updateServerUri(serverUri: String): Boolean {
        val cleanUri = serverUri.trim().trimEnd('/')
        if (cleanUri.isBlank()) return false
        synchronized(lock) {
            val current = _session.value ?: return false
            if (current.serverUri.equals(cleanUri, ignoreCase = true)) return false
            val updated = current.copy(serverUri = cleanUri)
            writeToDisk(updated)
            _session.value = updated
            return true
        }
    }

    /**
     * Backfills/updates persisted authenticated server device identity (`device_id`, `device_name`)
     * in `auth_session.json`.
     */
    fun updateDeviceInfo(deviceId: String, deviceName: String): Boolean {
        val cleanId = deviceId.trim()
        val cleanName = deviceName.trim()
        if (cleanId.isBlank() && cleanName.isBlank()) return false
        synchronized(lock) {
            val current = _session.value ?: return false
            val nextId = cleanId.ifBlank { current.deviceId }
            val nextName = cleanName.ifBlank { current.deviceName }
            if (nextId == current.deviceId && nextName == current.deviceName) return false
            val updated = current.copy(deviceId = nextId, deviceName = nextName)
            writeToDisk(updated)
            _session.value = updated
            return true
        }
    }

    fun clearSession() {
        synchronized(lock) {
            _session.value = null
            try {
                Files.deleteIfExists(filePath)
            } catch (_: Exception) {
                // Best-effort removal
            }
        }
    }

    fun needsProactiveRefresh(nowMs: Long = System.currentTimeMillis()): Boolean {
        val current = _session.value ?: return false
        if (current.masterToken.isBlank()) return false
        if (current.accessToken.isBlank()) return true
        if (current.lastRefreshMs <= 0L) return true
        return (nowMs - current.lastRefreshMs) >= TOKEN_REFRESH_INTERVAL_MS
    }

    private fun loadFromDisk(): AuthSession? {
        return try {
            if (!Files.exists(filePath)) return null
            val raw = Files.readString(filePath)
            if (raw.isNullOrBlank()) return null
            val parsed = gson.fromJson(raw, AuthSession::class.java) ?: return null
            if (parsed.serverUri.isBlank() || (parsed.masterToken.isBlank() && parsed.accessToken.isBlank())) {
                null
            } else {
                parsed
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeToDisk(session: AuthSession) {
        Files.createDirectories(configDir)
        val tmpFile = configDir.resolve("auth_session.json.tmp")
        Files.writeString(tmpFile, gson.toJson(session))
        restrictPermissions(tmpFile)
        try {
            Files.move(tmpFile, filePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Exception) {
            Files.move(tmpFile, filePath, StandardCopyOption.REPLACE_EXISTING)
        }
        restrictPermissions(filePath)
    }

    private fun restrictPermissions(path: Path) {
        try {
            val ownerOnly = setOf(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE
            )
            Files.setPosixFilePermissions(path, ownerOnly)
        } catch (_: Exception) {
            // Non-POSIX filesystems (e.g. Windows) do not support POSIX file permissions
        }
    }

    companion object {
        const val TOKEN_REFRESH_INTERVAL_MS = 4 * 60 * 60 * 1000L
    }
}

package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.model.AccentTheme
import com.codershubinc.aaxion_desk.core.model.IconPackTheme
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

data class SavedServerProfile(
    @SerializedName("uri") val uri: String,
    @SerializedName("name") val name: String = "",
    @SerializedName("last_connected_ms") val lastConnectedMs: Long = 0L
)

data class DesktopPreferences(
    @SerializedName("server_uri") val serverUri: String = "",
    @SerializedName("tunnel_server_uri") val tunnelServerUri: String = "",
    @SerializedName("saved_servers") val savedServers: List<SavedServerProfile> = emptyList(),
    @SerializedName("accent_theme_id") val accentThemeId: String = AccentTheme.SAPPHIRE_BLUE.id,
    @SerializedName("icon_pack_theme_id") val iconPackThemeId: String = IconPackTheme.MINIMAL_ROUNDED.id,
    @SerializedName("omdb_api_key") val omdbApiKey: String = "",
    @SerializedName("watch_library_base_url") val watchLibraryBaseUrl: String = "",
    @SerializedName("watch_library_api_key") val watchLibraryApiKey: String = "",
    @SerializedName("watch_library_blocklist_ids") val watchLibraryBlocklistIds: Set<String> = emptySet(),
    @SerializedName("watch_library_blocklist_titles") val watchLibraryBlocklistTitles: Set<String> = emptySet(),
    @SerializedName("directory_types") val directoryTypes: Map<String, String> = emptyMap(),
    @SerializedName("drive_view_mode") val driveViewMode: String = "GRID",
    @SerializedName("drive_open_mode") val driveOpenMode: String = "DOUBLE_CLICK",
    @SerializedName("preferred_audio_lang") val preferredAudioLang: String? = null,
    @SerializedName("preferred_audio_raw_name") val preferredAudioRawName: String? = null,
    @SerializedName("preferred_subtitle_lang") val preferredSubtitleLang: String? = null,
    @SerializedName("preferred_subtitle_raw_name") val preferredSubtitleRawName: String? = null,
    @SerializedName("subtitles_enabled") val subtitlesEnabled: Boolean? = null,
    @SerializedName("track_prefs_updated_at_ms") val trackPrefsUpdatedAtMs: Long = 0L,
    @SerializedName("track_prefs_dirty") val trackPrefsDirty: Boolean = false,
    @SerializedName("stats_device_id") val statsDeviceId: String = "",
    @SerializedName("last_synced_user_id") val lastSyncedUserId: Long = 0L
) {
    val accentTheme: AccentTheme
        get() = AccentTheme.fromId(accentThemeId)

    val iconPackTheme: IconPackTheme
        get() = IconPackTheme.fromId(iconPackThemeId)

    val doubleClickToOpen: Boolean
        get() = driveOpenMode != "SINGLE_CLICK"
}

/**
 * Atomic JSON-backed desktop preferences store under [DesktopAppPaths.configDir].
 */
class PreferencesStore(
    private val configDir: Path = DesktopAppPaths.configDir
) {
    private val filePath: Path = configDir.resolve("preferences.json")
    private val lock = Any()
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private val _preferences = MutableStateFlow(loadFromDisk())
    val preferences: StateFlow<DesktopPreferences> = _preferences.asStateFlow()

    val current: DesktopPreferences
        get() = _preferences.value

    fun update(transform: (DesktopPreferences) -> DesktopPreferences): DesktopPreferences {
        synchronized(lock) {
            val updated = transform(_preferences.value)
            writeToDisk(updated)
            _preferences.value = updated
            return updated
        }
    }

    fun setServerUri(uri: String) {
        val clean = uri.trim().trimEnd('/')
        update { it.copy(serverUri = clean) }
    }

    fun setTunnelServerUri(uri: String): String {
        val normalized = normalizeTunnelUri(uri)
        update { it.copy(tunnelServerUri = normalized) }
        return normalized
    }

    companion object {
        fun normalizeTunnelUri(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                val host = trimmed.substringBefore("/").substringBefore(":").lowercase()
                val isLocal = host == "localhost" || host == "127.0.0.1" || host.startsWith("192.168.") || host.startsWith("10.")
                if (isLocal) "http://$trimmed" else "https://$trimmed"
            }
        }
    }

    fun saveServerProfile(uri: String, name: String = "", connectedAtMs: Long = System.currentTimeMillis()) {
        val cleanUri = uri.trim().trimEnd('/')
        if (cleanUri.isBlank()) return
        val cleanName = name.trim().ifBlank { cleanUri.substringAfter("://").substringBefore("/") }
        update { prefs ->
            val filtered = prefs.savedServers.filterNot { it.uri.equals(cleanUri, ignoreCase = true) }
            val updatedList = listOf(SavedServerProfile(uri = cleanUri, name = cleanName, lastConnectedMs = connectedAtMs)) + filtered
            prefs.copy(serverUri = cleanUri, savedServers = updatedList.take(10))
        }
    }

    fun removeServerProfile(uri: String) {
        val cleanUri = uri.trim().trimEnd('/')
        update { prefs ->
            prefs.copy(savedServers = prefs.savedServers.filterNot { it.uri.equals(cleanUri, ignoreCase = true) })
        }
    }

    fun setAccentTheme(theme: AccentTheme) {
        update { it.copy(accentThemeId = theme.id) }
    }

    fun setIconPackTheme(theme: IconPackTheme) {
        update { it.copy(iconPackThemeId = theme.id) }
    }

    fun setOmdbApiKey(apiKey: String) {
        update { it.copy(omdbApiKey = apiKey.trim()) }
    }

    fun setWatchLibraryConfig(baseUrl: String, apiKey: String) {
        update {
            it.copy(
                watchLibraryBaseUrl = baseUrl.trim().trimEnd('/'),
                watchLibraryApiKey = apiKey.trim()
            )
        }
    }

    fun setDriveViewMode(mode: String) {
        update { it.copy(driveViewMode = mode) }
    }

    fun setDoubleClickToOpen(enabled: Boolean) {
        update { it.copy(driveOpenMode = if (enabled) "DOUBLE_CLICK" else "SINGLE_CLICK") }
    }

    fun setPreferredAudioTrack(canonicalLang: String, rawTrackName: String) {
        val cleanLang = canonicalLang.trim().takeIf { it.isNotBlank() }
        val cleanRaw = rawTrackName.trim().takeIf { it.isNotBlank() }
        update {
            it.copy(
                preferredAudioLang = cleanLang,
                preferredAudioRawName = cleanRaw,
                trackPrefsUpdatedAtMs = System.currentTimeMillis(),
                trackPrefsDirty = true
            )
        }
    }

    fun setPreferredSubtitleTrack(canonicalLang: String, rawTrackName: String) {
        val cleanLang = canonicalLang.trim().takeIf { it.isNotBlank() }
        val cleanRaw = rawTrackName.trim().takeIf { it.isNotBlank() }
        update {
            it.copy(
                subtitlesEnabled = true,
                preferredSubtitleLang = cleanLang,
                preferredSubtitleRawName = cleanRaw,
                trackPrefsUpdatedAtMs = System.currentTimeMillis(),
                trackPrefsDirty = true
            )
        }
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        update {
            it.copy(
                subtitlesEnabled = enabled,
                trackPrefsUpdatedAtMs = System.currentTimeMillis(),
                trackPrefsDirty = true
            )
        }
    }

    fun clearTrackPreferences() {
        update {
            it.copy(
                preferredAudioLang = null,
                preferredAudioRawName = null,
                preferredSubtitleLang = null,
                preferredSubtitleRawName = null,
                subtitlesEnabled = null,
                trackPrefsUpdatedAtMs = System.currentTimeMillis(),
                trackPrefsDirty = true
            )
        }
    }

    fun markTrackPrefsSynced(syncedAtMs: Long) {
        synchronized(lock) {
            val existing = _preferences.value
            if (!existing.trackPrefsDirty || existing.trackPrefsUpdatedAtMs > syncedAtMs) return
            val updated = existing.copy(trackPrefsDirty = false)
            writeToDisk(updated)
            _preferences.value = updated
        }
    }

    fun applyRemoteTrackPreferencesIfNewer(
        preferredAudioLang: String?,
        preferredSubtitleLang: String?,
        subtitlesEnabled: Boolean?,
        updatedAtMs: Long
    ): Boolean {
        if (updatedAtMs <= 0L) return false
        synchronized(lock) {
            val existing = _preferences.value
            if (updatedAtMs <= existing.trackPrefsUpdatedAtMs) return false
            val updated = existing.copy(
                preferredAudioLang = preferredAudioLang?.trim()?.takeIf { it.isNotBlank() } ?: existing.preferredAudioLang,
                preferredSubtitleLang = preferredSubtitleLang?.trim()?.takeIf { it.isNotBlank() } ?: existing.preferredSubtitleLang,
                subtitlesEnabled = subtitlesEnabled ?: existing.subtitlesEnabled,
                trackPrefsUpdatedAtMs = updatedAtMs,
                trackPrefsDirty = false
            )
            writeToDisk(updated)
            _preferences.value = updated
            return true
        }
    }

    fun getOrCreateStatsDeviceId(): String {
        val existing = current.statsDeviceId.trim()
        if (existing.isNotBlank()) return existing
        synchronized(lock) {
            val rechecked = _preferences.value.statsDeviceId.trim()
            if (rechecked.isNotBlank()) return rechecked
            val generated = UUID.randomUUID().toString()
            val updated = _preferences.value.copy(statsDeviceId = generated)
            writeToDisk(updated)
            _preferences.value = updated
            return generated
        }
    }

    fun setLastSyncedUserId(userId: Long) {
        if (userId <= 0L) return
        synchronized(lock) {
            if (_preferences.value.lastSyncedUserId == userId) return
            val updated = _preferences.value.copy(lastSyncedUserId = userId)
            writeToDisk(updated)
            _preferences.value = updated
        }
    }

    fun getStatsDeviceName(): String {
        return runCatching { InetAddress.getLocalHost().hostName?.trim()?.takeIf { it.isNotBlank() } }
            .getOrNull()
            ?: "AaxionDesk"
    }

    private fun loadFromDisk(): DesktopPreferences {
        return try {
            if (!Files.exists(filePath)) return DesktopPreferences()
            val raw = Files.readString(filePath)
            if (raw.isNullOrBlank()) return DesktopPreferences()
            gson.fromJson(raw, DesktopPreferences::class.java)?.sanitize() ?: DesktopPreferences()
        } catch (_: Exception) {
            DesktopPreferences()
        }
    }

    private fun writeToDisk(prefs: DesktopPreferences) {
        Files.createDirectories(configDir)
        val tmpFile = configDir.resolve("preferences.json.tmp")
        Files.writeString(tmpFile, gson.toJson(prefs))
        try {
            Files.move(tmpFile, filePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Exception) {
            Files.move(tmpFile, filePath, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun DesktopPreferences.sanitize(): DesktopPreferences = copy(
        serverUri = serverUri.orEmpty(),
        tunnelServerUri = normalizeTunnelUri(tunnelServerUri.orEmpty()),
        savedServers = savedServers.orEmpty(),
        accentThemeId = accentThemeId.ifBlank { AccentTheme.SAPPHIRE_BLUE.id },
        iconPackThemeId = iconPackThemeId.ifBlank { IconPackTheme.MINIMAL_ROUNDED.id },
        omdbApiKey = omdbApiKey.orEmpty(),
        watchLibraryBaseUrl = watchLibraryBaseUrl.orEmpty(),
        watchLibraryApiKey = watchLibraryApiKey.orEmpty(),
        watchLibraryBlocklistIds = watchLibraryBlocklistIds.orEmpty(),
        watchLibraryBlocklistTitles = watchLibraryBlocklistTitles.orEmpty(),
        directoryTypes = directoryTypes.orEmpty(),
        driveViewMode = driveViewMode.ifBlank { "GRID" },
        driveOpenMode = driveOpenMode.orEmpty().ifBlank { "DOUBLE_CLICK" },
        preferredAudioLang = preferredAudioLang?.trim()?.takeIf { it.isNotBlank() },
        preferredAudioRawName = preferredAudioRawName?.trim()?.takeIf { it.isNotBlank() },
        preferredSubtitleLang = preferredSubtitleLang?.trim()?.takeIf { it.isNotBlank() },
        preferredSubtitleRawName = preferredSubtitleRawName?.trim()?.takeIf { it.isNotBlank() },
        statsDeviceId = statsDeviceId.orEmpty().trim()
    )

    fun isWatchLibraryConfigured(): Boolean =
        current.watchLibraryApiKey.isNotBlank() || current.watchLibraryBaseUrl.isNotBlank()

    fun isNeverAddToWatchLibrary(imdbId: String?, title: String?): Boolean {
        val prefs = current
        val cleanId = imdbId?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "not_found" }
        val cleanTitle = title?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        return (cleanId != null && cleanId in prefs.watchLibraryBlocklistIds) ||
            (cleanTitle != null && cleanTitle in prefs.watchLibraryBlocklistTitles)
    }

    fun setNeverAddToWatchLibrary(imdbId: String?, title: String?, neverAdd: Boolean) {
        val cleanId = imdbId?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "not_found" }
        val cleanTitle = title?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        if (cleanId == null && cleanTitle == null) return
        update { prefs ->
            val newIds = prefs.watchLibraryBlocklistIds.toMutableSet()
            val newTitles = prefs.watchLibraryBlocklistTitles.toMutableSet()
            if (neverAdd) {
                if (cleanId != null) newIds.add(cleanId)
                if (cleanTitle != null) newTitles.add(cleanTitle)
            } else {
                if (cleanId != null) newIds.remove(cleanId)
                if (cleanTitle != null) newTitles.remove(cleanTitle)
            }
            prefs.copy(
                watchLibraryBlocklistIds = newIds,
                watchLibraryBlocklistTitles = newTitles
            )
        }
    }

    fun clearWatchLibraryBlocklist() {
        update {
            it.copy(
                watchLibraryBlocklistIds = emptySet(),
                watchLibraryBlocklistTitles = emptySet()
            )
        }
    }

    fun setDirectoryTypesMap(map: Map<String, String>) {
        update { it.copy(directoryTypes = map) }
    }
}

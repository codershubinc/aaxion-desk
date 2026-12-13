package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists directory media designations (MOVIES, SERIES, NONE) and resolves inherited
 * media types for nested directories.
 */
class MediaDirectoryManager(private val preferencesStore: PreferencesStore) {

    private val _directoryTypes = MutableStateFlow<Map<String, DirectoryMediaType>>(loadFromPrefs())
    val directoryTypes: StateFlow<Map<String, DirectoryMediaType>> = _directoryTypes.asStateFlow()

    private fun normalizePath(path: String): String {
        var p = path.trim()
        if (p.isEmpty()) return "/"
        if (!p.startsWith('/')) p = "/$p"
        if (p.length > 1 && p.endsWith('/')) p = p.dropLast(1)
        return p
    }

    private fun loadFromPrefs(): Map<String, DirectoryMediaType> {
        val raw = preferencesStore.current.directoryTypes
        val map = mutableMapOf<String, DirectoryMediaType>()
        raw.forEach { (path, typeName) ->
            val parsed = runCatching { DirectoryMediaType.valueOf(typeName) }.getOrNull()
            if (parsed != null && parsed != DirectoryMediaType.NONE) {
                map[normalizePath(path)] = parsed
            }
        }
        return map
    }

    fun getExplicitType(path: String): DirectoryMediaType =
        _directoryTypes.value[normalizePath(path)] ?: DirectoryMediaType.NONE

    fun resolveDirectoryType(path: String): DirectoryMediaType {
        val normalized = normalizePath(path)
        val map = _directoryTypes.value
        map[normalized]?.let { if (it != DirectoryMediaType.NONE) return it }

        var current = normalized
        while (current.contains('/') && current.length > 1) {
            current = current.substringBeforeLast('/', "").ifEmpty { "/" }
            map[current]?.let { if (it != DirectoryMediaType.NONE) return it }
            if (current == "/") break
        }
        return DirectoryMediaType.NONE
    }

    fun setDirectoryType(path: String, type: DirectoryMediaType) {
        val normalized = normalizePath(path)
        val updated = _directoryTypes.value.toMutableMap()
        if (type == DirectoryMediaType.NONE) {
            updated.remove(normalized)
        } else {
            updated[normalized] = type
        }
        _directoryTypes.value = updated
        preferencesStore.setDirectoryTypesMap(updated.mapValues { it.value.name })
    }
}

package com.codershubinc.aaxion_desk.core.media.mediasession

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Coordinates desktop OS MediaSession integration (MPRIS2 over D-Bus on Linux) across video,
 * series, and music playback, including async local artwork caching and transport callbacks.
 */
class DesktopMediaSessionManager(
    private val artworkCache: MediaArtworkCache = MediaArtworkCache(),
    private val enableOsSession: Boolean = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("linux"),
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    preferredBusName: String = LinuxMprisMediaSessionBackend.BUS_NAME_BASE
) {
    private val _currentSession = MutableStateFlow<MediaSessionMetadata?>(null)
    val currentSession: StateFlow<MediaSessionMetadata?> = _currentSession.asStateFlow()

    @Volatile
    private var callbacks: MediaSessionCallbacks? = null

    private var artworkJob: Job? = null
    private var currentArtworkUrl: String? = null
    private var currentLocalArtworkUri: String? = null

    private val backend: DesktopMediaSessionBackend? = if (enableOsSession) {
        LinuxMprisMediaSessionBackend(
            callbacksProvider = { callbacks },
            preferredBusName = preferredBusName
        )
    } else {
        null
    }

    fun setCallbacks(callbacks: MediaSessionCallbacks?) {
        this.callbacks = callbacks
    }

    fun update(metadata: MediaSessionMetadata) {
        _currentSession.value = metadata

        val artUrl = metadata.artworkUrl?.trim().orEmpty()
        if (artUrl != currentArtworkUrl) {
            currentArtworkUrl = artUrl
            artworkJob?.cancel()
            currentLocalArtworkUri = if (artUrl.isNotBlank()) artworkCache.getCachedFileUri(artUrl) else null

            if (artUrl.isNotBlank() && currentLocalArtworkUri == null) {
                artworkJob = scope.launch {
                    val fetchedUri = artworkCache.getOrFetchFileUri(artUrl)
                    if (fetchedUri != null && currentArtworkUrl == artUrl) {
                        currentLocalArtworkUri = fetchedUri
                        backend?.update(_currentSession.value ?: metadata, fetchedUri)
                    }
                }
            }
        }

        val snapshot = metadata
        val artUri = currentLocalArtworkUri
        scope.launch {
            backend?.update(snapshot, artUri)
        }
    }

    fun notifySeeked(positionMs: Long) {
        _currentSession.value?.let { curr ->
            _currentSession.value = curr.copy(positionMs = positionMs.coerceAtLeast(0L))
        }
        scope.launch {
            backend?.notifySeeked(positionMs)
        }
    }

    fun clear() {
        artworkJob?.cancel()
        currentArtworkUrl = null
        currentLocalArtworkUri = null
        _currentSession.value = null
        scope.launch {
            backend?.update(null, null)
        }
    }

    fun release() {
        artworkJob?.cancel()
        _currentSession.value = null
        backend?.close()
        scope.cancel()
    }
}

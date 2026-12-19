package com.codershubinc.aaxion_desk.feature.music

import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MusicUiState(
    val tracks: List<MusicTrack> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isAddingTrack: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val filteredTracks: List<MusicTrack>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return tracks
            return tracks.filter { t ->
                t.title.contains(q, ignoreCase = true) ||
                    t.artist.contains(q, ignoreCase = true) ||
                    t.album.contains(q, ignoreCase = true) ||
                    t.filePath.substringAfterLast('/').contains(q, ignoreCase = true)
            }
        }
}

class MusicViewModel(
    private val scope: CoroutineScope,
    private val tokenManager: TokenManager,
    private val libraryRepository: MusicLibraryRepository = MusicLibraryRepository.instance
) {
    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            libraryRepository.snapshot.collect { snap ->
                _uiState.update { current ->
                    current.copy(
                        tracks = snap.tracks,
                        isLoading = snap.isLoading,
                        isAddingTrack = snap.isAddingTrack,
                        statusMessage = snap.statusMessage,
                        errorMessage = snap.errorMessage
                    )
                }
            }
        }
    }

    fun ensureLoaded(serverUri: String) {
        if (serverUri.isBlank()) return
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            libraryRepository.ensureTracksLoaded(serverUri = serverUri, token = token, forceRefresh = false)
        }
    }

    fun reset() {
        libraryRepository.clear()
        _uiState.value = MusicUiState()
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateTrackSubsPath(trackId: Long, subsPath: String) {
        libraryRepository.updateTrackSubsPath(trackId = trackId, subsPath = subsPath)
    }

    fun fetchTracks() {
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (serverUri.isBlank()) return
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            libraryRepository.ensureTracksLoaded(serverUri = serverUri, token = token, forceRefresh = true)
        }
    }

    fun addTrack(uri: String) {
        val cleanUri = uri.trim()
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (cleanUri.isBlank() || serverUri.isBlank() || _uiState.value.isAddingTrack) return
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            libraryRepository.addTrack(uri = cleanUri, serverUri = serverUri, token = token)
        }
    }
}

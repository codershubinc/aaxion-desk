package com.codershubinc.aaxion_desk.feature.music

import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.network.Fetcher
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
    private val tokenManager: TokenManager
) {
    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()
    private var loadedForUri: String? = null

    fun ensureLoaded(serverUri: String) {
        if (serverUri.isBlank() || loadedForUri == serverUri) return
        loadedForUri = serverUri
        fetchTracks()
    }

    fun reset() {
        loadedForUri = null
        _uiState.value = MusicUiState()
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateTrackSubsPath(trackId: Long, subsPath: String) {
        if (subsPath.isBlank()) return
        _uiState.update { current ->
            val updatedTracks = current.tracks.map { track ->
                if (track.id == trackId) track.copy(subsPath = subsPath) else track
            }
            current.copy(tracks = updatedTracks)
        }
    }

    fun fetchTracks() {
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (serverUri.isBlank()) return
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val token = tokenManager.getAccessToken().orEmpty()
                val res = Fetcher.getInstance().getService(serverUri).getMusicTracks("Bearer $token")
                if (res.isSuccessful) {
                    _uiState.update { it.copy(tracks = res.body().orEmpty(), isLoading = false) }
                } else {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Failed to load music (HTTP ${res.code()})")
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to load music") }
            }
        }
    }

    fun addTrack(uri: String) {
        val cleanUri = uri.trim()
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (cleanUri.isBlank() || serverUri.isBlank() || _uiState.value.isAddingTrack) return
        scope.launch {
            _uiState.update { it.copy(isAddingTrack = true, statusMessage = null, errorMessage = null) }
            try {
                val token = tokenManager.getAccessToken().orEmpty()
                val res = Fetcher.getInstance().getService(serverUri).addMusicTrack(cleanUri, "Bearer $token")
                if (res.isSuccessful) {
                    val body = res.body()
                    _uiState.update {
                        it.copy(
                            isAddingTrack = false,
                            statusMessage = body?.message ?: "Track added"
                        )
                    }
                    fetchTracks()
                } else {
                    _uiState.update {
                        it.copy(isAddingTrack = false, errorMessage = "Add track failed (HTTP ${res.code()})")
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isAddingTrack = false, errorMessage = e.localizedMessage ?: "Add track failed") }
            }
        }
    }
}

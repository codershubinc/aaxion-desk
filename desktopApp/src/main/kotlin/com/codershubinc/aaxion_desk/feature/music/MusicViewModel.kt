package com.codershubinc.aaxion_desk.feature.music

import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.core.media.music.MusicFavoritesStore
import com.codershubinc.aaxion_desk.core.media.music.MusicFilterTab
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryRepository
import com.codershubinc.aaxion_desk.core.media.music.MusicLibraryStats
import com.codershubinc.aaxion_desk.core.media.music.MusicOfflineCacheManager
import com.codershubinc.aaxion_desk.core.media.music.MusicPlaylist
import com.codershubinc.aaxion_desk.core.media.music.MusicPlaylistRepository
import com.codershubinc.aaxion_desk.core.media.music.OfflineBatchDownloadState
import com.codershubinc.aaxion_desk.core.media.music.OfflineMusicRecord
import com.codershubinc.aaxion_desk.core.media.music.computeMusicStatsSummary
import com.codershubinc.aaxion_desk.core.media.music.extractSharedMusicUrl
import com.codershubinc.aaxion_desk.core.media.music.filterMusicTracks
import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.model.UpdateTrackRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MusicUiState(
    val tracks: List<MusicTrack> = emptyList(),
    val searchQuery: String = "",
    val filterTab: MusicFilterTab = MusicFilterTab.ALL,
    val favoriteIds: Set<Long> = emptySet(),
    val offlineRecords: Map<String, OfflineMusicRecord> = emptyMap(),
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val batchDownloadState: OfflineBatchDownloadState = OfflineBatchDownloadState(),
    val playlists: List<MusicPlaylist> = emptyList(),
    val isLoading: Boolean = false,
    val isAddingTrack: Boolean = false,
    val isOfflineFallback: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val libraryStats: MusicLibraryStats
        get() = computeMusicStatsSummary(tracks)

    val filteredTracks: List<MusicTrack>
        get() = filterMusicTracks(
            tracks = tracks,
            query = searchQuery,
            filter = filterTab,
            favoriteIds = favoriteIds,
            offlinePaths = offlineRecords.keys
        )
}

class MusicViewModel(
    private val scope: CoroutineScope,
    private val tokenManager: TokenManager,
    private val libraryRepository: MusicLibraryRepository = MusicLibraryRepository.instance,
    private val favoritesStore: MusicFavoritesStore = MusicFavoritesStore.instance,
    private val offlineCacheManager: MusicOfflineCacheManager = MusicOfflineCacheManager.instance,
    private val playlistRepository: MusicPlaylistRepository = MusicPlaylistRepository.instance
) {
    private val _uiState = MutableStateFlow(
        MusicUiState(
            favoriteIds = favoritesStore.favoriteIds.value,
            offlineRecords = offlineCacheManager.offlineRecords.value,
            downloadingProgress = offlineCacheManager.downloadingProgress.value,
            batchDownloadState = offlineCacheManager.batchDownloadState.value,
            playlists = playlistRepository.playlists.value
        )
    )
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            libraryRepository.snapshot.collect { snap ->
                _uiState.update { current ->
                    current.copy(
                        tracks = snap.tracks,
                        isLoading = snap.isLoading,
                        isAddingTrack = snap.isAddingTrack,
                        isOfflineFallback = snap.isOfflineFallback,
                        statusMessage = snap.statusMessage,
                        errorMessage = snap.errorMessage
                    )
                }
            }
        }
        scope.launch {
            favoritesStore.favoriteIds.collect { favs ->
                _uiState.update { it.copy(favoriteIds = favs) }
            }
        }
        scope.launch {
            offlineCacheManager.offlineRecords.collect { records ->
                _uiState.update { it.copy(offlineRecords = records) }
            }
        }
        scope.launch {
            offlineCacheManager.downloadingProgress.collect { progress ->
                _uiState.update { it.copy(downloadingProgress = progress) }
            }
        }
        scope.launch {
            offlineCacheManager.batchDownloadState.collect { batch ->
                _uiState.update { it.copy(batchDownloadState = batch) }
            }
        }
        scope.launch {
            playlistRepository.playlists.collect { pls ->
                _uiState.update { it.copy(playlists = pls) }
            }
        }
    }

    fun ensureLoaded(serverUri: String) {
        if (serverUri.isBlank()) {
            activateOfflineFallback()
            return
        }
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            libraryRepository.ensureTracksLoaded(serverUri = serverUri, token = token, forceRefresh = false)
            if (libraryRepository.snapshot.value.tracks.isEmpty()) {
                activateOfflineFallback()
            }
        }
    }

    fun activateOfflineFallback() {
        val offlineTracks = offlineCacheManager.getOfflineMusicTracks()
        if (offlineTracks.isNotEmpty()) {
            libraryRepository.activateOfflineFallback(offlineTracks)
        }
    }

    fun reset() {
        libraryRepository.clear()
        _uiState.update { state ->
            MusicUiState(
                favoriteIds = state.favoriteIds,
                offlineRecords = state.offlineRecords,
                playlists = state.playlists
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setFilterTab(tab: MusicFilterTab) {
        _uiState.update { it.copy(filterTab = tab) }
    }

    fun updateTrackSubsPath(trackId: Long, subsPath: String) {
        libraryRepository.updateTrackSubsPath(trackId = trackId, subsPath = subsPath)
    }

    fun fetchTracks() {
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (serverUri.isBlank()) {
            activateOfflineFallback()
            return
        }
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            libraryRepository.ensureTracksLoaded(serverUri = serverUri, token = token, forceRefresh = true)
            if (libraryRepository.snapshot.value.tracks.isEmpty()) {
                activateOfflineFallback()
            }
        }
    }

    fun addTrack(uri: String) {
        val extracted = extractSharedMusicUrl(uri) ?: uri.trim()
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (extracted.isBlank() || serverUri.isBlank() || _uiState.value.isAddingTrack) return
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            libraryRepository.addTrack(uri = extracted, serverUri = serverUri, token = token)
        }
    }

    suspend fun updateTrackMetadata(request: UpdateTrackRequest): MusicTrack? {
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (serverUri.isBlank()) return null
        val token = tokenManager.getAccessToken().orEmpty()
        return libraryRepository.updateTrack(request = request, serverUri = serverUri, token = token)
    }

    fun toggleFavorite(trackId: Long): Boolean = favoritesStore.toggleFavorite(trackId)

    fun downloadTrackOffline(track: MusicTrack, onResult: ((Boolean) -> Unit)? = null) {
        val serverUri = tokenManager.getServerUri().orEmpty()
        val token = tokenManager.getAccessToken().orEmpty()
        if (serverUri.isBlank()) {
            onResult?.invoke(false)
            return
        }
        scope.launch {
            val ok = offlineCacheManager.downloadTrackOffline(track = track, baseUrl = serverUri, token = token)
            onResult?.invoke(ok)
        }
    }

    fun removeTrackOffline(rawPath: String) {
        offlineCacheManager.removeTrackOffline(rawPath)
    }

    fun downloadAllOffline(
        tracks: List<MusicTrack> = _uiState.value.tracks,
        onComplete: ((completed: Int, failed: Int) -> Unit)? = null
    ) {
        val serverUri = tokenManager.getServerUri().orEmpty()
        val token = tokenManager.getAccessToken().orEmpty()
        if (serverUri.isBlank()) return
        offlineCacheManager.downloadAllOffline(
            tracks = tracks,
            baseUrl = serverUri,
            token = token,
            onComplete = onComplete
        )
    }

    fun cancelAllOfflineDownloads() {
        offlineCacheManager.cancelAllDownloads()
    }

    fun createPlaylist(name: String, initialItems: List<SavedAudioQueueTrack> = emptyList()): MusicPlaylist? =
        playlistRepository.createPlaylist(name = name, initialItems = initialItems)

    fun renamePlaylist(playlistId: String, newName: String) {
        playlistRepository.renamePlaylist(playlistId = playlistId, newName = newName)
    }

    fun deletePlaylist(playlistId: String) {
        playlistRepository.deletePlaylist(playlistId)
    }

    fun addTrackToPlaylist(playlistId: String, track: SavedAudioQueueTrack) {
        playlistRepository.addTrackToPlaylist(playlistId = playlistId, track = track)
    }

    fun removeTrackFromPlaylist(playlistId: String, rawPath: String) {
        playlistRepository.removeTrackFromPlaylist(playlistId = playlistId, rawPath = rawPath)
    }
}

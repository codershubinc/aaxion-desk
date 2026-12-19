package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.model.MusicTrack
import com.codershubinc.aaxion_desk.core.model.UpdateTrackRequest
import com.codershubinc.aaxion_desk.core.network.ApiService
import com.codershubinc.aaxion_desk.core.network.Fetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class MusicLibrarySnapshot(
    val tracks: List<MusicTrack> = emptyList(),
    val isLoading: Boolean = false,
    val isAddingTrack: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastServerUri: String = "",
    val lastFetchedAtMs: Long = 0L
)

/**
 * Application-scoped repository holding the global in-memory Music Library snapshot across
 * tab navigation and screen lifecycle boundaries, with TTL freshness caching and mutex-guarded
 * network deduplication.
 */
class MusicLibraryRepository(
    private val staleTtlMs: Long = DEFAULT_STALE_TTL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val serviceProvider: (String) -> ApiService = { serverUri ->
        Fetcher.getInstance().getService(serverUri)
    }
) {
    private val _snapshot = MutableStateFlow(MusicLibrarySnapshot())
    val snapshot: StateFlow<MusicLibrarySnapshot> = _snapshot.asStateFlow()

    private val fetchMutex = Mutex()

    fun isCacheFreshFor(
        serverUri: String,
        nowMs: Long = clockMs()
    ): Boolean {
        val cleanUri = serverUri.trim().trimEnd('/')
        if (cleanUri.isBlank()) return false
        val current = _snapshot.value
        if (current.tracks.isEmpty()) return false
        if (!current.lastServerUri.equals(cleanUri, ignoreCase = true)) return false
        val ageMs = nowMs - current.lastFetchedAtMs
        return ageMs in 0L until staleTtlMs
    }

    suspend fun ensureTracksLoaded(
        serverUri: String,
        token: String,
        forceRefresh: Boolean = false
    ) {
        val cleanUri = serverUri.trim().trimEnd('/')
        if (cleanUri.isBlank()) return

        fetchMutex.withLock {
            if (!forceRefresh && isCacheFreshFor(cleanUri)) {
                return
            }
            val current = _snapshot.value
            val switchedServer = current.lastServerUri.isNotBlank() &&
                !current.lastServerUri.equals(cleanUri, ignoreCase = true)

            _snapshot.update { snap ->
                snap.copy(
                    tracks = if (switchedServer) emptyList() else snap.tracks,
                    isLoading = true,
                    errorMessage = null
                )
            }

            try {
                val res = serviceProvider(cleanUri).getMusicTracks("Bearer $token")
                if (res.isSuccessful) {
                    _snapshot.update { snap ->
                        snap.copy(
                            tracks = res.body().orEmpty(),
                            isLoading = false,
                            errorMessage = null,
                            lastServerUri = cleanUri,
                            lastFetchedAtMs = clockMs()
                        )
                    }
                } else {
                    _snapshot.update { snap ->
                        snap.copy(
                            isLoading = false,
                            errorMessage = "Failed to load music (HTTP ${res.code()})"
                        )
                    }
                }
            } catch (cancel: CancellationException) {
                _snapshot.update { snap -> snap.copy(isLoading = false) }
                throw cancel
            } catch (e: Exception) {
                _snapshot.update { snap ->
                    snap.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to load music"
                    )
                }
            }
        }
    }

    suspend fun addTrack(
        uri: String,
        serverUri: String,
        token: String
    ) {
        val cleanTrackUri = uri.trim()
        val cleanServer = serverUri.trim().trimEnd('/')
        if (cleanTrackUri.isBlank() || cleanServer.isBlank() || _snapshot.value.isAddingTrack) return

        _snapshot.update { snap ->
            snap.copy(isAddingTrack = true, statusMessage = null, errorMessage = null)
        }
        try {
            val res = serviceProvider(cleanServer).addMusicTrack(cleanTrackUri, "Bearer $token")
            if (res.isSuccessful) {
                val body = res.body()
                _snapshot.update { snap ->
                    snap.copy(
                        isAddingTrack = false,
                        statusMessage = body?.message ?: "Track added"
                    )
                }
                ensureTracksLoaded(cleanServer, token, forceRefresh = true)
            } else {
                _snapshot.update { snap ->
                    snap.copy(
                        isAddingTrack = false,
                        errorMessage = "Add track failed (HTTP ${res.code()})"
                    )
                }
            }
        } catch (cancel: CancellationException) {
            _snapshot.update { snap -> snap.copy(isAddingTrack = false) }
            throw cancel
        } catch (e: Exception) {
            _snapshot.update { snap ->
                snap.copy(
                    isAddingTrack = false,
                    errorMessage = e.localizedMessage ?: "Add track failed"
                )
            }
        }
    }

    suspend fun updateTrack(
        request: UpdateTrackRequest,
        serverUri: String,
        token: String
    ): MusicTrack? {
        val cleanServer = serverUri.trim().trimEnd('/')
        if (cleanServer.isBlank()) return null
        return try {
            val res = serviceProvider(cleanServer).updateMusicTrack(request, "Bearer $token")
            if (!res.isSuccessful) return null
            val updated = res.body() ?: return null
            _snapshot.update { snap ->
                snap.copy(
                    tracks = snap.tracks.map { track ->
                        if (track.id == updated.id) updated else track
                    }
                )
            }
            updated
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
    }

    fun findTrackById(trackId: Long): MusicTrack? {
        return _snapshot.value.tracks.firstOrNull { it.id == trackId }
    }

    fun updateTrackSubsPath(trackId: Long, subsPath: String) {
        if (subsPath.isBlank()) return
        _snapshot.update { snap ->
            snap.copy(
                tracks = snap.tracks.map { track ->
                    if (track.id == trackId) track.copy(subsPath = subsPath) else track
                }
            )
        }
    }

    fun clear() {
        _snapshot.value = MusicLibrarySnapshot()
    }

    companion object {
        const val DEFAULT_STALE_TTL_MS = 120_000L

        val instance: MusicLibraryRepository by lazy { MusicLibraryRepository() }
    }
}

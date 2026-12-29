package com.codershubinc.aaxion_desk.core.model

import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueSession
import com.codershubinc.aaxion_desk.core.media.SavedAudioQueueTrack
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.google.gson.annotations.SerializedName

private fun safeString(raw: Any?): String = (raw as? String).orEmpty()

private fun safeStringList(raw: Any?): List<String> =
    (raw as? List<*>)?.mapNotNull { it as? String }.orEmpty()

data class MusicPlaySyncEvent(
    @SerializedName("eventId") val eventId: String,
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("songKey") val songKey: String,
    @SerializedName("trackId") val trackId: Long = 0L,
    @SerializedName("rawPath") val rawPath: String = "",
    @SerializedName("title") val title: String,
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("sourceApp") val sourceApp: String = "aaxion_desk",
    @SerializedName("playedAtMs") val playedAtMs: Long,
    @SerializedName("dateLocal") val dateLocal: String,
    @SerializedName("tzOffsetMin") val tzOffsetMin: Int,
    @SerializedName("listenedMs") val listenedMs: Long,
    @SerializedName("durationMs") val durationMs: Long,
    @SerializedName("countedPlay") val countedPlay: Boolean,
    @SerializedName("playCountWeight") val playCountWeight: Int = if (countedPlay) 1 else 0,
    @SerializedName("completed") val completed: Boolean,
    @SerializedName("hasArtwork") val hasArtwork: Boolean = false,
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class MusicStatsSyncRequest(
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("deviceName") val deviceName: String,
    @SerializedName("platform") val platform: String = "desktop",
    @SerializedName("clientTimeMs") val clientTimeMs: Long,
    @SerializedName("events") val events: List<MusicPlaySyncEvent>
)

data class MusicStatsSyncResponse(
    @SerializedName("ackedIds") val ackedIds: List<String> = emptyList(),
    @SerializedName("missingArtworkSongIds") val missingArtworkSongIds: List<String> = emptyList(),
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L,
    @SerializedName("todaySummary") val todaySummary: RemoteDailySummaryDto? = null
)

data class RemoteDailySummaryDto(
    @SerializedName("dateLocal") val dateLocal: String = "",
    @SerializedName("playCount") val playCount: Long = 0L,
    @SerializedName("totalListenMs") val totalListenMs: Long = 0L
)

data class MusicStatsPullResponse(
    @SerializedName("events") val events: List<MusicPlaySyncEvent> = emptyList(),
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L,
    @SerializedName("hasMore") val hasMore: Boolean = false,
    @SerializedName("nextSinceMs") val nextSinceMs: Long = 0L,
    @SerializedName("nextAfterEventId") val nextAfterEventId: String = ""
)

data class PlaybackSyncItem(
    @SerializedName("rawPath") val rawPath: String,
    @SerializedName("mediaType") val mediaType: String = "video",
    @SerializedName("title") val title: String = "",
    @SerializedName("subtitle") val subtitle: String = "",
    @SerializedName("artworkHint") val artworkHint: String = "",
    @SerializedName("musicTrackId") val musicTrackId: Long = 0L,
    @SerializedName("positionMs") val positionMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("isWatched") val isWatched: Boolean = false,
    @SerializedName("audioDelayUs") val audioDelayUs: Long = 0L,
    @SerializedName("subtitleDelayUs") val subtitleDelayUs: Long = 0L,
    @SerializedName("fileSize") val fileSize: Long = 0L,
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class PlaybackSyncPrefs(
    @SerializedName("preferredAudioLang") val preferredAudioLang: String? = null,
    @SerializedName("preferredSubtitleLang") val preferredSubtitleLang: String? = null,
    @SerializedName("subtitlesEnabled") val subtitlesEnabled: Boolean? = null,
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class PlaybackSyncRequest(
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("items") val items: List<PlaybackSyncItem> = emptyList(),
    @SerializedName("prefs") val prefs: PlaybackSyncPrefs? = null
)

data class PlaybackSyncResponse(
    @SerializedName("ackedPaths") val ackedPaths: List<String> = emptyList(),
    @SerializedName("items") val items: List<PlaybackSyncItem> = emptyList(),
    @SerializedName("prefs") val prefs: PlaybackSyncPrefs? = null,
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

data class PlaybackStateResponse(
    @SerializedName("items") val items: List<PlaybackSyncItem> = emptyList(),
    @SerializedName("prefs") val prefs: PlaybackSyncPrefs? = null,
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

data class DeviceStatsDto(
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("platform") val platform: String = "",
    @SerializedName("playCount") val playCount: Long = 0L,
    @SerializedName("totalListenMs") val totalListenMs: Long = 0L,
    @SerializedName("lastSeenMs") val lastSeenMs: Long = 0L
)

data class ServerSongStat(
    @SerializedName("songKey") val songKey: String = "",
    @SerializedName("trackId") val trackId: Long = 0L,
    @SerializedName("title") val title: String = "",
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("playCount") val playCount: Long = 0L,
    @SerializedName("totalListenMs") val totalListenMs: Long = 0L,
    @SerializedName("lastPlayedMs") val lastPlayedMs: Long = 0L,
    @SerializedName("hasArtwork") val hasArtwork: Boolean = false
)

data class ServerArtistStat(
    @SerializedName("artist") val artist: String = "",
    @SerializedName("artistKey") val artistKey: String = "",
    @SerializedName("imageUrl") val imageUrl: String = "",
    @SerializedName("playCount") val playCount: Long = 0L,
    @SerializedName("totalListenMs") val totalListenMs: Long = 0L,
    @SerializedName("uniqueSongsCount") val uniqueSongsCount: Int = 0
)

data class ServerMusicStatsSummary(
    @SerializedName("totalPlayCount") val totalPlayCount: Long = 0L,
    @SerializedName("totalListenMs") val totalListenMs: Long = 0L,
    @SerializedName("uniqueSongsCount") val uniqueSongsCount: Int = 0,
    @SerializedName("uniqueArtistsCount") val uniqueArtistsCount: Int = 0,
    @SerializedName("deviceCount") val deviceCount: Int = 0,
    @SerializedName("activeDaysCount") val activeDaysCount: Int = 0,
    @SerializedName("currentStreakDays") val currentStreakDays: Int = 0,
    @SerializedName("longestStreakDays") val longestStreakDays: Int = 0,
    @SerializedName("trackedFromDate") val trackedFromDate: String = "",
    @SerializedName("today") val today: RemoteDailySummaryDto? = null,
    @SerializedName("perDevice") val perDevice: List<DeviceStatsDto> = emptyList(),
    @SerializedName("topSongs") val topSongs: List<ServerSongStat> = emptyList(),
    @SerializedName("topArtists") val topArtists: List<ServerArtistStat> = emptyList(),
    @SerializedName("recentDaily") val recentDaily: List<RemoteDailySummaryDto> = emptyList()
)

data class MusicPlayEventView(
    @SerializedName("eventId") val eventId: String = "",
    @SerializedName("songKey") val songKey: String = "",
    @SerializedName("trackId") val trackId: Long = 0L,
    @SerializedName("title") val title: String = "",
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("sourceApp") val sourceApp: String = "",
    @SerializedName("playedAtMs") val playedAtMs: Long = 0L,
    @SerializedName("dateLocal") val dateLocal: String = "",
    @SerializedName("listenedMs") val listenedMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("countedPlay") val countedPlay: Boolean = false,
    @SerializedName("completed") val completed: Boolean = false
)

data class MusicStatsLiveResponse(
    @SerializedName("activeNowPlaying") val activeNowPlaying: RemoteNowPlayingState? = null,
    @SerializedName("deviceStates") val deviceStates: List<RemoteNowPlayingState> = emptyList(),
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

data class ImportReport(
    @SerializedName("format") val format: String = "",
    @SerializedName("dryRun") val dryRun: Boolean = false,
    @SerializedName("backupPath") val backupPath: String = "",
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("tracksImported") val tracksImported: Int = 0,
    @SerializedName("playsImported") val playsImported: Int = 0,
    @SerializedName("playsSkippedDupes") val playsSkippedDupes: Int = 0,
    @SerializedName("dailyStatsImported") val dailyStatsImported: Int = 0,
    @SerializedName("artworksSaved") val artworksSaved: Int = 0,
    @SerializedName("linkedAaxionTracks") val linkedAaxionTracks: Int = 0,
    @SerializedName("warnings") val warnings: List<String> = emptyList()
)

data class SyncedAudioQueueTrackDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "",
    @SerializedName("album") val album: String = "",
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("imagePath") val imagePath: String = "",
    @SerializedName("rawPath") val rawPath: String = "",
    @SerializedName("size") val size: Long = 0L,
    @SerializedName("ytUri") val ytUri: String = "",
    @SerializedName("subsPath") val subsPath: String = "",
    @SerializedName("isLibraryTrack") val isLibraryTrack: Boolean = true
)

data class AudioQueueMetaDto(
    @SerializedName("revision") val revision: Long = 0L,
    @SerializedName("queueLabel") val queueLabel: String = "Music Queue",
    @SerializedName("currentIndex") val currentIndex: Int = 0,
    @SerializedName("positionMs") val positionMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("isShuffled") val isShuffled: Boolean = false,
    @SerializedName("itemCount") val itemCount: Int = 0,
    @SerializedName("lastDeviceId") val lastDeviceId: String = "",
    @SerializedName("lastDeviceName") val lastDeviceName: String = "",
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class SyncedAudioQueueDto(
    @SerializedName("revision") val revision: Long = 0L,
    @SerializedName("queueLabel") val queueLabel: String = "Music Queue",
    @SerializedName("currentIndex") val currentIndex: Int = 0,
    @SerializedName("positionMs") val positionMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("isShuffled") val isShuffled: Boolean = false,
    @SerializedName("items") val items: List<SyncedAudioQueueTrackDto> = emptyList(),
    @SerializedName("lastDeviceId") val lastDeviceId: String = "",
    @SerializedName("lastDeviceName") val lastDeviceName: String = "",
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class AudioQueueGetResponse(
    @SerializedName("unchanged") val unchanged: Boolean = false,
    @SerializedName("meta") val meta: AudioQueueMetaDto? = null,
    @SerializedName("queue") val queue: SyncedAudioQueueDto? = null,
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

data class AudioQueueSaveRequest(
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("queue") val queue: SyncedAudioQueueDto
)

data class AudioQueueSaveResponse(
    @SerializedName("revision") val revision: Long = 0L,
    @SerializedName("meta") val meta: AudioQueueMetaDto? = null,
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

fun SavedAudioQueueSession.toSyncedQueueDto(
    revision: Long,
    deviceId: String,
    deviceName: String = "",
    maxItems: Int = 250
): SyncedAudioQueueDto {
    val capped = items.take(maxItems).map { track ->
        SyncedAudioQueueTrackDto(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs.coerceAtLeast(0L),
            imagePath = track.imagePath,
            rawPath = MusicStatsDb.sanitizePersistableRawPath(track.rawPath),
            size = track.size.coerceAtLeast(0L),
            ytUri = track.ytUri,
            subsPath = track.subsPath,
            isLibraryTrack = track.isLibraryTrack
        )
    }
    return SyncedAudioQueueDto(
        revision = revision.coerceAtLeast(0L),
        queueLabel = queueLabel.ifBlank { "Music Queue" },
        currentIndex = if (capped.isEmpty()) 0 else currentIndex.coerceIn(0, capped.lastIndex),
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = durationMs.coerceAtLeast(0L),
        isShuffled = isShuffled,
        items = capped,
        lastDeviceId = deviceId,
        lastDeviceName = deviceName,
        updatedAtMs = updatedAtTs
    )
}

fun SyncedAudioQueueDto.toSavedAudioQueueSession(): SavedAudioQueueSession? {
    val mapped = items.take(250).map { t ->
        SavedAudioQueueTrack(
            id = t.id,
            title = safeString(t.title),
            artist = safeString(t.artist),
            album = safeString(t.album),
            durationMs = t.durationMs.coerceAtLeast(0L),
            imagePath = safeString(t.imagePath),
            artworkUrl = null, // Never persist tokenized URLs; rebuilt dynamically on resume
            rawPath = MusicStatsDb.sanitizePersistableRawPath(safeString(t.rawPath)),
            size = t.size.coerceAtLeast(0L),
            ytUri = safeString(t.ytUri),
            subsPath = safeString(t.subsPath),
            isLibraryTrack = t.isLibraryTrack
        )
    }
    if (mapped.isEmpty()) return null
    return SavedAudioQueueSession(
        queueLabel = safeString(queueLabel).ifBlank { "Music Queue" },
        currentIndex = currentIndex.coerceIn(0, mapped.lastIndex),
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = durationMs.coerceAtLeast(0L),
        isShuffled = isShuffled,
        items = mapped,
        updatedAtTs = updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
    )
}

data class RemoteNowPlayingState(
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("platform") val platform: String = "",
    @SerializedName("sessionId") val sessionId: String = "",
    @SerializedName("songKey") val songKey: String = "",
    @SerializedName("playbackStatus") val playbackStatus: String = "Stopped",
    @SerializedName("title") val title: String = "",
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("trackId") val trackId: Long = 0L,
    @SerializedName("positionMs") val positionMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("listenedMs") val listenedMs: Long = 0L,
    @SerializedName("sourceApp") val sourceApp: String = "",
    @SerializedName("artworkHash") val artworkHash: String = "",
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

sealed interface RemotePlaybackCommand {
    data object PlayPause : RemotePlaybackCommand
    data object Next : RemotePlaybackCommand
    data object Previous : RemotePlaybackCommand
    data class Seek(val positionMs: Long) : RemotePlaybackCommand
}

data class RemoteVolumeSync(
    val action: String,
    val volume: Float? = null,
    val step: Float = 0.05f,
    val muted: Boolean? = null
)

data class RemoteQueueCursor(
    val revision: Long = 0L,
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffled: Boolean = false
)

data class RemoteQueueAction(
    val action: String,
    val payloadJson: String = "{}"
)

fun PlaybackSyncItem.toVideoPlaybackMeta(dirty: Boolean = false): VideoPlaybackMeta? {
    val cleanPath = safeString(rawPath).trim()
    if (cleanPath.isBlank()) return null
    val hint = VideoMetadataCacheDb.sanitizeArtworkHint(safeString(artworkHint))
    return VideoPlaybackMeta(
        rawPath = cleanPath,
        positionMs = positionMs,
        durationMs = durationMs,
        subtitleDelayUs = subtitleDelayUs,
        audioDelayUs = audioDelayUs,
        lastUpdatedTs = updatedAtMs,
        mediaType = safeString(mediaType).ifBlank { "video" },
        title = safeString(title),
        subtitle = safeString(subtitle),
        artworkHint = hint,
        fileSize = fileSize,
        isWatched = isWatched,
        dirty = dirty
    )
}

fun MusicPlaySyncEvent.toLocalPlaySessionRecord(): LocalPlaySessionRecord? {
    val cleanId = safeString(eventId).trim()
    if (cleanId.isBlank()) return null
    val cleanTitle = safeString(title)
    val cleanArtists = safeStringList(artists)
    val cleanKey = safeString(songKey).ifBlank { SongKeyHelper.buildSongKey(cleanTitle, cleanArtists) }
    return LocalPlaySessionRecord(
        sessionId = cleanId,
        songKey = cleanKey,
        trackId = trackId,
        rawPath = MusicStatsDb.sanitizePersistableRawPath(safeString(rawPath)),
        title = cleanTitle,
        artists = cleanArtists,
        album = safeString(album),
        sourceApp = safeString(sourceApp).ifBlank { "aaxion_desk" },
        startedAtMs = playedAtMs,
        dateLocal = safeString(dateLocal),
        tzOffsetMin = tzOffsetMin,
        listenedMs = listenedMs,
        durationMs = durationMs,
        countedPlay = countedPlay,
        playCountWeight = playCountWeight.coerceAtLeast(1),
        completed = completed,
        dirty = false,
        syncedListenedMs = listenedMs,
        syncedCounted = countedPlay,
        updatedAtMs = updatedAtMs.takeIf { it > 0L } ?: playedAtMs
    )
}

fun RemoteNowPlayingState.sanitized(): RemoteNowPlayingState = copy(
    deviceId = safeString(deviceId),
    deviceName = safeString(deviceName),
    platform = safeString(platform),
    sessionId = safeString(sessionId),
    songKey = safeString(songKey),
    playbackStatus = safeString(playbackStatus).ifBlank { "Stopped" },
    title = safeString(title),
    artists = safeStringList(artists),
    album = safeString(album),
    sourceApp = safeString(sourceApp),
    artworkHash = safeString(artworkHash)
)

/**
 * Collects active remote device playback states excluding [localDeviceId] and stopped/blank entries.
 */
fun listRemoteNowPlayingStates(
    activeNowPlaying: RemoteNowPlayingState?,
    deviceStates: List<RemoteNowPlayingState>,
    localDeviceId: String
): List<RemoteNowPlayingState> {
    val deduped = linkedMapOf<String, RemoteNowPlayingState>()
    buildList {
        if (activeNowPlaying != null) add(activeNowPlaying)
        addAll(deviceStates)
    }.forEach { state ->
        if (state.deviceId.isNotBlank() &&
            state.deviceId != localDeviceId &&
            state.title.isNotBlank() &&
            !state.playbackStatus.equals("Stopped", ignoreCase = true)
        ) {
            val prev = deduped[state.deviceId]
            if (prev == null || state.updatedAtMs >= prev.updatedAtMs) {
                deduped[state.deviceId] = state
            }
        }
    }
    return deduped.values.sortedWith(
        compareByDescending<RemoteNowPlayingState> { it.playbackStatus.equals("Playing", ignoreCase = true) }
            .thenByDescending { it.updatedAtMs }
    )
}

/**
 * Picks the highest-priority remote playback state (preferring active `"Playing"` devices over paused).
 */
fun selectRemoteNowPlayingState(
    activeNowPlaying: RemoteNowPlayingState?,
    deviceStates: List<RemoteNowPlayingState>,
    localDeviceId: String
): RemoteNowPlayingState? = listRemoteNowPlayingStates(
    activeNowPlaying = activeNowPlaying,
    deviceStates = deviceStates,
    localDeviceId = localDeviceId
).firstOrNull()

package com.codershubinc.aaxion_desk.core.model

import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoPlaybackMeta
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.google.gson.annotations.SerializedName

private fun safeString(raw: Any?): String = (raw as? String).orEmpty()

private fun safeStringList(raw: Any?): List<String> =
    (raw as? List<*>)?.mapNotNull { it as? String }.orEmpty()

data class MusicPlaySyncEvent(
    @SerializedName("eventId") val eventId: String,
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
    @SerializedName("completed") val completed: Boolean,
    @SerializedName("hasArtwork") val hasArtwork: Boolean = false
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
    @SerializedName("hasMore") val hasMore: Boolean = false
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
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

data class PlaybackStateResponse(
    @SerializedName("items") val items: List<PlaybackSyncItem> = emptyList(),
    @SerializedName("prefs") val prefs: PlaybackSyncPrefs? = null,
    @SerializedName("serverTimeMs") val serverTimeMs: Long = 0L
)

data class RemoteNowPlayingState(
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("sessionId") val sessionId: String = "",
    @SerializedName("playbackStatus") val playbackStatus: String = "Stopped",
    @SerializedName("title") val title: String = "",
    @SerializedName("artists") val artists: List<String> = emptyList(),
    @SerializedName("album") val album: String = "",
    @SerializedName("trackId") val trackId: Long = 0L,
    @SerializedName("positionMs") val positionMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("listenedMs") val listenedMs: Long = 0L,
    @SerializedName("sourceApp") val sourceApp: String = ""
)

sealed interface RemotePlaybackCommand {
    data object PlayPause : RemotePlaybackCommand
    data object Next : RemotePlaybackCommand
    data object Previous : RemotePlaybackCommand
    data class Seek(val positionMs: Long) : RemotePlaybackCommand
}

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
        completed = completed,
        dirty = false,
        syncedListenedMs = listenedMs,
        syncedCounted = countedPlay,
        updatedAtMs = playedAtMs
    )
}

fun RemoteNowPlayingState.sanitized(): RemoteNowPlayingState = copy(
    deviceId = safeString(deviceId),
    deviceName = safeString(deviceName),
    sessionId = safeString(sessionId),
    playbackStatus = safeString(playbackStatus).ifBlank { "Stopped" },
    title = safeString(title),
    artists = safeStringList(artists),
    album = safeString(album),
    sourceApp = safeString(sourceApp)
)

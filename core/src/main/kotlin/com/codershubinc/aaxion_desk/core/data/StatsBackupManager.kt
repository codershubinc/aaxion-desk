package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class BackupDeviceInfo(
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("deviceName") val deviceName: String,
    @SerializedName("platform") val platform: String = "desktop"
)

data class BackupPlaybackProgressItem(
    @SerializedName("rawPath") val rawPath: String,
    @SerializedName("mediaType") val mediaType: String = "video",
    @SerializedName("title") val title: String = "",
    @SerializedName("subtitle") val subtitle: String = "",
    @SerializedName("artworkHint") val artworkHint: String = "",
    @SerializedName("positionMs") val positionMs: Long = 0L,
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("isWatched") val isWatched: Boolean = false,
    @SerializedName("audioDelayUs") val audioDelayUs: Long = 0L,
    @SerializedName("subtitleDelayUs") val subtitleDelayUs: Long = 0L,
    @SerializedName("fileSize") val fileSize: Long = 0L,
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class BackupPlaybackPrefs(
    @SerializedName("preferredAudioLang") val preferredAudioLang: String? = null,
    @SerializedName("preferredSubtitleLang") val preferredSubtitleLang: String? = null,
    @SerializedName("subtitlesEnabled") val subtitlesEnabled: Boolean? = null,
    @SerializedName("updatedAtMs") val updatedAtMs: Long = 0L
)

data class StatsBackupPayload(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("exportedAtMs") val exportedAtMs: Long = System.currentTimeMillis(),
    @SerializedName("device") val device: BackupDeviceInfo,
    @SerializedName("musicSessions") val musicSessions: List<LocalPlaySessionRecord> = emptyList(),
    @SerializedName("playbackProgress") val playbackProgress: List<BackupPlaybackProgressItem> = emptyList(),
    @SerializedName("playbackPrefs") val playbackPrefs: BackupPlaybackPrefs? = null
)

data class BackupRestoreResult(
    val musicSessionsMerged: Int,
    val playbackItemsMerged: Int,
    val prefsUpdated: Boolean
)

/**
 * Manages rolling 7-day compressed `.json.gz` daily backups under `DesktopAppPaths.dataDir/backups`
 * and manual non-destructive export/import merge restores.
 */
class StatsBackupManager(
    private val statsDb: MusicStatsDb,
    private val videoDb: VideoMetadataCacheDb,
    private val preferencesStore: PreferencesStore,
    private val recentPlaybackManager: RecentPlaybackManager? = null,
    private val backupsDir: Path = DesktopAppPaths.dataDir.resolve("backups"),
    private val todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.systemDefault()) },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun buildPayload(): StatsBackupPayload {
        val prefs = preferencesStore.current
        val device = BackupDeviceInfo(
            deviceId = preferencesStore.getOrCreateStatsDeviceId(),
            deviceName = preferencesStore.getStatsDeviceName(),
            platform = "desktop"
        )
        val sessions = statsDb.getAllSessions(limit = 50_000)
        val videoProgress = videoDb.getAllItems().map { meta ->
            BackupPlaybackProgressItem(
                rawPath = meta.rawPath,
                mediaType = meta.mediaType,
                title = meta.title,
                subtitle = meta.subtitle,
                artworkHint = VideoMetadataCacheDb.sanitizeArtworkHint(meta.artworkHint),
                positionMs = meta.positionMs,
                durationMs = meta.durationMs,
                isWatched = meta.isWatched,
                audioDelayUs = meta.audioDelayUs,
                subtitleDelayUs = meta.subtitleDelayUs,
                fileSize = meta.fileSize,
                updatedAtMs = meta.lastUpdatedTs
            )
        }
        return StatsBackupPayload(
            version = 1,
            exportedAtMs = nowMsProvider(),
            device = device,
            musicSessions = sessions,
            playbackProgress = videoProgress,
            playbackPrefs = BackupPlaybackPrefs(
                preferredAudioLang = prefs.preferredAudioLang,
                preferredSubtitleLang = prefs.preferredSubtitleLang,
                subtitlesEnabled = prefs.subtitlesEnabled,
                updatedAtMs = prefs.trackPrefsUpdatedAtMs
            )
        )
    }

    /**
     * Creates today's `music_stats_YYYY-MM-DD.json.gz` backup if missing and prunes backups
     * beyond the latest 7 daily files.
     */
    fun ensureDailyBackupIfDue(): Path? {
        Files.createDirectories(backupsDir)
        val todayFile = backupsDir.resolve("music_stats_${todayProvider()}.json.gz")
        if (Files.exists(todayFile)) {
            pruneOldBackups()
            return todayFile
        }
        val payload = buildPayload()
        if (payload.musicSessions.isEmpty() && payload.playbackProgress.isEmpty()) {
            return null
        }
        exportBackupToFile(todayFile, payload)
        statsDb.setMeta(MusicStatsDb.META_LAST_BACKUP_MS, payload.exportedAtMs.toString())
        pruneOldBackups()
        return todayFile
    }

    fun exportBackupToFile(destFile: Path, payload: StatsBackupPayload = buildPayload()): Path {
        Files.createDirectories(destFile.parent ?: backupsDir)
        val jsonBytes = gson.toJson(payload).toByteArray(StandardCharsets.UTF_8)
        if (destFile.fileName.toString().endsWith(".gz", ignoreCase = true)) {
            val baos = ByteArrayOutputStream()
            GZIPOutputStream(baos).use { gz -> gz.write(jsonBytes) }
            Files.write(destFile, baos.toByteArray())
        } else {
            Files.write(destFile, jsonBytes)
        }
        return destFile
    }

    fun importBackupFromFile(srcFile: Path): BackupRestoreResult {
        val rawBytes = Files.readAllBytes(srcFile)
        val json = if (isGzipBytes(rawBytes) || srcFile.fileName.toString().endsWith(".gz", ignoreCase = true)) {
            GZIPInputStream(ByteArrayInputStream(rawBytes)).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } else {
            rawBytes.toString(StandardCharsets.UTF_8)
        }
        val payload = gson.fromJson(json, StatsBackupPayload::class.java)
            ?: return BackupRestoreResult(0, 0, false)
        return mergePayload(payload)
    }

    fun mergePayload(payload: StatsBackupPayload): BackupRestoreResult {
        val sessions = payload.musicSessions
        if (sessions.isNotEmpty()) {
            // Mark restored records that have not been acked as dirty=1 so server catches up seamlessly.
            val normalized = sessions.map { rec ->
                val isAlreadySynced = !rec.dirty && rec.syncedListenedMs >= rec.listenedMs &&
                    (!rec.countedPlay || rec.syncedCounted)
                rec.copy(dirty = !isAlreadySynced)
            }
            statsDb.mergePulledSessions(normalized, markUnsyncedDirty = true)
        }

        val remoteVideoMetas = payload.playbackProgress.map { item ->
            VideoPlaybackMeta(
                rawPath = item.rawPath,
                positionMs = item.positionMs,
                durationMs = item.durationMs,
                subtitleDelayUs = item.subtitleDelayUs,
                audioDelayUs = item.audioDelayUs,
                lastUpdatedTs = item.updatedAtMs,
                mediaType = item.mediaType,
                title = item.title,
                subtitle = item.subtitle,
                artworkHint = VideoMetadataCacheDb.sanitizeArtworkHint(item.artworkHint),
                fileSize = item.fileSize,
                isWatched = item.isWatched,
                dirty = true
            )
        }
        val mergedVideos = videoDb.mergeRemoteItems(
            remoteItems = remoteVideoMetas,
            allowEqualTimestamp = true,
            markMergedAsDirty = true
        )
        if (mergedVideos > 0) {
            recentPlaybackManager?.refreshFromCache()
        }

        val prefsApplied = payload.playbackPrefs?.let { rp ->
            preferencesStore.applyRemoteTrackPreferencesIfNewer(
                preferredAudioLang = rp.preferredAudioLang,
                preferredSubtitleLang = rp.preferredSubtitleLang,
                subtitlesEnabled = rp.subtitlesEnabled,
                updatedAtMs = rp.updatedAtMs
            )
        } ?: false

        return BackupRestoreResult(
            musicSessionsMerged = sessions.size,
            playbackItemsMerged = mergedVideos,
            prefsUpdated = prefsApplied
        )
    }

    fun listDailyBackups(): List<Path> {
        if (!Files.exists(backupsDir)) return emptyList()
        return Files.list(backupsDir).use { stream ->
            stream.filter { p ->
                val name = p.fileName.toString()
                Files.isRegularFile(p) && name.startsWith("music_stats_") && name.endsWith(".json.gz")
            }.sorted { a, b -> b.fileName.toString().compareTo(a.fileName.toString()) }
                .toList()
        }
    }

    private fun pruneOldBackups(keepCount: Int = MAX_DAILY_BACKUPS) {
        val backups = listDailyBackups()
        if (backups.size <= keepCount) return
        backups.drop(keepCount).forEach { old ->
            runCatching { Files.deleteIfExists(old) }
        }
    }

    private fun isGzipBytes(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    companion object {
        const val MAX_DAILY_BACKUPS = 7
    }
}

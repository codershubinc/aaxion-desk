package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.media.RecentMediaItem
import com.codershubinc.aaxion_desk.core.media.RecentPlaybackManager
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.time.LocalDate

class StatsBackupAndVideoSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun backupExportsCompressedJsonAndMergesNonDestructivelyAndPrunesToSevenDays() {
        val dataDir = tempFolder.newFolder("data").toPath()
        val configDir = tempFolder.newFolder("config").toPath()
        val backupsDir = dataDir.resolve("backups")
        var dayOffset = 0L
        val baseDay = LocalDate.of(2026, 12, 10)

        val prefs = PreferencesStore(configDir)
        val statsDb = MusicStatsDb(dataDir, todayDateProvider = { baseDay.plusDays(dayOffset).toString() })
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)

        val rec = LocalPlaySessionRecord(
            sessionId = "s-100",
            songKey = SongKeyHelper.buildSongKey("Blue Jeans", "Lana Del Rey"),
            trackId = 10L,
            rawPath = "/music/blue.flac",
            title = "Blue Jeans",
            artists = listOf("Lana Del Rey"),
            album = "Born To Die",
            startedAtMs = 1_766_000_000_000L,
            dateLocal = "2026-12-10",
            tzOffsetMin = 330,
            listenedMs = 45_000L,
            durationMs = 200_000L,
            countedPlay = true,
            completed = false,
            dirty = false,
            syncedListenedMs = 45_000L,
            syncedCounted = true
        )
        statsDb.recordOrUpdateSession(rec)
        videoDb.saveProgress(
            rawPath = "/Movies/Inception.mkv",
            positionMs = 120_000L,
            durationMs = 1_000_000L,
            mediaType = "movie",
            title = "Inception",
            artworkHint = "https://m.media-amazon.com/poster.jpg",
            fileSize = 4_000_000_000L
        )
        prefs.setPreferredAudioTrack("en", "English")

        val backupMgr = StatsBackupManager(
            statsDb = statsDb,
            videoDb = videoDb,
            preferencesStore = prefs,
            recentPlaybackManager = recent,
            backupsDir = backupsDir,
            todayProvider = { baseDay.plusDays(dayOffset) }
        )

        // Generate 9 daily backups -> retention must prune oldest to 7 files
        for (d in 0L..8L) {
            dayOffset = d
            backupMgr.ensureDailyBackupIfDue()
        }
        val kept = backupMgr.listDailyBackups()
        assertEquals(7, kept.size)
        assertTrue(kept.first().fileName.toString().contains("2026-12-18"))
        assertTrue(kept.last().fileName.toString().contains("2026-12-12"))

        // Export explicit backup, wipe DBs, then import -> everything restores cleanly!
        val exportPath = tempFolder.newFolder("export").toPath().resolve("manual_backup.json.gz")
        backupMgr.exportBackupToFile(exportPath)
        assertTrue(Files.exists(exportPath))

        statsDb.wipeAllData()
        videoDb.clearAll()
        assertEquals(0L, statsDb.summary.value.totalPlays)
        assertNull(videoDb.get("/Movies/Inception.mkv"))

        val res = backupMgr.importBackupFromFile(exportPath)
        assertEquals(1, res.musicSessionsMerged)
        assertEquals(1, res.playbackItemsMerged)
        assertEquals(1L, statsDb.summary.value.totalPlays)
        assertEquals(45_000L, statsDb.summary.value.totalListenMs)
        assertEquals(120_000L, videoDb.get("/Movies/Inception.mkv")?.positionMs)
    }

    @Test
    fun videoDbStripsTokensGuardsZeroOverwriteAndTombstonesPreventResurrection() {
        val dataDir = tempFolder.newFolder("video-sync").toPath()
        val statsDb = MusicStatsDb(dataDir)
        val videoDb = VideoMetadataCacheDb(dataDir)
        val recent = RecentPlaybackManager(dataDir, videoDb = videoDb, musicStatsDb = statsDb)

        // 1. Token URL must be sanitized out completely
        assertEquals("", VideoMetadataCacheDb.sanitizeArtworkHint("http://192.168.1.10:8080/api/v1/images/view?path=/a.jpg&tkn=secret"))
        assertEquals("https://m.media-amazon.com/p.jpg", VideoMetadataCacheDb.sanitizeArtworkHint("https://m.media-amazon.com/p.jpg"))

        recent.recordPlayback(
            RecentMediaItem(
                id = "/Movies/Matrix.mkv",
                title = "The Matrix",
                rawPath = "/Movies/Matrix.mkv",
                isVideo = true,
                isAudio = false,
                artworkUrl = "http://192.168.1.10:8080/api/v1/images/view?tkn=leaked",
                size = 2_500_000L
            )
        )
        assertNull(recent.recentItems.value.first().artworkUrl)

        // 2. 0ms resume guard must not clobber existing non-zero progress
        videoDb.saveProgress(
            rawPath = "/Movies/Matrix.mkv",
            positionMs = 950_000L,
            durationMs = 1_000_000L,
            mediaType = "movie",
            title = "The Matrix",
            fileSize = 2_500_000L
        )
        assertTrue(videoDb.get("/Movies/Matrix.mkv")!!.isWatched) // >= 90%
        videoDb.saveProgress("/Movies/Matrix.mkv", positionMs = 0L, durationMs = 1_000_000L)
        assertEquals(950_000L, videoDb.get("/Movies/Matrix.mkv")?.positionMs)

        // Moved file fallback lookup by size + filename
        val bySize = videoDb.findBySizeAndFilename("Matrix.mkv", 2_500_000L)
        assertNotNull(bySize)
        assertEquals(950_000L, bySize?.positionMs)

        // Dismiss -> adds tombstone and keeps item out across refreshFromCache
        recent.removeItem("/Movies/Matrix.mkv")
        assertTrue(recent.recentItems.value.isEmpty())
        assertEquals(1, statsDb.getTombstones().size)

        recent.refreshFromCache()
        assertFalse(recent.recentItems.value.any { it.rawPath == "/Movies/Matrix.mkv" })
    }
}

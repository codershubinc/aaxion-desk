package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecentPlaybackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun recordsReconcilesWithVideoAndOmdbCachesAndSupportsRemoveOrClear() {
        val dir = tempFolder.newFolder("recent-test").toPath()
        val videoDb = VideoMetadataCacheDb(dir)
        val omdbDb = OmdbMetadataCacheDb(dir)

        val videoPath = "/Movies/Inception.2010.mkv"
        videoDb.saveProgress(videoPath, positionMs = 420_000L, durationMs = 1_200_000L)
        omdbDb.put(
            OmdbMediaItem(
                queryKey = "inception:2010",
                rawPath = videoPath,
                imdbId = "tt1375666",
                title = "Inception",
                year = "2010",
                type = "movie",
                posterUrl = "https://example.com/inception.jpg"
            )
        )

        val manager1 = RecentPlaybackManager(dataDir = dir, videoDb = videoDb, omdbDb = omdbDb)
        assertEquals(1, manager1.recentItems.value.size)
        assertEquals("Inception (2010)", manager1.recentItems.value.first().title)
        assertEquals("https://example.com/inception.jpg", manager1.recentItems.value.first().artworkUrl)
        assertEquals(420_000L, manager1.recentItems.value.first().progressMs)

        // Recording an audio item puts it at the top and persists across instances
        val audioPath = "/Music/MidnightCity.flac"
        manager1.recordPlayback(
            RecentMediaItem(
                id = audioPath,
                title = "Midnight City",
                subtitle = "M83",
                rawPath = audioPath,
                isVideo = false,
                isAudio = true,
                durationMs = 244_000L
            )
        )

        val manager2 = RecentPlaybackManager(dataDir = dir, videoDb = videoDb, omdbDb = omdbDb)
        assertEquals(2, manager2.recentItems.value.size)
        assertEquals(audioPath, manager2.recentItems.value.first().rawPath)

        // Updating progress updates video position cleanly
        manager2.updateProgress(videoPath, positionMs = 600_000L, durationMs = 1_200_000L, persist = true)
        assertEquals(
            600_000L,
            manager2.recentItems.value.first { it.rawPath == videoPath }.progressMs
        )

        // Remove single item & clear all
        manager2.removeItem(audioPath)
        assertEquals(1, manager2.recentItems.value.size)

        manager2.clearAll()
        assertTrue(manager2.recentItems.value.isEmpty())
    }
}

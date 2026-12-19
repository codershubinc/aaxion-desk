package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.data.OmdbMediaItem
import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class RecentPlaybackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun enforcesVideoOnlyRecentHistoryAndFiltersLegacyAudioOnLoad() {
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

        // Seed legacy JSON containing both a video and an audio item
        val legacyJson = """
            [
              {
                "id": "/Music/LegacySong.mp3",
                "title": "Legacy Song",
                "subtitle": "Artist",
                "rawPath": "/Music/LegacySong.mp3",
                "isVideo": false,
                "isAudio": true,
                "durationMs": 180000,
                "progressMs": 30000,
                "lastPlayedTs": 999999
              }
            ]
        """.trimIndent()
        Files.writeString(dir.resolve("recent_playback.json"), legacyJson)

        val manager1 = RecentPlaybackManager(dataDir = dir, videoDb = videoDb, omdbDb = omdbDb)
        // Legacy audio entry must be filtered out on load; only video remains
        assertEquals(1, manager1.recentItems.value.size)
        assertEquals("Inception (2010)", manager1.recentItems.value.first().title)
        assertEquals("https://example.com/inception.jpg", manager1.recentItems.value.first().artworkUrl)
        assertEquals(420_000L, manager1.recentItems.value.first().progressMs)

        // Recording a non-video / audio item is strictly ignored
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
        assertEquals(1, manager1.recentItems.value.size)
        assertTrue(manager1.recentItems.value.all { it.isVideo })

        val manager2 = RecentPlaybackManager(dataDir = dir, videoDb = videoDb, omdbDb = omdbDb)
        assertEquals(1, manager2.recentItems.value.size)

        // Updating progress updates video position cleanly
        manager2.updateProgress(videoPath, positionMs = 600_000L, durationMs = 1_200_000L, persist = true)
        assertEquals(
            600_000L,
            manager2.recentItems.value.first { it.rawPath == videoPath }.progressMs
        )

        manager2.clearAll()
        assertTrue(manager2.recentItems.value.isEmpty())
    }

    @Test
    fun persistsSavedAudioQueueSessionClampsBoundsAndUpdatesProgress() {
        val dir = tempFolder.newFolder("saved-queue-test").toPath()
        val manager1 = RecentPlaybackManager(dataDir = dir)
        assertNull(manager1.savedAudioQueue.value)

        val items = listOf(
            SavedAudioQueueTrack(
                id = 10L,
                title = "Blue Jeans",
                artist = "Lana Del Rey",
                album = "Born To Die",
                durationMs = 217_000L,
                imagePath = "/art/10.jpg",
                rawPath = "/music/blue.flac",
                size = 24_000_000L,
                ytUri = "https://youtu.be/JRWox-i6aAk",
                subsPath = "/subs/10.vtt",
                isLibraryTrack = true
            ),
            SavedAudioQueueTrack(
                id = 11L,
                title = "Video Games",
                artist = "Lana Del Rey",
                album = "Born To Die",
                durationMs = 282_000L,
                imagePath = "/art/11.jpg",
                rawPath = "/music/vg.flac",
                size = 31_000_000L,
                ytUri = "https://youtu.be/cE6wxDqdOV0",
                subsPath = "/subs/11.vtt",
                isLibraryTrack = true
            )
        )

        manager1.saveAudioQueueSession(
            SavedAudioQueueSession(
                queueLabel = "Music Library",
                currentIndex = 99, // out of bounds -> should clamp to 1
                positionMs = -25L, // negative -> should clamp to 0
                durationMs = 282_000L,
                isShuffled = true,
                items = items
            )
        )

        val reloaded = RecentPlaybackManager(dataDir = dir)
        val restored = reloaded.savedAudioQueue.value!!
        assertEquals("Music Library", restored.queueLabel)
        assertEquals(1, restored.currentIndex)
        assertEquals(0L, restored.positionMs)
        assertEquals(282_000L, restored.durationMs)
        assertTrue(restored.isShuffled)
        assertEquals("https://youtu.be/cE6wxDqdOV0", restored.activeTrack?.ytUri)
        assertEquals("/subs/11.vtt", restored.activeTrack?.subsPath)
        assertEquals("/art/11.jpg", restored.activeTrack?.imagePath)

        // Update progress cleanly
        reloaded.updateAudioQueueProgress(index = 0, positionMs = 95_000L, durationMs = 217_000L)
        val updated = RecentPlaybackManager(dataDir = dir).savedAudioQueue.value!!
        assertEquals(0, updated.currentIndex)
        assertEquals(95_000L, updated.positionMs)
        assertEquals(217_000L, updated.durationMs)

        // Clear audio queue removes file and emits null
        reloaded.clearAudioQueueSession()
        assertNull(reloaded.savedAudioQueue.value)
        assertNull(RecentPlaybackManager(dataDir = dir).savedAudioQueue.value)
    }
}

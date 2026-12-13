package com.codershubinc.aaxion_desk.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VideoMetadataCacheDbTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun savesProgressReloadsAcrossRestartsAndPreservesDelays() {
        val dataDir = tempFolder.newFolder("db-video").toPath()
        val db1 = VideoMetadataCacheDb(dataDir)

        val videoPath = "/Movies/Interstellar.2014.mkv"
        db1.upsert(
            VideoPlaybackMeta(
                rawPath = videoPath,
                positionMs = 125_000L,
                durationMs = 10_000_000L,
                subtitleDelayUs = 250_000L,
                audioDelayUs = -100_000L
            )
        )

        db1.saveProgress(videoPath, positionMs = 3_725_000L, durationMs = 10_000_000L)

        val db2 = VideoMetadataCacheDb(dataDir)
        val reloaded = db2.get(videoPath)
        assertNotNull(reloaded)
        assertEquals(3_725_000L, reloaded?.positionMs)
        assertEquals(250_000L, reloaded?.subtitleDelayUs)
        assertEquals(-100_000L, reloaded?.audioDelayUs)
        assertEquals("1:02:05", reloaded?.formattedPosition)
        assertEquals("0:00", VideoPlaybackMeta("/empty").formattedPosition)

        // Updating delays preserves saved playback progress & reloads across instances
        db2.saveDelays(videoPath, audioDelayUs = 450_000L, subtitleDelayUs = -300_000L)
        val db3 = VideoMetadataCacheDb(dataDir)
        val reloadedDelays = db3.get(videoPath)
        assertNotNull(reloadedDelays)
        assertEquals(3_725_000L, reloadedDelays?.positionMs)
        assertEquals(10_000_000L, reloadedDelays?.durationMs)
        assertEquals(450_000L, reloadedDelays?.audioDelayUs)
        assertEquals(-300_000L, reloadedDelays?.subtitleDelayUs)
    }
}

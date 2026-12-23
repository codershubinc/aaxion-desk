package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import com.codershubinc.aaxion_desk.core.media.music.SongKeyHelper
import com.codershubinc.aaxion_desk.feature.music.stats.MusicStatsScreen
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class MusicStatsScreenTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun rendersEmptyAndPopulatedMusicStatsScreenWithoutErrors() {
        val dataDir = tempFolder.newFolder("stats-ui").toPath()
        val today = LocalDate.now().toString()
        val db = MusicStatsDb(dataDir = dataDir, todayDateProvider = { today })

        val emptyScene = ImageComposeScene(
            width = 1280,
            height = 800,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                MusicStatsScreen(
                    musicStatsDb = db,
                    onBackToLibrary = {}
                )
            }
        }
        try {
            val img = emptyScene.render(1_000_000_000L)
            assertEquals(1280, img.width)
        } finally {
            emptyScene.close()
        }

        repeat(7) { idx ->
            db.recordOrUpdateSession(
                LocalPlaySessionRecord(
                    sessionId = "ui-s-${idx + 1}",
                    songKey = SongKeyHelper.buildSongKey("Blue Jeans ${idx + 1}", "Lana Del Rey"),
                    trackId = (idx + 1).toLong(),
                    rawPath = "/music/blue_${idx + 1}.flac",
                    title = "Blue Jeans ${idx + 1}",
                    artists = listOf("Lana Del Rey"),
                    album = "Born To Die",
                    startedAtMs = System.currentTimeMillis() - idx * 60_000L,
                    dateLocal = today,
                    tzOffsetMin = 330,
                    listenedMs = 195_000L,
                    durationMs = 217_000L,
                    countedPlay = true,
                    completed = true,
                    dirty = true
                )
            )
        }

        val populatedScene = ImageComposeScene(
            width = 1280,
            height = 800,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            AaxionDeskTheme {
                MusicStatsScreen(
                    musicStatsDb = db,
                    onBackToLibrary = {},
                    onExitMusicMode = {}
                )
            }
        }
        try {
            val img = populatedScene.render(2_000_000_000L)
            assertEquals(1280, img.width)
        } finally {
            populatedScene.close()
        }
    }
}

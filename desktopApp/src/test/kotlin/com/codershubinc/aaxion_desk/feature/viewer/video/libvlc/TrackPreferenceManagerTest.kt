package com.codershubinc.aaxion_desk.feature.viewer.video.libvlc

import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.VideoMetadataCacheDb
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.platform.media.engine.AudioTelemetrySnapshot
import com.codershubinc.aaxion_desk.platform.media.video.VideoPlayerController
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.AudioTrack
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.SubtitleTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrackPreferenceManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun normalizesCanonicalLanguagesFromTrackNamesAndIsoCodes() {
        assertEquals("english", TrackPreferenceManager.normalizeLanguage("Track 1 - [English]"))
        assertEquals("english", TrackPreferenceManager.normalizeLanguage("English (US)"))
        assertEquals("english", TrackPreferenceManager.normalizeLanguage("eng"))
        assertEquals("japanese", TrackPreferenceManager.normalizeLanguage("Japanese [Original]"))
        assertEquals("japanese", TrackPreferenceManager.normalizeLanguage("jpn"))
        assertEquals("hindi", TrackPreferenceManager.normalizeLanguage("Hindi [Audio]"))
        assertEquals("spanish", TrackPreferenceManager.normalizeLanguage("Spanish (Latin America)"))
    }

    @Test
    fun matchesAudioAndSubtitleTracksIgnoringDisableTrackAndPreferringExactRawName() {
        val audioTracks = listOf(
            AudioTrack(id = -1, name = "Disable"),
            AudioTrack(id = 1, name = "Japanese [Original]"),
            AudioTrack(id = 2, name = "English [Dub]"),
            AudioTrack(id = 3, name = "Spanish [Dub]")
        )
        assertEquals(2, TrackPreferenceManager.matchAudioTrack(audioTracks, "english")?.id)
        assertEquals(1, TrackPreferenceManager.matchAudioTrack(audioTracks, "japanese")?.id)
        assertNull(TrackPreferenceManager.matchAudioTrack(audioTracks, "german"))

        val subTracks = listOf(
            SubtitleTrack(id = -1, name = "Disable"),
            SubtitleTrack(id = 1, name = "English [Standard]"),
            SubtitleTrack(id = 2, name = "English [SDH]"),
            SubtitleTrack(id = 3, name = "Track 3 - [fra]")
        )
        assertEquals(2, TrackPreferenceManager.matchSubtitleTrack(subTracks, "english", "English [SDH]")?.id)
        assertEquals(1, TrackPreferenceManager.matchSubtitleTrack(subTracks, "english", "English [Commentary]")?.id)
        assertEquals(3, TrackPreferenceManager.matchSubtitleTrack(subTracks, "french")?.id)
        assertNull(TrackPreferenceManager.matchSubtitleTrack(subTracks, "hindi"))
    }

    @Test
    fun persistsAndRestoresTrackPreferencesAcrossPreferencesStoreInstances() {
        val dir = tempFolder.newFolder("track-prefs").toPath()
        val store1 = PreferencesStore(dir)

        assertFalse(TrackPreferenceManager.hasExplicitSubtitlePreference(store1))

        TrackPreferenceManager.setPreferredAudio(store1, "Japanese [Original]")
        TrackPreferenceManager.setPreferredSubtitle(store1, "English [SDH]")

        val store2 = PreferencesStore(dir)
        assertEquals("japanese", TrackPreferenceManager.getPreferredAudioLanguage(store2))
        assertEquals("Japanese [Original]", TrackPreferenceManager.getPreferredAudioRawName(store2))
        assertTrue(TrackPreferenceManager.hasExplicitSubtitlePreference(store2))
        assertTrue(TrackPreferenceManager.areSubtitlesEnabled(store2))
        assertEquals("english", TrackPreferenceManager.getPreferredSubtitleLanguage(store2))
        assertEquals("English [SDH]", TrackPreferenceManager.getPreferredSubtitleRawName(store2))

        TrackPreferenceManager.disableSubtitles(store2)
        val store3 = PreferencesStore(dir)
        assertTrue(TrackPreferenceManager.hasExplicitSubtitlePreference(store3))
        assertFalse(TrackPreferenceManager.areSubtitlesEnabled(store3))
    }

    @Test
    fun videoControllerResolvesPreferredAudioAndSubtitlesAndRespectsDisabledFlag() {
        val dir = tempFolder.newFolder("controller-prefs").toPath()
        val prefs = PreferencesStore(dir)
        val videoDb = VideoMetadataCacheDb(tempFolder.newFolder("vdb").toPath())
        val omdbDb = OmdbMetadataCacheDb(tempFolder.newFolder("odb").toPath())
        val omdbClient = OmdbClient(prefs, omdbDb)
        val watchLib = WatchLibraryManager(prefs)

        TrackPreferenceManager.setPreferredAudio(prefs, "Japanese [Original]")
        TrackPreferenceManager.setPreferredSubtitle(prefs, "English [SDH]")

        val controller = VideoPlayerController(
            mediaEngine = AaxionMediaEngine(),
            videoDb = videoDb,
            watchLibraryManager = watchLib,
            omdbClient = omdbClient,
            preferencesStore = prefs,
            scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        )

        val telemetry = AudioTelemetrySnapshot(
            audioTracks = listOf(
                AudioTrack(id = 1, name = "English [Dub]", isSelected = true),
                AudioTrack(id = 2, name = "Japanese [Original]", isSelected = false)
            ),
            selectedAudioTrackId = 1,
            subtitleTracks = listOf(
                SubtitleTrack(id = -1, name = "Disable", isSelected = false),
                SubtitleTrack(id = 10, name = "Spanish", isSelected = true),
                SubtitleTrack(id = 11, name = "English [SDH]", isSelected = false)
            ),
            selectedSubtitleTrackId = 10
        )

        val (resolvedAudio, resolvedSub) = controller.resolveAndApplyTrackSelection(telemetry)
        assertNotNull(resolvedAudio)
        assertEquals(2, resolvedAudio)
        assertEquals(11, resolvedSub)

        // When user disables subtitles, preference overrides any default active subtitle with -1
        TrackPreferenceManager.disableSubtitles(prefs)
        val controller2 = VideoPlayerController(
            mediaEngine = AaxionMediaEngine(),
            videoDb = videoDb,
            watchLibraryManager = watchLib,
            omdbClient = omdbClient,
            preferencesStore = prefs,
            scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        )
        val (_, disabledSub) = controller2.resolveAndApplyTrackSelection(telemetry)
        assertEquals(-1, disabledSub)
    }
}

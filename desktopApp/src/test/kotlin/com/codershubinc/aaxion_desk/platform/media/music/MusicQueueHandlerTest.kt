package com.codershubinc.aaxion_desk.platform.media.music

import com.codershubinc.aaxion_desk.core.media.music.*
import com.codershubinc.aaxion_desk.platform.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.platform.media.engine.MediaPlaybackOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicQueueHandlerTest {

    @Test
    fun evaluatesNextAndPreviousFlagsCorrectly() {
        val q = listOf(
            AudioQueueItem(id = 1L, title = "Track 1", streamUrl = "http://localhost/1", rawPath = "/m/1.mp3"),
            AudioQueueItem(id = 2L, title = "Track 2", streamUrl = "http://localhost/2", rawPath = "/m/2.mp3")
        )

        val atFirst = MusicPlayerState(isActive = true, queue = q, queueIndex = 0)
        assertTrue(atFirst.hasNext)
        assertFalse(atFirst.hasPrevious)

        val atLast = MusicPlayerState(isActive = true, queue = q, queueIndex = 1)
        assertFalse(atLast.hasNext)
        assertTrue(atLast.hasPrevious)

        assertTrue(atLast.copy(isRepeat = true).hasNext)
        assertTrue(atLast.copy(isShuffle = true).hasNext)

        val handler = MusicQueueHandler()
        handler.startQueue(q, startIndex = 0, shuffle = false, repeat = false)
        assertEquals(1, handler.advanceNext()?.queueIndex)
        assertNull(handler.advanceNext())

        handler.setRepeat(true)
        assertEquals(0, handler.advanceNext()?.queueIndex)
        assertEquals(1, handler.stepPrevious()?.queueIndex)
    }

    @Test
    fun togglingShuffleReordersQueueKeepingActiveTrackFirstAndRestoresOrder() {
        val original = (1..6).map { idx ->
            AudioQueueItem(
                id = idx.toLong(),
                title = "Track $idx",
                streamUrl = "http://localhost/$idx",
                rawPath = "/m/$idx.flac"
            )
        }

        val handler = MusicQueueHandler()
        handler.startQueue(original, startIndex = 2, shuffle = false, repeat = false)

        val shuffled = handler.toggleShuffle()
        assertTrue(shuffled.isShuffle)
        assertEquals(0, shuffled.queueIndex)
        assertEquals(original[2].rawPath, shuffled.activeTrack?.rawPath)
        assertEquals(original.map { it.rawPath }.toSet(), shuffled.queue.map { it.rawPath }.toSet())

        val restored = handler.toggleShuffle()
        assertFalse(restored.isShuffle)
        assertEquals(2, restored.queueIndex)
        assertEquals(original.map { it.rawPath }, restored.queue.map { it.rawPath })
    }

    @Test
    fun mediaEngineTransfersOwnershipAndYieldsPreviousController() {
        val engine = AaxionMediaEngine()
        var yieldedPair: Pair<MediaPlaybackOwner, MediaPlaybackOwner>? = null
        engine.registerListener(MediaPlaybackOwner.MUSIC, object : AaxionMediaEngine.SessionListener {
            override fun onSessionYielded(previousOwner: MediaPlaybackOwner, newOwner: MediaPlaybackOwner) {
                yieldedPair = previousOwner to newOwner
            }
        })

        engine.acquireSession(MediaPlaybackOwner.MUSIC)
        assertEquals(MediaPlaybackOwner.MUSIC, engine.activeOwner.value)
        assertNull(yieldedPair)

        engine.acquireSession(MediaPlaybackOwner.VIDEO)
        assertEquals(MediaPlaybackOwner.VIDEO, engine.activeOwner.value)
        assertEquals(MediaPlaybackOwner.MUSIC to MediaPlaybackOwner.VIDEO, yieldedPair)
    }

    @Test
    fun queueManipulationHelpersPreserveActiveTrackIndex() {
        val base = (1..4).map { idx ->
            AudioQueueItem(
                id = idx.toLong(),
                title = "Track $idx",
                streamUrl = "http://localhost/$idx",
                rawPath = "/m/$idx.flac"
            )
        }
        val extraNext = AudioQueueItem(id = 99L, title = "PlayNext", streamUrl = "http://localhost/99", rawPath = "/m/99.flac")
        val extraEnd = AudioQueueItem(id = 100L, title = "EndTrack", streamUrl = "http://localhost/100", rawPath = "/m/100.flac")

        val handler = MusicQueueHandler()
        handler.startQueue(base, startIndex = 1, shuffle = false, repeat = false) // active = Track 2 (idx 1)

        // enqueuePlayNext inserts directly after idx 1 -> [1, 2*, 99, 3, 4], index stays 1
        var snap = handler.enqueuePlayNext(extraNext)
        assertEquals(listOf("Track 1", "Track 2", "PlayNext", "Track 3", "Track 4"), snap.queue.map { it.title })
        assertEquals(1, snap.queueIndex)
        assertEquals("Track 2", snap.activeTrack?.title)

        // enqueueAddToEnd appends -> [1, 2*, 99, 3, 4, 100], index stays 1
        snap = handler.enqueueAddToEnd(extraEnd)
        assertEquals(listOf("Track 1", "Track 2", "PlayNext", "Track 3", "Track 4", "EndTrack"), snap.queue.map { it.title })
        assertEquals(1, snap.queueIndex)

        // moveQueueItem moves Track 4 (idx 4) before active Track 2 (idx 1) -> queueIndex increments to 2
        snap = handler.moveQueueItem(fromIndex = 4, toIndex = 0)
        assertEquals(listOf("Track 4", "Track 1", "Track 2", "PlayNext", "Track 3", "EndTrack"), snap.queue.map { it.title })
        assertEquals(2, snap.queueIndex)
        assertEquals("Track 2", snap.activeTrack?.title)

        // moveQueueItem moves active Track 2 from idx 2 to idx 4 -> queueIndex follows to 4
        snap = handler.moveQueueItem(fromIndex = 2, toIndex = 4)
        assertEquals(4, snap.queueIndex)
        assertEquals("Track 2", snap.activeTrack?.title)

        // playQueueItemNext promotes Track 1 (idx 1) right after active idx 4 -> idx shifts to 3
        snap = handler.playQueueItemNext(1)
        assertEquals("Track 2", snap.activeTrack?.title)
        assertEquals("Track 1", snap.queue[snap.queueIndex + 1].title)

        // removeQueueItem removes item before active index -> active index decrements cleanly
        val beforeActiveTitle = snap.activeTrack?.title
        val prevIdx = snap.queueIndex
        snap = handler.removeQueueItem(0)
        assertEquals(prevIdx - 1, snap.queueIndex)
        assertEquals(beforeActiveTitle, snap.activeTrack?.title)
    }

    @Test
    fun controllerRemoveQueueItemAdvancesWhenActiveAndStopsWhenLastTrackRemoved() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = MusicPlayerController(
                mediaEngine = AaxionMediaEngine(),
                scope = scope
            )
            val tracks = listOf(
                AudioQueueItem(id = 1L, title = "First", streamUrl = "http://localhost/1", rawPath = "/m/1.mp3"),
                AudioQueueItem(id = 2L, title = "Second", streamUrl = "http://localhost/2", rawPath = "/m/2.mp3"),
                AudioQueueItem(id = 3L, title = "Third", streamUrl = "http://localhost/3", rawPath = "/m/3.mp3")
            )
            controller.playQueue(items = tracks, startIndex = 0, shuffle = false)
            assertEquals("First", controller.uiState.value.title)

            // Play third next in queue -> order becomes [First, Third, Second]
            controller.playQueueItemNext(2)
            assertEquals(listOf("First", "Third", "Second"), controller.uiState.value.queue.map { it.title })

            // Removing currently playing track (index 0) advances playback to "Third"
            controller.removeQueueItem(0)
            assertEquals(listOf("Third", "Second"), controller.uiState.value.queue.map { it.title })
            assertEquals(0, controller.uiState.value.queueIndex)
            assertEquals("Third", controller.uiState.value.title)
            assertTrue(controller.uiState.value.isActive)

            // Remove remaining items -> controller stops cleanly
            controller.removeQueueItem(1)
            controller.removeQueueItem(0)
            assertFalse(controller.uiState.value.isActive)
            assertTrue(controller.uiState.value.queue.isEmpty())
        } finally {
            scope.cancel()
        }
    }
}

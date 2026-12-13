package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.media.engine.AaxionMediaEngine
import com.codershubinc.aaxion_desk.core.media.engine.MediaPlaybackOwner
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
}

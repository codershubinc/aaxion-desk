package com.codershubinc.aaxion_desk.platform.media.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAudioAutoRetryTest {

    @Test
    fun retryBackoffScheduleStopsAfterMaxAttempts() {
        assertEquals(1_500L, nextAudioRetryDelayMs(0))
        assertEquals(3_000L, nextAudioRetryDelayMs(1))
        assertEquals(5_000L, nextAudioRetryDelayMs(2))
        assertEquals(8_000L, nextAudioRetryDelayMs(3))
        assertNull(nextAudioRetryDelayMs(4))
    }

    @Test
    fun detectsPrematureCompletionOnlyOnHttpMidTrackDrop() {
        val songMs = 240_000L
        assertTrue(isPrematureAudioCompletion(95_000L, songMs, isHttpStream = true))
        assertFalse(isPrematureAudioCompletion(95_000L, songMs, isHttpStream = false))
        assertFalse(isPrematureAudioCompletion(225_000L, songMs, isHttpStream = true))
        assertFalse(isPrematureAudioCompletion(0L, songMs, isHttpStream = true))
    }
}

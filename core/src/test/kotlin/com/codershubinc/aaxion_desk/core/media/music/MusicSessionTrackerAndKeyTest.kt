package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class MusicSessionTrackerAndKeyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun songKeyHelperNormalizesTitlesAndArtistsDeterministically() {
        val k1 = SongKeyHelper.buildSongKey("  Blue Jeans  ", "Lana Del Rey")
        val k2 = SongKeyHelper.buildSongKey("blue   jeans", listOf("LANA DEL REY"))
        assertEquals(32, k1.length)
        assertEquals(k1, k2)

        val split = SongKeyHelper.splitArtists("Artist A feat. Artist B & Artist C, Artist A")
        assertEquals(listOf("Artist A", "Artist B", "Artist C"), split)

        val k3 = SongKeyHelper.buildSongKey("Song", "Alpha ft. Beta & Gamma")
        val k4 = SongKeyHelper.buildSongKey("Song", listOf("Gamma", "Alpha", "Beta"))
        assertEquals(k3, k4)
    }

    @Test
    fun trackerExcludesPausedTimeCountsThresholdOnceAndMintsFreshIdsOnLoop() {
        val dataDir = tempFolder.newFolder("stats-tracker").toPath()
        val monoClock = AtomicLong(1_000L)
        val wallClock = AtomicLong(ZonedDateTime.of(2026, 12, 19, 14, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli())
        val seq = AtomicInteger(0)

        val db = MusicStatsDb(
            dataDir = dataDir,
            todayDateProvider = { LocalDate.of(2026, 12, 19).toString() }
        )
        val tracker = MusicSessionTracker(
            statsDb = db,
            monotonicNowMs = { monoClock.get() },
            wallNowMs = { wallClock.get() },
            zoneIdProvider = { ZoneId.of("UTC") },
            sessionIdFactory = { "sess-${seq.incrementAndGet()}" }
        )

        val track = AudioQueueItem(
            id = 42L,
            title = "Awari",
            artist = "Adnan Dhool & Momina Mustehsin",
            album = "Ek Villain",
            streamUrl = "http://127.0.0.1:8080/api/v1/music/stream?id=42&tkn=secret",
            rawPath = "/music/Awari.mp3",
            durationMs = 200_000L
        )

        val s1 = tracker.startSession(track, isPlaying = true, isBuffering = false)
        assertEquals("sess-1", s1.sessionId)
        assertEquals("/music/Awari.mp3", s1.rawPath)

        // Play 16 ticks * 1s = 16s (< 30s threshold)
        repeat(16) {
            monoClock.addAndGet(1_000L)
            wallClock.addAndGet(1_000L)
            tracker.tick()
        }
        // Pause for 60s -> must add 0 listened ms!
        val pausedSnap = tracker.onStateChanged(isPlaying = false, isBuffering = false, forceFlush = true)
        assertNotNull(pausedSnap)
        assertEquals(16_000L, pausedSnap!!.listenedMs)
        assertFalse(pausedSnap.countedPlay)

        monoClock.addAndGet(60_000L)
        wallClock.addAndGet(60_000L)
        tracker.onStateChanged(isPlaying = true, isBuffering = false)

        // Play 15 more seconds -> total 31s (>= 30s threshold -> counted_play = true)
        repeat(15) {
            monoClock.addAndGet(1_000L)
            wallClock.addAndGet(1_000L)
            val snap = tracker.tick()
            if (snap?.crossedPlayThreshold == true) {
                assertEquals(30_000L, snap.listenedMs)
            }
        }
        assertEquals(31_000L, tracker.currentSnapshot()?.listenedMs)
        assertTrue(tracker.currentSnapshot()?.countedPlay == true)

        // Repeat-1 restart mints brand new session_id and marks sess-1 completed
        val (completed1, nextLoop) = tracker.onLoopRestart(track, track.durationMs)
        assertNotNull(completed1)
        assertEquals("sess-1", completed1!!.sessionId)
        assertTrue(completed1.completed)
        assertTrue(completed1.countedPlay)
        assertEquals(31_000L, completed1.listenedMs)
        assertNotEquals(completed1.sessionId, nextLoop.sessionId)
        assertEquals("sess-2", nextLoop.sessionId)

        // Listen 32s in second loop then finish
        repeat(32) {
            monoClock.addAndGet(1_000L)
            wallClock.addAndGet(1_000L)
            tracker.tick()
        }
        val completed2 = tracker.finishSession(markCompleted = true)
        assertEquals(32_000L, completed2?.listenedMs)
        assertTrue(completed2?.countedPlay == true)

        val summary = db.summary.value
        assertEquals(2L, summary.totalPlays)
        assertEquals(63_000L, summary.totalListenMs)
        assertEquals(2, summary.unsyncedCount)
        assertEquals(1, db.getTopSongs().size)
        assertEquals(2L, db.getTopSongs().first().playCount)
    }

    @Test
    fun midnightRolloverSplitsSessionsAcrossCalendarDays() {
        val dataDir = tempFolder.newFolder("stats-midnight").toPath()
        val zone = ZoneId.of("UTC")
        val preMidnightMs = ZonedDateTime.of(2026, 12, 19, 23, 59, 58, 0, zone).toInstant().toEpochMilli()
        val monoClock = AtomicLong(10_000L)
        val wallClock = AtomicLong(preMidnightMs)
        val seq = AtomicInteger(0)

        val db = MusicStatsDb(dataDir = dataDir, todayDateProvider = { "2026-12-20" })
        val tracker = MusicSessionTracker(
            statsDb = db,
            monotonicNowMs = { monoClock.get() },
            wallNowMs = { wallClock.get() },
            zoneIdProvider = { zone },
            sessionIdFactory = { "mid-${seq.incrementAndGet()}" }
        )

        val track = AudioQueueItem(id = 7L, title = "Midnight", artist = "Artist", streamUrl = "http://x/7", rawPath = "/m/7.mp3", durationMs = 120_000L)
        tracker.startSession(track, isPlaying = true, isBuffering = false)

        // 1.5s before midnight
        monoClock.addAndGet(1_500L)
        wallClock.addAndGet(1_500L)
        tracker.tick()

        // Step across 00:00:00 on 2026-12-20
        monoClock.addAndGet(1_000L)
        wallClock.addAndGet(1_000L)
        val postMidnightSnap = tracker.tick()
        assertNotNull(postMidnightSnap)
        assertEquals("2026-12-20", postMidnightSnap!!.dateLocal)
        assertEquals("mid-2", postMidnightSnap.sessionId)

        // Finish post-midnight after 2 more seconds
        monoClock.addAndGet(2_000L)
        wallClock.addAndGet(2_000L)
        tracker.finishSession(markCompleted = false)

        val daily = db.getDailyStats().associateBy { it.dateLocal }
        assertEquals(2_500L, daily["2026-12-19"]?.totalListenMs)
        assertEquals(2_000L, daily["2026-12-20"]?.totalListenMs)
    }
}

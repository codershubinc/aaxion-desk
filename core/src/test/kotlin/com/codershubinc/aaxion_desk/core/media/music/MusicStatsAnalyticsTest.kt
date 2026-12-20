package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class MusicStatsAnalyticsTest {

    private fun session(
        id: String,
        songKey: String,
        title: String,
        artists: List<String>,
        dateLocal: String,
        startedAtMs: Long,
        listenedMs: Long,
        countedPlay: Boolean = true,
        dirty: Boolean = false,
        sourceApp: String = "aaxion_desk"
    ) = LocalPlaySessionRecord(
        sessionId = id,
        songKey = songKey,
        title = title,
        artists = artists,
        sourceApp = sourceApp,
        startedAtMs = startedAtMs,
        dateLocal = dateLocal,
        tzOffsetMin = 0,
        listenedMs = listenedMs,
        durationMs = 200_000L,
        countedPlay = countedPlay,
        completed = countedPlay,
        dirty = dirty
    )

    @Test
    fun buildsRangeFilteredSnapshotsZeroFilledSeriesTopSongsAndArtists() {
        val today = LocalDate.of(2026, 12, 19)
        val zone = ZoneId.of("UTC")
        fun ms(date: LocalDate, hour: Int) =
            ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, 30, 0, 0, zone).toInstant().toEpochMilli()

        val sessions = listOf(
            // Today: 2 plays of Track A (multi-artist), 1 skip
            session("s1", "kA", "Awari", listOf("Adnan Dhool", "Momina Mustehsin"), "2026-12-19", ms(today, 10), 180_000L, countedPlay = true, dirty = true),
            session("s2", "kA", "Awari", listOf("Adnan Dhool", "Momina Mustehsin"), "2026-12-19", ms(today, 12), 190_000L, countedPlay = true, dirty = false),
            session("s3", "kB", "Skip Track", listOf("Artist B"), "2026-12-19", ms(today, 13), 8_000L, countedPlay = false, dirty = false),
            // Yesterday: 1 play of Track C by Momina
            session("s4", "kC", "Afreen", listOf("Momina Mustehsin"), "2026-12-18", ms(today.minusDays(1), 20), 210_000L, countedPlay = true, sourceApp = "aaxion_mob"),
            // 10 days ago (outside 7D, inside 30D)
            session("s5", "kD", "Old Song", listOf("Retro Band"), "2026-12-09", ms(today.minusDays(10), 15), 240_000L, countedPlay = true)
        )

        val snap7 = MusicStatsAnalytics.buildSnapshot(sessions, MusicStatsRange.DAYS_7, today)
        assertEquals(7, snap7.dailySeries.size)
        assertEquals(2L, snap7.todayPlays)
        assertEquals(378_000L, snap7.todayListenMs)
        assertEquals(3L, snap7.totalPlays)
        assertEquals(588_000L, snap7.totalListenMs)
        assertEquals(3, snap7.uniqueSongsCount)
        assertEquals(2, snap7.currentStreakDays)
        assertEquals(1, snap7.unsyncedCount)

        // Zero-filled days in 7D series
        val emptyDay = snap7.dailySeries.first()
        assertEquals("2026-12-13", emptyDay.dateLocal)
        assertEquals(0L, emptyDay.playCount)
        assertEquals(0L, emptyDay.totalListenMs)

        // Top song is Awari (2 plays), top artist is Momina Mustehsin (3 plays across 2 unique songs)
        assertEquals("Awari", snap7.topSongs.first().title)
        assertEquals(2L, snap7.topSongs.first().playCount)
        assertEquals("Momina Mustehsin", snap7.topArtists.first().artist)
        assertEquals(3L, snap7.topArtists.first().playCount)
        assertEquals(2, snap7.topArtists.first().uniqueSongs)

        // 30D includes the 10-day-old track
        val snap30 = MusicStatsAnalytics.buildSnapshot(sessions, MusicStatsRange.DAYS_30, today)
        assertEquals(30, snap30.dailySeries.size)
        assertEquals(4L, snap30.totalPlays)
        assertEquals(828_000L, snap30.totalListenMs)
        assertTrue(snap30.topSongs.any { it.title == "Old Song" })

        val snapAll = MusicStatsAnalytics.buildSnapshot(sessions, MusicStatsRange.ALL_TIME, today)
        assertEquals(11, snapAll.dailySeries.size) // 2026-12-09 .. 2026-12-19 inclusive
    }

    @Test
    fun computesStreaksAndFormattingHelpersCorrectly() {
        val today = LocalDate.of(2026, 12, 19)
        assertEquals(0, MusicStatsAnalytics.computeStreakDays(emptySet(), today))
        assertEquals(2, MusicStatsAnalytics.computeStreakDays(setOf(today.minusDays(1), today.minusDays(2)), today))
        assertEquals(0, MusicStatsAnalytics.computeStreakDays(setOf(today.minusDays(2), today.minusDays(3)), today))

        assertEquals("0m", MusicStatsAnalytics.formatListenDuration(0L))
        assertEquals("42s", MusicStatsAnalytics.formatListenDuration(42_000L))
        assertEquals("5m", MusicStatsAnalytics.formatListenDuration(305_000L))
        assertEquals("2h 15m", MusicStatsAnalytics.formatListenDuration((2 * 3600 + 15 * 60) * 1000L))

        assertEquals("DESKTOP", MusicStatsAnalytics.formatSourceBadge("aaxion_desk"))
        assertEquals("MOBILE", MusicStatsAnalytics.formatSourceBadge("aaxion_mob"))
        assertEquals("APPLE MUSIC", MusicStatsAnalytics.formatSourceBadge("com.apple.android.music"))
    }
}

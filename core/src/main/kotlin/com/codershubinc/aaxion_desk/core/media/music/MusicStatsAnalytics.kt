package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class MusicStatsRange(val label: String, val days: Int?) {
    DAYS_7("7D", 7),
    DAYS_30("30D", 30),
    ALL_TIME("ALL", null)
}

data class MusicDailyBarPoint(
    val dateLocal: String,
    val shortLabel: String,
    val playCount: Long,
    val totalListenMs: Long,
    val isToday: Boolean
)

data class MusicTopSongEntry(
    val songKey: String,
    val trackId: Long,
    val rawPath: String,
    val title: String,
    val artist: String,
    val album: String,
    val playCount: Long,
    val totalListenMs: Long,
    val lastPlayedMs: Long
)

data class MusicTopArtistEntry(
    val artist: String,
    val playCount: Long,
    val totalListenMs: Long,
    val uniqueSongs: Int,
    val artistKey: String = SongKeyHelper.canonicalArtistKey(artist),
    val imageUrl: String = ""
)

data class MusicStatsSnapshot(
    val range: MusicStatsRange,
    val totalPlays: Long,
    val totalListenMs: Long,
    val todayPlays: Long,
    val todayListenMs: Long,
    val uniqueSongsCount: Int,
    val currentStreakDays: Int,
    val avgDailyListenMs: Long,
    val unsyncedCount: Int,
    val dailySeries: List<MusicDailyBarPoint>,
    val topSongs: List<MusicTopSongEntry>,
    val topArtists: List<MusicTopArtistEntry>,
    val recentSessions: List<LocalPlaySessionRecord>
)

/**
 * Pure Kotlin analytics builder transforming `local_play_sessions` rows into
 * range-filtered KPI metrics, zero-filled daily chart series, top songs/artists,
 * streaks, and recent session history.
 */
object MusicStatsAnalytics {

    private val SHORT_DAY_FMT = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    fun buildSnapshot(
        sessions: List<LocalPlaySessionRecord>,
        range: MusicStatsRange,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault())
    ): MusicStatsSnapshot {
        val todayStr = today.toString()
        val startDateFilter: LocalDate? = range.days?.let { today.minusDays((it - 1).toLong()) }
        val startDateStr: String? = startDateFilter?.toString()

        // Streak & today metrics always reflect full local history up to today.
        val allActiveDates = HashSet<LocalDate>()
        var todayPlays = 0L
        var todayListenMs = 0L
        var unsyncedCount = 0

        sessions.forEach { rec ->
            if (rec.dirty) unsyncedCount++
            val isLegacySeed = rec.sessionId.startsWith("klient_seed:") || rec.sessionId.startsWith("synkerd_seed:")
            val recPlays = if (rec.countedPlay) rec.playCountWeight.coerceAtLeast(1).toLong() else 0L
            if (!isLegacySeed && rec.dateLocal == todayStr) {
                todayPlays += recPlays
                todayListenMs += rec.listenedMs.coerceAtLeast(0L)
            }
            if (!isLegacySeed && (rec.countedPlay || rec.listenedMs > 0L)) {
                runCatching { LocalDate.parse(rec.dateLocal) }.getOrNull()?.let(allActiveDates::add)
            }
        }
        val currentStreak = computeStreakDays(allActiveDates, today)

        val filtered = if (startDateStr != null) {
            sessions.filter { it.dateLocal >= startDateStr && it.dateLocal <= todayStr }
        } else {
            sessions
        }

        var totalPlays = 0L
        var totalListenMs = 0L
        val dailyAgg = mutableMapOf<String, Pair<Long, Long>>() // date -> (plays, listenMs)

        data class SongAccum(
            var trackId: Long,
            var rawPath: String,
            var title: String,
            var artist: String,
            var album: String,
            var playCount: Long,
            var listenMs: Long,
            var lastPlayedMs: Long
        )
        data class ArtistAccum(
            var displayName: String,
            var playCount: Long,
            var listenMs: Long,
            val songKeys: MutableSet<String>
        )

        val songMap = LinkedHashMap<String, SongAccum>()
        val artistMap = LinkedHashMap<String, ArtistAccum>()

        filtered.forEach { rec ->
            val listen = rec.listenedMs.coerceAtLeast(0L)
            val playInc = if (rec.countedPlay) rec.playCountWeight.coerceAtLeast(1).toLong() else 0L
            val isLegacySeed = rec.sessionId.startsWith("klient_seed:") || rec.sessionId.startsWith("synkerd_seed:")
            totalPlays += playInc
            totalListenMs += listen

            if (!isLegacySeed) {
                val prevDay = dailyAgg[rec.dateLocal]
                dailyAgg[rec.dateLocal] = ((prevDay?.first ?: 0L) + playInc) to ((prevDay?.second ?: 0L) + listen)
            }

            val artistDisplay = rec.artists.filter { it.isNotBlank() }.joinToString(", ")
                .ifBlank { "Unknown Artist" }

            val sAcc = songMap[rec.songKey]
            if (sAcc == null) {
                songMap[rec.songKey] = SongAccum(
                    trackId = rec.trackId,
                    rawPath = rec.rawPath,
                    title = rec.title.ifBlank { "Unknown Track" },
                    artist = artistDisplay,
                    album = rec.album,
                    playCount = playInc,
                    listenMs = listen,
                    lastPlayedMs = rec.startedAtMs
                )
            } else {
                if (rec.trackId > 0L) sAcc.trackId = rec.trackId
                if (rec.rawPath.isNotBlank()) sAcc.rawPath = rec.rawPath
                if (rec.title.isNotBlank()) sAcc.title = rec.title
                if (artistDisplay != "Unknown Artist") sAcc.artist = artistDisplay
                if (rec.album.isNotBlank()) sAcc.album = rec.album
                sAcc.playCount += playInc
                sAcc.listenMs += listen
                sAcc.lastPlayedMs = maxOf(sAcc.lastPlayedMs, rec.startedAtMs)
            }

            val artistNames = rec.artists.map { it.trim() }.filter { it.isNotBlank() }
                .ifEmpty { listOf("Unknown Artist") }
            val seenNormInRec = HashSet<String>()
            artistNames.forEach { name ->
                val norm = name.lowercase()
                if (!seenNormInRec.add(norm)) return@forEach
                val aAcc = artistMap[norm]
                if (aAcc == null) {
                    artistMap[norm] = ArtistAccum(
                        displayName = name,
                        playCount = playInc,
                        listenMs = listen,
                        songKeys = mutableSetOf(rec.songKey)
                    )
                } else {
                    aAcc.playCount += playInc
                    aAcc.listenMs += listen
                    aAcc.songKeys.add(rec.songKey)
                }
            }
        }

        val dailySeries = buildDailySeries(range, filtered, dailyAgg, today)
        val divisorDays = when (range) {
            MusicStatsRange.DAYS_7 -> 7L
            MusicStatsRange.DAYS_30 -> 30L
            MusicStatsRange.ALL_TIME -> dailySeries.size.coerceAtLeast(1).toLong()
        }
        val avgDailyListenMs = if (totalListenMs > 0L) totalListenMs / divisorDays else 0L

        val topSongs = songMap.entries
            .map { (key, acc) ->
                MusicTopSongEntry(
                    songKey = key,
                    trackId = acc.trackId,
                    rawPath = acc.rawPath,
                    title = acc.title,
                    artist = acc.artist,
                    album = acc.album,
                    playCount = acc.playCount,
                    totalListenMs = acc.listenMs,
                    lastPlayedMs = acc.lastPlayedMs
                )
            }
            .sortedWith(
                compareByDescending<MusicTopSongEntry> { it.playCount }
                    .thenByDescending { it.totalListenMs }
                    .thenByDescending { it.lastPlayedMs }
            )
            .take(15)

        val topArtists = artistMap.values
            .map { acc ->
                MusicTopArtistEntry(
                    artist = acc.displayName,
                    playCount = acc.playCount,
                    totalListenMs = acc.listenMs,
                    uniqueSongs = acc.songKeys.size,
                    artistKey = SongKeyHelper.canonicalArtistKey(acc.displayName)
                )
            }
            .sortedWith(
                compareByDescending<MusicTopArtistEntry> { it.playCount }
                    .thenByDescending { it.totalListenMs }
            )
            .take(15)

        val recent = filtered.sortedByDescending { it.startedAtMs }.take(40)

        return MusicStatsSnapshot(
            range = range,
            totalPlays = totalPlays,
            totalListenMs = totalListenMs,
            todayPlays = todayPlays,
            todayListenMs = todayListenMs,
            uniqueSongsCount = songMap.size,
            currentStreakDays = currentStreak,
            avgDailyListenMs = avgDailyListenMs,
            unsyncedCount = unsyncedCount,
            dailySeries = dailySeries,
            topSongs = topSongs,
            topArtists = topArtists,
            recentSessions = recent
        )
    }

    private fun buildDailySeries(
        range: MusicStatsRange,
        filtered: List<LocalPlaySessionRecord>,
        dailyAgg: Map<String, Pair<Long, Long>>,
        today: LocalDate
    ): List<MusicDailyBarPoint> {
        val startDate: LocalDate = when (range) {
            MusicStatsRange.DAYS_7 -> today.minusDays(6)
            MusicStatsRange.DAYS_30 -> today.minusDays(29)
            MusicStatsRange.ALL_TIME -> {
                val earliest = filtered.mapNotNull { runCatching { LocalDate.parse(it.dateLocal) }.getOrNull() }.minOrNull()
                if (earliest == null || earliest.isAfter(today.minusDays(6))) {
                    today.minusDays(6)
                } else {
                    val span = ChronoUnit.DAYS.between(earliest, today).toInt()
                    if (span >= 90) today.minusDays(89) else earliest
                }
            }
        }
        val out = mutableListOf<MusicDailyBarPoint>()
        var cursor = startDate
        while (!cursor.isAfter(today)) {
            val key = cursor.toString()
            val agg = dailyAgg[key]
            val label = if (range == MusicStatsRange.DAYS_7) {
                cursor.format(SHORT_DAY_FMT)
            } else {
                cursor.format(SHORT_DATE_FMT)
            }
            out.add(
                MusicDailyBarPoint(
                    dateLocal = key,
                    shortLabel = label,
                    playCount = agg?.first ?: 0L,
                    totalListenMs = agg?.second ?: 0L,
                    isToday = cursor == today
                )
            )
            cursor = cursor.plusDays(1)
        }
        return out
    }

    fun computeStreakDays(activeDates: Set<LocalDate>, today: LocalDate): Int {
        if (activeDates.isEmpty()) return 0
        var cursor = when {
            today in activeDates -> today
            today.minusDays(1) in activeDates -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (cursor in activeDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun formatListenDuration(ms: Long): String {
        val safeSec = (ms.coerceAtLeast(0L)) / 1000L
        if (safeSec == 0L) return "0m"
        val hrs = safeSec / 3600L
        val mins = (safeSec % 3600L) / 60L
        val secs = safeSec % 60L
        return when {
            hrs > 0L -> "${hrs}h ${mins}m"
            mins > 0L -> "${mins}m"
            else -> "${secs}s"
        }
    }

    fun formatRelativeSessionTime(
        epochMs: Long,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val zoned = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val date = zoned.toLocalDate()
        val time = zoned.format(TIME_FMT)
        return when (date) {
            today -> "Today $time"
            today.minusDays(1) -> "Yesterday $time"
            else -> "${date.format(SHORT_DATE_FMT)} $time"
        }
    }

    fun formatSourceBadge(sourceApp: String): String = when {
        sourceApp.contains("apple", ignoreCase = true) -> "APPLE MUSIC"
        sourceApp.contains("mob", ignoreCase = true) || sourceApp.contains("android", ignoreCase = true) -> "MOBILE"
        sourceApp.contains("desk", ignoreCase = true) -> "DESKTOP"
        sourceApp.isBlank() -> "LOCAL"
        else -> sourceApp.uppercase(Locale.ENGLISH)
    }
}

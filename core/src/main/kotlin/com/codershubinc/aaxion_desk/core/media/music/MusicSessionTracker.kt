package com.codershubinc.aaxion_desk.core.media.music

import com.codershubinc.aaxion_desk.core.data.LocalPlaySessionRecord
import com.codershubinc.aaxion_desk.core.data.MusicStatsDb
import java.time.ZoneId
import java.util.UUID

/**
 * Pure elapsed-time `Playing` stopwatch for Music sessions.
 * Measures actual wall-clock playing intervals (ignoring pauses and seek jumps),
 * handles Repeat-1 loop restarts and midnight boundaries, applies duration clamping
 * and play-count thresholds, and flushes updates to [MusicStatsDb].
 */
class MusicSessionTracker(
    private val statsDb: MusicStatsDb,
    private val sourceApp: String = "aaxion_desk",
    private val monotonicNowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val wallNowMs: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val sessionIdFactory: () -> String = { UUID.randomUUID().toString() }
) {
    private val lock = Any()

    data class ActiveSessionSnapshot(
        val sessionId: String,
        val songKey: String,
        val trackId: Long,
        val rawPath: String,
        val title: String,
        val artists: List<String>,
        val album: String,
        val sourceApp: String,
        val startedAtMs: Long,
        val dateLocal: String,
        val tzOffsetMin: Int,
        val listenedMs: Long,
        val durationMs: Long,
        val countedPlay: Boolean,
        val completed: Boolean,
        val flushedToDb: Boolean,
        val crossedPlayThreshold: Boolean
    )

    private data class MutableActiveSession(
        val sessionId: String,
        val songKey: String,
        val trackId: Long,
        val rawPath: String,
        val title: String,
        val artists: List<String>,
        val album: String,
        val sourceApp: String,
        val startedAtMs: Long,
        val dateLocal: String,
        val tzOffsetMin: Int,
        var durationMs: Long,
        var listenedMs: Long = 0L,
        var countedPlay: Boolean = false,
        var completed: Boolean = false,
        var isPlaying: Boolean = false,
        var isBuffering: Boolean = false,
        var lastTickMonoMs: Long = 0L,
        var lastFlushWallMs: Long = startedAtMs,
        var lastFlushedListenedMs: Long = -1L,
        var lastFlushedCounted: Boolean = false,
        var lastFlushedCompleted: Boolean = false
    )

    private var active: MutableActiveSession? = null

    fun currentSessionId(): String? = synchronized(lock) { active?.sessionId }

    fun currentSnapshot(): ActiveSessionSnapshot? = synchronized(lock) {
        active?.toSnapshot(flushedToDb = false, crossedPlayThreshold = false)
    }

    fun startSession(
        item: AudioQueueItem,
        isPlaying: Boolean = true,
        isBuffering: Boolean = true
    ): ActiveSessionSnapshot {
        synchronized(lock) {
            finalizeCurrentLocked(markCompleted = false)
            val created = createSessionLocked(
                item = item,
                durationMs = item.durationMs.coerceAtLeast(0L),
                isPlaying = isPlaying,
                isBuffering = isBuffering
            )
            active = created
            return created.toSnapshot(flushedToDb = false, crossedPlayThreshold = false)
        }
    }

    fun onStateChanged(
        isPlaying: Boolean,
        isBuffering: Boolean,
        durationMs: Long = 0L,
        forceFlush: Boolean = false
    ): ActiveSessionSnapshot? {
        synchronized(lock) {
            var session = active ?: return null
            val monoNow = monotonicNowMs()
            val wallNow = wallNowMs()
            if (durationMs > 0L && durationMs > session.durationMs) {
                session.durationMs = durationMs
            }

            val wasRunning = session.isPlaying && !session.isBuffering
            if (wasRunning) {
                val (currentDateLocal, _) = MusicStatsDb.formatDateLocal(wallNow, zoneIdProvider())
                if (currentDateLocal != session.dateLocal) {
                    // Split cleanly at calendar midnight boundary so daily stats remain exact per day.
                    session = rolloverMidnightLocked(session, wallNow, monoNow)
                } else {
                    accumulateDeltaLocked(session, monoNow)
                }
            }

            val previouslyCounted = session.countedPlay
            if (!session.countedPlay && isCountedPlayThresholdMet(session.listenedMs, session.durationMs)) {
                session.countedPlay = true
            }
            val crossedThreshold = !previouslyCounted && session.countedPlay

            session.isPlaying = isPlaying
            session.isBuffering = isBuffering
            session.lastTickMonoMs = monoNow

            val shouldFlush = forceFlush ||
                crossedThreshold ||
                (wasRunning && (!isPlaying || isBuffering)) ||
                (wallNow - session.lastFlushWallMs >= PERIODIC_FLUSH_INTERVAL_MS && session.listenedMs > session.lastFlushedListenedMs)

            val flushed = if (shouldFlush && session.listenedMs > 0L) {
                flushLocked(session, wallNow)
            } else {
                false
            }
            return session.toSnapshot(flushedToDb = flushed, crossedPlayThreshold = crossedThreshold)
        }
    }

    fun tick(durationMs: Long = 0L): ActiveSessionSnapshot? {
        synchronized(lock) {
            val session = active ?: return null
            return onStateChanged(
                isPlaying = session.isPlaying,
                isBuffering = session.isBuffering,
                durationMs = durationMs,
                forceFlush = false
            )
        }
    }

    /**
     * Finalizes the completed iteration (`completed = true`), flushes to [MusicStatsDb],
     * and mints a fresh UUID `session_id` for the repeated iteration.
     */
    fun onLoopRestart(
        item: AudioQueueItem,
        durationMs: Long = item.durationMs
    ): Pair<LocalPlaySessionRecord?, ActiveSessionSnapshot> {
        synchronized(lock) {
            val finalized = finalizeCurrentLocked(markCompleted = true)
            val next = createSessionLocked(
                item = item,
                durationMs = durationMs.coerceAtLeast(0L),
                isPlaying = true,
                isBuffering = false
            )
            active = next
            return finalized to next.toSnapshot(flushedToDb = false, crossedPlayThreshold = false)
        }
    }

    fun finishSession(markCompleted: Boolean = false): LocalPlaySessionRecord? {
        synchronized(lock) {
            return finalizeCurrentLocked(markCompleted = markCompleted)
        }
    }

    private fun finalizeCurrentLocked(markCompleted: Boolean): LocalPlaySessionRecord? {
        val session = active ?: return null
        val monoNow = monotonicNowMs()
        val wallNow = wallNowMs()
        if (session.isPlaying && !session.isBuffering) {
            accumulateDeltaLocked(session, monoNow)
        }
        if (!session.countedPlay && isCountedPlayThresholdMet(session.listenedMs, session.durationMs)) {
            session.countedPlay = true
        }
        if (markCompleted) {
            session.completed = true
        }
        val persisted = if (session.listenedMs > 0L) {
            flushLocked(session, wallNow)
            session.toRecord(wallNow)
        } else {
            null
        }
        active = null
        return persisted
    }

    private fun rolloverMidnightLocked(
        preMidnight: MutableActiveSession,
        wallNow: Long,
        monoNow: Long
    ): MutableActiveSession {
        accumulateDeltaLocked(preMidnight, monoNow)
        if (!preMidnight.countedPlay && isCountedPlayThresholdMet(preMidnight.listenedMs, preMidnight.durationMs)) {
            preMidnight.countedPlay = true
        }
        if (preMidnight.listenedMs > 0L) {
            flushLocked(preMidnight, wallNow)
        }

        val (dateLocal, tzOffset) = MusicStatsDb.formatDateLocal(wallNow, zoneIdProvider())
        val next = MutableActiveSession(
            sessionId = sessionIdFactory(),
            songKey = preMidnight.songKey,
            trackId = preMidnight.trackId,
            rawPath = preMidnight.rawPath,
            title = preMidnight.title,
            artists = preMidnight.artists,
            album = preMidnight.album,
            sourceApp = preMidnight.sourceApp,
            startedAtMs = wallNow,
            dateLocal = dateLocal,
            tzOffsetMin = tzOffset,
            durationMs = preMidnight.durationMs,
            isPlaying = preMidnight.isPlaying,
            isBuffering = preMidnight.isBuffering,
            lastTickMonoMs = monoNow,
            lastFlushWallMs = wallNow
        )
        active = next
        return next
    }

    private fun accumulateDeltaLocked(session: MutableActiveSession, monoNow: Long) {
        val rawDelta = (monoNow - session.lastTickMonoMs).coerceIn(0L, MAX_TICK_DELTA_MS)
        session.lastTickMonoMs = monoNow
        if (rawDelta <= 0L) return
        val maxCap = clampMaxListenedMs(session.durationMs)
        session.listenedMs = (session.listenedMs + rawDelta).coerceAtMost(maxCap)
    }

    private fun flushLocked(session: MutableActiveSession, wallNow: Long): Boolean {
        if (session.listenedMs == session.lastFlushedListenedMs &&
            session.countedPlay == session.lastFlushedCounted &&
            session.completed == session.lastFlushedCompleted
        ) {
            return false
        }
        val rec = session.toRecord(wallNow)
        statsDb.recordOrUpdateSession(rec)
        session.lastFlushWallMs = wallNow
        session.lastFlushedListenedMs = session.listenedMs
        session.lastFlushedCounted = session.countedPlay
        session.lastFlushedCompleted = session.completed
        return true
    }

    private fun createSessionLocked(
        item: AudioQueueItem,
        durationMs: Long,
        isPlaying: Boolean,
        isBuffering: Boolean
    ): MutableActiveSession {
        val wallNow = wallNowMs()
        val monoNow = monotonicNowMs()
        val artists = SongKeyHelper.splitArtists(item.artist)
        val songKey = SongKeyHelper.buildSongKey(item.title, artists)
        val (dateLocal, tzOffset) = MusicStatsDb.formatDateLocal(wallNow, zoneIdProvider())
        return MutableActiveSession(
            sessionId = sessionIdFactory(),
            songKey = songKey,
            trackId = item.id ?: 0L,
            rawPath = MusicStatsDb.sanitizePersistableRawPath(item.rawPath),
            title = item.title,
            artists = artists,
            album = item.album,
            sourceApp = sourceApp,
            startedAtMs = wallNow,
            dateLocal = dateLocal,
            tzOffsetMin = tzOffset,
            durationMs = durationMs.coerceAtLeast(0L),
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            lastTickMonoMs = monoNow,
            lastFlushWallMs = wallNow
        )
    }

    private fun MutableActiveSession.toRecord(updatedAtMs: Long): LocalPlaySessionRecord = LocalPlaySessionRecord(
        sessionId = sessionId,
        songKey = songKey,
        trackId = trackId,
        rawPath = rawPath,
        title = title,
        artists = artists,
        album = album,
        sourceApp = sourceApp,
        startedAtMs = startedAtMs,
        dateLocal = dateLocal,
        tzOffsetMin = tzOffsetMin,
        listenedMs = listenedMs,
        durationMs = durationMs,
        countedPlay = countedPlay,
        completed = completed,
        dirty = true,
        updatedAtMs = updatedAtMs
    )

    private fun MutableActiveSession.toSnapshot(
        flushedToDb: Boolean,
        crossedPlayThreshold: Boolean
    ): ActiveSessionSnapshot = ActiveSessionSnapshot(
        sessionId = sessionId,
        songKey = songKey,
        trackId = trackId,
        rawPath = rawPath,
        title = title,
        artists = artists,
        album = album,
        sourceApp = sourceApp,
        startedAtMs = startedAtMs,
        dateLocal = dateLocal,
        tzOffsetMin = tzOffsetMin,
        listenedMs = listenedMs,
        durationMs = durationMs,
        countedPlay = countedPlay,
        completed = completed,
        flushedToDb = flushedToDb,
        crossedPlayThreshold = crossedPlayThreshold
    )

    companion object {
        const val PERIODIC_FLUSH_INTERVAL_MS = 15_000L
        const val MAX_TICK_DELTA_MS = 2_000L

        fun clampMaxListenedMs(durationMs: Long): Long {
            return if (durationMs > 0L) {
                maxOf((durationMs * 1.5).toLong(), 10 * 60 * 1000L)
            } else {
                15 * 60 * 1000L
            }
        }

        fun isCountedPlayThresholdMet(listenedMs: Long, durationMs: Long): Boolean {
            return when {
                durationMs >= 20_000L -> listenedMs >= minOf(durationMs / 2L, 30_000L)
                durationMs in 1L..19_999L -> listenedMs >= maxOf(durationMs / 2L, 5_000L)
                else -> listenedMs >= 30_000L
            }
        }
    }
}

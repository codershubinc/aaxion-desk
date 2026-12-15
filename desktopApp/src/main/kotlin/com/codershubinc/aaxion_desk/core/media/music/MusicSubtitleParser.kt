package com.codershubinc.aaxion_desk.core.media.music

import java.util.Locale

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class LyricsWindow(
    val previousCue: SubtitleCue? = null,
    val currentCue: SubtitleCue? = null,
    val nextCue: SubtitleCue? = null,
    val isInstrumentalBreak: Boolean = false
)

object MusicSubtitleParser {

    private const val INSTRUMENTAL_GAP_THRESHOLD_MS = 1800L

    private val YT_URL_PATTERNS = listOf(
        Regex("""(?:youtube\.com/watch\?(?:[^#]*&)?v=|music\.youtube\.com/watch\?(?:[^#]*&)?v=)([A-Za-z0-9_-]{11})"""),
        Regex("""(?:youtu\.be/|youtube\.com/(?:shorts|embed|live)/)([A-Za-z0-9_-]{11})""")
    )
    private val STANDALONE_YT_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val BRACKET_YT_ID_REGEX = Regex("""\[([A-Za-z0-9_-]{11})\]""")

    private val CUE_TIMING_REGEX = Regex(
        """^(\d{1,2}:)?\d{2}:\d{2}[.,]\d{1,3}\s*-->\s*(\d{1,2}:)?\d{2}:\d{2}[.,]\d{1,3}(?:\s+.*)?$"""
    )
    private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val LRC_OFFSET_REGEX = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val VTT_INLINE_TIMESTAMP_REGEX = Regex("""<\d{1,2}:\d{2}(?::\d{2})?(?:[.,]\d{1,3})?>""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][^>]*>""")
    private val ASS_OVERRIDE_REGEX = Regex("""\{[^}]*\}""")
    private val NUMERIC_ENTITY_DEC_REGEX = Regex("""&#(\d+);""")
    private val NUMERIC_ENTITY_HEX_REGEX = Regex("""&#x([0-9a-fA-F]+);""")

    fun parse(raw: String, formatHint: String? = null): List<SubtitleCue> {
        val normalized = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val hint = formatHint?.trim()?.lowercase(Locale.US).orEmpty()
        return when {
            hint == "lrc" -> parseLrc(normalized)
            hint == "ass" || hint == "ssa" -> parseAss(normalized)
            hint == "vtt" || hint == "srt" -> parseVttOrSrt(normalized)
            looksLikeAss(normalized) -> parseAss(normalized)
            looksLikeVttOrSrt(normalized) -> parseVttOrSrt(normalized)
            looksLikeLrc(normalized) -> parseLrc(normalized)
            else -> parseVttOrSrt(normalized)
        }
    }

    fun extractYouTubeVideoId(ytUri: String, rawPath: String = ""): String? {
        val trimmedUri = ytUri.trim()
        if (trimmedUri.isNotEmpty()) {
            if (STANDALONE_YT_ID_REGEX.matches(trimmedUri)) {
                return trimmedUri
            }
            for (pattern in YT_URL_PATTERNS) {
                pattern.find(trimmedUri)?.groupValues?.getOrNull(1)?.let { return it }
            }
        }
        val trimmedPath = rawPath.trim()
        if (trimmedPath.isNotEmpty()) {
            BRACKET_YT_ID_REGEX.findAll(trimmedPath).lastOrNull()?.groupValues?.getOrNull(1)?.let {
                return it
            }
        }
        return null
    }

    fun findActiveSubtitleCueIndex(cues: List<SubtitleCue>, positionMs: Long): Int {
        if (cues.isEmpty()) return -1
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= positionMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return -1
        for (i in candidate downTo 0) {
            val cue = cues[i]
            if (positionMs < cue.endMs) {
                return i
            }
            if (cue.startMs + 60_000L < positionMs && i < candidate) {
                break
            }
        }
        return -1
    }

    fun computeLyricsWindow(cues: List<SubtitleCue>, positionMs: Long): LyricsWindow {
        if (cues.isEmpty()) {
            return LyricsWindow()
        }
        val firstCue = cues.first()
        if (positionMs < firstCue.startMs) {
            return LyricsWindow(
                previousCue = null,
                currentCue = null,
                nextCue = firstCue,
                isInstrumentalBreak = true
            )
        }

        val activeIndex = findActiveSubtitleCueIndex(cues, positionMs)
        if (activeIndex >= 0) {
            return LyricsWindow(
                previousCue = cues.getOrNull(activeIndex - 1),
                currentCue = cues[activeIndex],
                nextCue = cues.getOrNull(activeIndex + 1),
                isInstrumentalBreak = false
            )
        }

        // Between cues or past the end of the last cue
        var prevIndex = -1
        for (i in cues.indices) {
            if (cues[i].endMs <= positionMs) {
                prevIndex = i
            } else {
                break
            }
        }
        val prevCue = cues.getOrNull(prevIndex)
        val nextCue = cues.getOrNull(prevIndex + 1)

        if (prevCue != null && nextCue != null) {
            val gapMs = (nextCue.startMs - prevCue.endMs).coerceAtLeast(0L)
            if (gapMs < INSTRUMENTAL_GAP_THRESHOLD_MS) {
                // Hold the last cue across brief inter-line pauses so the display never flickers.
                return LyricsWindow(
                    previousCue = cues.getOrNull(prevIndex - 1),
                    currentCue = prevCue,
                    nextCue = nextCue,
                    isInstrumentalBreak = false
                )
            }
            return LyricsWindow(
                previousCue = prevCue,
                currentCue = null,
                nextCue = nextCue,
                isInstrumentalBreak = true
            )
        }

        if (prevCue != null && (positionMs - prevCue.endMs) < INSTRUMENTAL_GAP_THRESHOLD_MS) {
            return LyricsWindow(
                previousCue = cues.getOrNull(prevIndex - 1),
                currentCue = prevCue,
                nextCue = null,
                isInstrumentalBreak = false
            )
        }

        return LyricsWindow(
            previousCue = prevCue,
            currentCue = null,
            nextCue = null,
            isInstrumentalBreak = true
        )
    }

    private fun looksLikeAss(content: String): Boolean {
        return content.contains("Dialogue:", ignoreCase = true) ||
            content.contains("[Events]", ignoreCase = true) ||
            content.contains("[Script Info]", ignoreCase = true)
    }

    private fun looksLikeVttOrSrt(content: String): Boolean {
        return content.startsWith("WEBVTT") || content.contains("-->")
    }

    private fun looksLikeLrc(content: String): Boolean {
        return LRC_TAG_REGEX.containsMatchIn(content)
    }

    private data class RawTimingBlock(
        val startMs: Long,
        val endMs: Long,
        val rawLines: List<String>
    )

    private fun parseVttOrSrt(content: String): List<SubtitleCue> {
        val lines = content.split('\n')
        val rawBlocks = mutableListOf<RawTimingBlock>()
        var index = 0

        if (lines.firstOrNull()?.startsWith("WEBVTT") == true) {
            index = 1
            // Skip VTT header metadata (Kind:, Language:, etc.) until the first blank line.
            while (index < lines.size && lines[index].isNotBlank() && !CUE_TIMING_REGEX.matches(lines[index].trim())) {
                index++
            }
        }

        while (index < lines.size) {
            val trimmed = lines[index].trim()
            if (trimmed.isEmpty()) {
                index++
                continue
            }

            if (trimmed.startsWith("NOTE") || trimmed.startsWith("STYLE") || trimmed.startsWith("REGION")) {
                index++
                while (index < lines.size && lines[index].isNotBlank()) {
                    index++
                }
                continue
            }

            val timingLine = if (CUE_TIMING_REGEX.matches(trimmed)) {
                trimmed
            } else {
                val nextLine = lines.getOrNull(index + 1)?.trim()
                if (nextLine != null && CUE_TIMING_REGEX.matches(nextLine)) {
                    index++
                    nextLine
                } else {
                    index++
                    continue
                }
            }

            val arrowParts = timingLine.split("-->", limit = 2)
            val startMs = parseCueTimestampMs(arrowParts.getOrNull(0).orEmpty())
            val endToken = arrowParts.getOrNull(1).orEmpty().trim().split(Regex("""\s+"""), limit = 2).firstOrNull().orEmpty()
            val endMs = parseCueTimestampMs(endToken)

            index++
            val cueLines = mutableListOf<String>()
            while (index < lines.size && lines[index].isNotBlank()) {
                val cleaned = cleanSubtitleLine(lines[index])
                if (cleaned.isNotEmpty() && cueLines.lastOrNull() != cleaned) {
                    cueLines.add(cleaned)
                }
                index++
            }

            if (startMs != null && endMs != null && endMs > startMs && cueLines.isNotEmpty()) {
                rawBlocks.add(RawTimingBlock(startMs = startMs, endMs = endMs, rawLines = cueLines))
            }
        }

        return deduplicateRollingBlocks(rawBlocks)
    }

    /**
     * YouTube auto-generated VTT emits rolling two-line snapshots plus 10ms bridge cues where the
     * top line repeats the previous cue's bottom line. Trim only carried-over rolling lines and
     * micro-flash overlaps so legitimate repeated chorus lyrics remain intact.
     */
    private fun deduplicateRollingBlocks(blocks: List<RawTimingBlock>): List<SubtitleCue> {
        if (blocks.isEmpty()) return emptyList()
        val result = mutableListOf<SubtitleCue>()
        var prevRawLines: List<String> = emptyList()
        var prevRawEndMs = -1L

        for (block in blocks) {
            val isAdjacentOrOverlapping = prevRawEndMs >= 0L && (block.startMs - prevRawEndMs) <= 220L
            var effectiveLines = block.rawLines

            if (isAdjacentOrOverlapping && prevRawLines.isNotEmpty() && effectiveLines.size >= 2) {
                val overlapCount = computeLineOverlapCount(prevRawLines, effectiveLines)
                if (overlapCount > 0 && overlapCount < effectiveLines.size) {
                    effectiveLines = effectiveLines.drop(overlapCount)
                }
            }

            val mergedText = effectiveLines.joinToString("\n").trim()
            prevRawLines = block.rawLines
            prevRawEndMs = block.endMs

            if (mergedText.isEmpty()) continue

            val last = result.lastOrNull()
            if (last != null && last.text == mergedText) {
                val lastDur = last.endMs - last.startMs
                val currDur = block.endMs - block.startMs
                val gapMs = block.startMs - last.endMs
                val isOverlapping = block.startMs < last.endMs
                val isMicroBridge = gapMs <= 120L && (lastDur <= 160L || currDur <= 160L)
                if (isOverlapping || isMicroBridge) {
                    result[result.lastIndex] = last.copy(endMs = maxOf(last.endMs, block.endMs))
                    continue
                }
            }

            // Also absorb 10ms duplicate-carryover snapshots whose single line matches the tail line of the previous cue.
            if (last != null &&
                (block.endMs - block.startMs) <= 160L &&
                (block.startMs - last.endMs) <= 120L &&
                last.text.split('\n').lastOrNull() == mergedText
            ) {
                result[result.lastIndex] = last.copy(endMs = maxOf(last.endMs, block.endMs))
                continue
            }

            val clampedStart = if (last != null && block.startMs < last.endMs && last.endMs - block.startMs <= 50L) {
                last.endMs
            } else {
                block.startMs
            }
            val finalEnd = maxOf(clampedStart + 1L, block.endMs)
            result.add(SubtitleCue(startMs = clampedStart, endMs = finalEnd, text = mergedText))
        }

        return result
    }

    private fun computeLineOverlapCount(previous: List<String>, current: List<String>): Int {
        val maxOverlap = minOf(previous.size, current.size)
        for (overlap in maxOverlap downTo 1) {
            var matches = true
            for (i in 0 until overlap) {
                if (previous[previous.size - overlap + i] != current[i]) {
                    matches = false
                    break
                }
            }
            if (matches) return overlap
        }
        return 0
    }

    private fun parseLrc(content: String): List<SubtitleCue> {
        var offsetMs = 0L
        val timedEntries = mutableListOf<Pair<Long, String>>()

        for (rawLine in content.split('\n')) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val offsetMatch = LRC_OFFSET_REGEX.matchEntire(trimmed)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = LRC_TAG_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) continue

            val lyricText = cleanSubtitleLine(LRC_TAG_REGEX.replace(trimmed, ""))
            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: continue
                val sec = match.groupValues[2].toLongOrNull() ?: continue
                val fracToken = match.groupValues[3]
                val fracMs = when (fracToken.length) {
                    0 -> 0L
                    1 -> (fracToken.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracToken.toLongOrNull() ?: 0L) * 10L
                    else -> fracToken.take(3).toLongOrNull() ?: 0L
                }
                val rawTimeMs = min * 60_000L + sec * 1_000L + fracMs
                val adjustedStart = (rawTimeMs - offsetMs).coerceAtLeast(0L)
                timedEntries.add(adjustedStart to lyricText)
            }
        }

        if (timedEntries.isEmpty()) return emptyList()
        val sorted = timedEntries.sortedBy { it.first }
        val cues = mutableListOf<SubtitleCue>()
        for (i in sorted.indices) {
            val (startMs, text) = sorted[i]
            if (text.isEmpty()) continue
            val nextStart = sorted.getOrNull(i + 1)?.first
            val endMs = if (nextStart != null && nextStart > startMs) {
                nextStart
            } else {
                startMs + 4_000L
            }
            cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = text))
        }
        return cues
    }

    private fun parseAss(content: String): List<SubtitleCue> {
        var inEvents = false
        var startCol = 1
        var endCol = 2
        var textCol = 9
        var columnCount = 10
        val cues = mutableListOf<SubtitleCue>()

        for (rawLine in content.split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[")) {
                inEvents = line.equals("[Events]", ignoreCase = true)
                continue
            }
            if (!inEvents && !line.startsWith("Dialogue:", ignoreCase = true)) {
                continue
            }

            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(':').split(',').map { it.trim().lowercase(Locale.US) }
                if (cols.isNotEmpty()) {
                    columnCount = cols.size
                    cols.indexOf("start").takeIf { it >= 0 }?.let { startCol = it }
                    cols.indexOf("end").takeIf { it >= 0 }?.let { endCol = it }
                    cols.indexOf("text").takeIf { it >= 0 }?.let { textCol = it }
                }
                continue
            }

            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val payload = line.substringAfter(':').trimStart()
            val fields = payload.split(',', limit = columnCount)
            if (fields.size <= maxOf(startCol, endCol, textCol)) continue

            val startMs = parseCueTimestampMs(fields[startCol].trim()) ?: continue
            val endMs = parseCueTimestampMs(fields[endCol].trim()) ?: continue
            if (endMs <= startMs) continue

            val rawText = fields[textCol]
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
            val cleaned = rawText
                .split('\n')
                .map { cleanSubtitleLine(it) }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            if (cleaned.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = cleaned))
            }
        }

        return cues.sortedBy { it.startMs }
    }

    private fun parseCueTimestampMs(rawToken: String): Long? {
        val cleaned = rawToken.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(':')
        if (parts.size !in 2..3) return null
        return try {
            val hours: Long
            val minutes: Long
            val secToken: String
            if (parts.size == 3) {
                hours = parts[0].toLong()
                minutes = parts[1].toLong()
                secToken = parts[2]
            } else {
                hours = 0L
                minutes = parts[0].toLong()
                secToken = parts[1]
            }
            val secParts = secToken.split('.', limit = 2)
            val seconds = secParts[0].toLong()
            val millis = when (val frac = secParts.getOrNull(1).orEmpty()) {
                "" -> 0L
                else -> frac.padEnd(3, '0').take(3).toLong()
            }
            ((hours * 3600L + minutes * 60L + seconds) * 1000L + millis).coerceAtLeast(0L)
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun cleanSubtitleLine(raw: String): String {
        var text = ASS_OVERRIDE_REGEX.replace(raw, "")
        text = VTT_INLINE_TIMESTAMP_REGEX.replace(text, "")
        text = HTML_TAG_REGEX.replace(text, "")
        text = decodeHtmlEntities(text)
        return text
            .replace(Regex("""[ \t]+"""), " ")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var out = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        out = NUMERIC_ENTITY_DEC_REGEX.replace(out) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        out = NUMERIC_ENTITY_HEX_REGEX.replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        return out
    }
}

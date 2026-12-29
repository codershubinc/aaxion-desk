package com.codershubinc.aaxion_desk.feature.music

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.codershubinc.aaxion_desk.core.media.music.MusicPlayerState
import com.codershubinc.aaxion_desk.core.network.AaxionUrlBuilder
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.StageDeepBlueFallback
import com.codershubinc.aaxion_desk.ui.theme.StageTealFallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Color as AwtColor
import java.util.Collections
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class ExtractedArtworkPalette(
    val dominantColor: Color = AccentEmerald,
    val vibrantColor: Color = StageTealFallback,
    val darkMutedColor: Color = StageDeepBlueFallback
)

internal object ArtworkColorExtractor {

    private const val MAX_PALETTE_CACHE = 48
    private val paletteCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, ExtractedArtworkPalette>(MAX_PALETTE_CACHE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ExtractedArtworkPalette>?): Boolean =
                size > MAX_PALETTE_CACHE
        }
    )

    fun getCachedPalette(cacheKey: String?): ExtractedArtworkPalette? {
        val raw = cacheKey?.trim().orEmpty()
        if (raw.isBlank()) return null
        val clean = AaxionUrlBuilder.canonicalImageCacheKey(raw).ifBlank { raw }
        return paletteCache[clean]
    }

    suspend fun extractFromBitmap(
        bitmap: ImageBitmap?,
        cacheKey: String? = null,
        defaultDominant: Color = AccentEmerald,
        defaultVibrant: Color = StageTealFallback,
        defaultDarkMuted: Color = StageDeepBlueFallback
    ): ExtractedArtworkPalette {
        val rawKey = cacheKey?.trim().orEmpty()
        val cleanKey = if (rawKey.isNotBlank()) AaxionUrlBuilder.canonicalImageCacheKey(rawKey).ifBlank { rawKey } else ""
        if (cleanKey.isNotBlank()) {
            paletteCache[cleanKey]?.let { return it }
        }
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            return ExtractedArtworkPalette(defaultDominant, defaultVibrant, defaultDarkMuted)
        }
        return withContext(Dispatchers.Default) {
            val extracted = runCatching {
                val stepX = max(1, bitmap.width / 48)
                val stepY = max(1, bitmap.height / 48)
                val rowPixels = IntArray(bitmap.width)

                val sampled = ArrayList<Int>(48 * 48)
                var y = 0
                while (y < bitmap.height) {
                    bitmap.readPixels(
                        buffer = rowPixels,
                        startX = 0,
                        startY = y,
                        width = bitmap.width,
                        height = 1
                    )
                    var x = 0
                    while (x < bitmap.width) {
                        sampled.add(rowPixels[x])
                        x += stepX
                    }
                    y += stepY
                }
                extractFromArgbPixels(
                    pixels = sampled.toIntArray(),
                    defaultDominant = defaultDominant,
                    defaultVibrant = defaultVibrant,
                    defaultDarkMuted = defaultDarkMuted
                )
            }.getOrDefault(
                ExtractedArtworkPalette(defaultDominant, defaultVibrant, defaultDarkMuted)
            )
            if (cleanKey.isNotBlank()) {
                paletteCache[cleanKey] = extracted
            }
            extracted
        }
    }

    fun extractFromArgbPixels(
        pixels: IntArray,
        defaultDominant: Color = AccentEmerald,
        defaultVibrant: Color = StageTealFallback,
        defaultDarkMuted: Color = StageDeepBlueFallback
    ): ExtractedArtworkPalette {
        if (pixels.isEmpty()) {
            return ExtractedArtworkPalette(defaultDominant, defaultVibrant, defaultDarkMuted)
        }

        data class BucketAcc(
            var weight: Double = 0.0,
            var rSum: Double = 0.0,
            var gSum: Double = 0.0,
            var bSum: Double = 0.0,
            var satSum: Double = 0.0,
            var valSum: Double = 0.0
        )

        // Quantize RGB into 5-bit/channel (32x32x32 max, sparse map) for rapid clustering.
        val buckets = HashMap<Int, BucketAcc>(256)
        val hsv = FloatArray(3)
        for (argb in pixels) {
            val a = (argb ushr 24) and 0xFF
            if (a < 128) continue
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            AwtColor.RGBtoHSB(r, g, b, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            // Ignore near-pure black/white background fringes so aura stays rich
            if (value < 0.08f || (value > 0.96f && sat < 0.08f)) continue

            val key = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
            val satWeight = 0.35 + sat * 1.45
            val acc = buckets.getOrPut(key) { BucketAcc() }
            acc.weight += satWeight
            acc.rSum += r * satWeight
            acc.gSum += g * satWeight
            acc.bSum += b * satWeight
            acc.satSum += sat * satWeight
            acc.valSum += value * satWeight
        }

        if (buckets.isEmpty()) {
            return ExtractedArtworkPalette(defaultDominant, defaultVibrant, defaultDarkMuted)
        }

        data class Candidate(
            val color: Color,
            val hue: Float,
            val sat: Float,
            val value: Float,
            val weight: Double
        )

        val candidates = buckets.values.map { acc ->
            val r = (acc.rSum / acc.weight).roundToInt().coerceIn(0, 255)
            val g = (acc.gSum / acc.weight).roundToInt().coerceIn(0, 255)
            val b = (acc.bSum / acc.weight).roundToInt().coerceIn(0, 255)
            AwtColor.RGBtoHSB(r, g, b, hsv)
            Candidate(
                color = Color(r, g, b),
                hue = hsv[0] * 360f,
                sat = hsv[1],
                value = hsv[2],
                weight = acc.weight
            )
        }

        val dominantCandidate = candidates
            .maxByOrNull { c ->
                val chromaBonus = if (c.sat >= 0.22f) 1.65 else 0.7
                val midValueBonus = if (c.value in 0.25f..0.90f) 1.25 else 0.75
                c.weight * chromaBonus * midValueBonus
            }

        val dominantColor = dominantCandidate
            ?.let { liftForDarkGlow(it.color, minBrightness = 0.44f, minSaturation = 0.24f) }
            ?: defaultDominant

        val dominantHue = dominantCandidate?.hue ?: -1f
        val vibrantCandidate = candidates
            .filter { it.sat >= 0.28f && it.value >= 0.26f }
            .maxByOrNull { c ->
                val hueDelta = if (dominantHue < 0f) 0f else minHueDistance(c.hue, dominantHue)
                val distinctBonus = if (hueDelta >= 28f) 1.8 else 0.85
                c.weight * (0.4 + c.sat * 1.8) * distinctBonus
            }

        val vibrantColor = vibrantCandidate
            ?.let { liftForDarkGlow(it.color, minBrightness = 0.48f, minSaturation = 0.35f) }
            ?: defaultVibrant

        val darkMutedCandidate = candidates
            .filter { it.value in 0.14f..0.60f }
            .maxByOrNull { c -> c.weight * (0.6 + c.sat) }

        val darkMutedColor = darkMutedCandidate?.color ?: defaultDarkMuted

        return ExtractedArtworkPalette(
            dominantColor = dominantColor,
            vibrantColor = vibrantColor,
            darkMutedColor = darkMutedColor
        )
    }

    private fun minHueDistance(a: Float, b: Float): Float {
        val diff = abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    private fun liftForDarkGlow(color: Color, minBrightness: Float, minSaturation: Float): Color {
        val argb = color.toArgb()
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val hsv = FloatArray(3)
        AwtColor.RGBtoHSB(r, g, b, hsv)
        if (hsv[1] < 0.08f) return color // Keep true grayscale neutral if artwork is B&W
        val adjustedSat = max(hsv[1], minSaturation).coerceIn(0f, 1f)
        val adjustedVal = max(hsv[2], minBrightness).coerceIn(0f, 1f)
        val liftedArgb = AwtColor.HSBtoRGB(hsv[0], adjustedSat, adjustedVal)
        return Color(liftedArgb)
    }
}

internal object WaveformProfileGenerator {
    fun generateBars(seed: String, barCount: Int = 112): List<Float> {
        val count = barCount.coerceIn(16, 240)
        val cleanSeed = seed.ifBlank { "aaxion-immersive-stage" }
        var state = cleanSeed.fold(0x9E3779B9L) { acc, ch ->
            (acc * 31L + ch.code.toLong()) xor (acc ushr 13)
        }
        return List(count) { idx ->
            state = state * 6364136223846793005L + 1442695040888963407L
            val randNorm = ((state ushr 33) and 0x7FFF_FFFFL).toFloat() / 0x7FFF_FFFFL.toFloat()

            val pos = idx.toDouble() / (count - 1).coerceAtLeast(1).toDouble()
            // Macro song phrasing with dynamic peak-to-valley variation tapering into black edges
            val phrase = 0.36 +
                0.26 * sin(pos * PI * 3.0 - 0.5) +
                0.18 * sin(pos * PI * 7.0 + 0.9) +
                0.12 * sin(pos * PI * 15.0)
            val taper = sin(pos * PI).coerceAtLeast(0.0).pow(0.55)
            val edgeEnvelope = 0.20 + 0.80 * taper
            val raw = (phrase * 0.58 + randNorm * 0.46) * edgeEnvelope
            raw.toFloat().coerceIn(0.14f, 1.0f)
        }
    }
}

internal fun formatAudioSpecsLine(state: MusicPlayerState): String {
    val parts = mutableListOf<String>()
    val codec = state.codecLabel.trim().uppercase()
    if (codec.isNotBlank()) parts.add(codec)

    if (state.sampleRateHz > 0) {
        val khz = state.sampleRateHz / 1000.0
        val rateText = if (state.sampleRateHz % 1000 == 0) {
            "${khz.toInt()}kHz"
        } else {
            String.format(java.util.Locale.US, "%.1fkHz", khz)
        }
        val bitDepth = if (codec in setOf("FLAC", "WAV", "ALAC", "PCM") && state.sampleRateHz >= 48000) {
            "24-bit / $rateText"
        } else {
            rateText
        }
        parts.add(bitDepth)
    }

    if (state.bitrateKbps > 0) {
        parts.add("${state.bitrateKbps} kbps")
    }

    val channelText = formatChannelLabel(state.channels)
    if (channelText.isNotBlank()) {
        parts.add(channelText)
    }

    val isHiRes = codec in setOf("FLAC", "WAV", "ALAC") ||
        state.sampleRateHz >= 48000 ||
        state.bitrateKbps >= 500
    if (isHiRes && parts.isNotEmpty()) {
        parts.add("Hi-Res Audio")
    }

    return if (parts.isNotEmpty()) parts.joinToString(" • ") else "AAXION STREAM • AUDIO"
}

internal fun formatChannelLabel(channels: Int): String = when {
    channels <= 0 -> "Stereo"
    channels == 1 -> "Mono"
    channels == 2 -> "Stereo"
    channels == 6 -> "5.1 Surround"
    channels == 8 -> "7.1 Surround"
    else -> "${channels}ch Audio"
}

internal fun formatMicroMetadataLine(
    queueIndex: Int,
    queueSize: Int,
    album: String?,
    rawPath: String
): String {
    val parts = mutableListOf<String>()
    if (queueSize > 0 && queueIndex in 0 until queueSize) {
        parts.add("Track ${queueIndex + 1} of $queueSize")
    }
    val cleanAlbum = album?.trim().orEmpty().ifBlank { "Unknown Album" }
    parts.add(cleanAlbum)
    val sourceLabel = when {
        rawPath.startsWith("http://", ignoreCase = true) || rawPath.startsWith("https://", ignoreCase = true) -> "Remote Stream"
        rawPath.startsWith("/") -> "Server Library"
        else -> "Aaxion Audio"
    }
    parts.add(sourceLabel)
    return parts.joinToString("  •  ")
}

internal data class EditorialTrackParts(
    val artistHeader: String,
    val titleHeadline: String,
    val subtitleLine: String,
    val secondaryLine: String = ""
)

internal fun formatEditorialTrackParts(
    title: String,
    artist: String,
    album: String?,
    subtitle: String,
    codecLabel: String = "",
    rawPath: String = ""
): EditorialTrackParts {
    val cleanTitle = title.trim().ifBlank { "Now Playing" }
    val cleanArtist = artist.trim().takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
    val cleanAlbum = album?.trim()
        ?.takeUnless { it.equals("Single", ignoreCase = true) || it.equals("Unknown Album", ignoreCase = true) }
        .orEmpty()

    val pipeSegments = cleanTitle
        .split(Regex("""\s*\|\s*"""))
        .map { it.trim() }
        .filter { it.isNotBlank() }

    val primarySegment = pipeSegments.firstOrNull() ?: cleanTitle
    val extraPipeSegments = if (pipeSegments.size > 1) pipeSegments.drop(1) else emptyList()

    val hasDashSplit = primarySegment.contains(" - ")
    val dashArtist = if (hasDashSplit) primarySegment.substringBefore(" - ").trim() else ""
    val segmentTrackRaw = if (hasDashSplit) primarySegment.substringAfter(" - ").trim() else primarySegment

    val parenMatch = Regex("""\(([^)]+)\)\s*$""").find(segmentTrackRaw)
    val baseTrackTitle = parenMatch?.let { segmentTrackRaw.removeRange(it.range).trim() }
        ?.ifBlank { segmentTrackRaw }
        ?: segmentTrackRaw
    val versionTag = parenMatch?.groupValues?.getOrNull(1)?.trim()

    val artistHeader = when {
        dashArtist.isNotBlank() -> dashArtist
        cleanArtist.isNotBlank() -> cleanArtist
        else -> "AAXION AUDIO"
    }

    val titleHeadline = baseTrackTitle.ifBlank { primarySegment }

    val trailingPipeLabel = if (extraPipeSegments.size >= 3) extraPipeSegments.last() else ""
    val middlePipeTags = if (extraPipeSegments.size >= 3) extraPipeSegments.dropLast(1) else extraPipeSegments

    val subParts = LinkedHashSet<String>()
    if (!versionTag.isNullOrBlank()) subParts.add("($versionTag)")
    middlePipeTags.forEach { tag ->
        if (tag.isNotBlank() && !tag.equals(titleHeadline, ignoreCase = true)) {
            subParts.add(tag)
        }
    }
    if (extraPipeSegments.isEmpty()) {
        if (cleanArtist.isNotBlank() && !artistHeader.equals(cleanArtist, ignoreCase = true)) {
            subParts.add(cleanArtist)
        } else if (cleanAlbum.isNotBlank()) {
            subParts.add(cleanAlbum)
        } else if (versionTag.isNullOrBlank() &&
            subtitle.isNotBlank() &&
            !subtitle.equals(artistHeader, ignoreCase = true)
        ) {
            subParts.add(subtitle)
        }
    } else if (subParts.isEmpty() && cleanArtist.isNotBlank()) {
        subParts.add(cleanArtist)
    }

    val resolvedSubtitle = subParts.joinToString(" • ").ifBlank {
        cleanArtist.ifBlank { cleanAlbum.ifBlank { "Aaxion Hi-Res Stream" } }
    }

    val secondaryParts = LinkedHashSet<String>()
    if (trailingPipeLabel.isNotBlank()) {
        secondaryParts.add(trailingPipeLabel)
    } else {
        if (cleanArtist.isNotBlank() &&
            resolvedSubtitle.noneMatches(cleanArtist)
        ) {
            secondaryParts.add(cleanArtist)
        } else if (dashArtist.isNotBlank() && resolvedSubtitle.noneMatches(dashArtist)) {
            secondaryParts.add(dashArtist)
        }
        if (cleanAlbum.isNotBlank() && resolvedSubtitle.noneMatches(cleanAlbum)) {
            secondaryParts.add(cleanAlbum)
        }
    }

    val extCodec = codecLabel.trim().uppercase().ifBlank {
        rawPath.substringBefore('?').substringAfterLast('.', "").trim().uppercase()
            .takeIf { it in setOf("FLAC", "MP3", "WAV", "AAC", "M4A", "OGG", "OPUS", "ALAC", "AIFF") }
            .orEmpty()
    }
    if (extCodec.isNotBlank()) {
        val origin = when {
            rawPath.startsWith("http://", ignoreCase = true) || rawPath.startsWith("https://", ignoreCase = true) -> "Stream $extCodec"
            rawPath.startsWith("/") -> "Server $extCodec"
            else -> "Local $extCodec"
        }
        secondaryParts.add(origin)
    } else if (secondaryParts.isEmpty()) {
        secondaryParts.add(if (rawPath.startsWith("/")) "Server Audio" else "Local Audio")
    }

    return EditorialTrackParts(
        artistHeader = artistHeader.uppercase(),
        titleHeadline = titleHeadline.uppercase(),
        subtitleLine = resolvedSubtitle,
        secondaryLine = secondaryParts.joinToString(" • ")
    )
}

private fun String.noneMatches(candidate: String): Boolean =
    candidate.isNotBlank() && !this.contains(candidate, ignoreCase = true)

internal fun formatVerticalSpecRailLine(state: MusicPlayerState): String {
    val trackPart = if (state.queue.isNotEmpty() && state.queueIndex in state.queue.indices) {
        val cur = (state.queueIndex + 1).toString().padStart(2, '0')
        val tot = state.queue.size.toString().padStart(2, '0')
        "TRACK $cur / $tot"
    } else {
        "SINGLE TRACK"
    }
    return "$trackPart  •  ${formatAudioSpecsLine(state).uppercase()}"
}

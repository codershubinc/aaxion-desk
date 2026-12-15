package com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.util

import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.AudioTrack
import com.codershubinc.aaxion_desk.feature.viewer.video.libvlc.SubtitleTrack
import java.util.Locale

/**
 * Manages user track preferences (persisting preferred audio and subtitle languages via
 * [PreferencesStore]). Automatically remembers user choices across videos and episodes,
 * and matches the preferred language against available streams.
 */
object TrackPreferenceManager {

    // Canonical language to common language keywords / ISO 639-1 / 639-2 codes
    private val LANGUAGE_MAP: Map<String, List<String>> = mapOf(
        "english" to listOf("english", "eng", "en", "en-us", "en-gb"),
        "japanese" to listOf("japanese", "jpn", "ja", "jap"),
        "hindi" to listOf("hindi", "hin", "hi"),
        "spanish" to listOf("spanish", "español", "espanol", "spa", "es"),
        "french" to listOf("french", "français", "francais", "fra", "fre", "fr"),
        "german" to listOf("german", "deutsch", "ger", "deu", "de"),
        "italian" to listOf("italian", "italiano", "ita", "it"),
        "portuguese" to listOf("portuguese", "português", "por", "pt", "pt-br"),
        "korean" to listOf("korean", "kor", "ko"),
        "chinese" to listOf("chinese", "mandarin", "cantonese", "chi", "zho", "zh"),
        "russian" to listOf("russian", "rus", "ru"),
        "arabic" to listOf("arabic", "ara", "ar"),
        "telugu" to listOf("telugu", "tel", "te"),
        "tamil" to listOf("tamil", "tam", "ta"),
        "bengali" to listOf("bengali", "ben", "bn"),
        "turkish" to listOf("turkish", "tur", "tr"),
        "polish" to listOf("polish", "pol", "pl"),
        "dutch" to listOf("dutch", "nld", "dut", "nl"),
        "indonesian" to listOf("indonesian", "ind", "id"),
        "vietnamese" to listOf("vietnamese", "vie", "vi"),
        "thai" to listOf("thai", "tha", "th")
    )

    private val NON_ALPHA_REGEX = Regex("""[^a-z]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    /**
     * Extracts a normalized canonical language key from a track name string.
     * Examples:
     * - "Track 1 - [English]" -> "english"
     * - "Japanese [Original]" -> "japanese"
     * - "en" -> "english"
     */
    fun normalizeLanguage(trackName: String): String {
        val lower = trackName.lowercase(Locale.ROOT)

        for ((canonical, aliases) in LANGUAGE_MAP) {
            for (alias in aliases) {
                val regex = Regex("""(?:\b|\[|\()${Regex.escape(alias)}(?:\b|\]|\))""")
                if (regex.containsMatchIn(lower)) {
                    return canonical
                }
            }
        }

        val clean = lower.replace(NON_ALPHA_REGEX, " ").trim()
        val firstWord = clean.split(WHITESPACE_REGEX)
            .firstOrNull { it.length >= 3 && it != "track" && it != "audio" && it != "subtitle" && it != "subtitles" }
        return firstWord ?: lower.trim()
    }

    // --- Audio Preferences ---

    fun getPreferredAudioLanguage(store: PreferencesStore): String? =
        store.current.preferredAudioLang

    fun getPreferredAudioRawName(store: PreferencesStore): String? =
        store.current.preferredAudioRawName

    fun setPreferredAudio(store: PreferencesStore, rawTrackName: String) {
        val cleanRaw = rawTrackName.trim()
        if (cleanRaw.isBlank()) return
        val canonical = normalizeLanguage(cleanRaw)
        store.setPreferredAudioTrack(canonicalLang = canonical, rawTrackName = cleanRaw)
    }

    /**
     * Searches audio tracks for the one best matching the user's preferred language or raw name.
     */
    fun matchAudioTrack(
        tracks: List<AudioTrack>,
        preferredLang: String?,
        preferredRawName: String? = null
    ): AudioTrack? = matchTrackByLanguage(
        tracks = tracks.filter { it.id != -1 },
        nameOf = { it.name },
        preferredLang = preferredLang,
        preferredRawName = preferredRawName
    )

    // --- Subtitle Preferences ---

    fun hasExplicitSubtitlePreference(store: PreferencesStore): Boolean =
        store.current.subtitlesEnabled != null

    fun areSubtitlesEnabled(store: PreferencesStore): Boolean =
        store.current.subtitlesEnabled == true

    fun setSubtitlesEnabled(store: PreferencesStore, enabled: Boolean) {
        store.setSubtitlesEnabled(enabled)
    }

    fun disableSubtitles(store: PreferencesStore) {
        store.setSubtitlesEnabled(false)
    }

    fun getPreferredSubtitleLanguage(store: PreferencesStore): String? =
        store.current.preferredSubtitleLang

    fun getPreferredSubtitleRawName(store: PreferencesStore): String? =
        store.current.preferredSubtitleRawName

    fun setPreferredSubtitle(store: PreferencesStore, rawTrackName: String) {
        val cleanRaw = rawTrackName.trim()
        if (cleanRaw.isBlank()) return
        val canonical = normalizeLanguage(cleanRaw)
        store.setPreferredSubtitleTrack(canonicalLang = canonical, rawTrackName = cleanRaw)
    }

    /**
     * Searches subtitle tracks for the one best matching the user's preferred language or raw name.
     */
    fun matchSubtitleTrack(
        tracks: List<SubtitleTrack>,
        preferredLang: String?,
        preferredRawName: String? = null
    ): SubtitleTrack? = matchTrackByLanguage(
        tracks = tracks.filter { it.id != -1 },
        nameOf = { it.name },
        preferredLang = preferredLang,
        preferredRawName = preferredRawName
    )

    private inline fun <T> matchTrackByLanguage(
        tracks: List<T>,
        nameOf: (T) -> String,
        preferredLang: String?,
        preferredRawName: String?
    ): T? {
        if (tracks.isEmpty()) return null

        // 1. Exact raw track name match (preserves variants like "English [SDH]")
        if (!preferredRawName.isNullOrBlank()) {
            val rawMatch = tracks.firstOrNull { nameOf(it).equals(preferredRawName, ignoreCase = true) }
            if (rawMatch != null) return rawMatch
        }

        if (preferredLang.isNullOrBlank()) return null

        val canonicalPref = preferredLang.lowercase(Locale.ROOT)
        val aliases = LANGUAGE_MAP[canonicalPref] ?: listOf(canonicalPref)

        // 2. Canonical normalized language match
        val canonicalMatch = tracks.firstOrNull { track ->
            normalizeLanguage(nameOf(track)) == canonicalPref
        }
        if (canonicalMatch != null) return canonicalMatch

        // 3. Alias boundary/bracket match
        return tracks.firstOrNull { track ->
            val lower = nameOf(track).lowercase(Locale.ROOT)
            aliases.any { alias ->
                Regex("""(?:\b|\[|\()${Regex.escape(alias)}(?:\b|\]|\))""").containsMatchIn(lower)
            }
        }
    }
}

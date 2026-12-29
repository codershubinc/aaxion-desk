package com.codershubinc.aaxion_desk.core.media.music

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Canonical song title & artist normalization producing deterministic 32-hex SHA-256 keys
 * compatible across AaxionMob, AaxionDesk, and the Aaxion server.
 */
object SongKeyHelper {

    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(?:,|;|&|×|\b(?:feat|ft|vs)\.?(?=\s|$)|/)\s*""")

    fun normalizeTitle(rawTitle: String): String {
        return rawTitle
            .trim()
            .lowercase()
            .replace(WHITESPACE_REGEX, " ")
    }

    fun splitArtists(rawArtists: String): List<String> {
        if (rawArtists.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        ARTIST_SPLIT_REGEX.split(rawArtists).forEach { part ->
            val cleaned = part.trim().replace(WHITESPACE_REGEX, " ")
            if (cleaned.isNotBlank()) {
                val lower = cleaned.lowercase()
                if (seen.add(lower)) {
                    result.add(cleaned)
                }
            }
        }
        return result
    }

    fun normalizeArtists(artists: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        artists.forEach { raw ->
            splitArtists(raw).forEach { piece ->
                val norm = piece.trim().lowercase().replace(WHITESPACE_REGEX, " ")
                if (norm.isNotBlank()) {
                    seen.add(norm)
                }
            }
        }
        return seen.sorted()
    }

    fun buildSongKey(title: String, artists: List<String>): String {
        val normTitle = normalizeTitle(title)
        val normArtists = normalizeArtists(artists).joinToString(",")
        return sha256Prefix32("$normTitle|$normArtists")
    }

    fun buildSongKey(title: String, rawArtist: String): String =
        buildSongKey(title, splitArtists(rawArtist))

    /**
     * Deterministic 32-hex SHA-256 prefix matching the Go server's `CanonicalArtistID(name)`.
     */
    fun canonicalArtistKey(artistName: String): String {
        val norm = normalizeTitle(artistName)
        if (norm.isBlank() || norm == "unknown artist") return ""
        return sha256Prefix32(norm)
    }

    private fun sha256Prefix32(canonical: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return buildString(32) {
            for (i in 0 until 16) {
                val b = digest[i].toInt() and 0xFF
                append(HEX_CHARS[b ushr 4])
                append(HEX_CHARS[b and 0x0F])
            }
        }
    }

    private const val HEX_CHARS = "0123456789abcdef"
}

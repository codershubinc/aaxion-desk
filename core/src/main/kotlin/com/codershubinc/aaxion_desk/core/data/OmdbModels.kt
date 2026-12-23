package com.codershubinc.aaxion_desk.core.data

data class OmdbMediaItem(
    val queryKey: String,
    val rawPath: String = "",
    val imdbId: String = "",
    val title: String,
    val year: String = "",
    val type: String = "movie",
    val posterUrl: String = "",
    val plot: String = "",
    val genre: String = "",
    val rating: String = "",
    val runtime: String = "",
    val director: String = "",
    val actors: String = "",
    val rated: String = "",
    val released: String = "",
    val imdbVotes: String = "",
    val isCustom: Boolean = false,
    val lastUpdatedTs: Long = System.currentTimeMillis()
) {
    val isNotFound: Boolean
        get() = imdbId == "NOT_FOUND" || posterUrl == "NOT_FOUND"

    val hasPoster: Boolean
        get() = !isNotFound && posterUrl.isNotBlank() && posterUrl != "N/A"
}

package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.media.MediaTitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OmdbMetadataCacheDbTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsOmdbItemsAndResolvesByMediaHierarchyAcrossInstances() {
        val dataDir = tempFolder.newFolder("db-omdb").toPath()
        val db1 = OmdbMetadataCacheDb(dataDir)

        val movieItem = OmdbMediaItem(
            queryKey = "inception:2010",
            rawPath = "/Movies/Inception.2010.mkv",
            imdbId = "tt1375666",
            title = "Inception",
            year = "2010",
            type = "movie",
            posterUrl = "https://example.com/inception.jpg",
            rating = "8.8"
        )
        val seriesItem = OmdbMediaItem(
            queryKey = "severance",
            rawPath = "/Series/Severance",
            imdbId = "tt11280740",
            title = "Severance",
            year = "2022",
            type = "series",
            posterUrl = "https://example.com/severance.jpg",
            rating = "8.7"
        )

        db1.put(movieItem)
        db1.put(seriesItem)

        val db2 = OmdbMetadataCacheDb(dataDir)
        val loadedMovie = db2.getByPath("/Movies/Inception.2010.mkv")
        assertNotNull(loadedMovie)
        assertEquals("Inception", loadedMovie?.title)
        assertTrue(loadedMovie!!.hasPoster)
        assertFalse(loadedMovie.isNotFound)

        val parsedEpisode = MediaTitleParser.parse("Severance.S02E03.1080p.mkv", isSeriesHint = true)
        val resolvedSeries = db2.getForMedia(parsedEpisode, "/Series/Severance/Season 2/Severance.S02E03.1080p.mkv")
        assertNotNull(resolvedSeries)
        assertEquals("tt11280740", resolvedSeries?.imdbId)

        assertNull(db2.getByPath("/Movies/NonExistent.mkv"))
    }
}

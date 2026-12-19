package com.codershubinc.aaxion_desk.feature.drive

import com.codershubinc.aaxion_desk.core.media.RecentMediaItem
import com.codershubinc.aaxion_desk.core.file.DrivePathHelper

object SeriesContinueHelper {
    fun findLastPlayedEpisode(
        currentDirPath: String,
        recentItems: List<RecentMediaItem>
    ): RecentMediaItem? {
        val normalizedDir = DrivePathHelper.normalizePath(currentDirPath)
        val dirPrefix = if (normalizedDir == "/") "/" else "$normalizedDir/"
        return recentItems
            .asSequence()
            .filter { it.isVideo && it.rawPath.isNotBlank() }
            .filter { item ->
                val normItemPath = DrivePathHelper.normalizePath(item.rawPath)
                if (dirPrefix == "/") true else normItemPath.startsWith(dirPrefix)
            }
            .maxByOrNull { it.lastPlayedTs }
    }
}

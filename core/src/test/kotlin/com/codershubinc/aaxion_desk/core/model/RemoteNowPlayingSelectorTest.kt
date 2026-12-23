package com.codershubinc.aaxion_desk.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteNowPlayingSelectorTest {

    @Test
    fun excludesLocalDeviceBlankTitlesAndStoppedStatesAndPrefersPlaying() {
        val localId = "desktop-self"
        val states = listOf(
            RemoteNowPlayingState(
                deviceId = localId,
                deviceName = "This PC",
                playbackStatus = "Playing",
                title = "Local Song"
            ),
            RemoteNowPlayingState(
                deviceId = "phone-1",
                deviceName = "Pixel 8",
                platform = "android",
                playbackStatus = "Stopped",
                title = "Stopped Track",
                updatedAtMs = 999L
            ),
            RemoteNowPlayingState(
                deviceId = "tablet-1",
                deviceName = "TB132FU",
                platform = "android",
                playbackStatus = "Paused",
                title = "Paused Track",
                updatedAtMs = 500L
            ),
            RemoteNowPlayingState(
                deviceId = "phone-2",
                deviceName = "Galaxy",
                platform = "android",
                playbackStatus = "Playing",
                songKey = "abc123",
                title = "Active Remote Track",
                artists = listOf("Artist A"),
                updatedAtMs = 400L
            )
        )

        val picked = selectRemoteNowPlayingState(
            activeNowPlaying = states.first(),
            deviceStates = states,
            localDeviceId = localId
        )
        assertEquals("phone-2", picked?.deviceId)
        assertEquals("Active Remote Track", picked?.title)

        val ordered = listRemoteNowPlayingStates(
            activeNowPlaying = null,
            deviceStates = states,
            localDeviceId = localId
        )
        assertEquals(listOf("phone-2", "tablet-1"), ordered.map { it.deviceId })
    }

    @Test
    fun returnsNullWhenOnlyLocalOrStoppedDevicesExist() {
        val picked = selectRemoteNowPlayingState(
            activeNowPlaying = RemoteNowPlayingState(
                deviceId = "self",
                playbackStatus = "Playing",
                title = "Mine"
            ),
            deviceStates = listOf(
                RemoteNowPlayingState(
                    deviceId = "other",
                    playbackStatus = "Stopped",
                    title = "Done"
                )
            ),
            localDeviceId = "self"
        )
        assertNull(picked)
    }

    @Test
    fun sanitizedReplacesNullPlatformSongKeyAndArtworkHash() {
        val dirty = RemoteNowPlayingState(
            deviceId = "d1",
            title = "Song",
            playbackStatus = ""
        )
        val clean = dirty.sanitized()
        assertEquals("Stopped", clean.playbackStatus)
        assertEquals("", clean.platform)
        assertEquals("", clean.songKey)
        assertEquals("", clean.artworkHash)
    }
}

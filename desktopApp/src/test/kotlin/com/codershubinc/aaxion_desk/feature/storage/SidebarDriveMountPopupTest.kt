package com.codershubinc.aaxion_desk.feature.storage

import com.codershubinc.aaxion_desk.core.model.ExternalDeviceInfo
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarDriveMountPopupTest {

    @Test
    fun buildsHostAndExternalDriveEntriesFromStorageInfo() {
        assertTrue(buildDrivePopupEntries(null).isEmpty())

        val storage = StorageInfoResponse(
            total = 500_000_000_000L,
            used = 250_000_000_000L,
            available = 250_000_000_000L,
            usagePercentage = 50.0,
            externalDevices = listOf(
                ExternalDeviceInfo(
                    device = "/dev/sdb1",
                    mountPoint = "/run/media/swap/HDD",
                    filesystemType = "ext4",
                    total = 1_000_000_000_000L,
                    used = 400_000_000_000L,
                    available = 600_000_000_000L,
                    usagePercentage = 40.0
                )
            )
        )

        val entries = buildDrivePopupEntries(storage)
        assertEquals(2, entries.size)

        assertEquals("System Volume", entries[0].title)
        assertEquals("HOST", entries[0].badge)
        assertEquals("/", entries[0].mountPoint)
        assertFalse(entries[0].isExternal)

        assertEquals("HDD", entries[1].title)
        assertEquals("USB", entries[1].badge)
        assertEquals("/run/media/swap/HDD", entries[1].mountPoint)
        assertEquals(600_000_000_000L, entries[1].availableBytes)
        assertTrue(entries[1].isExternal)
    }
}

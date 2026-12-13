package com.codershubinc.aaxion_desk.core.network

import com.codershubinc.aaxion_desk.core.model.ExternalDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkRoutingTest {

    @Test
    fun testLocalVsRemoteUriDetection() {
        assertTrue(NetworkRouting.isLocalConnection("http://localhost:8080"))
        assertTrue(NetworkRouting.isLocalConnection("http://127.0.0.1:8080"))
        assertTrue(NetworkRouting.isLocalConnection("http://192.168.1.42:8080"))
        assertTrue(NetworkRouting.isLocalConnection("http://10.0.0.5:8080"))
        assertTrue(NetworkRouting.isLocalConnection("http://172.16.0.10:8080"))
        assertFalse(NetworkRouting.isLocalConnection("http://172.32.0.10:8080"))
        assertFalse(NetworkRouting.isLocalConnection("https://aaxion.example.com"))
    }

    @Test
    fun testExternalDeviceDisplayNameUsesLastMountSegment() {
        val dev = ExternalDeviceInfo(
            device = "/dev/sdb1",
            mountPoint = "/run/media/swap/HDD",
            filesystemType = "ext4",
            total = 1000L,
            used = 400L,
            available = 600L,
            usagePercentage = 40.0
        )
        assertEquals("HDD", dev.displayName)
    }
}

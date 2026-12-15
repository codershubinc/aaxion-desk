package com.codershubinc.aaxion_desk.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DiscoveryLogTest {

    @Before
    fun setUp() {
        DiscoveryLog.clear()
    }

    @Test
    fun capsLogBufferAt200EntriesAndPreservesOrder() {
        repeat(215) { i ->
            DiscoveryLog.info("Discovery", "msg-$i")
        }
        val entries = DiscoveryLog.entries.value
        assertEquals(200, entries.size)
        assertEquals("msg-15", entries.first().message)
        assertEquals("msg-214", entries.last().message)

        DiscoveryLog.warn("LanResolver", "probe failed")
        val updated = DiscoveryLog.entries.value
        assertEquals(DiscoveryLogLevel.WARN, updated.last().level)
        assertTrue(updated.last().message.contains("probe failed"))
    }
}

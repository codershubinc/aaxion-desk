package com.codershubinc.aaxion_desk.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class JmDnsServerDiscoveryTest {

    @Test
    fun prefersIpv4OverIpv6AndStripsZoneIds() {
        val preferred = JmDnsServerDiscovery.selectPreferredHost(
            ipv4Addresses = listOf("192.168.1.42"),
            ipv6Addresses = listOf("fe80::1ff:fe23:4567:890a%wlan0")
        )
        assertEquals("192.168.1.42", preferred)
        assertEquals("http://192.168.1.42:8080", JmDnsServerDiscovery.buildServerUri(preferred!!, 8080))
    }

    @Test
    fun bracketsIpv6HostAndStripsZoneSuffix() {
        val preferred = JmDnsServerDiscovery.selectPreferredHost(
            ipv4Addresses = emptyList(),
            ipv6Addresses = listOf("fe80::1ff:fe23:4567:890a%eth0")
        )
        assertEquals("fe80::1ff:fe23:4567:890a", preferred)
        assertEquals(
            "http://[fe80::1ff:fe23:4567:890a]:8080",
            JmDnsServerDiscovery.buildServerUri(preferred!!, 8080)
        )
    }
}

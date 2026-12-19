package com.codershubinc.aaxion_desk.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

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
    fun normalizesServiceTypeToLocalDomain() {
        assertEquals("_aaxion._tcp.local.", JmDnsServerDiscovery.normalizeServiceType("_aaxion._tcp"))
        assertEquals("_aaxion._tcp.local.", JmDnsServerDiscovery.normalizeServiceType("_aaxion._tcp.local."))
    }

    @Test
    fun parsesAvahiParsableOutputFiltersDockerBridgeAndConsolidatesByDeviceId() {
        val bridgeIgnored = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;br-0ce14bf5d29b;IPv4;Aaxion Server \\043 swap-arch;_aaxion._tcp;local;swap-arch.local;172.18.0.1;8080;\"version=unreleased\" \"device_id=TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls\" \"device_name=swap-arch\""
        )
        assertNull("Expected br-* bridge interface entry to be ignored", bridgeIgnored)

        val wifi = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;wlp4s0;IPv4;Aaxion Server \\043 swap-arch;_aaxion._tcp;local;swap-arch.local;192.168.1.150;8080;\"version=unreleased\" \"description=Aaxion File Server\" \"device_id=TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls\" \"device_name=swap-arch\""
        )
        assertNotNull(wifi)
        assertEquals("Aaxion Server + swap-arch", wifi?.name)
        assertEquals("http://192.168.1.150:8080", wifi?.uri)
        assertEquals("TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls", wifi?.deviceId)
        assertEquals("swap-arch", wifi?.deviceName)

        val loopback = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;lo;IPv4;Aaxion Server \\043 swap-arch;_aaxion._tcp;local;swap-arch.local;192.168.1.150;8080;\"device_id=TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls\" \"device_name=swap-arch\""
        )
        // Even if a container subnet slipped in without interfaceName, 192.168.1.150 & 192.168.1.104
        // both remain available so the concurrent checker can ping every LAN IP, while 172.18.0.1 drops.
        val fallbackBridgeIp = DiscoveredServer(
            name = "Aaxion Server + swap-arch",
            host = "172.18.0.1",
            port = 8080,
            uri = "http://172.18.0.1:8080",
            deviceId = "TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls",
            deviceName = "swap-arch"
        )
        val liveWifi = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;wlp4s0;IPv4;Aaxion Server \\043 swap-arch;_aaxion._tcp;local;swap-arch.local;192.168.1.104;8080;\"device_id=TdLdW~eSsVdU2a3iE0wgXSRyymBwL3Ls\" \"device_name=swap-arch\""
        )
        val consolidated = JmDnsServerDiscovery.consolidateDiscoveredServers(
            listOfNotNull(fallbackBridgeIp, loopback, wifi, liveWifi)
        )
        assertEquals(2, consolidated.size)
        assertEquals(setOf("http://192.168.1.150:8080", "http://192.168.1.104:8080"), consolidated.map { it.uri }.toSet())
        assertEquals("wlp4s0", consolidated.first { it.uri == "http://192.168.1.150:8080" }.interfaceName)

        val removed = JmDnsServerDiscovery.parseAvahiRemovedLine(
            "-;wlp4s0;IPv4;Aaxion Server \\043 swap-arch;_aaxion._tcp;local"
        )
        assertEquals("Aaxion Server + swap-arch" to "wlp4s0", removed)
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

    @Test
    fun parsesRoutesTxtExcludesNegativePrioritiesAndOrdersFastestFirst() {
        val raw = "docker0|172.17.0.1|-1|docker,lo|127.0.0.1|-2|local,wlp4s0|192.168.1.109|2|wifi:5ghz,wlp5s0|192.168.1.110|3|wifi:2.4ghz,eno1|192.168.1.150|0|ethernet,wlp6s0|192.168.1.111|1|wifi:6ghz"
        val parsed = JmDnsServerDiscovery.parseRoutesTxt(raw)
        assertEquals(6, parsed.size)

        val broadcastable = JmDnsServerDiscovery.filterBroadcastableRoutes(parsed)
        assertEquals(listOf(0, 1, 2, 3), broadcastable.map { it.priority })
        assertEquals(
            listOf("192.168.1.150", "192.168.1.111", "192.168.1.109", "192.168.1.110"),
            broadcastable.map { it.address }
        )
        assertTrue(broadcastable.none { it.priority < 0 || it.interfaceName == "docker0" || it.interfaceName == "lo" })
    }

    @Test
    fun avahiLineDropsExcludedRoutesAndConsolidatesEthernetBeforeWifiBands() {
        val routesTxt = "routes=docker0|172.17.0.1|-1|docker,lo|127.0.0.1|-2|local,eno1|10.0.0.50|0|ethernet,wlp6s0|192.168.1.11|1|wifi:6ghz,wlp4s0|192.168.1.10|2|wifi:5ghz,wlp5s0|192.168.1.12|3|wifi:2.4ghz"

        val localDropped = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;wlp4s0;IPv4;Aaxion Server;_aaxion._tcp;local;host.local;127.0.0.1;8080;\"device_id=dev1\" \"$routesTxt\""
        )
        assertNull(localDropped)

        val wifi24 = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;wlp5s0;IPv4;Aaxion Server;_aaxion._tcp;local;host.local;192.168.1.12;8080;\"device_id=dev1\" \"$routesTxt\""
        )!!
        val wifi5 = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;wlp4s0;IPv4;Aaxion Server;_aaxion._tcp;local;host.local;192.168.1.10;8080;\"device_id=dev1\" \"$routesTxt\""
        )!!
        val wifi6 = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;wlp6s0;IPv4;Aaxion Server;_aaxion._tcp;local;host.local;192.168.1.11;8080;\"device_id=dev1\" \"$routesTxt\""
        )!!
        val ethernet = JmDnsServerDiscovery.parseAvahiParsableLine(
            "=;eno1;IPv4;Aaxion Server;_aaxion._tcp;local;host.local;10.0.0.50;8080;\"device_id=dev1\" \"$routesTxt\""
        )!!

        val sorted = JmDnsServerDiscovery.consolidateDiscoveredServers(listOf(wifi24, wifi5, wifi6, ethernet))
        assertEquals(listOf(0, 1, 2, 3), sorted.map { it.interfacePriority })
        assertEquals("ethernet", sorted.first().interfaceType)
        assertEquals("http://10.0.0.50:8080", sorted.first().uri)
    }

    @Test
    fun terminateActiveSubprocessesDestroysTrackedChildProcess() {
        val process = ProcessBuilder("sh", "-c", "sleep 30")
            .redirectErrorStream(true)
            .start()
        try {
            JmDnsServerDiscovery.registerSubprocess(process)
            assertTrue(process.isAlive)

            val terminatedCount = JmDnsServerDiscovery.terminateActiveSubprocesses()
            assertTrue(terminatedCount >= 1)
            process.waitFor(2, TimeUnit.SECONDS)
            assertFalse("Tracked subprocess should no longer be alive", process.isAlive)
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
            }
        }
    }
}

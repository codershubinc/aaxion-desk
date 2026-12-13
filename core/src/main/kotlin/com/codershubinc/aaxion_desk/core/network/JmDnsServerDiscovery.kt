package com.codershubinc.aaxion_desk.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

data class DiscoveredServer(
    val name: String,
    val host: String,
    val port: Int,
    val uri: String,
    val addresses: List<String> = emptyList()
)

/**
 * Discovers Aaxion Server instances on the local network via mDNS/DNS-SD (`_aaxion._tcp.local.`).
 */
class JmDnsServerDiscovery {

    fun discoverServersFlow(): Flow<List<DiscoveredServer>> = callbackFlow {
        val discovered = ConcurrentHashMap<String, DiscoveredServer>()
        val instances = mutableListOf<JmDNS>()

        fun emitSnapshot() {
            val snapshot = discovered.values
                .distinctBy { it.uri }
                .sortedBy { it.name.lowercase() }
            trySend(snapshot)
        }

        val listener = object : ServiceListener {
            override fun serviceAdded(event: ServiceEvent) {
                event.dns.requestServiceInfo(event.type, event.name, true)
            }

            override fun serviceRemoved(event: ServiceEvent) {
                discovered.remove(event.name)
                emitSnapshot()
            }

            override fun serviceResolved(event: ServiceEvent) {
                val server = fromServiceInfo(event.info) ?: return
                discovered[event.name] = server
                emitSnapshot()
            }
        }

        val bindAddresses = localBindAddresses()
        if (bindAddresses.isEmpty()) {
            runCatching {
                JmDNS.create().also { dns ->
                    instances.add(dns)
                    dns.addServiceListener(SERVICE_TYPE, listener)
                }
            }
        } else {
            bindAddresses.forEach { addr ->
                runCatching {
                    JmDNS.create(addr).also { dns ->
                        instances.add(dns)
                        dns.addServiceListener(SERVICE_TYPE, listener)
                    }
                }
            }
        }

        emitSnapshot()

        awaitClose {
            instances.forEach { dns ->
                runCatching {
                    dns.removeServiceListener(SERVICE_TYPE, listener)
                    dns.close()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun scanOnce(timeoutMs: Long = 3_500L): List<DiscoveredServer> {
        var latest = emptyList<DiscoveredServer>()
        withTimeoutOrNull(timeoutMs) {
            discoverServersFlow().collect { servers ->
                latest = servers
            }
        }
        return latest
    }

    private fun localBindAddresses(): List<java.net.InetAddress> {
        return try {
            NetworkInterface.getNetworkInterfaces()
                ?.toList()
                .orEmpty()
                .filter { iface ->
                    runCatching { iface.isUp && !iface.isLoopback && !iface.isVirtual }.getOrDefault(false)
                }
                .flatMap { iface -> iface.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filterNot { it.isLoopbackAddress }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val SERVICE_TYPE = "_aaxion._tcp.local."

        fun cleanHost(rawHost: String): String {
            return rawHost
                .trim()
                .removePrefix("[")
                .removeSuffix("]")
                .substringBefore('%')
                .trim()
        }

        fun selectPreferredHost(
            ipv4Addresses: List<String>,
            ipv6Addresses: List<String>,
            fallbackHost: String? = null
        ): String? {
            val v4 = ipv4Addresses.map(::cleanHost).firstOrNull { it.isNotBlank() }
            if (v4 != null) return v4
            val v6 = ipv6Addresses.map(::cleanHost).firstOrNull { it.isNotBlank() }
            if (v6 != null) return v6
            return fallbackHost?.let(::cleanHost)?.takeIf { it.isNotBlank() }
        }

        fun buildServerUri(host: String, port: Int): String {
            val cleaned = cleanHost(host)
            val formattedHost = if (cleaned.contains(':')) "[$cleaned]" else cleaned
            return "http://$formattedHost:$port"
        }

        fun fromServiceInfo(info: ServiceInfo): DiscoveredServer? {
            val port = info.port
            if (port <= 0) return null
            val v4 = info.inet4Addresses.mapNotNull { it.hostAddress }
            val v6 = info.inet6Addresses.mapNotNull { it.hostAddress }
            val preferredHost = selectPreferredHost(v4, v6, info.server) ?: return null
            val uri = buildServerUri(preferredHost, port)
            val displayName = info.name?.trim()?.takeIf { it.isNotBlank() } ?: preferredHost
            return DiscoveredServer(
                name = displayName,
                host = preferredHost,
                port = port,
                uri = uri,
                addresses = (v4 + v6).map(::cleanHost).distinct()
            )
        }
    }
}

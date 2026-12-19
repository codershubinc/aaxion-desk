package com.codershubinc.aaxion_desk.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

data class ServerDiscoveryRoute(
    val interfaceName: String,
    val address: String,
    val priority: Int,
    val interfaceType: String = ""
) {
    val isBroadcastable: Boolean get() = priority >= 0
}

data class DiscoveredServer(
    val name: String,
    val host: String,
    val port: Int,
    val uri: String,
    val addresses: List<String> = emptyList(),
    val deviceId: String = "",
    val deviceName: String = "",
    val interfaceName: String = "",
    val txtRecords: Map<String, String> = emptyMap(),
    val interfacePriority: Int? = null,
    val interfaceType: String = ""
) {
    fun effectivePriority(): Int = interfacePriority ?: JmDnsServerDiscovery.hostPriority(host)
}

interface LanServerDiscovery {
    fun discoverServersFlow(): Flow<List<DiscoveredServer>>
    suspend fun scanOnce(timeoutMs: Long = 3_500L): List<DiscoveredServer>
}

/**
 * Discovers Aaxion Server instances on the local network via mDNS/DNS-SD (`_aaxion._tcp.local.`),
 * combining JmDNS with Avahi lookup on Linux hosts and filtering virtual container bridge IPs.
 */
class JmDnsServerDiscovery : LanServerDiscovery {

    override fun discoverServersFlow(): Flow<List<DiscoveredServer>> = callbackFlow {
        // Key by unique endpoint (name + uri) so a virtual bridge never overwrites the real LAN IP.
        val discovered = ConcurrentHashMap<String, DiscoveredServer>()
        val instances = CopyOnWriteArrayList<JmDNS>()
        val childProcesses = CopyOnWriteArrayList<Process>()
        var lastSnapshotSummary: String? = null

        fun emitSnapshot() {
            val snapshot = consolidateDiscoveredServers(discovered.values.toList())
            val summary = snapshot.joinToString { "${it.name}->${it.uri}(${it.interfaceName.ifBlank { "mdns" }},id=${it.deviceId.take(8)})" }
            if (summary != lastSnapshotSummary) {
                lastSnapshotSummary = summary
                DiscoveryLog.info("Discovery", "Snapshot (${snapshot.size}): [$summary]")
            }
            trySend(snapshot)
        }

        fun recordServer(source: String, server: DiscoveredServer) {
            if (server.interfaceName.isNotBlank() && isIgnoredInterfaceName(server.interfaceName)) {
                DiscoveryLog.info("Discovery/$source", "Ignored bridge/virtual interface=${server.interfaceName} uri=${server.uri}")
                return
            }
            val key = "${server.name}|${server.uri}"
            val existing = discovered[key]
            // Prefer entries carrying richer metadata / real non-loopback interface names
            if (existing == null || existing.deviceId.isBlank() && server.deviceId.isNotBlank()) {
                DiscoveryLog.info(
                    "Discovery/$source",
                    "Resolved name=\"${server.name}\" uri=${server.uri} iface=${server.interfaceName.ifBlank { "default" }} deviceId=${server.deviceId.ifBlank { "-" }} deviceName=${server.deviceName.ifBlank { "-" }}"
                )
                discovered[key] = server
                emitSnapshot()
            }
        }

        fun removeByServiceName(source: String, serviceName: String, interfaceName: String = "") {
            val removedKeys = discovered.entries
                .filter { (key, server) ->
                    key.startsWith("$serviceName|") &&
                        (interfaceName.isBlank() || server.interfaceName.equals(interfaceName, ignoreCase = true))
                }
                .map { it.key }
            if (removedKeys.isNotEmpty()) {
                DiscoveryLog.info("Discovery/$source", "Removed service=\"$serviceName\" iface=${interfaceName.ifBlank { "any" }} count=${removedKeys.size}")
                removedKeys.forEach { discovered.remove(it) }
                emitSnapshot()
            }
        }

        val listener = object : ServiceListener {
            override fun serviceAdded(event: ServiceEvent) {
                DiscoveryLog.info("Discovery/JmDNS", "serviceAdded type=${event.type} name=\"${event.name}\"")
                event.dns.requestServiceInfo(event.type, event.name, false, 2_500L)
            }

            override fun serviceRemoved(event: ServiceEvent) {
                removeByServiceName("JmDNS", event.name)
            }

            override fun serviceResolved(event: ServiceEvent) {
                val server = fromServiceInfo(event.info) ?: return
                recordServer("JmDNS", server)
            }
        }

        fun attachDiscovery(dns: JmDNS, interfaceName: String) {
            instances.add(dns)
            DiscoveryLog.info("Discovery/JmDNS", "Listening for $SERVICE_TYPE on iface=${interfaceName.ifBlank { "default" }}")
            dns.addServiceListener(SERVICE_TYPE, listener)
            runCatching {
                dns.list(SERVICE_TYPE, 400L).forEach { info ->
                    fromServiceInfo(info, interfaceName)?.let { recordServer("JmDNS-Cache", it) }
                }
            }
        }

        val isLinux = System.getProperty("os.name").orEmpty().contains("Linux", ignoreCase = true)
        val bindInterfaces = localBindInterfaces()
        DiscoveryLog.info(
            "Discovery",
            "Starting _aaxion._tcp.local. stream (linux=$isLinux, bindInterfaces=${bindInterfaces.map { "${it.first}=${it.second.hostAddress}" }})"
        )

        // Live Linux Avahi event stream (`avahi-browse -rp _aaxion._tcp`): dumps cache immediately
        // and pushes service additions/removals/IP changes in real time with zero polling.
        if (isLinux) {
            launch(Dispatchers.IO) {
                val process = runCatching {
                    ProcessBuilder("avahi-browse", "-rp", "_aaxion._tcp")
                        .redirectErrorStream(true)
                        .start()
                }.onFailure { err ->
                    DiscoveryLog.warn("Discovery/Avahi", "Failed to start avahi-browse: ${err.message}")
                }.getOrNull() ?: return@launch
                registerSubprocess(process)
                childProcesses.add(process)
                DiscoveryLog.info("Discovery/Avahi", "Started live avahi-browse -rp _aaxion._tcp stream")
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            if (line.startsWith("=")) {
                                val resolved = parseAvahiParsableLine(line)
                                if (resolved != null) {
                                    recordServer("Avahi", resolved)
                                } else {
                                    val iface = line.split(';', limit = 3).getOrNull(1).orEmpty()
                                    if (isIgnoredInterfaceName(iface)) {
                                        DiscoveryLog.info("Discovery/Avahi", "Skipped ignored bridge line on iface=$iface")
                                    }
                                }
                            } else if (line.startsWith("-")) {
                                parseAvahiRemovedLine(line)?.let { (svcName, iface) ->
                                    removeByServiceName("Avahi", svcName, iface)
                                }
                            }
                        }
                    }
                    DiscoveryLog.info("Discovery/Avahi", "avahi-browse stream ended")
                } catch (e: Exception) {
                    if (isActive) {
                        DiscoveryLog.warn("Discovery/Avahi", "avahi-browse read error: ${e.message}")
                    }
                } finally {
                    destroySubprocess(process)
                    childProcesses.remove(process)
                }
            }
        }

        if (bindInterfaces.isEmpty()) {
            launch(Dispatchers.IO) {
                runCatching { JmDNS.create() }
                    .onFailure { DiscoveryLog.warn("Discovery/JmDNS", "Failed JmDNS.create(): ${it.message}") }
                    .getOrNull()?.let { attachDiscovery(it, "") }
            }
        } else {
            bindInterfaces.forEach { (ifaceName, addr) ->
                launch(Dispatchers.IO) {
                    runCatching { JmDNS.create(addr) }
                        .onFailure { DiscoveryLog.warn("Discovery/JmDNS", "Failed JmDNS.create($ifaceName/${addr.hostAddress}): ${it.message}") }
                        .getOrNull()?.let { attachDiscovery(it, ifaceName) }
                }
            }
        }

        emitSnapshot()

        awaitClose {
            val jmSnapshot = instances.toList()
            val procSnapshot = childProcesses.toList()
            childProcesses.clear()
            instances.clear()
            DiscoveryLog.info("Discovery", "Closing _aaxion._tcp.local. stream (jmDnsInstances=${jmSnapshot.size}, avahiProcs=${procSnapshot.size})")
            procSnapshot.forEach { proc ->
                destroySubprocess(proc)
            }
            // JmDNS.close() blocks for several seconds waiting on internal timers/sockets;
            // close on a detached daemon thread so coroutine cancellation never stalls callers.
            if (jmSnapshot.isNotEmpty()) {
                Thread({
                    jmSnapshot.forEach { dns ->
                        runCatching {
                            dns.removeServiceListener(SERVICE_TYPE, listener)
                            dns.close()
                        }
                    }
                }, "jmdns-close").apply {
                    isDaemon = true
                    start()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun scanOnce(timeoutMs: Long): List<DiscoveredServer> {
        var latest = emptyList<DiscoveredServer>()
        withTimeoutOrNull(timeoutMs) {
            discoverServersFlow().collect { servers ->
                latest = servers
            }
        }
        return latest
    }

    private fun localBindInterfaces(): List<Pair<String, InetAddress>> {
        return try {
            NetworkInterface.getNetworkInterfaces()
                ?.toList()
                .orEmpty()
                .filter { iface ->
                    runCatching {
                        iface.isUp &&
                            !iface.isLoopback &&
                            !iface.isVirtual &&
                            !isIgnoredInterfaceName(iface.name)
                    }.getOrDefault(false)
                }
                .flatMap { iface ->
                    iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .filterNot { it.isLoopbackAddress }
                        .map { iface.name to it }
                }
                .sortedBy { (_, addr) -> hostPriority(addr.hostAddress.orEmpty()) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val SERVICE_TYPE = "_aaxion._tcp.local."

        private val activeSubprocesses = ConcurrentHashMap.newKeySet<Process>()

        internal fun registerSubprocess(process: Process) {
            if (process.isAlive) {
                activeSubprocesses.add(process)
            }
        }

        internal fun destroySubprocess(process: Process) {
            activeSubprocesses.remove(process)
            runCatching {
                process.descendants().forEach { child ->
                    runCatching { child.destroyForcibly() }
                }
            }
            if (process.isAlive) {
                runCatching { process.destroy() }
                runCatching { process.waitFor(150, TimeUnit.MILLISECONDS) }
                if (process.isAlive) {
                    runCatching { process.destroyForcibly() }
                }
            }
        }

        /**
         * Terminates any live discovery child processes (such as `avahi-browse -rp _aaxion._tcp`)
         * so no orphaned helpers survive application shutdown.
         */
        fun terminateActiveSubprocesses(): Int {
            val snapshot = activeSubprocesses.toList()
            activeSubprocesses.clear()
            var terminated = 0
            snapshot.forEach { proc ->
                if (proc.isAlive) terminated++
                destroySubprocess(proc)
            }
            if (terminated > 0) {
                DiscoveryLog.info("Discovery", "Terminated $terminated active discovery subprocess(es) on shutdown")
            }
            return terminated
        }

        private val IGNORED_INTERFACE_PREFIXES = listOf(
            "docker", "br-", "veth", "virbr", "podman", "cni", "flannel", "kube", "tun", "tap", "vmnet", "vboxnet",
            "wg", "tailscale"
        )

        fun isIgnoredInterfaceName(interfaceName: String): Boolean {
            val lower = interfaceName.trim().lowercase()
            if (lower.isBlank()) return false
            return IGNORED_INTERFACE_PREFIXES.any { lower.startsWith(it) }
        }

        fun normalizeServiceType(rawType: String): String {
            val trimmed = rawType.trim().trimEnd('.')
            if (trimmed.isBlank()) return SERVICE_TYPE
            return if (trimmed.endsWith(".local", ignoreCase = true)) {
                "$trimmed."
            } else {
                "$trimmed.local."
            }
        }

        fun cleanHost(rawHost: String): String {
            return rawHost
                .trim()
                .removePrefix("[")
                .removeSuffix("]")
                .substringBefore('%')
                .trim()
                .trimEnd('.')
                .trim()
        }

        /**
         * Ranks candidate hosts so standard physical LAN subnets (`192.168.*`, `10.*`) always beat
         * container/bridge `172.16-31.*` subnets, link-local addresses, or unresolved hostnames.
         */
        fun hostPriority(host: String): Int {
            val clean = cleanHost(host).lowercase()
            if (clean.isBlank()) return 99
            if (clean == "127.0.0.1" || clean == "localhost" || clean == "::1") return 80
            val isIpv4 = !clean.contains(':') && clean.count { it == '.' } == 3 &&
                clean.split('.').all { seg -> seg.toIntOrNull()?.let { it in 0..255 } == true }
            if (isIpv4) {
                return when {
                    clean.startsWith("192.168.") -> 0
                    clean.startsWith("10.") -> 1
                    clean.startsWith("169.254.") -> 40
                    clean.startsWith("172.") -> {
                        val second = clean.split('.').getOrNull(1)?.toIntOrNull()
                        if (second != null && second in 16..31) 20 else 5
                    }
                    else -> 2
                }
            }
            if (clean.contains(':')) {
                return if (clean.startsWith("fe80:")) 60 else 50
            }
            // Non-IP hostname fallback (e.g. swap-arch.local) — lowest priority vs real IPs
            return 90
        }

        fun selectPreferredHost(
            ipv4Addresses: List<String>,
            ipv6Addresses: List<String>,
            fallbackHost: String? = null
        ): String? {
            val candidates = (ipv4Addresses + ipv6Addresses + listOfNotNull(fallbackHost))
                .map(::cleanHost)
                .filter { it.isNotBlank() }
                .distinct()
            return candidates.minByOrNull(::hostPriority)
        }

        fun buildServerUri(host: String, port: Int): String {
            val cleaned = cleanHost(host)
            val formattedHost = if (cleaned.contains(':')) "[$cleaned]" else cleaned
            return "http://$formattedHost:$port"
        }

        /**
         * Parses compact mDNS `routes` TXT records:
         * `routes=eno1|192.168.1.150|0|ethernet,wlp4s0|192.168.1.109|2|wifi:5ghz`
         */
        fun parseRoutesTxt(rawRoutes: String?): List<ServerDiscoveryRoute> {
            if (rawRoutes.isNullOrBlank()) return emptyList()
            return rawRoutes.split(',')
                .mapNotNull { token ->
                    val parts = token.trim().split('|')
                    if (parts.size < 3) return@mapNotNull null
                    val ifaceName = parts[0].trim()
                    val addr = cleanHost(parts[1])
                    val priority = parts[2].trim().toIntOrNull() ?: return@mapNotNull null
                    val ifaceType = parts.getOrNull(3)?.trim().orEmpty()
                    if (addr.isBlank()) return@mapNotNull null
                    ServerDiscoveryRoute(
                        interfaceName = ifaceName,
                        address = addr,
                        priority = priority,
                        interfaceType = ifaceType
                    )
                }
        }

        fun filterBroadcastableRoutes(routes: List<ServerDiscoveryRoute>): List<ServerDiscoveryRoute> =
            routes.filter { it.isBroadcastable && !isIgnoredInterfaceName(it.interfaceName) }
                .sortedWith(compareBy<ServerDiscoveryRoute>({ it.priority }, { hostPriority(it.address) }))

        fun fromServiceInfo(info: ServiceInfo, interfaceName: String = ""): DiscoveredServer? {
            val port = info.port
            if (port <= 0) return null
            val txtMap = buildMap {
                val names = info.propertyNames
                while (names.hasMoreElements()) {
                    val key = names.nextElement()?.trim().orEmpty()
                    if (key.isNotBlank()) {
                        put(key, info.getPropertyString(key).orEmpty())
                    }
                }
            }
            val allRoutes = parseRoutesTxt(txtMap["routes"])
            val validRoutes = filterBroadcastableRoutes(allRoutes)
            val excludedRouteAddrs = allRoutes.filter { it.priority < 0 }.map { it.address.lowercase() }.toSet()

            val v4 = info.inet4Addresses.mapNotNull { it.hostAddress }
                .filterNot { cleanHost(it).lowercase() in excludedRouteAddrs }
            // Skip link-local IPv6 (fe80::) which requires explicit scope IDs and isn't routable in HTTP URLs
            val v6 = info.inet6Addresses
                .mapNotNull { it.hostAddress }
                .filterNot {
                    val c = cleanHost(it).lowercase()
                    c.startsWith("fe80:") || c in excludedRouteAddrs
                }

            val preferredRouteHost = validRoutes.firstOrNull()?.address
            val preferredHost = preferredRouteHost ?: selectPreferredHost(v4, v6, info.server) ?: return null
            if (allRoutes.isNotEmpty() && validRoutes.isEmpty() && v4.isEmpty() && v6.isEmpty()) {
                return null
            }
            if (hostPriority(preferredHost) >= 90 && v4.isEmpty() && v6.isEmpty() && validRoutes.isEmpty()) {
                // Skip bare `.local` mDNS hostname-only resolution until a concrete IP arrives
                return null
            }

            val matchedRoute = validRoutes.firstOrNull { it.address.equals(preferredHost, ignoreCase = true) }
            val uri = buildServerUri(preferredHost, port)
            val displayName = info.name?.trim()?.takeIf { it.isNotBlank() } ?: preferredHost
            val mergedAddresses = (validRoutes.map { it.address } + v4 + v6)
                .map(::cleanHost)
                .filter { it.isNotBlank() && it.lowercase() !in excludedRouteAddrs }
                .distinct()

            return DiscoveredServer(
                name = displayName,
                host = preferredHost,
                port = port,
                uri = uri,
                addresses = mergedAddresses,
                deviceId = txtMap["device_id"].orEmpty(),
                deviceName = txtMap["device_name"].orEmpty(),
                interfaceName = interfaceName.ifBlank { matchedRoute?.interfaceName.orEmpty() },
                txtRecords = txtMap,
                interfacePriority = matchedRoute?.priority,
                interfaceType = matchedRoute?.interfaceType.orEmpty()
            )
        }

        /**
         * Parses a resolved `avahi-browse -rpt` line:
         * `=;wlp4s0;IPv4;Aaxion Server \043 swap-arch;_aaxion._tcp;local;swap-arch.local;192.168.1.150;8080;"device_id=..." ...`
         */
        fun parseAvahiParsableLine(line: String): DiscoveredServer? {
            if (!line.startsWith("=")) return null
            val fields = line.split(';', limit = 10)
            if (fields.size < 9) return null

            val ifaceName = fields[1].trim()
            if (isIgnoredInterfaceName(ifaceName)) return null

            val rawServiceName = unescapeAvahiLabel(fields[3].trim())
            val hostname = cleanHost(fields[6])
            val address = cleanHost(fields[7])
            val port = fields[8].trim().toIntOrNull() ?: return null
            if (port <= 0) return null

            val host = address.takeIf { it.isNotBlank() } ?: hostname.takeIf { it.isNotBlank() } ?: return null
            val txtField = fields.getOrNull(9).orEmpty()
            val txtMap = parseAvahiTxtField(txtField)
            val allRoutes = parseRoutesTxt(txtMap["routes"])
            val matchedRoute = allRoutes.firstOrNull { it.address.equals(host, ignoreCase = true) }
                ?: allRoutes.firstOrNull { ifaceName.isNotBlank() && it.interfaceName.equals(ifaceName, ignoreCase = true) }
            if (matchedRoute != null && matchedRoute.priority < 0) {
                return null
            }

            val excludedAddrs = allRoutes.filter { it.priority < 0 }.map { it.address.lowercase() }.toSet()
            if (host.lowercase() in excludedAddrs) {
                return null
            }
            val validRouteAddrs = filterBroadcastableRoutes(allRoutes).map { it.address }

            return DiscoveredServer(
                name = rawServiceName.ifBlank { txtMap["device_name"].orEmpty().ifBlank { host } },
                host = host,
                port = port,
                uri = buildServerUri(host, port),
                addresses = (listOf(host) + validRouteAddrs).map(::cleanHost).filter { it.isNotBlank() }.distinct(),
                deviceId = txtMap["device_id"].orEmpty(),
                deviceName = txtMap["device_name"].orEmpty(),
                interfaceName = ifaceName,
                txtRecords = txtMap,
                interfacePriority = matchedRoute?.priority,
                interfaceType = matchedRoute?.interfaceType.orEmpty()
            )
        }

        /**
         * Parses a service-removed `avahi-browse -rp` line (`-;iface;proto;serviceName;_aaxion._tcp;local`)
         * returning `(unescapedServiceName, interfaceName)`.
         */
        fun parseAvahiRemovedLine(line: String): Pair<String, String>? {
            if (!line.startsWith("-")) return null
            val fields = line.split(';', limit = 6)
            if (fields.size < 5) return null
            val ifaceName = fields[1].trim()
            val serviceName = unescapeAvahiLabel(fields[3].trim())
            if (serviceName.isBlank()) return null
            return serviceName to ifaceName
        }

        /**
         * Deduplicates identical URIs across NICs and prunes lower-tier entries (Docker/bridge
         * `172.16-31.*`, loopback, or unresolved `.local` hostnames) when the same `device_id:port`
         * has primary LAN IPv4 addresses, while preserving ALL distinct primary LAN IPs so the
         * concurrent endpoint checker can ping every candidate and pick the working IP.
         */
        fun consolidateDiscoveredServers(servers: List<DiscoveredServer>): List<DiscoveredServer> {
            val filtered = servers.filterNot { srv ->
                isIgnoredInterfaceName(srv.interfaceName) || (srv.interfacePriority != null && srv.interfacePriority < 0)
            }
            val byUri = filtered
                .groupBy { it.uri }
                .values
                .map { group ->
                    group.minWithOrNull(
                        compareBy<DiscoveredServer>(
                            { it.interfaceName.equals("lo", ignoreCase = true) },
                            { it.interfacePriority == null },
                            { it.deviceId.isBlank() }
                        )
                    ) ?: group.first()
                }

            val byDeviceIdentity = byUri.groupBy { server ->
                if (server.deviceId.isNotBlank()) "id:${server.deviceId}:${server.port}" else "uri:${server.uri}"
            }

            return byDeviceIdentity.values
                .flatMap { group ->
                    val bestPriority = group.minOfOrNull { it.effectivePriority() } ?: 99
                    val primaryLanCutoff = 5
                    if (bestPriority <= primaryLanCutoff) {
                        // Keep ALL primary LAN IPs (e.g. Ethernet + 5GHz Wi-Fi) ranked by server priority
                        // so downstream ping checks test every IP; drop secondary bridge/hostname entries.
                        group.filter { it.effectivePriority() <= primaryLanCutoff }
                    } else {
                        group.filter { it.effectivePriority() == bestPriority }
                    }
                }
                .sortedWith(
                    compareBy<DiscoveredServer>(
                        { it.effectivePriority() },
                        { it.interfaceName.equals("lo", ignoreCase = true) },
                        { it.name.lowercase() }
                    )
                )
        }

        private val AVAHI_ESCAPE_REGEX = Regex("""\\(\d{3})""")

        internal fun unescapeAvahiLabel(raw: String): String {
            return AVAHI_ESCAPE_REGEX.replace(raw) { match ->
                val code = match.groupValues[1].toIntOrNull()
                if (code != null && code in 1..255) {
                    code.toChar().toString()
                } else {
                    match.value
                }
            }
        }

        private val QUOTED_TXT_TOKEN_REGEX = Regex(""""([^"]*)"""")

        internal fun parseAvahiTxtField(rawTxt: String): Map<String, String> {
            if (rawTxt.isBlank()) return emptyMap()
            return buildMap {
                QUOTED_TXT_TOKEN_REGEX.findAll(rawTxt).forEach { match ->
                    val entry = match.groupValues[1]
                    val idx = entry.indexOf('=')
                    if (idx > 0) {
                        val key = entry.substring(0, idx).trim()
                        val value = unescapeAvahiLabel(entry.substring(idx + 1).trim())
                        if (key.isNotBlank()) put(key, value)
                    }
                }
            }
        }
    }
}

package com.trycorder.lcars.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import com.trycorder.lcars.model.DiscoveredLanHost
import com.trycorder.lcars.model.NetInterfaceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class NetworkSnapshot(
    val transportType: String,
    val isConnected: Boolean,
    val isValidated: Boolean,
    val isUnmetered: Boolean,
    val linkDownMbps: Int,
    val linkUpMbps: Int,
    val totalRxBytes: Long,
    val totalTxBytes: Long,
    val dnsServers: List<String>,
    val interfaces: List<NetInterfaceInfo>
)

/**
 * Real Android Network Monitor querying ConnectivityManager, TrafficStats,
 * NetworkInterface, DNS resolution, TCP/ICMP latency probes, and LAN /24 sweeps.
 */
class NetworkMonitorRepository(private val context: Context) {

    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun captureSnapshot(): NetworkSnapshot {
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val linkProps = network?.let { cm.getLinkProperties(it) }

        val transport = when {
            caps == null -> "OFFLINE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN TUNNEL"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "BLUETOOTH PAN"
            else -> "ACTIVE LINK"
        }

        val isConnected = caps != null
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val isUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val downMbps = (caps?.linkDownstreamBandwidthKbps ?: 0) / 1000
        val upMbps = (caps?.linkUpstreamBandwidthKbps ?: 0) / 1000

        val dns = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val interfaces = readNetworkInterfaces()

        val rxBytes = TrafficStats.getTotalRxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val txBytes = TrafficStats.getTotalTxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }

        return NetworkSnapshot(
            transportType = transport,
            isConnected = isConnected,
            isValidated = isValidated,
            isUnmetered = isUnmetered,
            linkDownMbps = downMbps,
            linkUpMbps = upMbps,
            totalRxBytes = rxBytes,
            totalTxBytes = txBytes,
            dnsServers = dns,
            interfaces = interfaces
        )
    }

    private fun readNetworkInterfaces(): List<NetInterfaceInfo> {
        val result = mutableListOf<NetInterfaceInfo>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                var ipv4: String? = null
                var ipv6: String? = null
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    when {
                        addr is Inet4Address && !addr.isLoopbackAddress -> ipv4 = addr.hostAddress
                        addr is Inet6Address && !addr.isLoopbackAddress -> {
                            ipv6 = addr.hostAddress?.substringBefore('%')
                        }
                    }
                }
                if (ipv4 != null || ipv6 != null) {
                    result.add(
                        NetInterfaceInfo(
                            name = iface.name,
                            ipv4 = ipv4 ?: "--",
                            ipv6 = ipv6,
                            mtu = iface.mtu,
                            isUp = iface.isUp
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return result.sortedBy { it.name }
    }

    suspend fun probeHost(host: String): String = withContext(Dispatchers.IO) {
        val trimmed = host.trim()
        if (trimmed.isBlank()) return@withContext "ENTER HOSTNAME OR IP"
        try {
            val startDns = System.nanoTime()
            val addresses = InetAddress.getAllByName(trimmed)
            val dnsMs = (System.nanoTime() - startDns) / 1_000_000L
            val primary = addresses.firstOrNull() ?: return@withContext "DNS RESOLUTION FAILED"
            val ip = primary.hostAddress ?: trimmed

            // Try TCP 443 / 80 / 53 or ICMP reachability
            val tcpPorts = listOf(443, 80, 53, 22)
            var rttMs: Long? = null
            var reachedVia = "ICMP"

            for (port in tcpPorts) {
                val t0 = System.nanoTime()
                try {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(primary, port), 1200)
                        rttMs = (System.nanoTime() - t0) / 1_000_000L
                        reachedVia = "TCP/$port"
                    }
                    break
                } catch (_: Throwable) {
                }
            }

            if (rttMs == null) {
                val t0 = System.nanoTime()
                val ok = try {
                    primary.isReachable(1500)
                } catch (_: Throwable) {
                    false
                }
                if (ok) {
                    rttMs = (System.nanoTime() - t0) / 1_000_000L
                    reachedVia = "ICMP"
                }
            }

            if (rttMs != null) {
                "REACHABLE: $ip ($reachedVia ${rttMs}ms • DNS ${dnsMs}ms • ${addresses.size} A/AAAA)"
            } else {
                "RESOLVED $ip (DNS ${dnsMs}ms) — NO TCP/ICMP RESPONSE"
            }
        } catch (e: Throwable) {
            "PROBE FAILED: ${e.message ?: "UNREACHABLE"}"
        }
    }

    suspend fun sweepLocalSubnet(localIp: String): List<DiscoveredLanHost> = withContext(Dispatchers.IO) {
        val parts = localIp.split(".")
        if (parts.size != 4) return@withContext emptyList()
        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
        val found = mutableListOf<DiscoveredLanHost>()

        // Sweep in batches of 32 concurrent probes for speed without exhausting sockets
        val hosts = (1..254).toList()
        for (batch in hosts.chunked(32)) {
            val hits = coroutineScope {
                batch.map { octet ->
                    async {
                        val ip = "$prefix.$octet"
                        val t0 = System.nanoTime()
                        try {
                            val addr = InetAddress.getByName(ip)
                            val reachable = addr.isReachable(260) || tryQuickTcp(ip)
                            if (reachable) {
                                val rtt = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                                val name = try {
                                    val canon = addr.canonicalHostName
                                    if (canon == ip) if (ip == localIp) "THIS DEVICE" else "LAN NODE" else canon
                                } catch (_: Throwable) {
                                    "LAN NODE"
                                }
                                DiscoveredLanHost(ip = ip, hostname = name, latencyMs = rtt)
                            } else {
                                null
                            }
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            found.addAll(hits)
        }
        found.sortedBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 999 }
    }

    private fun tryQuickTcp(ip: String): Boolean {
        for (port in listOf(80, 443, 22, 53, 8080)) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 160)
                    return true
                }
            } catch (_: Throwable) {
            }
        }
        return false
    }
}

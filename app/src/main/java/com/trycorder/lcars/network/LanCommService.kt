package com.trycorder.lcars.network

import android.content.Context
import android.net.wifi.WifiManager
import com.trycorder.lcars.model.LanPeer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.nio.charset.StandardCharsets
import java.util.UUID

data class LanIncomingMessage(
    val senderId: String,
    val callsign: String,
    val ipAddress: String,
    val frequency: Float,
    val type: String, // "MSG" or "HAIL"
    val body: String
)

/**
 * Same-Wi-Fi peer-to-peer LAN communicator using UDP Multicast (239.47.9.21:47921)
 * and subnet/global UDP broadcast so Trycorder units on the same Wi-Fi network
 * automatically discover each other and exchange real-time messages and hails.
 */
class LanCommService(
    context: Context,
    private val onPeersChanged: (List<LanPeer>) -> Unit,
    private val onMessageReceived: (LanIncomingMessage) -> Unit,
    private val onLocalIpResolved: (String) -> Unit
) {
    companion object {
        const val LAN_PORT = 47921
        private const val MULTICAST_GROUP = "239.47.9.21"
        private const val PEER_TTL_MS = 14_000L
        private const val BEACON_INTERVAL_MS = 3_500L
    }

    val deviceId: String = UUID.randomUUID().toString().take(8)

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var listenJob: Job? = null
    private var beaconJob: Job? = null
    private var socket: MulticastSocket? = null

    private val peersMap = LinkedHashMap<String, LanPeer>()

    @Volatile
    private var currentCallsign: String = "TRYCORDER-47"

    @Volatile
    private var currentFrequency: Float = 121.5f

    @Volatile
    private var running: Boolean = false

    fun updateIdentity(callsign: String, frequency: Float) {
        currentCallsign = callsign.ifBlank { "TRYCORDER-47" }
        currentFrequency = frequency
    }

    fun start() {
        if (running) return
        running = true

        onLocalIpResolved(resolveLocalIpv4Address())

        try {
            multicastLock = wifiManager?.createMulticastLock("TrycorderLcarsLanLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }

        listenJob = scope.launch {
            runReceiverLoop()
        }

        beaconJob = scope.launch {
            while (isActive && running) {
                onLocalIpResolved(resolveLocalIpv4Address())
                sendPacket(type = "HELLO", body = "")
                pruneStalePeers()
                delay(BEACON_INTERVAL_MS)
            }
        }
    }

    fun stop() {
        running = false
        listenJob?.cancel()
        beaconJob?.cancel()
        try {
            socket?.close()
        } catch (_: Throwable) {
        }
        socket = null
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Throwable) {
        }
        multicastLock = null
        synchronized(peersMap) {
            peersMap.clear()
        }
        onPeersChanged(emptyList())
    }

    fun sendChatMessage(text: String) {
        if (!running || text.isBlank()) return
        scope.launch {
            sendPacket(type = "MSG", body = text.trim())
        }
    }

    fun sendHail(body: String = "HAILING FREQUENCIES OPEN") {
        if (!running) return
        scope.launch {
            sendPacket(type = "HAIL", body = body)
        }
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun runReceiverLoop() {
        var rxSocket: MulticastSocket? = null
        try {
            rxSocket = MulticastSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(InetSocketAddress(LAN_PORT))
                try {
                    val group = InetAddress.getByName(MULTICAST_GROUP)
                    @Suppress("DEPRECATION")
                    joinGroup(group)
                } catch (_: Throwable) {
                    // Subnet broadcast still works even if multicast group join is unavailable
                }
            }
            socket = rxSocket
            val buffer = ByteArray(4096)
            while (running) {
                val packet = DatagramPacket(buffer, buffer.size)
                rxSocket.receive(packet)
                val raw = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                val remoteIp = packet.address?.hostAddress ?: "UNKNOWN"
                handleIncomingJson(raw, remoteIp)
            }
        } catch (_: Throwable) {
            // Socket closed or network unavailable
        } finally {
            try {
                rxSocket?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun handleIncomingJson(raw: String, remoteIp: String) {
        try {
            val json = JSONObject(raw)
            if (json.optString("proto") != "TRYCORDER_LCARS_V1") return
            val senderId = json.optString("id")
            if (senderId.isBlank() || senderId == deviceId) return

            val callsign = json.optString("callsign", "UNIT-$senderId")
            val freq = json.optDouble("freq", 121.5).toFloat()
            val type = json.optString("type", "HELLO")
            val body = json.optString("body", "")

            val peer = LanPeer(
                id = senderId,
                callsign = callsign,
                ipAddress = remoteIp,
                frequency = freq,
                lastSeenMs = System.currentTimeMillis()
            )
            val snapshot = synchronized(peersMap) {
                peersMap[senderId] = peer
                peersMap.values.sortedBy { it.callsign }
            }
            onPeersChanged(snapshot)

            if (type == "MSG" || type == "HAIL") {
                onMessageReceived(
                    LanIncomingMessage(
                        senderId = senderId,
                        callsign = callsign,
                        ipAddress = remoteIp,
                        frequency = freq,
                        type = type,
                        body = body
                    )
                )
            }
        } catch (_: Throwable) {
        }
    }

    private fun pruneStalePeers() {
        val now = System.currentTimeMillis()
        val snapshot = synchronized(peersMap) {
            val iter = peersMap.entries.iterator()
            var changed = false
            while (iter.hasNext()) {
                if (now - iter.next().value.lastSeenMs > PEER_TTL_MS) {
                    iter.remove()
                    changed = true
                }
            }
            if (changed) peersMap.values.sortedBy { it.callsign } else null
        }
        if (snapshot != null) {
            onPeersChanged(snapshot)
        }
    }

    private fun sendPacket(type: String, body: String) {
        val payload = JSONObject().apply {
            put("proto", "TRYCORDER_LCARS_V1")
            put("id", deviceId)
            put("callsign", currentCallsign)
            put("freq", currentFrequency.toDouble())
            put("type", type)
            put("body", body)
        }.toString().toByteArray(StandardCharsets.UTF_8)

        val targets = buildSet {
            try {
                add(InetAddress.getByName(MULTICAST_GROUP))
            } catch (_: Throwable) {
            }
            try {
                add(InetAddress.getByName("255.255.255.255"))
            } catch (_: Throwable) {
            }
            // Add interface-specific subnet broadcast addresses (e.g. 192.168.1.255)
            try {
                val ifaces = NetworkInterface.getNetworkInterfaces()
                while (ifaces != null && ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    for (addr in iface.interfaceAddresses) {
                        addr.broadcast?.let { add(it) }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        var txSocket: DatagramSocket? = null
        try {
            txSocket = DatagramSocket().apply { broadcast = true }
            for (target in targets) {
                try {
                    txSocket.send(DatagramPacket(payload, payload.size, target, LAN_PORT))
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        } finally {
            try {
                txSocket?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun resolveLocalIpv4Address(): String {
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: continue
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return "OFFLINE"
    }
}

package com.rebelroot.omni.sync.transport.lan

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

data class DiscoveredPeer(
    val deviceId: String,
    val deviceName: String,
    val hostAddress: String,
    val port: Int,
    val publicKeyBase64: String,
    val lastSeenTimestamp: Long = System.currentTimeMillis()
)

class LanDiscoveryService(
    val deviceId: String,
    val deviceName: String,
    var port: Int,
    val publicKeyBase64: String,
    private val broadcastPort: Int = 18235
) {
    private val discoveredPeers = ConcurrentHashMap<String, DiscoveredPeer>()
    private var isRunning = false
    private var broadcastSocket: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun start(onPeerDiscovered: ((DiscoveredPeer) -> Unit)? = null) {
        if (isRunning || broadcastPort <= 0) return
        isRunning = true

        acquireMulticastLock()

        thread(isDaemon = true, name = "LanDiscovery-Receiver") {
            try {
                val socket = DatagramSocket(broadcastPort)
                broadcastSocket = socket
                socket.broadcast = true
                val buffer = ByteArray(4096)
                while (isRunning && !socket.isClosed) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    try {
                        val json = JSONObject(text)
                        val peerId = json.getString("deviceId")
                        if (peerId != deviceId) {
                            val peer = DiscoveredPeer(
                                deviceId = peerId,
                                deviceName = json.getString("deviceName"),
                                hostAddress = packet.address.hostAddress ?: "127.0.0.1",
                                port = json.getInt("port"),
                                publicKeyBase64 = json.getString("publicKey"),
                                lastSeenTimestamp = System.currentTimeMillis()
                            )
                            discoveredPeers[peerId] = peer
                            onPeerDiscovered?.invoke(peer)
                        }
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }
    }

    private fun acquireMulticastLock() {
        try {
            val ctx = com.rebelroot.omni.OmniApplication.appContext ?: return
            val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("OmniSyncMulticastLock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (_: Exception) {}
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {}
        multicastLock = null
    }

    fun broadcastBeacon() {
        if (!isRunning || broadcastPort <= 0) return
        thread(isDaemon = true) {
            try {
                val socket = DatagramSocket()
                socket.broadcast = true
                val beaconJson = JSONObject().apply {
                    put("service", "_omni-sync._tcp")
                    put("deviceId", deviceId)
                    put("deviceName", deviceName)
                    put("port", port)
                    put("publicKey", publicKeyBase64)
                }.toString()
                val bytes = beaconJson.toByteArray(Charsets.UTF_8)

                val targets = getBroadcastAddresses()
                for (target in targets) {
                    try {
                        val packet = DatagramPacket(bytes, bytes.size, target, broadcastPort)
                        socket.send(packet)
                    } catch (_: Exception) {}
                }
                socket.close()
            } catch (_: Exception) {}
        }
    }

    private fun getBroadcastAddresses(): List<InetAddress> {
        val addresses = mutableListOf<InetAddress>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isLoopback || !iface.isUp) continue
                for (interfaceAddress in iface.interfaceAddresses) {
                    val broadcast = interfaceAddress.broadcast
                    if (broadcast != null) {
                        addresses.add(broadcast)
                    }
                }
            }
        } catch (_: Exception) {}

        if (addresses.isEmpty()) {
            try {
                addresses.add(InetAddress.getByName("255.255.255.255"))
            } catch (_: Exception) {}
        }
        return addresses
    }

    fun stop() {
        isRunning = false
        try {
            broadcastSocket?.close()
        } catch (_: Exception) {}
        releaseMulticastLock()
    }

    fun getDiscoveredPeers(): List<DiscoveredPeer> = discoveredPeers.values.toList()
}

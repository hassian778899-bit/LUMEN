package com.lumen.app.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.NetworkInterface

data class NetworkInterfaceCandidate(
    val interfaceName: String,
    val ipv4Address: String,
    val isLoopback: Boolean,
    val isUp: Boolean
)

data class NetworkDiagnosticsInfo(
    val isConnected: Boolean,
    val transportType: String,
    val isWifi: Boolean,
    val isEthernet: Boolean,
    val isCellular: Boolean,
    val isVpn: Boolean,
    val wifiIpv4: String?,
    val linkDownstreamKbps: Int?,
    val linkUpstreamKbps: Int?,
    val wifiFrequencyMhz: Int?,
    val wifiLinkSpeedMbps: Int?,
    val note: String
)

/**
 * Pure JVM helper for selecting the best LAN IPv4 address for local Wi-Fi/hotspot pairing.
 */
object LocalNetworkSelector {
    fun pickPreferredIpv4(candidates: List<NetworkInterfaceCandidate>): String? {
        val usable = candidates.filter { it.isUp && !it.isLoopback && isValidIpv4(it.ipv4Address) }
        if (usable.isEmpty()) return null

        val ranked = usable.sortedBy { scoreInterface(it.interfaceName, it.ipv4Address) }
        return ranked.first().ipv4Address
    }

    private fun scoreInterface(name: String, ip: String): Int {
        val lower = name.lowercase()
        val isPrivate = isPrivateLanIpv4(ip)
        return when {
            (lower.startsWith("wlan") || lower.startsWith("swlan") || lower.startsWith("ap")) && isPrivate -> 0
            lower.startsWith("wlan") || lower.startsWith("swlan") || lower.startsWith("ap") -> 1
            lower.startsWith("eth") && isPrivate -> 2
            lower.startsWith("eth") -> 3
            lower.startsWith("rndis") || lower.startsWith("usb") -> 4
            lower.startsWith("tun") || lower.startsWith("ppp") || lower.startsWith("vpn") -> 20
            lower.startsWith("rmnet") || lower.startsWith("ccmni") || lower.startsWith("pdp") -> 30
            isPrivate -> 10
            else -> 15
        }
    }

    fun isPrivateLanIpv4(ip: String): Boolean {
        val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        val (a, b) = parts
        return (a == 10) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }

    private fun isValidIpv4(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            val n = part.toIntOrNull() ?: return false
            n in 0..255
        } && !ip.startsWith("169.254.")
    }
}

class LocalNetworkInspector(private val context: Context) {

    fun collectNetworkInfo(): NetworkDiagnosticsInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = runCatching { cm?.activeNetwork }.getOrNull()
        val caps = runCatching { activeNetwork?.let { cm?.getNetworkCapabilities(it) } }.getOrNull()

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isConnected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true ||
            isWifi || isEthernet || isCellular

        val transport = when {
            isWifi && isVpn -> "Wi-Fi + VPN"
            isWifi -> "Wi-Fi"
            isEthernet -> "Ethernet"
            isCellular && isVpn -> "Cellular + VPN"
            isCellular -> "Cellular"
            isVpn -> "VPN"
            isConnected -> "Connected (Other)"
            else -> "Offline / Local Only"
        }

        val downstream = runCatching { caps?.linkDownstreamBandwidthKbps }.getOrNull()?.takeIf { it > 0 }
        val upstream = runCatching { caps?.linkUpstreamBandwidthKbps }.getOrNull()?.takeIf { it > 0 }

        var wifiFreqMhz: Int? = null
        var wifiSpeedMbps: Int? = null
        if (isWifi) {
            runCatching {
                val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val info = wifiMgr?.connectionInfo
                if (info != null) {
                    if (info.frequency > 0) wifiFreqMhz = info.frequency
                    if (info.linkSpeed > 0) wifiSpeedMbps = info.linkSpeed
                }
            }
        }

        val ipv4 = findLocalIpv4Address()
        val note = when {
            ipv4 == null -> "No active LAN IPv4 detected. Connect phone and laptop to the same Wi-Fi/hotspot or use USB + adb reverse."
            isVpn -> "VPN detected. Disable VPN if the laptop cannot reach the phone over local Wi-Fi."
            isCellular && !isWifi -> "Phone appears to be on cellular data. Use Wi-Fi, hotspot, or USB adb reverse for local streaming."
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && wifiFreqMhz != null && wifiFreqMhz!! < 3000 ->
                "2.4 GHz Wi-Fi detected. 5 GHz Wi-Fi or USB adb reverse provides lower latency."
            else -> "Local interface ready. Streaming stays on the local network with no cloud relay."
        }

        return NetworkDiagnosticsInfo(
            isConnected = isConnected,
            transportType = transport,
            isWifi = isWifi,
            isEthernet = isEthernet,
            isCellular = isCellular,
            isVpn = isVpn,
            wifiIpv4 = ipv4,
            linkDownstreamKbps = downstream,
            linkUpstreamKbps = upstream,
            wifiFrequencyMhz = wifiFreqMhz,
            wifiLinkSpeedMbps = wifiSpeedMbps,
            note = note
        )
    }

    companion object {
        fun findLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<NetworkInterfaceCandidate>()
                for (iface in interfaces) {
                    val isUp = runCatching { iface.isUp }.getOrDefault(false)
                    val isLoopback = runCatching { iface.isLoopback }.getOrDefault(true)
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address) {
                            candidates.add(
                                NetworkInterfaceCandidate(
                                    interfaceName = iface.name.orEmpty(),
                                    ipv4Address = addr.hostAddress.orEmpty(),
                                    isLoopback = isLoopback || addr.isLoopbackAddress,
                                    isUp = isUp
                                )
                            )
                        }
                    }
                }
                LocalNetworkSelector.pickPreferredIpv4(candidates)
            }.getOrNull()
        }
    }
}

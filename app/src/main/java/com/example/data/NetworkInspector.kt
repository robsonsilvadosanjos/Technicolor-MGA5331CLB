package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ConnectionKind
import com.example.model.NetworkInfo
import com.example.model.WifiDetails
import java.net.Inet4Address
import java.net.InetAddress
import java.util.Locale

class NetworkInspector(private val context: Context) {

    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(WifiManager::class.java)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasLocalNetworkPermission(): Boolean {
        if (Build.VERSION.SDK_INT < 37) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_LOCAL_NETWORK
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun readCurrentNetworkInfo(): NetworkInfo = runCatching {
        val cm = connectivityManager ?: return@runCatching NetworkInfo()
        val activeNetwork: Network = cm.activeNetwork ?: return@runCatching NetworkInfo()
        val caps: NetworkCapabilities = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching NetworkInfo()
        val linkProps: LinkProperties? = runCatching { cm.getLinkProperties(activeNetwork) }.getOrNull()

        val kind = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> ConnectionKind.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> ConnectionKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ConnectionKind.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionKind.CELLULAR
            else -> ConnectionKind.OTHER
        }

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        val ipv4Link = linkProps?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val localIpv4 = ipv4Link?.address?.hostAddress
        val prefixLen = ipv4Link?.prefixLength

        val gateway = linkProps?.routes
            ?.firstOrNull { route ->
                route.isDefaultRoute && route.gateway is Inet4Address &&
                    route.gateway?.hostAddress != "0.0.0.0"
            }
            ?.gateway?.hostAddress
            ?: linkProps?.routes
                ?.firstOrNull { route ->
                    val addr = route.gateway
                    addr is Inet4Address && addr.hostAddress != "0.0.0.0" && addr.isSiteLocalAddress
                }
                ?.gateway?.hostAddress

        val dnsServers = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.distinct()
            .orEmpty()

        val downMbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 }?.let { it / 1000 }
        val upMbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 }?.let { it / 1000 }

        val wifiDetails = if (kind == ConnectionKind.WIFI) {
            runCatching { extractWifiDetails(caps) }.getOrNull()
        } else {
            null
        }

        NetworkInfo(
            isConnected = true,
            hasInternet = hasInternet,
            connectionKind = kind,
            localIpv4 = localIpv4,
            detectedGateway = gateway,
            subnetMaskPrefix = prefixLen,
            dnsServers = dnsServers,
            interfaceName = linkProps?.interfaceName,
            downstreamMbps = downMbps,
            upstreamMbps = upMbps,
            wifiDetails = wifiDetails
        )
    }.getOrDefault(NetworkInfo())

    @Suppress("DEPRECATION")
    private fun extractWifiDetails(caps: NetworkCapabilities): WifiDetails {
        val permitted = hasLocationPermission()
        val transportWifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            caps.transportInfo as? WifiInfo
        } else {
            null
        }
        val legacyInfo: WifiInfo? = runCatching { wifiManager?.connectionInfo }.getOrNull()
        val info = transportWifiInfo ?: legacyInfo

        val rawSsid = info?.ssid
            ?.removePrefix("\"")
            ?.removeSuffix("\"")
            ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }

        val rawBssid = info?.bssid
            ?.trim()
            ?.uppercase(Locale.US)
            ?.takeIf {
                it.isNotBlank() &&
                    it != "02:00:00:00:00:00" &&
                    it != "00:00:00:00:00:00"
            }

        val rssi = info?.rssi?.takeIf { it in -120..-1 }
        val signalPct = rssi?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifiManager != null) {
                val maxLevel = wifiManager.maxSignalLevel.coerceAtLeast(1)
                ((wifiManager.calculateSignalLevel(it).toFloat() / maxLevel) * 100).toInt()
                    .coerceIn(0, 100)
            } else {
                WifiManager.calculateSignalLevel(it, 101).coerceIn(0, 100)
            }
        }

        val linkSpeed = info?.linkSpeed?.takeIf { it > 0 }
        val frequency = info?.frequency?.takeIf { it > 0 }

        val standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && info != null) {
            when (info.wifiStandard) {
                ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7"
                ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6"
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5"
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4"
                ScanResult.WIFI_STANDARD_LEGACY -> "802.11 a/b/g"
                else -> null
            }
        } else {
            null
        }

        return WifiDetails(
            ssid = rawSsid,
            bssid = rawBssid,
            rssiDbm = rssi,
            signalPercent = signalPct,
            linkSpeedMbps = linkSpeed,
            frequencyMhz = frequency,
            wifiStandard = standard,
            locationPermissionGranted = permitted
        )
    }

    fun readTrafficCounters(): Pair<Long, Long>? {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val unsupported = TrafficStats.UNSUPPORTED.toLong()
        if (rx == unsupported || tx == unsupported || rx < 0L || tx < 0L) {
            return null
        }
        return rx to tx
    }

    fun resolveHostName(hostOrIp: String): String? = runCatching {
        val clean = hostOrIp.trim()
        if (clean.isEmpty()) return@runCatching null
        val canonical = InetAddress.getByName(clean).canonicalHostName?.trim()
        canonical?.takeIf { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
    }.getOrNull()

    fun registerNetworkCallback(onChanged: () -> Unit): ConnectivityManager.NetworkCallback? {
        val cm = connectivityManager ?: return null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onChanged()
            override fun onLost(network: Network) = onChanged()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = onChanged()
            override fun onLinkPropertiesChanged(network: Network, props: LinkProperties) = onChanged()
        }
        return runCatching {
            cm.registerDefaultNetworkCallback(callback)
            callback
        }.getOrNull()
    }

    fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback?) {
        if (callback == null) return
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
    }

    fun isLocalAddress(host: String): Boolean {
        return runCatching {
            val addr = InetAddress.getByName(host)
            addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
        }.getOrDefault(false)
    }
}

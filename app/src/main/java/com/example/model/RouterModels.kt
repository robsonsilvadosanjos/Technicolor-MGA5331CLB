package com.example.model

enum class RouterProtocol(val scheme: String, val defaultPort: Int, val label: String) {
    HTTP("http", 80, "HTTP"),
    HTTPS("https", 443, "HTTPS")
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    DARK("Escuro"),
    LIGHT("Claro")
}

enum class GlassEffectMode(val label: String) {
    FULL("Completo"),
    LIGHT("Leve")
}

enum class AutoRefreshInterval(val seconds: Int, val label: String) {
    MANUAL(0, "Manual"),
    SEC_15(15, "15s"),
    SEC_30(30, "30s"),
    SEC_60(60, "60s")
}

enum class ConnectionTimeoutOption(val timeoutMs: Int, val label: String) {
    FAST(1500, "1,5s"),
    NORMAL(2500, "2,5s"),
    PATIENT(5000, "5s"),
    LONG(8000, "8s")
}

data class RouterProfile(
    val id: String,
    val config: RouterConfig
)

data class ProbeHistoryEntry(
    val timestampMillis: Long,
    val host: String,
    val status: ProbeStatus,
    val latencyMs: Long?,
    val httpCode: Int?
)

enum class AppTab(val route: String) {
    DASHBOARD("dashboard"),
    WIFI("wifi"),
    WEB_ADMIN("web_admin"),
    DIAGNOSTICS("diagnostics"),
    SETTINGS("settings")
}

enum class DiagnosticsSubTab {
    PING,
    PORTS,
    LAN,
    DNS
}

data class RouterConfig(
    val name: String = "Technicolor MGA5331CLB",
    val host: String = DEFAULT_ROUTER_IP,
    val protocol: RouterProtocol = RouterProtocol.HTTPS,
    val port: Int? = null,
    val desktopModeDefault: Boolean = false
) {
    val effectivePort: Int get() = port ?: protocol.defaultPort

    val baseUrl: String
        get() {
            val cleanHost = host.trim()
            val portSuffix = if (port != null && port != protocol.defaultPort) ":$port" else ""
            return "${protocol.scheme}://$cleanHost$portSuffix"
        }

    companion object {
        const val DEFAULT_ROUTER_IP = "192.168.0.1"
    }
}

enum class ConnectionKind(val label: String) {
    WIFI("Wi-Fi"),
    ETHERNET("Ethernet"),
    CELLULAR("Dados móveis"),
    VPN("VPN"),
    OTHER("Outra rede"),
    NONE("Sem conexão")
}

data class WifiDetails(
    val ssid: String? = null,
    val bssid: String? = null,
    val rssiDbm: Int? = null,
    val signalPercent: Int? = null,
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val wifiStandard: String? = null,
    val locationPermissionGranted: Boolean = false
) {
    val bandLabel: String?
        get() = when {
            frequencyMhz == null || frequencyMhz <= 0 -> null
            frequencyMhz in 2400..2500 -> "2,4 GHz"
            frequencyMhz in 4900..5900 -> "5 GHz"
            frequencyMhz in 5925..7125 -> "6 GHz"
            else -> "$frequencyMhz MHz"
        }

    val channel: Int?
        get() = NetworkDetailFormatters.frequencyToChannel(frequencyMhz)
}

data class TrafficSpeed(
    val downloadBitsPerSec: Long = 0L,
    val uploadBitsPerSec: Long = 0L
)

object NetworkDetailFormatters {
    fun frequencyToChannel(frequencyMhz: Int?): Int? {
        val freq = frequencyMhz ?: return null
        return when {
            freq == 2484 -> 14
            freq in 2412..2472 -> (freq - 2407) / 5
            freq in 5035..5895 -> (freq - 5000) / 5
            freq in 5955..7115 -> (freq - 5950) / 5
            else -> null
        }
    }

    fun prefixToSubnetMask(prefixLength: Int?): String? {
        val prefix = prefixLength ?: return null
        if (prefix !in 0..32) return null
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        return listOf(
            (mask ushr 24) and 0xFFL,
            (mask ushr 16) and 0xFFL,
            (mask ushr 8) and 0xFFL,
            mask and 0xFFL
        ).joinToString(".")
    }

    fun computeBroadcastAddress(ipv4: String?, prefixLength: Int?): String? {
        val ipStr = ipv4?.trim() ?: return null
        val prefix = prefixLength ?: return null
        if (prefix !in 0..32) return null
        val parts = ipStr.split(".")
        if (parts.size != 4) return null
        val octets = parts.map { it.toIntOrNull() ?: return null }
        if (octets.any { it !in 0..255 }) return null

        val ipInt = (octets[0].toLong() shl 24) or
            (octets[1].toLong() shl 16) or
            (octets[2].toLong() shl 8) or
            octets[3].toLong()
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val broadcast = (ipInt or (mask.inv() and 0xFFFFFFFFL)) and 0xFFFFFFFFL

        return listOf(
            (broadcast ushr 24) and 0xFFL,
            (broadcast ushr 16) and 0xFFL,
            (broadcast ushr 8) and 0xFFL,
            broadcast and 0xFFL
        ).joinToString(".")
    }

    fun formatBitRate(bitsPerSec: Long): String {
        val safe = bitsPerSec.coerceAtLeast(0L)
        val ptBr = java.util.Locale.forLanguageTag("pt-BR")
        return when {
            safe < 1_000L -> "$safe b/s"
            safe < 1_000_000L -> String.format(ptBr, "%.1f Kb/s", safe / 1_000.0)
            safe < 1_000_000_000L -> String.format(ptBr, "%.2f Mb/s", safe / 1_000_000.0)
            else -> String.format(ptBr, "%.2f Gb/s", safe / 1_000_000_000.0)
        }
    }
}

data class NetworkInfo(
    val isConnected: Boolean = false,
    val hasInternet: Boolean = false,
    val connectionKind: ConnectionKind = ConnectionKind.NONE,
    val localIpv4: String? = null,
    val detectedGateway: String? = null,
    val subnetMaskPrefix: Int? = null,
    val dnsServers: List<String> = emptyList(),
    val interfaceName: String? = null,
    val downstreamMbps: Int? = null,
    val upstreamMbps: Int? = null,
    val wifiDetails: WifiDetails? = null
) {
    val subnetMask: String?
        get() = NetworkDetailFormatters.prefixToSubnetMask(subnetMaskPrefix)

    val broadcastAddress: String?
        get() = NetworkDetailFormatters.computeBroadcastAddress(localIpv4, subnetMaskPrefix)

    val dns1: String?
        get() = dnsServers.getOrNull(0)

    val dns2: String?
        get() = dnsServers.getOrNull(1)
}

enum class ProbeStatus {
    IDLE,
    CHECKING,
    ONLINE,
    UNREACHABLE,
    NO_NETWORK
}

data class RouterProbeResult(
    val status: ProbeStatus = ProbeStatus.IDLE,
    val latencyMs: Long? = null,
    val httpCode: Int? = null,
    val serverHeader: String? = null,
    val pageTitle: String? = null,
    val openPort80: Boolean = false,
    val openPort443: Boolean = false,
    val sslUntrusted: Boolean = false,
    val errorDetail: String? = null,
    val checkedAtMillis: Long = 0L
)

data class PingSample(
    val sequence: Int,
    val host: String,
    val port: Int,
    val latencyMs: Long?,
    val success: Boolean,
    val error: String? = null
)

data class PingStats(
    val sent: Int = 0,
    val received: Int = 0,
    val minMs: Long? = null,
    val avgMs: Double? = null,
    val maxMs: Long? = null,
    val jitterMs: Double? = null
) {
    val lossPercent: Int
        get() = if (sent == 0) 0 else (((sent - received) * 100.0) / sent).toInt()
}

data class PortScanResult(
    val port: Int,
    val serviceName: String,
    val description: String,
    val isOpen: Boolean,
    val latencyMs: Long? = null
)

data class LanDevice(
    val ip: String,
    val hostname: String?,
    val latencyMs: Long,
    val openPorts: List<Int>,
    val isRouter: Boolean
)

data class DnsCheckResult(
    val domain: String,
    val resolvedIps: List<String>,
    val latencyMs: Long?,
    val success: Boolean,
    val error: String? = null
)

data class SecurityTip(
    val title: String,
    val summary: String,
    val recommendation: String
)

enum class WifiBand(val label: String, val channels: List<String>) {
    BAND_2_4GHZ(
        "2,4 GHz",
        listOf("Automático", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13")
    ),
    BAND_5GHZ(
        "5 GHz",
        listOf("Automático", "36", "40", "44", "48", "149", "153", "157", "161", "165")
    )
}

enum class WifiSecurityMode(
    val label: String,
    val apiValue: String,
    val encryptionValue: String
) {
    WPA2_PSK("WPA2-PSK (AES)", "wpa2psk", "aes"),
    WPA2_WPA3("WPA2 / WPA3", "wpa2wpa3", "aes"),
    WPA3_PSK("WPA3-SAE", "wpa3sae", "sae"),
    OPEN("Aberta (sem senha)", "none", "none")
}

enum class WifiGatewayAuthType(val label: String) {
    UNKNOWN("Não detectado"),
    BASIC_AUTH("HTTP Basic Auth"),
    GOAHEAD_FORM("Formulário GoAhead (Intelbras/Tenda)"),
    OPENWRT_LUCI("OpenWrt / LuCI"),
    WEB_FORM("Interface Web do Roteador")
}

data class WifiGatewayProfile(
    val reachable: Boolean = false,
    val vendorLabel: String = "Não verificado",
    val serverHeader: String? = null,
    val authType: WifiGatewayAuthType = WifiGatewayAuthType.UNKNOWN,
    val httpCode: Int? = null,
    val suggestedReadPath: String = "/goform/getWifi",
    val suggestedWritePath: String = "/goform/setWifi",
    val suggestedWebPath: String = "/",
    val statusMessage: String = ""
)

data class WifiUpdatePayload(
    val band: WifiBand,
    val ssid: String,
    val password: String,
    val security: WifiSecurityMode,
    val channel: String,
    val hiddenSsid: Boolean
)

data class WifiUpdateResponse(
    val success: Boolean,
    val httpCode: Int? = null,
    val needsWebFallback: Boolean = false,
    val message: String
)

data class WifiConfigUiState(
    val gatewayProfile: WifiGatewayProfile = WifiGatewayProfile(),
    val isDetecting: Boolean = false,
    val isLoggingIn: Boolean = false,
    val isReading: Boolean = false,
    val isApplying: Boolean = false,
    val isAuthenticated: Boolean = false,
    val sessionCookieCount: Int = 0,
    val authStatusMessage: String? = null,
    val authStatusSuccess: Boolean? = null,
    val adminUsername: String = "admin",
    val adminPassword: String = "",
    val rememberCredentials: Boolean = true,
    val loginEndpointPath: String = "/login",
    val selectedBand: WifiBand = WifiBand.BAND_2_4GHZ,
    val ssid: String = "",
    val wifiPassword: String = "",
    val securityMode: WifiSecurityMode = WifiSecurityMode.WPA2_PSK,
    val channel: String = "Automático",
    val hiddenSsid: Boolean = false,
    val readEndpointPath: String = "/goform/getWifi",
    val writeEndpointPath: String = "/goform/setWifi",
    val httpMethod: String = "POST",
    val useJsonBody: Boolean = false,
    val lastReadMessage: String? = null,
    val lastReadSuccess: Boolean? = null,
    val lastApplyResponse: WifiUpdateResponse? = null,
    val pendingWebAdminUrl: String? = null
)

enum class UpdateCheckStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    NO_RELEASES,
    NOT_CONFIGURED,
    ERROR
}

data class AppUpdateCheckResult(
    val status: UpdateCheckStatus = UpdateCheckStatus.IDLE,
    val currentVersion: String = "1.0",
    val latestVersion: String? = null,
    val releaseTitle: String? = null,
    val releaseNotes: String? = null,
    val releaseUrl: String? = null,
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long? = null,
    val publishedAt: String? = null,
    val message: String = "",
    val checkedAtMillis: Long = 0L
)

enum class InAppUpdatePhase {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    ERROR
}

data class InAppUpdateState(
    val phase: InAppUpdatePhase = InAppUpdatePhase.IDLE,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val fileName: String? = null,
    val filePath: String? = null,
    val versionLabel: String? = null,
    val errorMessage: String? = null
)

data class RouterUiState(
    val config: RouterConfig = RouterConfig(),
    val routerProfiles: List<RouterProfile> = emptyList(),
    val activeProfileId: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val glassEffectMode: GlassEffectMode = GlassEffectMode.FULL,
    val autoRefreshInterval: AutoRefreshInterval = AutoRefreshInterval.MANUAL,
    val connectionTimeout: ConnectionTimeoutOption = ConnectionTimeoutOption.NORMAL,
    val autoCheckUpdates: Boolean = true,
    val notifyUpdates: Boolean = true,
    val notifyOutages: Boolean = true,
    val webViewClearCounter: Int = 0,
    val probeHistory: List<ProbeHistoryEntry> = emptyList(),
    val networkInfo: NetworkInfo = NetworkInfo(),
    val routerHostName: String? = null,
    val trafficSpeed: TrafficSpeed = TrafficSpeed(),
    val probeResult: RouterProbeResult = RouterProbeResult(),
    val isRefreshing: Boolean = false,
    // App Updates
    val updateRepoSlug: String = "robsonsilvadosanjos/Technicolor-MGA5331CLB",
    val updateCheckResult: AppUpdateCheckResult = AppUpdateCheckResult(),
    val inAppUpdateState: InAppUpdateState = InAppUpdateState(),
    // Wi-Fi settings
    val wifiConfigState: WifiConfigUiState = WifiConfigUiState(),
    // Diagnostics
    val selectedDiagTab: DiagnosticsSubTab = DiagnosticsSubTab.PING,
    val pingTargetHost: String = RouterConfig.DEFAULT_ROUTER_IP,
    val pingTargetPort: Int = 80,
    val pingSamples: List<PingSample> = emptyList(),
    val pingStats: PingStats = PingStats(),
    val isPinging: Boolean = false,
    val portResults: List<PortScanResult> = emptyList(),
    val isScanningPorts: Boolean = false,
    val lanDevices: List<LanDevice> = emptyList(),
    val isScanningLan: Boolean = false,
    val lanScanProgress: Float = 0f,
    val lanScannedCount: Int = 0,
    val dnsResults: List<DnsCheckResult> = emptyList(),
    val isCheckingDns: Boolean = false
)

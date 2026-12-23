package com.example.viewmodel

import android.app.Application
import android.net.ConnectivityManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppUpdateChecker
import com.example.data.NetworkInspector
import com.example.data.RouterDiagnosticsEngine
import com.example.data.RouterPreferencesRepository
import com.example.data.RouterWifiApiClient
import com.example.model.AppUpdateCheckResult
import com.example.model.DiagnosticsSubTab
import com.example.model.PingSample
import com.example.model.PingStats
import com.example.model.ProbeStatus
import com.example.model.RouterConfig
import com.example.model.RouterProbeResult
import com.example.model.RouterProtocol
import com.example.model.RouterUiState
import com.example.model.ThemeMode
import com.example.model.UpdateCheckStatus
import com.example.model.WifiBand
import com.example.model.WifiSecurityMode
import com.example.model.WifiUpdatePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class RouterViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = RouterPreferencesRepository(application)
    private val networkInspector = NetworkInspector(application)
    private val diagnosticsEngine = RouterDiagnosticsEngine()
    private val wifiApiClient = RouterWifiApiClient()
    private val updateChecker = AppUpdateChecker()

    private val _uiState = MutableStateFlow(RouterUiState())
    val uiState: StateFlow<RouterUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkDebounceJob: Job? = null
    private var pingJob: Job? = null
    private var portScanJob: Job? = null
    private var lanScanJob: Job? = null
    private var dnsJob: Job? = null
    private var initialProbeDone = false

    private val callbackLock = Any()

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow
                .collect { stored ->
                    val previousHost = _uiState.value.config.host
                    val previousProtocol = _uiState.value.config.protocol
                    val previousPort = _uiState.value.config.port

                    _uiState.update { current ->
                        val shouldUpdatePingTarget =
                            !current.isPinging && (current.pingTargetHost == previousHost || current.pingSamples.isEmpty())
                        current.copy(
                            config = stored.config,
                            themeMode = stored.themeMode,
                            updateRepoSlug = stored.updateRepoSlug,
                            updateCheckResult = if (current.updateCheckResult.status == UpdateCheckStatus.IDLE) {
                                current.updateCheckResult.copy(
                                    currentVersion = BuildConfig.VERSION_NAME,
                                    checkedAtMillis = stored.lastUpdateCheckMillis
                                )
                            } else {
                                current.updateCheckResult
                            },
                            pingTargetHost = if (shouldUpdatePingTarget) stored.config.host else current.pingTargetHost,
                            pingTargetPort = if (shouldUpdatePingTarget) stored.config.effectivePort else current.pingTargetPort
                        )
                    }

                    if (!initialProbeDone ||
                        previousHost != stored.config.host ||
                        previousProtocol != stored.config.protocol ||
                        previousPort != stored.config.port
                    ) {
                        initialProbeDone = true
                        refreshNetworkAndProbe()
                    }
                }
        }

        networkCallback = networkInspector.registerNetworkCallback {
            synchronized(callbackLock) {
                networkDebounceJob?.cancel()
                networkDebounceJob = viewModelScope.launch {
                    delay(500L)
                    val info = withContext(Dispatchers.IO) {
                        networkInspector.readCurrentNetworkInfo()
                    }
                    _uiState.update { current ->
                        if (current.networkInfo == info) current
                        else current.copy(networkInfo = info)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        synchronized(callbackLock) {
            networkDebounceJob?.cancel()
            networkDebounceJob = null
        }
        networkInspector.unregisterNetworkCallback(networkCallback)
        pingJob?.cancel()
        portScanJob?.cancel()
        lanScanJob?.cancel()
        dnsJob?.cancel()
    }

    fun refreshNetworkAndProbe() {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                networkInspector.readCurrentNetworkInfo()
            }
            _uiState.update {
                it.copy(
                    networkInfo = info,
                    isRefreshing = true,
                    probeResult = it.probeResult.copy(status = ProbeStatus.CHECKING)
                )
            }
            val probe = diagnosticsEngine.probeRouter(
                config = _uiState.value.config,
                hasNetwork = info.isConnected
            )
            val freshInfo = withContext(Dispatchers.IO) {
                networkInspector.readCurrentNetworkInfo()
            }
            _uiState.update { current ->
                val detectedSsid = freshInfo.wifiDetails?.ssid
                val wifiState = if (current.wifiConfigState.ssid.isBlank() && !detectedSsid.isNullOrBlank()) {
                    current.wifiConfigState.copy(ssid = detectedSsid)
                } else {
                    current.wifiConfigState
                }
                current.copy(
                    networkInfo = freshInfo,
                    probeResult = probe,
                    wifiConfigState = wifiState,
                    isRefreshing = false
                )
            }
        }
    }

    fun refreshNetworkOnly() {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                networkInspector.readCurrentNetworkInfo()
            }
            _uiState.update { current ->
                val detectedSsid = info.wifiDetails?.ssid
                val wifiState = if (current.wifiConfigState.ssid.isBlank() && !detectedSsid.isNullOrBlank()) {
                    current.wifiConfigState.copy(ssid = detectedSsid)
                } else {
                    current.wifiConfigState
                }
                if (current.networkInfo == info && current.wifiConfigState == wifiState) current
                else current.copy(networkInfo = info, wifiConfigState = wifiState)
            }
        }
    }

    // --- Wi-Fi configuration actions (communicates with configured gateway e.g. 192.168.0.1) ---

    fun updateWifiAdminUsername(value: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(adminUsername = value)) }
    }

    fun updateWifiAdminPassword(value: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(adminPassword = value)) }
    }

    fun updateWifiBand(band: WifiBand) {
        _uiState.update {
            it.copy(
                wifiConfigState = it.wifiConfigState.copy(
                    selectedBand = band,
                    channel = "Automático"
                )
            )
        }
    }

    fun updateWifiSsid(ssid: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(ssid = ssid)) }
    }

    fun updateWifiPassword(password: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(wifiPassword = password)) }
    }

    fun updateWifiSecurityMode(mode: WifiSecurityMode) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(securityMode = mode)) }
    }

    fun updateWifiChannel(channel: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(channel = channel)) }
    }

    fun updateWifiHidden(hidden: Boolean) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(hiddenSsid = hidden)) }
    }

    fun updateWifiReadEndpoint(path: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(readEndpointPath = path)) }
    }

    fun updateWifiWriteEndpoint(path: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(writeEndpointPath = path)) }
    }

    fun updateWifiHttpMethod(method: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(httpMethod = method)) }
    }

    fun updateWifiUseJsonBody(useJson: Boolean) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(useJsonBody = useJson)) }
    }

    fun generateStrongWifiPassword() {
        val pwd = RouterWifiApiClient.generateStrongPassword(16)
        _uiState.update {
            it.copy(
                wifiConfigState = it.wifiConfigState.copy(
                    wifiPassword = pwd,
                    securityMode = if (it.wifiConfigState.securityMode == WifiSecurityMode.OPEN) {
                        WifiSecurityMode.WPA2_PSK
                    } else {
                        it.wifiConfigState.securityMode
                    }
                )
            )
        }
        _messages.tryEmit("Nova senha forte gerada")
    }

    fun detectWifiGateway() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    wifiConfigState = it.wifiConfigState.copy(
                        isDetecting = true,
                        lastApplyResponse = null
                    )
                )
            }
            val profile = wifiApiClient.detectGatewayProfile(_uiState.value.config)
            _uiState.update { current ->
                current.copy(
                    wifiConfigState = current.wifiConfigState.copy(
                        gatewayProfile = profile,
                        isDetecting = false,
                        readEndpointPath = profile.suggestedReadPath,
                        writeEndpointPath = profile.suggestedWritePath
                    )
                )
            }
        }
    }

    fun readWifiFromGateway() {
        viewModelScope.launch {
            val state = _uiState.value
            val wifi = state.wifiConfigState
            _uiState.update {
                it.copy(
                    wifiConfigState = it.wifiConfigState.copy(
                        isReading = true,
                        lastReadMessage = null,
                        lastReadSuccess = null
                    )
                )
            }
            val result = wifiApiClient.readWifiConfigFromGateway(
                config = state.config,
                endpointPath = wifi.readEndpointPath,
                username = wifi.adminUsername,
                password = wifi.adminPassword
            )
            _uiState.update { current ->
                val w = current.wifiConfigState
                current.copy(
                    wifiConfigState = w.copy(
                        isReading = false,
                        ssid = result.ssid ?: w.ssid,
                        wifiPassword = result.password ?: w.wifiPassword,
                        securityMode = result.security ?: w.securityMode,
                        channel = result.channel ?: w.channel,
                        hiddenSsid = result.hidden ?: w.hiddenSsid,
                        lastReadMessage = result.message,
                        lastReadSuccess = result.success
                    )
                )
            }
        }
    }

    fun applyWifiToGateway() {
        val state = _uiState.value
        val wifi = state.wifiConfigState
        val validationError = RouterWifiApiClient.validateSsidAndPassword(
            ssid = wifi.ssid,
            password = wifi.wifiPassword,
            security = wifi.securityMode
        )
        if (validationError != null) {
            _messages.tryEmit(validationError)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    wifiConfigState = it.wifiConfigState.copy(
                        isApplying = true,
                        lastApplyResponse = null
                    )
                )
            }
            val response = wifiApiClient.applyWifiConfigToGateway(
                config = state.config,
                payload = WifiUpdatePayload(
                    band = wifi.selectedBand,
                    ssid = wifi.ssid.trim(),
                    password = if (wifi.securityMode == WifiSecurityMode.OPEN) "" else wifi.wifiPassword,
                    security = wifi.securityMode,
                    channel = wifi.channel,
                    hiddenSsid = wifi.hiddenSsid
                ),
                endpointPath = wifi.writeEndpointPath,
                useJsonBody = wifi.useJsonBody,
                httpMethod = wifi.httpMethod,
                username = wifi.adminUsername,
                adminPassword = wifi.adminPassword
            )
            _uiState.update { current ->
                current.copy(
                    wifiConfigState = current.wifiConfigState.copy(
                        isApplying = false,
                        lastApplyResponse = response
                    )
                )
            }
            if (response.success) {
                _messages.tryEmit("Alterações enviadas para ${state.config.host}")
            }
        }
    }

    fun consumePendingWebAdminUrl(): String? {
        val url = _uiState.value.wifiConfigState.pendingWebAdminUrl
        if (url != null) {
            _uiState.update {
                it.copy(wifiConfigState = it.wifiConfigState.copy(pendingWebAdminUrl = null))
            }
        }
        return url
    }

    fun requestOpenWifiInWebAdmin() {
        val state = _uiState.value
        val path = state.wifiConfigState.gatewayProfile.suggestedWebPath.ifBlank { "/" }
        val base = state.config.baseUrl.trimEnd('/')
        val fullUrl = if (path.startsWith("/")) "$base$path" else "$base/$path"
        _uiState.update {
            it.copy(wifiConfigState = it.wifiConfigState.copy(pendingWebAdminUrl = fullUrl))
        }
    }

    fun requestOpenCustomWebUrl(url: String) {
        _uiState.update {
            it.copy(wifiConfigState = it.wifiConfigState.copy(pendingWebAdminUrl = url))
        }
    }

    fun pingSpecificHost(host: String, port: Int = 80) {
        _uiState.update {
            it.copy(
                selectedDiagTab = DiagnosticsSubTab.PING,
                pingTargetHost = host.trim(),
                pingTargetPort = port
            )
        }
        startPing()
    }

    fun saveRouterConfig(config: RouterConfig, showFeedback: Boolean = true) {
        viewModelScope.launch {
            preferencesRepository.saveRouterConfig(config)
            if (showFeedback) {
                _messages.tryEmit("Configuração salva (${config.baseUrl})")
            }
        }
    }

    fun updateGatewayIp(newHost: String) {
        val parsed = RouterDiagnosticsEngine.parseEndpointInput(newHost)
        if (parsed == null) {
            _messages.tryEmit("Endereço IP ou URL inválida")
            return
        }
        val current = _uiState.value.config
        val updated = current.copy(
            host = parsed.host,
            protocol = parsed.protocol ?: current.protocol,
            port = parsed.port ?: if (parsed.protocol != null && current.port == current.protocol.defaultPort) null else current.port
        )
        saveRouterConfig(updated)
    }

    fun toggleProtocol() {
        val current = _uiState.value.config
        val nextProtocol = if (current.protocol == RouterProtocol.HTTP) {
            RouterProtocol.HTTPS
        } else {
            RouterProtocol.HTTP
        }
        val clearedPort = if (current.port == current.protocol.defaultPort) null else current.port
        saveRouterConfig(current.copy(protocol = nextProtocol, port = clearedPort), showFeedback = false)
        _messages.tryEmit("Protocolo alterado para ${nextProtocol.label}")
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.saveThemeMode(mode)
        }
    }

    fun resetToDefaultRouter() {
        viewModelScope.launch {
            preferencesRepository.resetRouterToDefault()
            _messages.tryEmit("Restaurado para https://192.168.0.1")
        }
    }

    fun checkForAppUpdates(repoSlugInput: String) {
        val normalized = AppUpdateChecker.normalizeRepoSlug(repoSlugInput)
        viewModelScope.launch {
            if (normalized.isEmpty() || AppUpdateChecker.isValidRepoSlug(normalized)) {
                preferencesRepository.saveUpdateRepoSlug(normalized)
            }
            _uiState.update {
                it.copy(
                    updateRepoSlug = normalized,
                    updateCheckResult = it.updateCheckResult.copy(
                        status = UpdateCheckStatus.CHECKING,
                        currentVersion = BuildConfig.VERSION_NAME,
                        message = "Verificando atualizações…"
                    )
                )
            }
            val result = updateChecker.checkLatestRelease(normalized)
            if (result.status == UpdateCheckStatus.UP_TO_DATE ||
                result.status == UpdateCheckStatus.UPDATE_AVAILABLE
            ) {
                preferencesRepository.saveLastUpdateCheckMillis(result.checkedAtMillis)
            }
            _uiState.update {
                it.copy(
                    updateCheckResult = result
                )
            }
        }
    }

    fun selectDiagTab(tab: DiagnosticsSubTab) {
        _uiState.update { it.copy(selectedDiagTab = tab) }
    }

    fun updatePingTarget(host: String, port: Int) {
        _uiState.update { it.copy(pingTargetHost = host.trim(), pingTargetPort = port) }
    }

    fun togglePing() {
        if (_uiState.value.isPinging) {
            stopPing()
        } else {
            startPing()
        }
    }

    private fun startPing() {
        val targetHost = _uiState.value.pingTargetHost.ifBlank { _uiState.value.config.host }
        val targetPort = _uiState.value.pingTargetPort
        if (!RouterDiagnosticsEngine.isValidHostOrIp(targetHost)) {
            _messages.tryEmit("Endereço de destino inválido")
            return
        }

        pingJob?.cancel()
        _uiState.update {
            it.copy(
                isPinging = true,
                pingSamples = emptyList(),
                pingStats = PingStats()
            )
        }

        pingJob = viewModelScope.launch {
            var seq = 1
            while (isActive && seq <= 20) {
                val sample = diagnosticsEngine.pingTcp(targetHost, targetPort, seq)
                _uiState.update { current ->
                    val updated = (current.pingSamples + sample).takeLast(20)
                    current.copy(
                        pingSamples = updated,
                        pingStats = computePingStats(updated)
                    )
                }
                seq++
                if (seq <= 20) delay(900L)
            }
            _uiState.update { it.copy(isPinging = false) }
        }
    }

    fun stopPing() {
        pingJob?.cancel()
        pingJob = null
        _uiState.update { it.copy(isPinging = false) }
    }

    fun startPortScan() {
        portScanJob?.cancel()
        val host = _uiState.value.config.host
        _uiState.update { it.copy(isScanningPorts = true, portResults = emptyList()) }
        portScanJob = viewModelScope.launch {
            val results = diagnosticsEngine.scanCommonPorts(host)
            _uiState.update { it.copy(portResults = results, isScanningPorts = false) }
        }
    }

    fun toggleLanScan() {
        if (_uiState.value.isScanningLan) {
            lanScanJob?.cancel()
            lanScanJob = null
            _uiState.update { it.copy(isScanningLan = false) }
            return
        }
        val state = _uiState.value
        val subnetPrefix = RouterDiagnosticsEngine.deriveSubnetPrefix(
            primaryIp = state.networkInfo.localIpv4,
            fallbackIp = state.config.host
        )
        _uiState.update {
            it.copy(
                isScanningLan = true,
                lanDevices = emptyList(),
                lanScanProgress = 0f,
                lanScannedCount = 0
            )
        }
        lanScanJob = viewModelScope.launch {
            runCatching {
                diagnosticsEngine.scanLanSubnet(
                    subnetPrefix = subnetPrefix,
                    routerIp = state.config.host,
                    onProgress = { done, total ->
                        if (done % 4 == 0 || done == total) {
                            _uiState.update {
                                it.copy(
                                    lanScannedCount = done,
                                    lanScanProgress = done.toFloat() / total.toFloat()
                                )
                            }
                        }
                    },
                    onDeviceFound = { device ->
                        _uiState.update { current ->
                            val merged = (current.lanDevices + device)
                                .distinctBy { it.ip }
                                .sortedWith(
                                    compareByDescending<com.example.model.LanDevice> { it.isRouter }
                                        .thenBy { ipLastOctet(it.ip) }
                                )
                            current.copy(lanDevices = merged)
                        }
                    }
                )
            }
            _uiState.update { it.copy(isScanningLan = false) }
        }
    }

    fun runDnsCheck() {
        dnsJob?.cancel()
        _uiState.update { it.copy(isCheckingDns = true, dnsResults = emptyList()) }
        dnsJob = viewModelScope.launch {
            val results = diagnosticsEngine.checkDnsResolution()
            _uiState.update { it.copy(dnsResults = results, isCheckingDns = false) }
        }
    }

    fun buildShareReport(): String {
        val s = _uiState.value
        val net = s.networkInfo
        val p = s.probeResult
        val wifi = net.wifiDetails
        return buildString {
            appendLine("=== Relatório Meu Roteador ===")
            appendLine("Roteador: ${s.config.name} (${s.config.baseUrl})")
            appendLine("Status: ${when (p.status) {
                ProbeStatus.ONLINE -> "Acessível"
                ProbeStatus.UNREACHABLE -> "Inacessível"
                ProbeStatus.NO_NETWORK -> "Sem rede"
                else -> "Não verificado"
            }}")
            p.latencyMs?.let { appendLine("Latência HTTP/TCP: ${it} ms") }
            p.httpCode?.let { appendLine("Código HTTP: $it") }
            p.serverHeader?.let { appendLine("Servidor: $it") }
            appendLine("Conexão: ${net.connectionKind.label}")
            net.localIpv4?.let { appendLine("IP local: $it${net.subnetMaskPrefix?.let { p -> "/$p" } ?: ""}") }
            net.detectedGateway?.let { appendLine("Gateway detectado: $it") }
            if (net.dnsServers.isNotEmpty()) {
                appendLine("DNS: ${net.dnsServers.joinToString(", ")}")
            }
            wifi?.let {
                it.ssid?.let { ssid -> appendLine("Wi-Fi: $ssid") }
                it.bandLabel?.let { band -> appendLine("Banda: $band (${it.frequencyMhz} MHz)") }
                it.rssiDbm?.let { rssi -> appendLine("Sinal: $rssi dBm (${it.signalPercent ?: 0}%)") }
                it.linkSpeedMbps?.let { spd -> appendLine("Velocidade do link: $spd Mbps") }
            }
        }.trim()
    }

    private fun computePingStats(samples: List<PingSample>): PingStats {
        val ok = samples.mapNotNull { it.latencyMs }
        if (ok.isEmpty()) return PingStats(sent = samples.size, received = 0)
        val min = ok.minOrNull()
        val max = ok.maxOrNull()
        val avg = ok.average()
        val jitter = if (ok.size > 1) {
            ok.zipWithNext { a, b -> abs(a - b).toDouble() }.average()
        } else {
            0.0
        }
        return PingStats(
            sent = samples.size,
            received = ok.size,
            minMs = min,
            avgMs = avg,
            maxMs = max,
            jitterMs = jitter
        )
    }

    private fun ipLastOctet(ip: String): Int =
        ip.substringAfterLast(".").toIntOrNull() ?: 999
}

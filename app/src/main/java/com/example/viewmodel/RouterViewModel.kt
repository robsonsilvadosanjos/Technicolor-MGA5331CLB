package com.example.viewmodel

import android.app.Application
import android.net.ConnectivityManager
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppNotificationHelper
import com.example.data.AppUpdateChecker
import com.example.data.InAppUpdateManager
import com.example.data.NetworkInspector
import com.example.data.RouterDiagnosticsEngine
import com.example.data.RouterPreferencesRepository
import com.example.data.RouterWifiApiClient
import com.example.model.AutoRefreshInterval
import com.example.model.ConnectionTimeoutOption
import com.example.model.DiagnosticsSubTab
import com.example.model.GlassEffectMode
import com.example.model.InAppUpdatePhase
import com.example.model.InAppUpdateState
import com.example.model.PingSample
import com.example.model.PingStats
import com.example.model.ProbeHistoryEntry
import com.example.model.ProbeStatus
import com.example.model.RouterConfig
import com.example.model.RouterProbeResult
import com.example.model.RouterProtocol
import com.example.model.RouterUiState
import com.example.model.ThemeMode
import com.example.model.TrafficSpeed
import com.example.model.UpdateCheckStatus
import com.example.model.WifiBand
import com.example.model.WifiSecurityMode
import com.example.model.WifiUpdatePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import java.io.File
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

    private val _installReadyFile = MutableSharedFlow<File>(extraBufferCapacity = 2)
    val installReadyFile: SharedFlow<File> = _installReadyFile.asSharedFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkDebounceJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var speedMonitorJob: Job? = null
    private var inAppUpdateJob: Job? = null
    private var pingJob: Job? = null
    private var portScanJob: Job? = null
    private var lanScanJob: Job? = null
    private var dnsJob: Job? = null
    private var credentialSaveJob: Job? = null
    private var initialProbeDone = false
    private var credentialsRestored = false
    private var autoUpdateCheckedOnce = false
    private var isAppInForeground = true
    private var lastSettledStatus: ProbeStatus? = null

    private val callbackLock = Any()

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow
                .collect { stored ->
                    val previousHost = _uiState.value.config.host
                    val previousProtocol = _uiState.value.config.protocol
                    val previousPort = _uiState.value.config.port

                    val previousInterval = _uiState.value.autoRefreshInterval

                    val restoreCredsNow = !credentialsRestored
                    credentialsRestored = true

                    _uiState.update { current ->
                        val shouldUpdatePingTarget =
                            !current.isPinging && (current.pingTargetHost == previousHost || current.pingSamples.isEmpty())
                        val updatedWifiState = if (restoreCredsNow) {
                            current.wifiConfigState.copy(
                                adminUsername = stored.gatewayUsername,
                                adminPassword = stored.gatewayPassword,
                                rememberCredentials = stored.rememberGatewayCredentials,
                                loginEndpointPath = stored.gatewayLoginPath,
                                readEndpointPath = stored.gatewayReadPath
                            )
                        } else {
                            current.wifiConfigState
                        }
                        current.copy(
                            config = stored.config,
                            routerProfiles = stored.profiles,
                            activeProfileId = stored.activeProfileId,
                            themeMode = stored.themeMode,
                            glassEffectMode = stored.glassEffectMode,
                            autoRefreshInterval = stored.autoRefreshInterval,
                            connectionTimeout = stored.connectionTimeout,
                            autoCheckUpdates = stored.autoCheckUpdates,
                            notifyUpdates = stored.notifyUpdates,
                            notifyOutages = stored.notifyOutages,
                            probeHistory = stored.probeHistory,
                            updateRepoSlug = stored.updateRepoSlug,
                            wifiConfigState = updatedWifiState,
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

                    if (!autoUpdateCheckedOnce) {
                        autoUpdateCheckedOnce = true
                        val sixHoursMs = 6 * 60 * 60 * 1000L
                        val stale = System.currentTimeMillis() - stored.lastUpdateCheckMillis > sixHoursMs
                        if (stored.autoCheckUpdates && stored.updateRepoSlug.isNotBlank() && stale) {
                            checkForAppUpdates(stored.updateRepoSlug, silent = true)
                        }
                    }

                    if (previousInterval != stored.autoRefreshInterval || autoRefreshJob == null) {
                        restartAutoRefreshLoop(stored.autoRefreshInterval)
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
        startSpeedMonitor()
    }

    override fun onCleared() {
        super.onCleared()
        synchronized(callbackLock) {
            networkDebounceJob?.cancel()
            networkDebounceJob = null
        }
        networkInspector.unregisterNetworkCallback(networkCallback)
        autoRefreshJob?.cancel()
        speedMonitorJob?.cancel()
        inAppUpdateJob?.cancel()
        pingJob?.cancel()
        portScanJob?.cancel()
        lanScanJob?.cancel()
        dnsJob?.cancel()
        credentialSaveJob?.cancel()
    }

    fun setAppInForeground(inForeground: Boolean) {
        if (isAppInForeground == inForeground) return
        isAppInForeground = inForeground
        if (inForeground) {
            restartAutoRefreshLoop(_uiState.value.autoRefreshInterval)
            startSpeedMonitor()
        } else {
            autoRefreshJob?.cancel()
            autoRefreshJob = null
            speedMonitorJob?.cancel()
            speedMonitorJob = null
        }
    }

    private fun startSpeedMonitor() {
        speedMonitorJob?.cancel()
        speedMonitorJob = null
        if (!isAppInForeground) return
        speedMonitorJob = viewModelScope.launch(Dispatchers.IO) {
            val initial = networkInspector.readTrafficCounters() ?: return@launch
            var prevRx = initial.first
            var prevTx = initial.second
            var prevTime = SystemClock.elapsedRealtime()
            while (isActive && isAppInForeground) {
                delay(1000L)
                val current = networkInspector.readTrafficCounters() ?: continue
                val now = SystemClock.elapsedRealtime()
                val dtMs = (now - prevTime).coerceAtLeast(1L)
                if (current.first >= prevRx && current.second >= prevTx) {
                    val downBps = ((current.first - prevRx) * 8L * 1000L) / dtMs
                    val upBps = ((current.second - prevTx) * 8L * 1000L) / dtMs
                    val nextSpeed = TrafficSpeed(downBps, upBps)
                    _uiState.update { state ->
                        if (state.trafficSpeed == nextSpeed) state
                        else state.copy(trafficSpeed = nextSpeed)
                    }
                }
                prevRx = current.first
                prevTx = current.second
                prevTime = now
            }
        }
    }

    private fun restartAutoRefreshLoop(interval: AutoRefreshInterval) {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        if (!isAppInForeground || interval == AutoRefreshInterval.MANUAL) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(interval.seconds * 1000L)
                if (!_uiState.value.isRefreshing) {
                    refreshNetworkAndProbe(recordHistory = true)
                }
            }
        }
    }

    fun refreshNetworkAndProbe(recordHistory: Boolean = true) {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                networkInspector.readCurrentNetworkInfo()
            }
            val currentConfig = _uiState.value.config
            val timeoutMs = _uiState.value.connectionTimeout.timeoutMs
            _uiState.update {
                it.copy(
                    networkInfo = info,
                    isRefreshing = true,
                    probeResult = it.probeResult.copy(status = ProbeStatus.CHECKING)
                )
            }
            val probe = diagnosticsEngine.probeRouter(
                config = currentConfig,
                hasNetwork = info.isConnected,
                timeoutMs = timeoutMs
            )
            val freshInfo = withContext(Dispatchers.IO) {
                networkInspector.readCurrentNetworkInfo()
            }
            val resolvedHost = withContext(Dispatchers.IO) {
                networkInspector.resolveHostName(currentConfig.host)
            }
            val updatedHistory = if (recordHistory && probe.status != ProbeStatus.IDLE && probe.status != ProbeStatus.CHECKING) {
                val entry = ProbeHistoryEntry(
                    timestampMillis = probe.checkedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    host = currentConfig.host,
                    status = probe.status,
                    latencyMs = probe.latencyMs,
                    httpCode = probe.httpCode
                )
                (listOf(entry) + _uiState.value.probeHistory).take(RouterPreferencesRepository.MAX_HISTORY_ENTRIES)
            } else {
                _uiState.value.probeHistory
            }

            // Trigger router outage / recovery notifications on meaningful status transitions
            val prevStatus = lastSettledStatus
            if (probe.status == ProbeStatus.ONLINE || probe.status == ProbeStatus.UNREACHABLE) {
                if (_uiState.value.notifyOutages && prevStatus != null && prevStatus != probe.status) {
                    val app = getApplication<Application>()
                    if (prevStatus == ProbeStatus.ONLINE && probe.status == ProbeStatus.UNREACHABLE) {
                        AppNotificationHelper.notifyRouterOutage(app, currentConfig.name, currentConfig.host)
                    } else if (prevStatus == ProbeStatus.UNREACHABLE && probe.status == ProbeStatus.ONLINE) {
                        AppNotificationHelper.notifyRouterRecovered(
                            app,
                            currentConfig.name,
                            currentConfig.host,
                            probe.latencyMs
                        )
                    }
                }
                lastSettledStatus = probe.status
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
                    routerHostName = resolvedHost,
                    probeResult = probe,
                    probeHistory = updatedHistory,
                    wifiConfigState = wifiState,
                    isRefreshing = false
                )
            }
            if (recordHistory && updatedHistory.isNotEmpty()) {
                preferencesRepository.saveProbeHistory(updatedHistory)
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
        scheduleGatewayCredentialsSave(immediate = false)
    }

    fun updateWifiAdminPassword(value: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(adminPassword = value)) }
        scheduleGatewayCredentialsSave(immediate = false)
    }

    fun setRememberGatewayCredentials(remember: Boolean) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(rememberCredentials = remember)) }
        credentialSaveJob?.cancel()
        if (remember) {
            scheduleGatewayCredentialsSave(immediate = true)
            _messages.tryEmit("Login e senha serão salvos neste aparelho")
        } else {
            viewModelScope.launch {
                withContext(NonCancellable) {
                    preferencesRepository.clearGatewayCredentials()
                }
            }
            _messages.tryEmit("Credenciais removidas do armazenamento")
        }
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
        scheduleGatewayCredentialsSave(immediate = false)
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

    fun updateWifiLoginEndpoint(path: String) {
        _uiState.update { it.copy(wifiConfigState = it.wifiConfigState.copy(loginEndpointPath = path)) }
        scheduleGatewayCredentialsSave(immediate = false)
    }

    private fun scheduleGatewayCredentialsSave(immediate: Boolean) {
        credentialSaveJob?.cancel()
        credentialSaveJob = viewModelScope.launch {
            if (!immediate) {
                delay(200L)
            }
            val wifi = _uiState.value.wifiConfigState
            if (wifi.rememberCredentials) {
                withContext(NonCancellable) {
                    preferencesRepository.saveGatewayCredentials(
                        username = wifi.adminUsername,
                        password = wifi.adminPassword,
                        loginPath = wifi.loginEndpointPath,
                        readPath = wifi.readEndpointPath,
                        remember = true
                    )
                }
            }
        }
    }

    fun loginToWifiGateway() {
        val state = _uiState.value
        val wifi = state.wifiConfigState
        scheduleGatewayCredentialsSave(immediate = true)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    wifiConfigState = it.wifiConfigState.copy(
                        isLoggingIn = true,
                        authStatusMessage = null,
                        authStatusSuccess = null
                    )
                )
            }
            val result = wifiApiClient.loginToGateway(
                config = state.config,
                username = wifi.adminUsername,
                password = wifi.adminPassword,
                loginPath = wifi.loginEndpointPath
            )
            _uiState.update { current ->
                current.copy(
                    wifiConfigState = current.wifiConfigState.copy(
                        isLoggingIn = false,
                        isAuthenticated = result.success,
                        sessionCookieCount = result.cookieCount,
                        authStatusMessage = result.message,
                        authStatusSuccess = result.success
                    )
                )
            }
            if (result.success) {
                _messages.tryEmit("Login realizado em ${state.config.host}")
            }
        }
    }

    fun logoutWifiGateway() {
        val host = _uiState.value.config.host
        wifiApiClient.logoutFromGateway(host)
        _uiState.update {
            it.copy(
                wifiConfigState = it.wifiConfigState.copy(
                    isAuthenticated = false,
                    sessionCookieCount = 0,
                    authStatusMessage = "Sessão encerrada neste aparelho.",
                    authStatusSuccess = null
                )
            )
        }
        _messages.tryEmit("Sessão encerrada")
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
        scheduleGatewayCredentialsSave(immediate = true)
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

    fun setGlassEffectMode(mode: GlassEffectMode) {
        viewModelScope.launch {
            preferencesRepository.saveGlassEffectMode(mode)
            _messages.tryEmit("Efeito visual alterado para ${mode.label}")
        }
    }

    fun setAutoRefreshInterval(interval: AutoRefreshInterval) {
        viewModelScope.launch {
            preferencesRepository.saveAutoRefreshInterval(interval)
            restartAutoRefreshLoop(interval)
            _messages.tryEmit(
                if (interval == AutoRefreshInterval.MANUAL) "Atualização automática desativada"
                else "Atualização automática a cada ${interval.label}"
            )
        }
    }

    fun setConnectionTimeout(option: ConnectionTimeoutOption) {
        viewModelScope.launch {
            preferencesRepository.saveConnectionTimeout(option)
            _messages.tryEmit("Tempo limite ajustado para ${option.label}")
        }
    }

    fun saveAsNewProfile(config: RouterConfig) {
        viewModelScope.launch {
            preferencesRepository.saveNewProfile(config)
            _messages.tryEmit("Perfil \"${config.name}\" salvo (${config.host})")
        }
    }

    fun selectRouterProfile(profileId: String) {
        viewModelScope.launch {
            preferencesRepository.selectProfile(profileId)
            _messages.tryEmit("Perfil de roteador alternado")
        }
    }

    fun deleteRouterProfile(profileId: String) {
        viewModelScope.launch {
            preferencesRepository.deleteProfile(profileId)
            _messages.tryEmit("Perfil removido")
        }
    }

    fun clearProbeHistory() {
        viewModelScope.launch {
            preferencesRepository.clearProbeHistory()
            _uiState.update { it.copy(probeHistory = emptyList()) }
            _messages.tryEmit("Histórico de verificações limpo")
        }
    }

    fun clearWebViewCacheAndCookies() {
        runCatching {
            CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
        _uiState.update { it.copy(webViewClearCounter = it.webViewClearCounter + 1) }
        _messages.tryEmit("Cache e cookies do painel limpos")
    }

    fun resetToDefaultRouter() {
        viewModelScope.launch {
            preferencesRepository.resetRouterToDefault()
            _messages.tryEmit("Restaurado para https://192.168.0.1")
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveAutoCheckUpdates(enabled)
        }
    }

    fun setNotifyUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveNotifyUpdates(enabled)
        }
    }

    fun setNotifyOutages(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveNotifyOutages(enabled)
        }
    }

    fun sendTestNotification(): Boolean {
        val sent = AppNotificationHelper.notifyTest(getApplication())
        if (sent) {
            _messages.tryEmit("Notificação de teste enviada")
        } else {
            _messages.tryEmit("Permita as notificações nas configurações do app")
        }
        return sent
    }

    fun checkForAppUpdates(repoSlugInput: String, silent: Boolean = false) {
        val normalized = AppUpdateChecker.normalizeRepoSlug(repoSlugInput)
        viewModelScope.launch {
            if (!silent && (normalized.isEmpty() || AppUpdateChecker.isValidRepoSlug(normalized))) {
                preferencesRepository.saveUpdateRepoSlug(normalized)
            }
            if (!silent) {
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
            }
            val result = updateChecker.checkLatestRelease(normalized)
            if (result.status == UpdateCheckStatus.UP_TO_DATE ||
                result.status == UpdateCheckStatus.UPDATE_AVAILABLE
            ) {
                preferencesRepository.saveLastUpdateCheckMillis(result.checkedAtMillis)
            }
            if (!silent || result.status == UpdateCheckStatus.UPDATE_AVAILABLE) {
                _uiState.update {
                    it.copy(updateCheckResult = result)
                }
            }
            if (result.status == UpdateCheckStatus.UPDATE_AVAILABLE && _uiState.value.notifyUpdates) {
                AppNotificationHelper.notifyUpdateAvailable(
                    context = getApplication(),
                    latestVersion = result.latestVersion ?: "nova versão",
                    apkUrl = result.apkDownloadUrl,
                    releaseUrl = result.releaseUrl
                )
            }
        }
    }

    fun startInAppUpdate(
        apkUrl: String,
        fileName: String? = null,
        expectedSizeBytes: Long? = null,
        versionLabel: String? = null
    ) {
        if (apkUrl.isBlank()) return
        inAppUpdateJob?.cancel()
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                inAppUpdateState = InAppUpdateState(
                    phase = InAppUpdatePhase.DOWNLOADING,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = expectedSizeBytes ?: -1L,
                    fileName = fileName,
                    versionLabel = versionLabel
                )
            )
        }
        inAppUpdateJob = viewModelScope.launch {
            val result = InAppUpdateManager.downloadApk(
                context = app,
                url = apkUrl,
                suggestedFileName = fileName,
                expectedTotalBytes = expectedSizeBytes
            ) { downloaded, total ->
                val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                _uiState.update { current ->
                    if (current.inAppUpdateState.phase != InAppUpdatePhase.DOWNLOADING) current
                    else current.copy(
                        inAppUpdateState = current.inAppUpdateState.copy(
                            progress = pct,
                            downloadedBytes = downloaded,
                            totalBytes = total
                        )
                    )
                }
            }

            result.fold(
                onSuccess = { file ->
                    _uiState.update {
                        it.copy(
                            inAppUpdateState = it.inAppUpdateState.copy(
                                phase = InAppUpdatePhase.VERIFYING,
                                progress = 1f,
                                filePath = file.absolutePath,
                                fileName = file.name
                            )
                        )
                    }
                    val valid = withContext(Dispatchers.IO) {
                        InAppUpdateManager.verifyApkForSelfUpdate(app, file)
                    }
                    if (!valid) {
                        runCatching { file.delete() }
                        _uiState.update {
                            it.copy(
                                inAppUpdateState = InAppUpdateState(
                                    phase = InAppUpdatePhase.ERROR,
                                    versionLabel = versionLabel,
                                    errorMessage = "O arquivo baixado é inválido ou não corresponde a este aplicativo."
                                )
                            )
                        }
                        _messages.tryEmit("Falha ao verificar o APK baixado")
                    } else {
                        _uiState.update {
                            it.copy(
                                inAppUpdateState = it.inAppUpdateState.copy(
                                    phase = InAppUpdatePhase.READY_TO_INSTALL,
                                    progress = 1f,
                                    filePath = file.absolutePath,
                                    fileName = file.name,
                                    errorMessage = null
                                )
                            )
                        }
                        _installReadyFile.tryEmit(file)
                    }
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            inAppUpdateState = InAppUpdateState(
                                phase = InAppUpdatePhase.ERROR,
                                versionLabel = versionLabel,
                                errorMessage = err.localizedMessage ?: "Erro ao baixar a atualização."
                            )
                        )
                    }
                }
            )
        }
    }

    fun cancelInAppUpdate() {
        inAppUpdateJob?.cancel()
        inAppUpdateJob = null
        InAppUpdateManager.cleanTempFiles(getApplication())
        _uiState.update {
            it.copy(inAppUpdateState = InAppUpdateState(phase = InAppUpdatePhase.IDLE))
        }
        _messages.tryEmit("Download cancelado")
    }

    fun installDownloadedUpdate() {
        val path = _uiState.value.inAppUpdateState.filePath ?: return
        val file = File(path)
        if (!file.exists()) {
            _uiState.update {
                it.copy(
                    inAppUpdateState = InAppUpdateState(
                        phase = InAppUpdatePhase.ERROR,
                        errorMessage = "Arquivo não encontrado. Baixe a atualização novamente."
                    )
                )
            }
            return
        }
        _installReadyFile.tryEmit(file)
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
            appendLine("Host: ${s.routerHostName ?: s.config.host}")
            net.localIpv4?.let { appendLine("IP local: $it${net.subnetMaskPrefix?.let { p -> "/$p" } ?: ""}") }
            net.detectedGateway?.let { appendLine("Gateway detectado: $it") }
            net.subnetMask?.let { appendLine("Subnet Mask: $it") }
            net.broadcastAddress?.let { appendLine("Broadcast Address: $it") }
            net.dns1?.let { appendLine("DNS Address 1: $it") }
            net.dns2?.let { appendLine("DNS Address 2: $it") }
            appendLine(
                "Download: ${com.example.model.NetworkDetailFormatters.formatBitRate(s.trafficSpeed.downloadBitsPerSec)} • " +
                    "Upload: ${com.example.model.NetworkDetailFormatters.formatBitRate(s.trafficSpeed.uploadBitsPerSec)}"
            )
            wifi?.let {
                it.ssid?.let { ssid -> appendLine("Wi-Fi: $ssid") }
                it.bssid?.let { mac -> appendLine("MAC Address (BSSID): $mac") }
                it.bandLabel?.let { band -> appendLine("Banda: $band (${it.frequencyMhz} MHz)") }
                it.channel?.let { ch -> appendLine("Channel: $ch") }
                it.rssiDbm?.let { rssi -> appendLine("Sinal: $rssi dBm (${it.signalPercent ?: 0}%)") }
                it.linkSpeedMbps?.let { spd -> appendLine("Velocidade do link: $spd Mbps") }
            }
            if (s.probeHistory.isNotEmpty()) {
                val outages = s.probeHistory.count { it.status == ProbeStatus.UNREACHABLE }
                val avgLat = s.probeHistory.mapNotNull { it.latencyMs }.takeIf { it.isNotEmpty() }?.average()
                appendLine("Histórico (${s.probeHistory.size} checks): $outages quedas" +
                    (avgLat?.let { String.format(java.util.Locale.US, " • média %.1f ms", it) } ?: ""))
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

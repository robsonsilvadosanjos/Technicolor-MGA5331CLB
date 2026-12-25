package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppNotificationHelper
import com.example.data.InAppDownloader
import com.example.data.InAppUpdateManager
import com.example.model.AppTab
import com.example.model.ProbeStatus
import com.example.model.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassNavDock
import com.example.ui.components.GlassNavItem
import com.example.ui.components.GlassNavRail
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WebAdminScreen
import com.example.ui.screens.WifiConfigScreen
import com.example.ui.theme.MeuRoteadorTheme
import com.example.viewmodel.RouterViewModel
import kotlinx.coroutines.launch

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navDestinations = listOf(
    NavDestination(
        tab = AppTab.DASHBOARD,
        labelRes = R.string.nav_dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_dashboard"
    ),
    NavDestination(
        tab = AppTab.WIFI,
        labelRes = R.string.nav_wifi,
        selectedIcon = Icons.Filled.Wifi,
        unselectedIcon = Icons.Outlined.Wifi,
        testTag = "nav_wifi"
    ),
    NavDestination(
        tab = AppTab.DIAGNOSTICS,
        labelRes = R.string.nav_tools,
        selectedIcon = Icons.Filled.NetworkCheck,
        unselectedIcon = Icons.Outlined.NetworkCheck,
        testTag = "nav_diagnostics"
    ),
    NavDestination(
        tab = AppTab.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

class MainActivity : ComponentActivity() {
    private val pendingOpenUrl = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingOpenUrl.value = extractInAppUrl(intent)
        setContent {
            val viewModel: RouterViewModel = viewModel(
                factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application)
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val incomingUrl by pendingOpenUrl.collectAsStateWithLifecycle()
            val darkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            val view = LocalView.current
            DisposableEffect(view, darkTheme) {
                runCatching {
                    val controller = WindowCompat.getInsetsController(this@MainActivity.window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
                onDispose {}
            }

            MeuRoteadorTheme(
                themeMode = uiState.themeMode,
                glassEffectMode = uiState.glassEffectMode
            ) {
                MeuRoteadorApp(
                    viewModel = viewModel,
                    incomingUrl = incomingUrl,
                    onIncomingUrlConsumed = { pendingOpenUrl.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractInAppUrl(intent)?.let { url ->
            pendingOpenUrl.value = url
        }
    }

    private fun extractInAppUrl(intent: Intent?): String? {
        if (intent == null) return null
        val fromExtra = intent.getStringExtra(AppNotificationHelper.EXTRA_OPEN_URL_IN_APP)
            ?.trim()
            ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        if (fromExtra != null) return fromExtra
        if (intent.action == Intent.ACTION_VIEW) {
            val fromData = intent.data?.toString()?.trim()
            if (!fromData.isNullOrBlank() &&
                (fromData.startsWith("http://", true) || fromData.startsWith("https://", true))
            ) {
                return fromData
            }
        }
        return null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeuRoteadorApp(
    viewModel: RouterViewModel,
    incomingUrl: String? = null,
    onIncomingUrlConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var hasVisitedWebAdmin by rememberSaveable { mutableStateOf(false) }

    fun checkLocalNetworkGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 37) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_LOCAL_NETWORK
        ) == PackageManager.PERMISSION_GRANTED
    }

    var hasLocalNetworkPermission by remember { mutableStateOf(checkLocalNetworkGranted()) }
    var hasNotificationPermission by remember {
        mutableStateOf(AppNotificationHelper.hasNotificationPermission(context))
    }
    var canInstallPackages by remember {
        mutableStateOf(InAppUpdateManager.canInstallPackages(context))
    }
    var askedNotificationPermissionOnce by rememberSaveable { mutableStateOf(false) }

    val openNotificationSettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || AppNotificationHelper.hasNotificationPermission(context)
        scope.launch {
            if (hasNotificationPermission) {
                snackbarHostState.showSnackbar("Notificações ativadas")
            } else {
                snackbarHostState.showSnackbar("Permissão negada. Você pode ativar nas configurações do sistema.")
            }
        }
    }

    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val activity = context as? ComponentActivity
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS
                )
            if (!askedNotificationPermissionOnce || shouldShowRationale) {
                askedNotificationPermissionOnce = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openNotificationSettings()
            }
        } else {
            openNotificationSettings()
        }
    }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocalNetworkPermission = granted || checkLocalNetworkGranted()
        if (hasLocalNetworkPermission) {
            viewModel.refreshNetworkAndProbe()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Permissão de rede local necessária para acessar 192.168.0.1")
            }
        }
    }

    val requestLocalNetworkPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 37) {
            localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    // Create notification channels once and request ACCESS_LOCAL_NETWORK on Android 17+ (targetSdk 37)
    LaunchedEffect(Unit) {
        AppNotificationHelper.ensureChannels(context)
        hasNotificationPermission = AppNotificationHelper.hasNotificationPermission(context)
        if (Build.VERSION.SDK_INT >= 37 && !hasLocalNetworkPermission) {
            localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    // Re-check permissions if the user enables them in system Settings and returns
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppInForeground(false)
                Lifecycle.Event.ON_RESUME -> {
                    val nowGranted = checkLocalNetworkGranted()
                    if (nowGranted != hasLocalNetworkPermission) {
                        hasLocalNetworkPermission = nowGranted
                        if (nowGranted) {
                            viewModel.refreshNetworkAndProbe()
                        }
                    }
                    hasNotificationPermission = AppNotificationHelper.hasNotificationPermission(context)
                    canInstallPackages = InAppUpdateManager.canInstallPackages(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentTab) {
        if (currentTab == AppTab.WEB_ADMIN) {
            hasVisitedWebAdmin = true
        }
    }

    LaunchedEffect(incomingUrl) {
        val target = incomingUrl ?: return@LaunchedEffect
        val updateUrl = uiState.updateCheckResult.apkDownloadUrl
        if (target.substringBefore('?').endsWith(".apk", ignoreCase = true) ||
            (updateUrl != null && target == updateUrl)
        ) {
            currentTab = AppTab.SETTINGS
            viewModel.startInAppUpdate(
                apkUrl = target,
                fileName = uiState.updateCheckResult.apkFileName,
                expectedSizeBytes = uiState.updateCheckResult.apkSizeBytes,
                versionLabel = uiState.updateCheckResult.latestVersion
            )
        } else {
            viewModel.requestOpenCustomWebUrl(target)
            hasVisitedWebAdmin = true
            currentTab = AppTab.WEB_ADMIN
        }
        onIncomingUrlConsumed()
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val openInstallPermissionSettings: () -> Unit = {
        runCatching {
            context.startActivity(InAppUpdateManager.buildUnknownSourcesSettingsIntent(context))
        }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("Abra as configurações do app e permita instalar apps desconhecidos.")
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.installReadyFile.collect { apkFile ->
            val allowed = InAppUpdateManager.canInstallPackages(context)
            canInstallPackages = allowed
            if (!allowed) {
                snackbarHostState.showSnackbar(
                    "Permita \"Instalar apps desconhecidos\" para concluir a atualização dentro do app."
                )
            } else {
                runCatching {
                    context.startActivity(InAppUpdateManager.buildInstallIntent(context, apkFile))
                }.onFailure {
                    snackbarHostState.showSnackbar("Não foi possível abrir o instalador do Android.")
                }
            }
        }
    }

    // Back button returns to Dashboard from secondary tabs
    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    val showFeedback: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    LiquidGlassBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp
            val glassNavItems = navDestinations.map { dest ->
                val isSelected = currentTab == dest.tab ||
                    (dest.tab == AppTab.SETTINGS && currentTab == AppTab.WEB_ADMIN)
                GlassNavItem(
                    label = stringResource(dest.labelRes),
                    selectedIcon = dest.selectedIcon,
                    unselectedIcon = dest.unselectedIcon,
                    testTag = dest.testTag,
                    selected = isSelected,
                    onClick = { currentTab = dest.tab }
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavRail) {
                    GlassNavRail(items = glassNavItems)
                }

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                    ),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        if (currentTab != AppTab.WEB_ADMIN) {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent,
                                    scrolledContainerColor = Color.Transparent,
                                    titleContentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                title = {
                                    Text(
                                        text = when (currentTab) {
                                            AppTab.DASHBOARD -> stringResource(R.string.app_name)
                                            AppTab.WIFI -> stringResource(R.string.wifi_config_title)
                                            AppTab.DIAGNOSTICS -> stringResource(R.string.nav_tools)
                                            AppTab.SETTINGS -> stringResource(R.string.nav_settings)
                                            AppTab.WEB_ADMIN -> stringResource(R.string.nav_web_admin)
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                actions = {
                                    val dotColor = when (uiState.probeResult.status) {
                                        ProbeStatus.ONLINE -> MaterialTheme.colorScheme.secondary
                                        ProbeStatus.UNREACHABLE -> MaterialTheme.colorScheme.error
                                        ProbeStatus.CHECKING -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.tertiary
                                    }
                                    GlassCard(
                                        shape = RoundedCornerShape(999.dp),
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        onClick = { currentTab = AppTab.WEB_ADMIN },
                                        modifier = Modifier
                                            .padding(end = 14.dp)
                                            .testTag("topbar_ip_badge")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Text(
                                                text = uiState.config.host,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(1.dp))
                                        }
                                    }
                                }
                            )
                        }
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            GlassNavDock(items = glassNavItems)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                    // Keep WebAdminScreen alive once visited so router sessions persist across tabs
                    if (hasVisitedWebAdmin) {
                        val webActive = currentTab == AppTab.WEB_ADMIN
                        WebAdminScreen(
                            config = uiState.config,
                            isActiveTab = webActive,
                            hasLocalNetworkPermission = hasLocalNetworkPermission,
                            onRequestLocalNetworkPermission = requestLocalNetworkPermission,
                            clearCacheSignal = uiState.webViewClearCounter,
                            overrideUrl = uiState.wifiConfigState.pendingWebAdminUrl,
                            onOverrideUrlConsumed = { viewModel.consumePendingWebAdminUrl() },
                            onToggleProtocol = viewModel::toggleProtocol,
                            onUpdateIp = viewModel::updateGatewayIp,
                            onNotify = showFeedback,
                            modifier = if (webActive) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .size(0.dp)
                                    .alpha(0f)
                            }
                        )
                    }

                    if (currentTab != AppTab.WEB_ADMIN) {
                        Crossfade(
                            targetState = currentTab,
                            animationSpec = tween(180),
                            label = "tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                AppTab.DASHBOARD -> DashboardScreen(
                                    uiState = uiState,
                                    hasLocalNetworkPermission = hasLocalNetworkPermission,
                                    onRequestLocalNetworkPermission = requestLocalNetworkPermission,
                                    onRefresh = { viewModel.refreshNetworkAndProbe() },
                                    onOpenWifiConfig = { currentTab = AppTab.WIFI },
                                    onOpenWebAdmin = { currentTab = AppTab.WEB_ADMIN },
                                    onOpenDiagnostics = { currentTab = AppTab.DIAGNOSTICS },
                                    onUpdateIp = viewModel::updateGatewayIp,
                                    onCopyFeedback = showFeedback,
                                    onPermissionUpdated = viewModel::refreshNetworkOnly,
                                    onClearHistory = viewModel::clearProbeHistory,
                                    onOpenUpdatesTab = { currentTab = AppTab.SETTINGS }
                                )
                                AppTab.WIFI -> WifiConfigScreen(
                                    uiState = uiState,
                                    onUpdateAdminUsername = viewModel::updateWifiAdminUsername,
                                    onUpdateAdminPassword = viewModel::updateWifiAdminPassword,
                                    onDetectGateway = viewModel::detectWifiGateway,
                                    onReadFromGateway = viewModel::readWifiFromGateway,
                                    onUpdateBand = viewModel::updateWifiBand,
                                    onUpdateSsid = viewModel::updateWifiSsid,
                                    onUpdateWifiPassword = viewModel::updateWifiPassword,
                                    onUpdateSecurityMode = viewModel::updateWifiSecurityMode,
                                    onUpdateChannel = viewModel::updateWifiChannel,
                                    onUpdateHidden = viewModel::updateWifiHidden,
                                    onUpdateReadEndpoint = viewModel::updateWifiReadEndpoint,
                                    onUpdateWriteEndpoint = viewModel::updateWifiWriteEndpoint,
                                    onUpdateHttpMethod = viewModel::updateWifiHttpMethod,
                                    onUpdateUseJsonBody = viewModel::updateWifiUseJsonBody,
                                    onGeneratePassword = viewModel::generateStrongWifiPassword,
                                    onApplyToGateway = viewModel::applyWifiToGateway,
                                    onOpenInWebAdmin = {
                                        viewModel.requestOpenWifiInWebAdmin()
                                        hasVisitedWebAdmin = true
                                        currentTab = AppTab.WEB_ADMIN
                                    },
                                    onPermissionUpdated = viewModel::refreshNetworkOnly,
                                    onNotify = showFeedback
                                )
                                AppTab.DIAGNOSTICS -> DiagnosticsScreen(
                                    uiState = uiState,
                                    onSelectSubTab = viewModel::selectDiagTab,
                                    onSelectPingTarget = viewModel::updatePingTarget,
                                    onTogglePing = viewModel::togglePing,
                                    onStartPortScan = viewModel::startPortScan,
                                    onToggleLanScan = viewModel::toggleLanScan,
                                    onRunDnsCheck = viewModel::runDnsCheck,
                                    onPingDevice = viewModel::pingSpecificHost,
                                    onOpenDeviceWeb = { url ->
                                        viewModel.requestOpenCustomWebUrl(url)
                                        hasVisitedWebAdmin = true
                                        currentTab = AppTab.WEB_ADMIN
                                    },
                                    onNotify = showFeedback
                                )
                                AppTab.SETTINGS -> SettingsScreen(
                                    config = uiState.config,
                                    profiles = uiState.routerProfiles,
                                    activeProfileId = uiState.activeProfileId,
                                    themeMode = uiState.themeMode,
                                    glassEffectMode = uiState.glassEffectMode,
                                    autoRefreshInterval = uiState.autoRefreshInterval,
                                    connectionTimeout = uiState.connectionTimeout,
                                    probeHistoryCount = uiState.probeHistory.size,
                                    hasNotificationPermission = hasNotificationPermission,
                                    autoCheckUpdates = uiState.autoCheckUpdates,
                                    notifyUpdates = uiState.notifyUpdates,
                                    notifyOutages = uiState.notifyOutages,
                                    updateRepoSlug = uiState.updateRepoSlug,
                                    updateCheckResult = uiState.updateCheckResult,
                                    inAppUpdateState = uiState.inAppUpdateState,
                                    canInstallPackages = canInstallPackages,
                                    onSaveConfig = viewModel::saveRouterConfig,
                                    onSaveNewProfile = viewModel::saveAsNewProfile,
                                    onSelectProfile = viewModel::selectRouterProfile,
                                    onDeleteProfile = viewModel::deleteRouterProfile,
                                    onResetDefault = viewModel::resetToDefaultRouter,
                                    onSelectTheme = viewModel::setThemeMode,
                                    onSelectGlassMode = viewModel::setGlassEffectMode,
                                    onSelectAutoRefresh = viewModel::setAutoRefreshInterval,
                                    onSelectTimeout = viewModel::setConnectionTimeout,
                                    onClearWebViewCache = viewModel::clearWebViewCacheAndCookies,
                                    onClearHistory = viewModel::clearProbeHistory,
                                    onRequestNotificationPermission = requestNotificationPermission,
                                    onOpenNotificationSettings = openNotificationSettings,
                                    onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                                    onSetNotifyUpdates = viewModel::setNotifyUpdates,
                                    onSetNotifyOutages = viewModel::setNotifyOutages,
                                    onSendTestNotification = { viewModel.sendTestNotification() },
                                    onCheckForUpdates = { repo -> viewModel.checkForAppUpdates(repo) },
                                    onOpenAdmin = {
                                        hasVisitedWebAdmin = true
                                        currentTab = AppTab.WEB_ADMIN
                                    },
                                    onOpenUrlInApp = { url ->
                                        viewModel.requestOpenCustomWebUrl(url)
                                        hasVisitedWebAdmin = true
                                        currentTab = AppTab.WEB_ADMIN
                                    },
                                    onDownloadApkInApp = { url, fileName ->
                                        viewModel.startInAppUpdate(
                                            apkUrl = url,
                                            fileName = fileName,
                                            expectedSizeBytes = uiState.updateCheckResult.apkSizeBytes,
                                            versionLabel = uiState.updateCheckResult.latestVersion
                                        )
                                    },
                                    onCancelInAppUpdate = viewModel::cancelInAppUpdate,
                                    onInstallDownloadedUpdate = viewModel::installDownloadedUpdate,
                                    onRequestInstallPermission = openInstallPermissionSettings,
                                    onBuildReport = viewModel::buildShareReport
                                )
                                AppTab.WEB_ADMIN -> Unit
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

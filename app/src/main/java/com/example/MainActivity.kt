package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.model.ThemeMode
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WebAdminScreen
import com.example.ui.screens.WifiConfigScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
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
        tab = AppTab.WEB_ADMIN,
        labelRes = R.string.nav_web_admin,
        selectedIcon = Icons.Filled.Language,
        unselectedIcon = Icons.Outlined.Language,
        testTag = "nav_web_admin"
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: RouterViewModel = viewModel(
                factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application)
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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

            MeuRoteadorTheme(themeMode = uiState.themeMode) {
                MeuRoteadorApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeuRoteadorApp(viewModel: RouterViewModel) {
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

    // Automatically request ACCESS_LOCAL_NETWORK once on launch on Android 17+ (targetSdk 37)
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 37 && !hasLocalNetworkPermission) {
            localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    // Re-check permission if the user enables "Nearby devices" in system Settings and returns
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = checkLocalNetworkGranted()
                if (nowGranted != hasLocalNetworkPermission) {
                    hasLocalNetworkPermission = nowGranted
                    if (nowGranted) {
                        viewModel.refreshNetworkAndProbe()
                    }
                }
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

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back button returns to Dashboard from secondary tabs
    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    val showFeedback: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    navDestinations.forEach { dest ->
                        val selected = currentTab == dest.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = dest.tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(dest.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (currentTab != AppTab.WEB_ADMIN) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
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
                                Surface(
                                    onClick = { currentTab = AppTab.WEB_ADMIN },
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .testTag("topbar_ip_badge")
                                ) {
                                    Text(
                                        text = uiState.config.host,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 2.dp
                        ) {
                            navDestinations.forEach { dest ->
                                val selected = currentTab == dest.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = dest.tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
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
                                    onRefresh = viewModel::refreshNetworkAndProbe,
                                    onOpenWifiConfig = { currentTab = AppTab.WIFI },
                                    onOpenWebAdmin = { currentTab = AppTab.WEB_ADMIN },
                                    onOpenDiagnostics = { currentTab = AppTab.DIAGNOSTICS },
                                    onUpdateIp = viewModel::updateGatewayIp,
                                    onCopyFeedback = showFeedback,
                                    onPermissionUpdated = viewModel::refreshNetworkOnly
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
                                    themeMode = uiState.themeMode,
                                    updateRepoSlug = uiState.updateRepoSlug,
                                    updateCheckResult = uiState.updateCheckResult,
                                    onSaveConfig = viewModel::saveRouterConfig,
                                    onResetDefault = viewModel::resetToDefaultRouter,
                                    onSelectTheme = viewModel::setThemeMode,
                                    onCheckForUpdates = viewModel::checkForAppUpdates,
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

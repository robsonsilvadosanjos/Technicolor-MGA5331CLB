package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionKind
import com.example.model.InAppUpdatePhase
import com.example.model.NetworkDetailFormatters
import com.example.model.ProbeStatus
import com.example.model.RouterUiState
import com.example.model.UpdateCheckStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.GlassPillBadge
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MetricCard
import com.example.ui.components.QuickEditIpDialog
import com.example.ui.components.SectionTitle
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: RouterUiState,
    hasLocalNetworkPermission: Boolean = true,
    onRequestLocalNetworkPermission: () -> Unit = {},
    onRefresh: () -> Unit,
    onOpenWifiConfig: () -> Unit,
    onOpenWebAdmin: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onUpdateIp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onPermissionUpdated: () -> Unit,
    onClearHistory: () -> Unit = {},
    onOpenUpdatesTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showEditIpDialog by remember { mutableStateOf(false) }
    var expandHistory by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionUpdated()
    }

    val config = uiState.config
    val net = uiState.networkInfo
    val probe = uiState.probeResult
    val detectedGateway = net.detectedGateway
    val gatewayMismatch = detectedGateway != null &&
        detectedGateway.isNotBlank() &&
        detectedGateway != config.host &&
        net.connectionKind == ConnectionKind.WIFI

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner Card
            item(key = "hero") {
                RouterHeroCard(
                    routerName = config.name,
                    routerUrl = config.baseUrl,
                    routerIp = config.host,
                    probeStatus = probe.status,
                    latencyMs = probe.latencyMs,
                    isRefreshing = uiState.isRefreshing,
                    onEditIp = { showEditIpDialog = true },
                    onRefresh = onRefresh,
                    onOpenWebAdmin = onOpenWebAdmin
                )
            }

            // In-app update available banner
            if (uiState.updateCheckResult.status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                uiState.inAppUpdateState.phase == InAppUpdatePhase.DOWNLOADING ||
                uiState.inAppUpdateState.phase == InAppUpdatePhase.READY_TO_INSTALL
            ) {
                item(key = "update_banner") {
                    val phase = uiState.inAppUpdateState.phase
                    val bannerAccent = if (phase == InAppUpdatePhase.READY_TO_INSTALL) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        accentColor = bannerAccent,
                        elevation = 4.dp,
                        onClick = onOpenUpdatesTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_update_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            GlassIconBadge(
                                icon = Icons.Default.SystemUpdate,
                                accentColor = bannerAccent,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (phase) {
                                        InAppUpdatePhase.DOWNLOADING ->
                                            "Baixando atualização (${(uiState.inAppUpdateState.progress * 100).toInt()}%)"
                                        InAppUpdatePhase.READY_TO_INSTALL ->
                                            "Atualização pronta para instalar"
                                        else ->
                                            "Nova versão ${uiState.updateCheckResult.latestVersion.orEmpty()}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Toque para atualizar dentro do próprio app.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            GlassPillBadge(
                                text = if (phase == InAppUpdatePhase.READY_TO_INSTALL) "Instalar" else "Ver",
                                color = bannerAccent,
                                icon = Icons.AutoMirrored.Filled.ArrowForward
                            )
                        }
                    }
                }
            }

            // Local Network Permission banner (Android 17 / API 37+)
            if (!hasLocalNetworkPermission) {
                item(key = "local_network_permission") {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        elevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Default.Warning,
                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                    size = 40.dp,
                                    iconSize = 20.dp
                                )
                                Text(
                                    text = "Permissão de rede local necessária para conectar ao roteador (${config.host}) no Android 17.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = onRequestLocalNetworkPermission,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_request_local_network_button")
                                ) {
                                    Text("Permitir rede local", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Gateway mismatch alert
            if (gatewayMismatch) {
                item(key = "gateway_mismatch") {
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(150))
                    ) {
                        GlassCard(
                            shape = RoundedCornerShape(22.dp),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            elevation = 3.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    GlassIconBadge(
                                        icon = Icons.Default.Warning,
                                        accentColor = MaterialTheme.colorScheme.tertiary,
                                        size = 40.dp,
                                        iconSize = 20.dp
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.label_gateway_mismatch,
                                            detectedGateway,
                                            config.host
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { onUpdateIp(detectedGateway) },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("use_detected_gateway_button")
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.action_use_detected_gateway,
                                                detectedGateway
                                            ),
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Actions Row
            item(key = "quick_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        icon = Icons.Default.Wifi,
                        label = stringResource(R.string.nav_wifi),
                        onClick = onOpenWifiConfig,
                        testTag = "quick_action_wifi_config",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionButton(
                        icon = Icons.Default.ContentCopy,
                        label = stringResource(R.string.action_copy_ip),
                        onClick = {
                            clipboard.setText(AnnotatedString(config.host))
                            onCopyFeedback("Endereço ${config.host} copiado")
                        },
                        testTag = "quick_action_copy_ip",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionButton(
                        icon = Icons.Default.NetworkCheck,
                        label = stringResource(R.string.action_diagnostics),
                        onClick = onOpenDiagnostics,
                        testTag = "quick_action_diagnostics",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Key live telemetry strip
            item(key = "telemetry_strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        label = "Latência",
                        value = probe.latencyMs?.toString() ?: "—",
                        unit = if (probe.latencyMs != null) "ms" else "",
                        accent = when {
                            probe.latencyMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            probe.latencyMs < 20 -> MaterialTheme.colorScheme.secondary
                            probe.latencyMs < 80 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.tertiary
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "HTTP",
                        value = probe.httpCode?.toString() ?: "—",
                        unit = "",
                        accent = when {
                            probe.httpCode == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            probe.httpCode in 200..399 -> MaterialTheme.colorScheme.secondary
                            probe.httpCode == 401 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.tertiary
                        },
                        modifier = Modifier.weight(1f)
                    )
                    val portsLabel = remember(probe.openPort80, probe.openPort443) {
                        when {
                            probe.openPort80 && probe.openPort443 -> "80/443"
                            probe.openPort80 -> "80"
                            probe.openPort443 -> "443"
                            else -> "—"
                        }
                    }
                    MetricCard(
                        label = "Portas",
                        value = portsLabel,
                        unit = "",
                        accent = if (probe.openPort80 || probe.openPort443) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Router response detail card
            item(key = "router_response") {
                SectionTitle(
                    title = stringResource(R.string.section_router_response),
                    icon = Icons.Default.Http
                )
                Spacer(modifier = Modifier.height(8.dp))
                val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        KeyValueRow(
                            label = "Status",
                            value = when (probe.status) {
                                ProbeStatus.ONLINE -> stringResource(R.string.status_online)
                                ProbeStatus.CHECKING -> stringResource(R.string.status_checking)
                                ProbeStatus.UNREACHABLE -> stringResource(R.string.status_unreachable)
                                ProbeStatus.NO_NETWORK -> stringResource(R.string.status_no_network)
                                ProbeStatus.IDLE -> "Aguardando teste"
                            },
                            accentColor = when (probe.status) {
                                ProbeStatus.ONLINE -> MaterialTheme.colorScheme.secondary
                                ProbeStatus.UNREACHABLE -> MaterialTheme.colorScheme.error
                                ProbeStatus.NO_NETWORK -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        HorizontalDivider(color = dividerColor)
                        KeyValueRow(
                            label = "URL configurada",
                            value = config.baseUrl,
                            monospace = true
                        )
                        if (probe.serverHeader != null) {
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Servidor",
                                value = probe.serverHeader,
                                monospace = true
                            )
                        }
                        if (probe.pageTitle != null) {
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Título do painel",
                                value = probe.pageTitle
                            )
                        }
                        if (probe.checkedAtMillis > 0L) {
                            HorizontalDivider(color = dividerColor)
                            val formattedTime = remember(probe.checkedAtMillis) {
                                SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("pt-BR"))
                                    .format(Date(probe.checkedAtMillis))
                            }
                            KeyValueRow(
                                label = "Última verificação",
                                value = formattedTime,
                                monospace = true
                            )
                        }
                        if (probe.errorDetail != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val calloutAccent = if (probe.sslUntrusted) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                            GlassCard(
                                shape = RoundedCornerShape(16.dp),
                                accentColor = calloutAccent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = calloutAccent,
                                        modifier = Modifier
                                            .padding(top = 1.dp)
                                            .size(18.dp)
                                    )
                                    Text(
                                        text = if (probe.status == ProbeStatus.UNREACHABLE) {
                                            "${probe.errorDetail}\nDica: conecte o celular ao Wi-Fi do ${config.name} (${config.host})."
                                        } else {
                                            probe.errorDetail
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Wi-Fi Signal Card (when on Wi-Fi)
            val wifi = net.wifiDetails
            if (net.connectionKind == ConnectionKind.WIFI && wifi != null) {
                item(key = "wifi_signal") {
                    SectionTitle(
                        title = stringResource(R.string.section_wifi_signal),
                        icon = Icons.Default.Wifi
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val wifiAccent = when {
                        wifi.signalPercent == null -> null
                        wifi.signalPercent >= 70 -> MaterialTheme.colorScheme.secondary
                        wifi.signalPercent >= 40 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.tertiary
                    }
                    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        accentColor = wifiAccent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = wifi.ssid ?: "Rede Wi-Fi conectada",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = remember(wifi.bandLabel, wifi.channel, wifi.wifiStandard) {
                                        listOfNotNull(
                                            wifi.bandLabel,
                                            wifi.channel?.let { "Canal $it" },
                                            wifi.wifiStandard
                                        ).joinToString(" • ")
                                    }
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (wifi.signalPercent != null) {
                                    val pillTint = wifiAccent ?: MaterialTheme.colorScheme.primary
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = pillTint.copy(alpha = 0.14f),
                                        border = BorderStroke(0.9.dp, pillTint.copy(alpha = 0.38f))
                                    ) {
                                        Text(
                                            text = "${wifi.signalPercent}%",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = pillTint,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            if (wifi.signalPercent != null) {
                                LinearProgressIndicator(
                                    progress = { (wifi.signalPercent / 100f).coerceIn(0f, 1f) },
                                    color = wifiAccent ?: MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                )
                            }

                            Column {
                                if (wifi.rssiDbm != null) {
                                    KeyValueRow(
                                        label = "Intensidade (RSSI)",
                                        value = "${wifi.rssiDbm} dBm",
                                        monospace = true
                                    )
                                }
                                if (wifi.linkSpeedMbps != null) {
                                    HorizontalDivider(color = dividerColor)
                                    KeyValueRow(
                                        label = "Velocidade do link",
                                        value = "${wifi.linkSpeedMbps} Mbps",
                                        monospace = true
                                    )
                                }
                                if (wifi.frequencyMhz != null) {
                                    HorizontalDivider(color = dividerColor)
                                    KeyValueRow(
                                        label = "Frequência",
                                        value = "${wifi.frequencyMhz} MHz",
                                        monospace = true
                                    )
                                }
                            }

                            if (wifi.ssid == null && !wifi.locationPermissionGranted) {
                                OutlinedButton(
                                    onClick = {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("request_ssid_permission_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.btn_read_ssid))
                                }
                                Text(
                                    text = "O Android exige permissão de localização apenas para exibir o nome (SSID) da rede Wi-Fi atual.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Advanced WiFi Router Details Card
            item(key = "wifi_router_details") {
                val hostLabel = uiState.routerHostName ?: config.host
                val ipLabel = net.localIpv4 ?: "Não disponível"
                val gatewayLabel = net.detectedGateway ?: config.host
                val subnetMaskLabel = net.subnetMask ?: "Não disponível"
                val macLabel = wifi?.bssid ?: when {
                    wifi != null && !wifi.locationPermissionGranted -> "Requer localização"
                    else -> "Restrito pelo Android"
                }
                val dns1Label = net.dns1 ?: "Não disponível"
                val dns2Label = net.dns2 ?: "Não disponível"
                val broadcastLabel = net.broadcastAddress ?: "Não disponível"
                val freqLabel = wifi?.frequencyMhz?.let { "$it MHz" } ?: "Não disponível"
                val channelLabel = wifi?.channel?.toString() ?: "Não disponível"
                val downloadLabel = NetworkDetailFormatters.formatBitRate(uiState.trafficSpeed.downloadBitsPerSec)
                val uploadLabel = NetworkDetailFormatters.formatBitRate(uiState.trafficSpeed.uploadBitsPerSec)
                val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

                SectionTitle(
                    title = "WiFi Router Details",
                    icon = Icons.Default.Router,
                    trailing = {
                        TextButton(
                            onClick = {
                                val summary = buildString {
                                    appendLine("WiFi Router Details")
                                    appendLine("Host: $hostLabel")
                                    appendLine("IP: $ipLabel")
                                    appendLine("Download: $downloadLabel | Upload: $uploadLabel")
                                    appendLine("Gateway: $gatewayLabel")
                                    appendLine("Subnet Mask: $subnetMaskLabel")
                                    appendLine("MAC Address: $macLabel")
                                    appendLine("DNS Address 1: $dns1Label")
                                    appendLine("DNS Address 2: $dns2Label")
                                    appendLine("Broadcast Address: $broadcastLabel")
                                    appendLine("Frequency: $freqLabel")
                                    appendLine("Channel: $channelLabel")
                                }.trim()
                                clipboard.setText(AnnotatedString(summary))
                                onCopyFeedback("Detalhes do roteador copiados")
                            },
                            modifier = Modifier.testTag("wifi_router_details_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copiar")
                        }
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Live Download / Upload Glass Speed Tiles
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlassCard(
                                shape = RoundedCornerShape(18.dp),
                                accentColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wifi_details_download_speed")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                                ) {
                                    GlassIconBadge(
                                        icon = Icons.Default.ArrowDownward,
                                        accentColor = MaterialTheme.colorScheme.secondary,
                                        size = 34.dp,
                                        iconSize = 17.dp,
                                        contentDescription = "Download"
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Download",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = downloadLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            GlassCard(
                                shape = RoundedCornerShape(18.dp),
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wifi_details_upload_speed")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                                ) {
                                    GlassIconBadge(
                                        icon = Icons.Default.ArrowUpward,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        size = 34.dp,
                                        iconSize = 17.dp,
                                        contentDescription = "Upload"
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Upload",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = uploadLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Column {
                            KeyValueRow(label = "Host", value = hostLabel, monospace = true)
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "IP",
                                value = ipLabel,
                                monospace = net.localIpv4 != null
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(label = "Gateway", value = gatewayLabel, monospace = true)
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Subnet Mask",
                                value = subnetMaskLabel,
                                monospace = net.subnetMask != null
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "MAC Address",
                                value = macLabel,
                                monospace = wifi?.bssid != null,
                                accentColor = if (wifi?.bssid == null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "DNS Address 1",
                                value = dns1Label,
                                monospace = net.dns1 != null
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "DNS Address 2",
                                value = dns2Label,
                                monospace = net.dns2 != null
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Broadcast Address",
                                value = broadcastLabel,
                                monospace = net.broadcastAddress != null
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Frequency",
                                value = freqLabel,
                                monospace = wifi?.frequencyMhz != null
                            )
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Channel",
                                value = channelLabel,
                                monospace = wifi?.channel != null
                            )
                        }

                        if (wifi != null && wifi.bssid == null && !wifi.locationPermissionGranted) {
                            OutlinedButton(
                                onClick = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("wifi_details_request_location_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Wifi,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Permitir leitura do MAC (BSSID)")
                            }
                        }
                    }
                }
            }

            // Current Network Details Card
            item(key = "network_info") {
                SectionTitle(
                    title = stringResource(R.string.section_network_info),
                    icon = if (net.isConnected) Icons.Default.Lan else Icons.Default.WifiOff
                )
                Spacer(modifier = Modifier.height(8.dp))
                val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        KeyValueRow(
                            label = "Tipo de rede",
                            value = net.connectionKind.label
                        )
                        HorizontalDivider(color = dividerColor)
                        KeyValueRow(
                            label = "Acesso à internet",
                            value = when {
                                !net.isConnected -> "Desconectado"
                                net.hasInternet -> "Validado"
                                else -> "Somente rede local / sem validação"
                            },
                            accentColor = when {
                                !net.isConnected -> MaterialTheme.colorScheme.error
                                net.hasInternet -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.tertiary
                            }
                        )
                        HorizontalDivider(color = dividerColor)
                        KeyValueRow(
                            label = "IP deste aparelho",
                            value = net.localIpv4?.let { ip ->
                                net.subnetMaskPrefix?.let { p -> "$ip/$p" } ?: ip
                            } ?: "Não disponível",
                            monospace = net.localIpv4 != null
                        )
                        HorizontalDivider(color = dividerColor)
                        KeyValueRow(
                            label = "Gateway detectado",
                            value = net.detectedGateway ?: "Não detectado",
                            monospace = net.detectedGateway != null
                        )
                        if (net.interfaceName != null) {
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "Interface",
                                value = net.interfaceName,
                                monospace = true
                            )
                        }
                        if (net.dnsServers.isNotEmpty()) {
                            HorizontalDivider(color = dividerColor)
                            KeyValueRow(
                                label = "DNS",
                                value = net.dnsServers.joinToString(", "),
                                monospace = true
                            )
                        }
                        if (net.downstreamMbps != null || net.upstreamMbps != null) {
                            HorizontalDivider(color = dividerColor)
                            val bw = buildString {
                                net.downstreamMbps?.let { append("↓ $it Mbps") }
                                if (net.downstreamMbps != null && net.upstreamMbps != null) append("  ")
                                net.upstreamMbps?.let { append("↑ $it Mbps") }
                            }
                            KeyValueRow(
                                label = "Capacidade estimada",
                                value = bw,
                                monospace = true
                            )
                        }
                    }
                }
            }

            // Recent Stability & Outage History Card
            if (uiState.probeHistory.isNotEmpty()) {
                item(key = "probe_history") {
                    val history = uiState.probeHistory
                    val outages = remember(history) {
                        history.count { it.status == ProbeStatus.UNREACHABLE }
                    }
                    val avgLatency = remember(history) {
                        history.mapNotNull { it.latencyMs }.takeIf { it.isNotEmpty() }?.average()
                    }
                    val visibleEntries = if (expandHistory) history else history.take(5)
                    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    val timeFormatter = remember {
                        SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("pt-BR"))
                    }

                    SectionTitle(
                        title = "Histórico recente",
                        icon = Icons.Default.History,
                        trailing = {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("history_clear_button")
                            ) {
                                Text("Limpar")
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val neutralPill = MaterialTheme.colorScheme.onSurface
                                val outageColor = if (outages > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                val summaryItems = listOf(
                                    Triple("Verificações", "${history.size}", neutralPill),
                                    Triple("Quedas", "$outages", outageColor),
                                    Triple(
                                        "Média",
                                        avgLatency?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—",
                                        MaterialTheme.colorScheme.primary
                                    )
                                )
                                summaryItems.forEach { (label, value, color) ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = color.copy(alpha = 0.08f),
                                        border = BorderStroke(0.8.dp, color.copy(alpha = 0.22f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = value,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = color,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = dividerColor)

                            visibleEntries.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(color = dividerColor)
                                }
                                val entryColor = when (entry.status) {
                                    ProbeStatus.ONLINE -> MaterialTheme.colorScheme.secondary
                                    ProbeStatus.UNREACHABLE -> MaterialTheme.colorScheme.error
                                    ProbeStatus.NO_NETWORK -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(entryColor.copy(alpha = 0.18f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(entryColor)
                                        )
                                    }
                                    Text(
                                        text = timeFormatter.format(Date(entry.timestampMillis)),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = entry.host,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = when {
                                            entry.status == ProbeStatus.ONLINE && entry.latencyMs != null -> "${entry.latencyMs} ms"
                                            entry.status == ProbeStatus.ONLINE -> "Online"
                                            entry.status == ProbeStatus.NO_NETWORK -> "Sem rede"
                                            else -> "Queda"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = entryColor
                                    )
                                }
                            }

                            if (history.size > 5) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TextButton(onClick = { expandHistory = !expandHistory }) {
                                        Text(if (expandHistory) "Mostrar menos" else "Ver tudo (${history.size})")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showEditIpDialog) {
        QuickEditIpDialog(
            currentHost = config.host,
            onDismiss = { showEditIpDialog = false },
            onConfirm = { newHost ->
                showEditIpDialog = false
                onUpdateIp(newHost)
            }
        )
    }
}

@Composable
private fun RouterHeroCard(
    routerName: String,
    routerUrl: String,
    routerIp: String,
    probeStatus: ProbeStatus,
    latencyMs: Long?,
    isRefreshing: Boolean,
    onEditIp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenWebAdmin: () -> Unit
) {
    val heroRim = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f),
                Color(0xFF38E1FF).copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.10f)
            )
        )
    }
    Surface(
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, heroRim),
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(222.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_router_hero),
                contentDescription = "Ilustração do roteador Wi-Fi",
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.fillMaxSize()
            )
            // Deep oceanic scrim with subtle specular sheen for crisp legibility on the left
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xDC020712),
                                Color(0x70040B1A),
                                Color(0x00020712)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.12f),
                                Color.Transparent,
                                Color(0x45040914)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusPill(status = probeStatus)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        ) {
                            IconButton(
                                onClick = onEditIp,
                                modifier = Modifier.testTag("hero_edit_ip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.action_edit_ip),
                                    tint = Color(0xFFEFF6FF),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        ) {
                            IconButton(
                                onClick = onRefresh,
                                enabled = !isRefreshing,
                                modifier = Modifier.testTag("hero_refresh_button")
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(19.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF38E1FF)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.action_test_now),
                                        tint = Color(0xFFEFF6FF),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = Color(0xFF38E1FF),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = routerName,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFD0E6FA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = routerIp,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFFF6FAFF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = remember(routerUrl, latencyMs) {
                        if (latencyMs != null) "$routerUrl  •  ${latencyMs} ms" else routerUrl
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = Color(0xFFA7C6E6),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    GlassCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp)
        ) {
            GlassIconBadge(
                icon = icon,
                accentColor = MaterialTheme.colorScheme.primary,
                size = 42.dp,
                iconSize = 20.dp,
                contentDescription = label
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

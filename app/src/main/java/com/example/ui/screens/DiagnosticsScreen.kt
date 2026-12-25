package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RouterDiagnosticsEngine
import com.example.model.DiagnosticsSubTab
import com.example.model.RouterUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.GlassPillBadge
import com.example.ui.components.LatencySparkChart
import com.example.ui.components.MetricCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    uiState: RouterUiState,
    onSelectSubTab: (DiagnosticsSubTab) -> Unit,
    onSelectPingTarget: (host: String, port: Int) -> Unit,
    onTogglePing: () -> Unit,
    onStartPortScan: () -> Unit,
    onToggleLanScan: () -> Unit,
    onRunDnsCheck: () -> Unit,
    onPingDevice: (ip: String, port: Int) -> Unit = { _, _ -> },
    onOpenDeviceWeb: (url: String) -> Unit = {},
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val selectedIdx = uiState.selectedDiagTab.ordinal

    Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        GlassCard(
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedIdx,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = {},
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(
                    DiagnosticsSubTab.PING to R.string.tools_tab_ping,
                    DiagnosticsSubTab.PORTS to R.string.tools_tab_ports,
                    DiagnosticsSubTab.LAN to R.string.tools_tab_lan,
                    DiagnosticsSubTab.DNS to R.string.tools_tab_dns
                ).forEach { (tab, labelRes) ->
                    Tab(
                        selected = uiState.selectedDiagTab == tab,
                        onClick = { onSelectSubTab(tab) },
                        text = {
                            Text(
                                text = stringResource(labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (uiState.selectedDiagTab == tab) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Medium
                                }
                            )
                        },
                        modifier = Modifier.testTag("diag_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (uiState.selectedDiagTab) {
                DiagnosticsSubTab.PING -> PingPanel(
                    uiState = uiState,
                    onSelectTarget = onSelectPingTarget,
                    onTogglePing = onTogglePing
                )
                DiagnosticsSubTab.PORTS -> PortsPanel(
                    uiState = uiState,
                    onStartScan = onStartPortScan
                )
                DiagnosticsSubTab.LAN -> LanScannerPanel(
                    uiState = uiState,
                    onToggleScan = onToggleLanScan,
                    onPingDevice = onPingDevice,
                    onOpenDeviceWeb = onOpenDeviceWeb,
                    onNotify = onNotify
                )
                DiagnosticsSubTab.DNS -> DnsPanel(
                    uiState = uiState,
                    onRunCheck = onRunDnsCheck
                )
            }
        }
    }
}

@Composable
private fun PingPanel(
    uiState: RouterUiState,
    onSelectTarget: (String, Int) -> Unit,
    onTogglePing: () -> Unit
) {
    val stats = uiState.pingStats
    val routerHost = uiState.config.host
    val routerPort = uiState.config.effectivePort

    val targets = listOf(
        Triple("Roteador", routerHost, routerPort),
        Triple("Cloudflare DNS", "1.1.1.1", 53),
        Triple("Google DNS", "8.8.8.8", 53)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Destino do teste TCP",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    targets.forEach { (label, host, port) ->
                        val selected = uiState.pingTargetHost == host && uiState.pingTargetPort == port
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTarget(host, port) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("ping_target_${host.replace('.', '_')}")
                        )
                    }
                }
                Text(
                    text = "${uiState.pingTargetHost}:${uiState.pingTargetPort}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            LatencySparkChart(samples = uiState.pingSamples)
        }

        item {
            Button(
                onClick = onTogglePing,
                colors = if (uiState.isPinging) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ping_toggle_button")
            ) {
                Icon(
                    imageVector = if (uiState.isPinging) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isPinging) "Parar teste" else "Iniciar teste de latência",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricCard(
                    label = "Mín",
                    value = stats.minMs?.toString() ?: "—",
                    unit = if (stats.minMs != null) "ms" else "",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Média",
                    value = stats.avgMs?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unit = if (stats.avgMs != null) "ms" else "",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Perda",
                    value = "${stats.lossPercent}",
                    unit = "%",
                    accent = if (stats.lossPercent > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (uiState.pingSamples.isNotEmpty()) {
            item {
                val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        uiState.pingSamples.reversed().forEachIndexed { idx, sample ->
                            if (idx > 0) {
                                HorizontalDivider(color = dividerColor)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = "#${sample.sequence.toString().padStart(2, '0')}  ${sample.host}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (sample.success && sample.latencyMs != null) {
                                        "${sample.latencyMs} ms"
                                    } else {
                                        sample.error ?: "Falha"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sample.success) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item {
                EmptyDiagPlaceholder(
                    icon = Icons.Default.Speed,
                    title = "Pronto para medir latência",
                    description = "Toque em Iniciar para testar o tempo real de resposta TCP até ${uiState.pingTargetHost}."
                )
            }
        }
    }
}

@Composable
private fun PortsPanel(
    uiState: RouterUiState,
    onStartScan: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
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
                            icon = Icons.Default.Security,
                            accentColor = MaterialTheme.colorScheme.primary,
                            size = 42.dp,
                            iconSize = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Varredura de portas em ${uiState.config.host}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Verifica serviços comuns de administração e rede (SSH, Telnet, DNS, HTTP, HTTPS, RTSP, UPnP).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onStartScan,
                        enabled = !uiState.isScanningPorts,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("port_scan_button")
                    ) {
                        if (uiState.isScanningPorts) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Verificando portas…")
                        } else {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Verificar portas")
                        }
                    }
                }
            }
        }

        if (uiState.portResults.isNotEmpty()) {
            items(uiState.portResults, key = { it.port }) { result ->
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    accentColor = if (result.isOpen) MaterialTheme.colorScheme.secondary else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (result.isOpen) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                        ) {
                            Text(
                                text = result.port.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (result.isOpen) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = result.serviceName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = result.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GlassPillBadge(
                            text = if (result.isOpen) {
                                "Aberta (${result.latencyMs ?: 0} ms)"
                            } else {
                                "Fechada"
                            },
                            color = if (result.isOpen) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        } else if (!uiState.isScanningPorts) {
            item {
                EmptyDiagPlaceholder(
                    icon = Icons.Default.Security,
                    title = "Nenhuma varredura executada",
                    description = "Toque em Verificar portas para inspecionar quais serviços do roteador estão respondendo."
                )
            }
        }
    }
}

@Composable
private fun LanScannerPanel(
    uiState: RouterUiState,
    onToggleScan: () -> Unit,
    onPingDevice: (ip: String, port: Int) -> Unit,
    onOpenDeviceWeb: (url: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedDevice by remember { mutableStateOf<com.example.model.LanDevice?>(null) }

    val prefix = remember(uiState.networkInfo.localIpv4, uiState.config.host) {
        RouterDiagnosticsEngine.deriveSubnetPrefix(
            primaryIp = uiState.networkInfo.localIpv4,
            fallbackIp = uiState.config.host
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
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
                            icon = Icons.Default.Radar,
                            accentColor = MaterialTheme.colorScheme.primary,
                            size = 42.dp,
                            iconSize = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scanner local ($prefix.0/24)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Procura endereços ativos na rede Wi-Fi atual usando conexões TCP e ICMP reais.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (uiState.isScanningLan) {
                        LinearProgressIndicator(
                            progress = { uiState.lanScanProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                        Text(
                            text = "Verificados ${uiState.lanScannedCount}/254 • Encontrados: ${uiState.lanDevices.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onToggleScan,
                        shape = RoundedCornerShape(999.dp),
                        colors = if (uiState.isScanningLan) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("lan_scan_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isScanningLan) Icons.Default.Stop else Icons.Default.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (uiState.isScanningLan) "Parar varredura" else "Escanear rede local")
                    }
                }
            }
        }

        if (uiState.lanDevices.isNotEmpty()) {
            items(uiState.lanDevices, key = { it.ip }, contentType = { "lan_device" }) { device ->
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    accentColor = if (device.isRouter) MaterialTheme.colorScheme.primary else null,
                    onClick = { selectedDevice = device },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lan_device_${device.ip.replace('.', '_')}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        GlassIconBadge(
                            icon = if (device.isRouter) Icons.Default.Router else Icons.Default.Devices,
                            accentColor = if (device.isRouter) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            iconTint = if (device.isRouter) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            size = 42.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.ip,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    device.isRouter -> "Roteador configurado"
                                    device.hostname != null -> device.hostname
                                    device.openPorts.isNotEmpty() -> "Portas: ${device.openPorts.joinToString(", ")}"
                                    else -> "Host ativo"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        GlassPillBadge(
                            text = "${device.latencyMs} ms",
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        } else if (!uiState.isScanningLan) {
            item {
                EmptyDiagPlaceholder(
                    icon = Icons.Default.Radar,
                    title = stringResource(R.string.empty_lan_title),
                    description = stringResource(R.string.empty_lan_hint, prefix)
                )
            }
        }
    }

    selectedDevice?.let { device ->
        val preferredPort = device.openPorts.firstOrNull { it == 80 || it == 443 || it == 8080 } ?: 80
        val webScheme = if (preferredPort == 443) "https" else "http"
        val webUrl = if (preferredPort == 80 || preferredPort == 443) {
            "$webScheme://${device.ip}"
        } else {
            "$webScheme://${device.ip}:$preferredPort"
        }

        AlertDialog(
            onDismissRequest = { selectedDevice = null },
            title = {
                Text(
                    text = device.ip,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = buildString {
                            append(if (device.isRouter) "Roteador principal" else device.hostname ?: "Dispositivo ativo na LAN")
                            append(" • ${device.latencyMs} ms")
                            if (device.openPorts.isNotEmpty()) {
                                append("\nPortas abertas: ${device.openPorts.joinToString(", ")}")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            selectedDevice = null
                            onPingDevice(device.ip, device.openPorts.firstOrNull() ?: 80)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Testar latência (Ping)")
                    }
                    OutlinedButton(
                        onClick = {
                            selectedDevice = null
                            onOpenDeviceWeb(webUrl)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Abrir $webUrl")
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(device.ip))
                            onNotify("IP ${device.ip} copiado")
                            selectedDevice = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Copiar IP")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDevice = null }) {
                    Text("Fechar")
                }
            }
        )
    }
}

@Composable
private fun DnsPanel(
    uiState: RouterUiState,
    onRunCheck: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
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
                            icon = Icons.Default.Dns,
                            accentColor = MaterialTheme.colorScheme.primary,
                            size = 42.dp,
                            iconSize = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Teste de resolução DNS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (uiState.networkInfo.dnsServers.isNotEmpty()) {
                                    "Servidores DNS ativos: ${uiState.networkInfo.dnsServers.joinToString(", ")}"
                                } else {
                                    "Mede o tempo real de consulta DNS do dispositivo para domínios públicos."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onRunCheck,
                        enabled = !uiState.isCheckingDns,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dns_check_button")
                    ) {
                        if (uiState.isCheckingDns) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Consultando DNS…")
                        } else {
                            Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testar DNS agora")
                        }
                    }
                }
            }
        }

        if (uiState.dnsResults.isNotEmpty()) {
            items(uiState.dnsResults, key = { it.domain }) { item ->
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    accentColor = if (!item.success) MaterialTheme.colorScheme.error else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.domain,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (item.success) {
                                    item.resolvedIps.joinToString(", ")
                                } else {
                                    item.error ?: "Falha"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = if (item.success) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        GlassPillBadge(
                            text = item.latencyMs?.let { "$it ms" } ?: "Erro",
                            color = if (item.success) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                }
            }
        } else if (!uiState.isCheckingDns) {
            item {
                EmptyDiagPlaceholder(
                    icon = Icons.Default.Dns,
                    title = "Nenhum teste de DNS realizado",
                    description = "Toque em Testar DNS agora para verificar se o roteador está resolvendo nomes corretamente."
                )
            }
        }
    }
}

@Composable
private fun EmptyDiagPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 24.dp)
    ) {
        GlassIconBadge(
            icon = icon,
            accentColor = MaterialTheme.colorScheme.primary,
            size = 64.dp,
            iconSize = 28.dp
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

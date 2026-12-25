package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.RouterDiagnosticsEngine
import com.example.model.AppUpdateCheckResult
import com.example.model.AutoRefreshInterval
import com.example.model.ConnectionTimeoutOption
import com.example.model.GlassEffectMode
import com.example.model.InAppUpdatePhase
import com.example.model.InAppUpdateState
import com.example.model.RouterConfig
import com.example.model.RouterProfile
import com.example.model.RouterProtocol
import com.example.model.SecurityTip
import com.example.model.ThemeMode
import com.example.model.UpdateCheckStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionTitle
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun formatReleaseDate(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    val ptBr = Locale.forLanguageTag("pt-BR")
    val parsers = listOf(
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        },
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    )
    for (parser in parsers) {
        val parsed = runCatching { parser.parse(iso.trim()) }.getOrNull()
        if (parsed != null) {
            return SimpleDateFormat("dd/MM/yyyy", ptBr).format(parsed)
        }
    }
    return null
}

private fun formatApkSize(bytes: Long?): String? {
    if (bytes == null || bytes <= 0L) return null
    val ptBr = Locale.forLanguageTag("pt-BR")
    return when {
        bytes >= 1024L * 1024L -> String.format(ptBr, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: RouterConfig,
    profiles: List<RouterProfile> = emptyList(),
    activeProfileId: String? = null,
    themeMode: ThemeMode,
    glassEffectMode: GlassEffectMode = GlassEffectMode.FULL,
    autoRefreshInterval: AutoRefreshInterval = AutoRefreshInterval.MANUAL,
    connectionTimeout: ConnectionTimeoutOption = ConnectionTimeoutOption.NORMAL,
    probeHistoryCount: Int = 0,
    hasNotificationPermission: Boolean = false,
    autoCheckUpdates: Boolean = true,
    notifyUpdates: Boolean = true,
    notifyOutages: Boolean = true,
    updateRepoSlug: String = "",
    updateCheckResult: AppUpdateCheckResult = AppUpdateCheckResult(),
    inAppUpdateState: InAppUpdateState = InAppUpdateState(),
    canInstallPackages: Boolean = true,
    onSaveConfig: (RouterConfig) -> Unit,
    onSaveNewProfile: (RouterConfig) -> Unit = {},
    onSelectProfile: (String) -> Unit = {},
    onDeleteProfile: (String) -> Unit = {},
    onResetDefault: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectGlassMode: (GlassEffectMode) -> Unit = {},
    onSelectAutoRefresh: (AutoRefreshInterval) -> Unit = {},
    onSelectTimeout: (ConnectionTimeoutOption) -> Unit = {},
    onClearWebViewCache: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onSetAutoCheckUpdates: (Boolean) -> Unit = {},
    onSetNotifyUpdates: (Boolean) -> Unit = {},
    onSetNotifyOutages: (Boolean) -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onCheckForUpdates: (String) -> Unit = {},
    onOpenAdmin: () -> Unit = {},
    onOpenUrlInApp: (String) -> Unit = {},
    onDownloadApkInApp: (String, String?) -> Unit = { _, _ -> },
    onCancelInAppUpdate: () -> Unit = {},
    onInstallDownloadedUpdate: () -> Unit = {},
    onRequestInstallPermission: () -> Unit = {},
    onBuildReport: () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var name by remember(config.name) { mutableStateOf(config.name) }
    var host by remember(config.host) { mutableStateOf(config.host) }
    var protocol by remember(config.protocol) { mutableStateOf(config.protocol) }
    var portText by remember(config.port) { mutableStateOf(config.port?.toString().orEmpty()) }
    var desktopDefault by remember(config.desktopModeDefault) {
        mutableStateOf(config.desktopModeDefault)
    }
    var repoInput by remember(updateRepoSlug) { mutableStateOf(updateRepoSlug) }

    var hostError by remember { mutableStateOf<String?>(null) }
    var portError by remember { mutableStateOf<String?>(null) }
    var expandedTipIndex by remember { mutableStateOf<Int?>(0) }

    val tips = remember {
        listOf(
            SecurityTip(
                title = "Troque a senha padrão de fábrica",
                summary = "Senhas como admin/admin são o principal risco em redes domésticas.",
                recommendation = "Use uma senha exclusiva para o painel do roteador (192.168.0.1) diferente da senha do Wi-Fi."
            ),
            SecurityTip(
                title = "Ative WPA2-AES ou WPA3",
                summary = "Evite WEP ou WPA/TKIP, pois são fáceis de quebrar.",
                recommendation = "No painel web, vá em Segurança Wireless e selecione WPA2-PSK (AES) ou WPA3-SAE."
            ),
            SecurityTip(
                title = "Desative o WPS",
                summary = "O recurso WPS por PIN possui vulnerabilidades conhecidas.",
                recommendation = "Mantenha o WPS desligado e conecte novos aparelhos digitando a senha normalmente."
            ),
            SecurityTip(
                title = "Atualize o firmware",
                summary = "Fabricantes corrigem falhas de segurança e melhoram estabilidade.",
                recommendation = "Verifique periodicamente a seção Sistema / Atualização no painel do roteador."
            ),
            SecurityTip(
                title = "Separe redes 2,4 GHz e 5 GHz",
                summary = "2,4 GHz alcança mais longe; 5 GHz oferece maior velocidade perto do roteador.",
                recommendation = "Use a rede 5 GHz para TVs, consoles e celulares próximos ao roteador."
            )
        )
    }

    val presets = remember {
        listOf("192.168.0.1", "192.168.1.1", "192.168.15.1", "192.168.100.1", "10.0.0.1")
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Admin Web Panel Card (moved inside Configurações)
            item(key = "admin_panel") {
                SectionTitle(
                    title = stringResource(R.string.nav_web_admin),
                    icon = Icons.Default.Language
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = onOpenAdmin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_admin_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Painel Admin do roteador",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = config.baseUrl,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onOpenAdmin,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_open_admin_button")
                        ) {
                            Text("Abrir", fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Router Profile Card
            item(key = "router_profile") {
                SectionTitle(
                    title = stringResource(R.string.settings_router_profile),
                    icon = Icons.Default.Router
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (profiles.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Perfis salvos (${profiles.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (profiles.size > 1 && activeProfileId != null) {
                                        OutlinedButton(
                                            onClick = { onDeleteProfile(activeProfileId) },
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.testTag("settings_delete_profile_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Remover perfil atual",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Remover")
                                        }
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    profiles.forEach { profile ->
                                        val isSelected = profile.id == activeProfileId
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                if (!isSelected) onSelectProfile(profile.id)
                                            },
                                            label = {
                                                Text(
                                                    text = "${profile.config.name} (${profile.config.host})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            },
                                            modifier = Modifier.testTag("settings_profile_chip_${profile.id}")
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.settings_friendly_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_name_input")
                        )

                        OutlinedTextField(
                            value = host,
                            onValueChange = {
                                host = it
                                hostError = null
                            },
                            label = { Text(stringResource(R.string.settings_ip_label)) },
                            placeholder = { Text("192.168.0.1") },
                            singleLine = true,
                            isError = hostError != null,
                            supportingText = hostError?.let { { Text(it) } },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_host_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.settings_presets),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                presets.forEach { preset ->
                                    FilterChip(
                                        selected = host.trim() == preset,
                                        onClick = {
                                            host = preset
                                            hostError = null
                                        },
                                        label = {
                                            Text(
                                                text = preset,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_protocol_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    RouterProtocol.entries.forEachIndexed { idx, proto ->
                                        SegmentedButton(
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = idx,
                                                count = RouterProtocol.entries.size
                                            ),
                                            onClick = { protocol = proto },
                                            selected = protocol == proto
                                        ) {
                                            Text(proto.label)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = portText,
                                onValueChange = {
                                    if (it.length <= 5 && it.all { ch -> ch.isDigit() }) {
                                        portText = it
                                        portError = null
                                    }
                                },
                                label = { Text("Porta") },
                                placeholder = { Text(protocol.defaultPort.toString()) },
                                singleLine = true,
                                isError = portError != null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                modifier = Modifier
                                    .width(108.dp)
                                    .testTag("settings_port_input")
                            )
                        }
                        if (portError != null) {
                            Text(
                                text = portError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Abrir painel em modo desktop",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Útil para roteadores antigos com menu largo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = desktopDefault,
                                onCheckedChange = { desktopDefault = it },
                                modifier = Modifier.testTag("settings_desktop_switch")
                            )
                        }

                        Button(
                            onClick = {
                                val parsedInput = RouterDiagnosticsEngine.parseEndpointInput(host)
                                if (parsedInput == null) {
                                    hostError = "Informe um endereço IPv4, host ou URL válida (ex.: https://192.168.0.1)"
                                    return@Button
                                }
                                val parsedPort = if (portText.isBlank()) {
                                    parsedInput.port
                                } else {
                                    portText.toIntOrNull()?.takeIf { it in 1..65535 }
                                }
                                if (portText.isNotBlank() && parsedPort == null) {
                                    portError = "Porta inválida (1 a 65535)"
                                    return@Button
                                }
                                val finalProtocol = parsedInput.protocol ?: protocol
                                host = parsedInput.host
                                protocol = finalProtocol
                                portText = parsedPort?.toString().orEmpty()
                                onSaveConfig(
                                    RouterConfig(
                                        name = name.trim().ifBlank { "Technicolor MGA5331CLB" },
                                        host = parsedInput.host,
                                        protocol = finalProtocol,
                                        port = parsedPort,
                                        desktopModeDefault = desktopDefault
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_save_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_save))
                        }

                        OutlinedButton(
                            onClick = {
                                val parsedInput = RouterDiagnosticsEngine.parseEndpointInput(host)
                                if (parsedInput == null) {
                                    hostError = "Informe um endereço IPv4, host ou URL válida (ex.: https://192.168.0.1)"
                                    return@OutlinedButton
                                }
                                val parsedPort = if (portText.isBlank()) {
                                    parsedInput.port
                                } else {
                                    portText.toIntOrNull()?.takeIf { it in 1..65535 }
                                }
                                if (portText.isNotBlank() && parsedPort == null) {
                                    portError = "Porta inválida (1 a 65535)"
                                    return@OutlinedButton
                                }
                                val finalProtocol = parsedInput.protocol ?: protocol
                                onSaveNewProfile(
                                    RouterConfig(
                                        name = name.trim().ifBlank { "Roteador ${parsedInput.host}" },
                                        host = parsedInput.host,
                                        protocol = finalProtocol,
                                        port = parsedPort,
                                        desktopModeDefault = desktopDefault
                                    )
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_save_new_profile_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Salvar como novo perfil")
                        }

                        OutlinedButton(
                            onClick = {
                                name = "Technicolor MGA5331CLB"
                                host = RouterConfig.DEFAULT_ROUTER_IP
                                protocol = RouterProtocol.HTTPS
                                portText = ""
                                desktopDefault = false
                                hostError = null
                                portError = null
                                onResetDefault()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_reset_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_reset_default))
                        }
                    }
                }
            }

            // Advanced App & Connection Controls Card
            item(key = "advanced_controls") {
                SectionTitle(
                    title = "Controles avançados",
                    icon = Icons.Default.Tune
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Atualização automática do status",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pausa automaticamente quando o app está em segundo plano.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                AutoRefreshInterval.entries.forEachIndexed { idx, interval ->
                                    SegmentedButton(
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = AutoRefreshInterval.entries.size
                                        ),
                                        onClick = { onSelectAutoRefresh(interval) },
                                        selected = autoRefreshInterval == interval,
                                        modifier = Modifier.testTag("settings_refresh_${interval.name.lowercase()}")
                                    ) {
                                        Text(interval.label, maxLines = 1)
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Tempo limite de conexão (timeout)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Aumente para 5s ou 8s se o painel do roteador demorar a responder.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ConnectionTimeoutOption.entries.forEachIndexed { idx, opt ->
                                    SegmentedButton(
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = ConnectionTimeoutOption.entries.size
                                        ),
                                        onClick = { onSelectTimeout(opt) },
                                        selected = connectionTimeout == opt,
                                        modifier = Modifier.testTag("settings_timeout_${opt.name.lowercase()}")
                                    ) {
                                        Text(opt.label, maxLines = 1)
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        OutlinedButton(
                            onClick = onClearWebViewCache,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_clear_webview_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Limpar cache e cookies do painel")
                        }

                        if (probeHistoryCount > 0) {
                            OutlinedButton(
                                onClick = onClearHistory,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_clear_history_button")
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Limpar histórico de quedas ($probeHistoryCount)")
                            }
                        }
                    }
                }
            }

            // Appearance Card
            item(key = "appearance") {
                SectionTitle(
                    title = stringResource(R.string.settings_appearance),
                    icon = Icons.Default.Palette
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = ThemeMode.entries.size
                                    ),
                                    onClick = { onSelectTheme(mode) },
                                    selected = themeMode == mode,
                                    modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                                ) {
                                    Text(mode.label, maxLines = 1)
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Efeito Liquid Glass",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Use \"Leve\" para economizar bateria e ganhar fluidez em celulares mais simples.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                GlassEffectMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = GlassEffectMode.entries.size
                                        ),
                                        onClick = { onSelectGlassMode(mode) },
                                        selected = glassEffectMode == mode,
                                        modifier = Modifier.testTag("glass_mode_${mode.name.lowercase()}")
                                    ) {
                                        Text(mode.label, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Notifications Card
            item(key = "notifications") {
                SectionTitle(
                    title = "Notificações",
                    icon = Icons.Default.Notifications
                )
                Spacer(modifier = Modifier.height(8.dp))
                val notifAccent = if (hasNotificationPermission) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.tertiary
                }
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    accentColor = notifAccent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(notifAccent.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = if (hasNotificationPermission) {
                                        Icons.Default.NotificationsActive
                                    } else {
                                        Icons.Default.NotificationsOff
                                    },
                                    contentDescription = null,
                                    tint = notifAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Alertas do aplicativo",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hasNotificationPermission) {
                                        "Pronto para avisar quedas, retorno e novas versões."
                                    } else {
                                        "Permita as notificações para receber alertas em segundo plano."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = notifAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, notifAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = if (hasNotificationPermission) "Permitidas" else "Desativadas",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = notifAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (!hasNotificationPermission) {
                            Button(
                                onClick = onRequestNotificationPermission,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_request_notifications_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Permitir notificações")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOpenNotificationSettings,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_open_notification_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Configurações do sistema")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Novas versões no GitHub",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Notifica quando houver APK mais recente disponível.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notifyUpdates,
                                onCheckedChange = onSetNotifyUpdates,
                                modifier = Modifier.testTag("settings_notify_updates_switch")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Quedas e retorno do roteador",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Avisa quando ${config.host} ficar inacessível ou voltar.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notifyOutages,
                                onCheckedChange = onSetNotifyOutages,
                                modifier = Modifier.testTag("settings_notify_outages_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        OutlinedButton(
                            onClick = onSendTestNotification,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_test_notification_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Enviar notificação de teste")
                        }
                    }
                }
            }

            // App Updates Card
            item(key = "app_updates") {
                SectionTitle(
                    title = stringResource(R.string.settings_updates_title),
                    icon = Icons.Default.SystemUpdate
                )
                Spacer(modifier = Modifier.height(8.dp))
                val isChecking = updateCheckResult.status == UpdateCheckStatus.CHECKING
                val (statusBadgeLabel, statusAccent, statusIcon) = when (updateCheckResult.status) {
                    UpdateCheckStatus.UP_TO_DATE ->
                        Triple("Atualizado", MaterialTheme.colorScheme.secondary, Icons.Default.CheckCircle)
                    UpdateCheckStatus.UPDATE_AVAILABLE ->
                        Triple("Nova versão", MaterialTheme.colorScheme.primary, Icons.Default.SystemUpdate)
                    UpdateCheckStatus.CHECKING ->
                        Triple("Verificando", MaterialTheme.colorScheme.primary, Icons.Default.SystemUpdate)
                    UpdateCheckStatus.NO_RELEASES ->
                        Triple("Sem release", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Info)
                    UpdateCheckStatus.NOT_CONFIGURED ->
                        Triple("Pendente", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Info)
                    UpdateCheckStatus.ERROR ->
                        Triple("Erro", MaterialTheme.colorScheme.error, Icons.Default.ErrorOutline)
                    UpdateCheckStatus.IDLE ->
                        Triple("Não verificado", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Info)
                }

                val cardAccent = when (updateCheckResult.status) {
                    UpdateCheckStatus.UPDATE_AVAILABLE,
                    UpdateCheckStatus.UP_TO_DATE,
                    UpdateCheckStatus.ERROR -> statusAccent
                    else -> MaterialTheme.colorScheme.primary
                }

                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    accentColor = cardAccent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Version comparison header + status pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Text(
                                    text = "Versão do aplicativo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val latestVer = updateCheckResult.latestVersion
                                    if (updateCheckResult.status == UpdateCheckStatus.UPDATE_AVAILABLE &&
                                        !latestVer.isNullOrBlank()
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = latestVer,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "Build ${BuildConfig.VERSION_CODE}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(statusAccent)
                                    )
                                    Text(
                                        text = statusBadgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusAccent
                                    )
                                }
                            }
                        }

                        if (updateCheckResult.checkedAtMillis > 0L) {
                            val checkedLabel = remember(updateCheckResult.checkedAtMillis) {
                                SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR"))
                                    .format(Date(updateCheckResult.checkedAtMillis))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Última verificação: $checkedLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Verificar automaticamente",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Busca novas releases ao abrir o app (a cada 6 horas).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoCheckUpdates,
                                onCheckedChange = onSetAutoCheckUpdates,
                                modifier = Modifier.testTag("settings_auto_check_updates_switch")
                            )
                        }

                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            label = { Text(stringResource(R.string.settings_update_repo_label)) },
                            placeholder = { Text("robsonsilvadosanjos/Technicolor-MGA5331CLB") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            supportingText = {
                                Text("Consulta as releases públicas no GitHub para baixar o APK mais recente.")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_repo_input")
                        )

                        Button(
                            onClick = { onCheckForUpdates(repoInput) },
                            enabled = !isChecking,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_check_updates_button")
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_checking_updates))
                            } else {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verificar atualizações")
                            }
                        }

                        if (updateCheckResult.status != UpdateCheckStatus.IDLE &&
                            updateCheckResult.status != UpdateCheckStatus.CHECKING &&
                            updateCheckResult.message.isNotBlank()
                        ) {
                            val publishedLabel = remember(updateCheckResult.publishedAt) {
                                formatReleaseDate(updateCheckResult.publishedAt)
                            }
                            val apkSizeLabel = remember(updateCheckResult.apkSizeBytes) {
                                formatApkSize(updateCheckResult.apkSizeBytes)
                            }

                            GlassCard(
                                shape = RoundedCornerShape(16.dp),
                                accentColor = statusAccent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = statusIcon,
                                            contentDescription = null,
                                            tint = statusAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = updateCheckResult.message,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (!updateCheckResult.releaseTitle.isNullOrBlank()) {
                                                Text(
                                                    text = updateCheckResult.releaseTitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    if (publishedLabel != null || !updateCheckResult.apkFileName.isNullOrBlank()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (publishedLabel != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                                ) {
                                                    Text(
                                                        text = "Publicada em $publishedLabel",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            val apkName = updateCheckResult.apkFileName
                                            if (!apkName.isNullOrBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                                ) {
                                                    val text = if (apkSizeLabel != null) {
                                                        "$apkName • $apkSizeLabel"
                                                    } else {
                                                        apkName
                                                    }
                                                    Text(
                                                        text = text,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (!updateCheckResult.releaseNotes.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = updateCheckResult.releaseNotes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }

                                    val apkUrl = updateCheckResult.apkDownloadUrl
                                    if (updateCheckResult.status == UpdateCheckStatus.UPDATE_AVAILABLE &&
                                        !apkUrl.isNullOrBlank() &&
                                        apkUrl.startsWith("https://")
                                    ) {
                                        when (inAppUpdateState.phase) {
                                            InAppUpdatePhase.DOWNLOADING -> {
                                                val pct = (inAppUpdateState.progress * 100).toInt().coerceIn(0, 100)
                                                val downloadedLabel = formatApkSize(inAppUpdateState.downloadedBytes) ?: "0 KB"
                                                val totalLabel = formatApkSize(inAppUpdateState.totalBytes)
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(
                                                            text = if (inAppUpdateState.totalBytes > 0L && totalLabel != null) {
                                                                "Baixando: $downloadedLabel / $totalLabel"
                                                            } else {
                                                                "Baixando: $downloadedLabel"
                                                            },
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (inAppUpdateState.totalBytes > 0L) {
                                                            Text(
                                                                text = "$pct%",
                                                                style = MaterialTheme.typography.labelMedium.copy(
                                                                    fontFamily = JetBrainsMonoFontFamily,
                                                                    fontWeight = FontWeight.Bold
                                                                ),
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                    if (inAppUpdateState.totalBytes > 0L) {
                                                        LinearProgressIndicator(
                                                            progress = { inAppUpdateState.progress.coerceIn(0f, 1f) },
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(8.dp)
                                                                .clip(RoundedCornerShape(999.dp))
                                                        )
                                                    } else {
                                                        LinearProgressIndicator(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(8.dp)
                                                                .clip(RoundedCornerShape(999.dp))
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = onCancelInAppUpdate,
                                                        shape = RoundedCornerShape(999.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(48.dp)
                                                            .testTag("settings_cancel_update_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("Cancelar download")
                                                    }
                                                }
                                            }
                                            InAppUpdatePhase.VERIFYING -> {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(20.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Text(
                                                        text = "Verificando integridade do APK…",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            InAppUpdatePhase.READY_TO_INSTALL -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (!canInstallPackages) {
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                                                            border = BorderStroke(
                                                                1.dp,
                                                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                                                            ),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text(
                                                                text = "Permita \"Instalar apps desconhecidos\" para concluir a atualização dentro do app.",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                modifier = Modifier.padding(10.dp)
                                                            )
                                                        }
                                                        Button(
                                                            onClick = onRequestInstallPermission,
                                                            shape = RoundedCornerShape(999.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(48.dp)
                                                                .testTag("settings_allow_install_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Settings,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text("Permitir instalação")
                                                        }
                                                    } else {
                                                        Button(
                                                            onClick = onInstallDownloadedUpdate,
                                                            shape = RoundedCornerShape(999.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(48.dp)
                                                                .testTag("settings_install_update_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.InstallMobile,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text("Instalar atualização agora")
                                                        }
                                                    }
                                                }
                                            }
                                            InAppUpdatePhase.ERROR,
                                            InAppUpdatePhase.IDLE -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (inAppUpdateState.phase == InAppUpdatePhase.ERROR &&
                                                        !inAppUpdateState.errorMessage.isNullOrBlank()
                                                    ) {
                                                        Text(
                                                            text = inAppUpdateState.errorMessage,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                    Button(
                                                        onClick = {
                                                            onDownloadApkInApp(apkUrl, updateCheckResult.apkFileName)
                                                        },
                                                        shape = RoundedCornerShape(999.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(48.dp)
                                                            .testTag("settings_download_apk_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Download,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            when {
                                                                inAppUpdateState.phase == InAppUpdatePhase.ERROR -> "Tentar atualizar novamente"
                                                                apkSizeLabel != null -> "Atualizar no app ($apkSizeLabel)"
                                                                else -> "Atualizar no app"
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val releaseUrl = updateCheckResult.releaseUrl
                                    if (!releaseUrl.isNullOrBlank() && releaseUrl.startsWith("https://")) {
                                        OutlinedButton(
                                            onClick = { onOpenUrlInApp(releaseUrl) },
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("settings_open_release_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Abrir no app (GitHub)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Share Diagnostics Report
            item(key = "share_report") {
                OutlinedButton(
                    onClick = {
                        val report = onBuildReport()
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Diagnóstico do Roteador ${config.host}")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(sendIntent, "Compartilhar diagnóstico")
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_share_report_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_share_report))
                }
            }

            // Security Tips
            item(key = "security_tips") {
                SectionTitle(
                    title = stringResource(R.string.settings_security_tips),
                    icon = Icons.Default.Shield
                )
                Spacer(modifier = Modifier.height(8.dp))
                val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        tips.forEachIndexed { idx, tip ->
                            if (idx > 0) {
                                HorizontalDivider(color = dividerColor)
                            }
                            val expanded = expandedTipIndex == idx
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedTipIndex = if (expanded) null else idx
                                    }
                                    .padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = tip.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Icon(
                                        imageVector = if (expanded) {
                                            Icons.Default.ExpandLess
                                        } else {
                                            Icons.Default.ExpandMore
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 8.dp)
                                    ) {
                                        Text(
                                            text = tip.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = tip.recommendation,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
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
}

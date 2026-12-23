package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.RouterDiagnosticsEngine
import com.example.model.AppUpdateCheckResult
import com.example.model.RouterConfig
import com.example.model.RouterProtocol
import com.example.model.SecurityTip
import com.example.model.ThemeMode
import com.example.model.UpdateCheckStatus
import com.example.ui.components.SectionTitle
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: RouterConfig,
    themeMode: ThemeMode,
    updateRepoSlug: String = "",
    updateCheckResult: AppUpdateCheckResult = AppUpdateCheckResult(),
    onSaveConfig: (RouterConfig) -> Unit,
    onResetDefault: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onCheckForUpdates: (String) -> Unit = {},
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
            // Router Profile Card
            item(key = "router_profile") {
                SectionTitle(
                    title = stringResource(R.string.settings_router_profile),
                    icon = Icons.Default.Router
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                name = "Technicolor MGA5331CLB"
                                host = RouterConfig.DEFAULT_ROUTER_IP
                                protocol = RouterProtocol.HTTPS
                                portText = ""
                                desktopDefault = false
                                hostError = null
                                portError = null
                                onResetDefault()
                            },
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

            // Appearance Card
            item(key = "appearance") {
                SectionTitle(
                    title = stringResource(R.string.settings_appearance),
                    icon = Icons.Default.Palette
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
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
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = "Versão instalada",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (updateCheckResult.checkedAtMillis > 0L) {
                                val checkedLabel = remember(updateCheckResult.checkedAtMillis) {
                                    SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))
                                        .format(Date(updateCheckResult.checkedAtMillis))
                                }
                                Text(
                                    text = "Verificado: $checkedLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            label = { Text(stringResource(R.string.settings_update_repo_label)) },
                            placeholder = { Text("robsonsilvadosanjos/Technicolor-MGA5331CLB") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            supportingText = {
                                Text("Consulta as releases públicas no GitHub para avisar quando houver nova versão.")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_repo_input")
                        )

                        val isChecking = updateCheckResult.status == UpdateCheckStatus.CHECKING
                        Button(
                            onClick = { onCheckForUpdates(repoInput) },
                            enabled = !isChecking,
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
                                Text(stringResource(R.string.settings_check_updates))
                            }
                        }

                        if (updateCheckResult.status != UpdateCheckStatus.IDLE &&
                            updateCheckResult.status != UpdateCheckStatus.CHECKING &&
                            updateCheckResult.message.isNotBlank()
                        ) {
                            val (containerColor, contentColor, icon) = when (updateCheckResult.status) {
                                UpdateCheckStatus.UP_TO_DATE -> Triple(
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                    Icons.Default.CheckCircle
                                )
                                UpdateCheckStatus.UPDATE_AVAILABLE -> Triple(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                    Icons.Default.SystemUpdate
                                )
                                UpdateCheckStatus.NOT_CONFIGURED,
                                UpdateCheckStatus.NO_RELEASES -> Triple(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    MaterialTheme.colorScheme.onSurface,
                                    Icons.Default.Info
                                )
                                else -> Triple(
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                    Icons.Default.ErrorOutline
                                )
                            }

                            Surface(
                                color = containerColor,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = contentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = updateCheckResult.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = contentColor
                                            )
                                            if (!updateCheckResult.releaseNotes.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = updateCheckResult.releaseNotes,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = contentColor.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                    }

                                    val releaseUrl = updateCheckResult.releaseUrl
                                    if (updateCheckResult.status == UpdateCheckStatus.UPDATE_AVAILABLE &&
                                        !releaseUrl.isNullOrBlank()
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl))
                                                runCatching { context.startActivity(intent) }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("settings_open_release_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.settings_open_release))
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
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        tips.forEachIndexed { idx, tip ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

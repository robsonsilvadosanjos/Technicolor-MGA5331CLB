package com.example.ui.screens

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RouterWifiApiClient
import com.example.model.RouterUiState
import com.example.model.WifiBand
import com.example.model.WifiSecurityMode
import com.example.ui.components.SectionTitle
import com.example.ui.components.WifiQrCodeDialog
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiConfigScreen(
    uiState: RouterUiState,
    onUpdateAdminUsername: (String) -> Unit,
    onUpdateAdminPassword: (String) -> Unit,
    onDetectGateway: () -> Unit,
    onReadFromGateway: () -> Unit,
    onUpdateBand: (WifiBand) -> Unit,
    onUpdateSsid: (String) -> Unit,
    onUpdateWifiPassword: (String) -> Unit,
    onUpdateSecurityMode: (WifiSecurityMode) -> Unit,
    onUpdateChannel: (String) -> Unit,
    onUpdateHidden: (Boolean) -> Unit,
    onUpdateReadEndpoint: (String) -> Unit,
    onUpdateWriteEndpoint: (String) -> Unit,
    onUpdateHttpMethod: (String) -> Unit,
    onUpdateUseJsonBody: (Boolean) -> Unit,
    onGeneratePassword: () -> Unit,
    onApplyToGateway: () -> Unit,
    onOpenInWebAdmin: () -> Unit,
    onPermissionUpdated: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val config = uiState.config
    val wifiState = uiState.wifiConfigState
    val liveWifi = uiState.networkInfo.wifiDetails
    val profile = wifiState.gatewayProfile

    var showAdminPassword by remember { mutableStateOf(false) }
    var showWifiPassword by remember { mutableStateOf(false) }
    var showSecurityMenu by remember { mutableStateOf(false) }
    var showChannelMenu by remember { mutableStateOf(false) }
    var showAdvancedEndpoints by remember { mutableStateOf(false) }
    var showConfirmApplyDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionUpdated()
    }

    val ssidBytes = remember(wifiState.ssid) { wifiState.ssid.toByteArray(Charsets.UTF_8).size }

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
            // 1. Live Wi-Fi snapshot from Android
            item {
                SectionTitle(
                    title = "Rede conectada agora",
                    icon = Icons.Default.Wifi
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = liveWifi?.ssid ?: "SSID indisponível sem permissão",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = listOfNotNull(
                                    liveWifi?.bandLabel,
                                    liveWifi?.wifiStandard,
                                    liveWifi?.signalPercent?.let { "Sinal $it%" }
                                ).joinToString(" • ")
                                Text(
                                    text = subtitle.ifBlank { "Gateway configurado: ${config.host}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!liveWifi?.ssid.isNullOrBlank()) {
                                TextButton(
                                    onClick = {
                                        onUpdateSsid(liveWifi.ssid)
                                        onNotify("SSID atual preenchido")
                                    }
                                ) {
                                    Text("Usar")
                                }
                            }
                        }

                        if (liveWifi?.ssid == null && liveWifi?.locationPermissionGranted == false) {
                            OutlinedButton(
                                onClick = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_screen_request_ssid_button")
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.btn_read_ssid))
                            }
                        }
                    }
                }
            }

            // 2. Gateway Authentication & Detection Card
            item {
                SectionTitle(
                    title = "Autenticação no gateway (${config.host})",
                    icon = Icons.Default.AdminPanelSettings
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
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = profile.vendorLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (profile.reachable) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = if (profile.statusMessage.isNotBlank()) {
                                        profile.statusMessage
                                    } else {
                                        "Detecte o modelo e informe o acesso admin para ler/alterar via ${config.baseUrl}."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onDetectGateway,
                                enabled = !wifiState.isDetecting,
                                modifier = Modifier.testTag("wifi_detect_gateway_button")
                            ) {
                                if (wifiState.isDetecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Detectar")
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = wifiState.adminUsername,
                                onValueChange = onUpdateAdminUsername,
                                label = { Text("Usuário admin") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wifi_admin_user_input")
                            )
                            OutlinedTextField(
                                value = wifiState.adminPassword,
                                onValueChange = onUpdateAdminPassword,
                                label = { Text("Senha admin") },
                                singleLine = true,
                                visualTransformation = if (showAdminPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showAdminPassword = !showAdminPassword }) {
                                        Icon(
                                            imageVector = if (showAdminPassword) {
                                                Icons.Default.VisibilityOff
                                            } else {
                                                Icons.Default.Visibility
                                            },
                                            contentDescription = "Mostrar ou ocultar senha de administrador"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("wifi_admin_password_input")
                            )
                        }

                        Text(
                            text = "As credenciais são mantidas apenas em memória durante a sessão e enviadas diretamente para ${config.baseUrl}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedButton(
                            onClick = onReadFromGateway,
                            enabled = !wifiState.isReading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wifi_read_router_button")
                        ) {
                            if (wifiState.isReading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Consultando ${config.host}…")
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ler SSID e senha de ${config.host}")
                            }
                        }

                        if (wifiState.lastReadMessage != null) {
                            FeedbackBanner(
                                success = wifiState.lastReadSuccess == true,
                                message = wifiState.lastReadMessage,
                                showWebFallback = wifiState.lastReadSuccess != true,
                                onOpenWebAdmin = onOpenInWebAdmin
                            )
                        }
                    }
                }
            }

            // 3. SSID & Security Password Editor Card
            item {
                SectionTitle(
                    title = stringResource(R.string.wifi_config_title),
                    icon = Icons.Default.Password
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
                        // Band selector
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            WifiBand.entries.forEachIndexed { idx, band ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = WifiBand.entries.size
                                    ),
                                    onClick = { onUpdateBand(band) },
                                    selected = wifiState.selectedBand == band,
                                    modifier = Modifier.testTag("wifi_band_${band.name.lowercase()}")
                                ) {
                                    Text(band.label)
                                }
                            }
                        }

                        // SSID input
                        OutlinedTextField(
                            value = wifiState.ssid,
                            onValueChange = {
                                onUpdateSsid(it)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.wifi_ssid_label)) },
                            placeholder = { Text("Ex.: MinhaCasa_5G") },
                            singleLine = true,
                            supportingText = {
                                Text(
                                    text = "$ssidBytes / 32 bytes",
                                    color = if (ssidBytes > 32) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            isError = ssidBytes > 32,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wifi_ssid_input")
                        )

                        // Security Mode Dropdown
                        ExposedDropdownMenuBox(
                            expanded = showSecurityMenu,
                            onExpandedChange = { showSecurityMenu = it }
                        ) {
                            OutlinedTextField(
                                value = wifiState.securityMode.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.wifi_security_label)) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = showSecurityMenu)
                                },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("wifi_security_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = showSecurityMenu,
                                onDismissRequest = { showSecurityMenu = false }
                            ) {
                                WifiSecurityMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        onClick = {
                                            onUpdateSecurityMode(mode)
                                            showSecurityMenu = false
                                            validationError = null
                                        }
                                    )
                                }
                            }
                        }

                        // Wi-Fi Password input
                        if (wifiState.securityMode != WifiSecurityMode.OPEN) {
                            OutlinedTextField(
                                value = wifiState.wifiPassword,
                                onValueChange = {
                                    onUpdateWifiPassword(it)
                                    validationError = null
                                },
                                label = { Text(stringResource(R.string.wifi_password_label)) },
                                placeholder = { Text("Mínimo de 8 caracteres") },
                                singleLine = true,
                                visualTransformation = if (showWifiPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                supportingText = {
                                    Text("${wifiState.wifiPassword.length} / 63 caracteres")
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (wifiState.wifiPassword.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(wifiState.wifiPassword))
                                                    onNotify("Senha Wi-Fi copiada")
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ContentCopy,
                                                    contentDescription = "Copiar senha Wi-Fi",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = { showWifiPassword = !showWifiPassword }) {
                                            Icon(
                                                imageVector = if (showWifiPassword) {
                                                    Icons.Default.VisibilityOff
                                                } else {
                                                    Icons.Default.Visibility
                                                },
                                                contentDescription = "Mostrar ou ocultar senha Wi-Fi"
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_password_input")
                            )

                            OutlinedButton(
                                onClick = {
                                    onGeneratePassword()
                                    showWifiPassword = true
                                    validationError = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("wifi_generate_password_button")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.wifi_generate_password))
                            }
                        }

                        // Channel selector
                        ExposedDropdownMenuBox(
                            expanded = showChannelMenu,
                            onExpandedChange = { showChannelMenu = it }
                        ) {
                            OutlinedTextField(
                                value = wifiState.channel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.wifi_channel_label)) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = showChannelMenu)
                                },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("wifi_channel_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = showChannelMenu,
                                onDismissRequest = { showChannelMenu = false }
                            ) {
                                wifiState.selectedBand.channels.forEach { ch ->
                                    DropdownMenuItem(
                                        text = { Text(if (ch == "Automático") ch else "Canal $ch") },
                                        onClick = {
                                            onUpdateChannel(ch)
                                            showChannelMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // Hide SSID toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.wifi_hidden_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "A rede não aparecerá na lista pública de Wi-Fi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = wifiState.hiddenSsid,
                                onCheckedChange = onUpdateHidden,
                                modifier = Modifier.testTag("wifi_hidden_switch")
                            )
                        }

                        // Expandable advanced endpoint customization
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showAdvancedEndpoints = !showAdvancedEndpoints }
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Endpoint HTTP avançado",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showAdvancedEndpoints) {
                                            Icons.Default.ExpandLess
                                        } else {
                                            Icons.Default.ExpandMore
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AnimatedVisibility(visible = showAdvancedEndpoints) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = wifiState.readEndpointPath,
                                            onValueChange = onUpdateReadEndpoint,
                                            label = { Text("Caminho leitura (GET)") },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = wifiState.writeEndpointPath,
                                            onValueChange = onUpdateWriteEndpoint,
                                            label = { Text("Caminho gravação") },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                            listOf("POST", "GET").forEachIndexed { idx, method ->
                                                SegmentedButton(
                                                    shape = SegmentedButtonDefaults.itemShape(idx, 2),
                                                    onClick = { onUpdateHttpMethod(method) },
                                                    selected = wifiState.httpMethod == method
                                                ) {
                                                    Text(method)
                                                }
                                            }
                                        }
                                        if (wifiState.httpMethod == "POST") {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "Enviar corpo como JSON",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                Switch(
                                                    checked = wifiState.useJsonBody,
                                                    onCheckedChange = onUpdateUseJsonBody
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (validationError != null) {
                            Text(
                                text = validationError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        // Primary Apply button
                        Button(
                            onClick = {
                                val error = RouterWifiApiClient.validateSsidAndPassword(
                                    ssid = wifiState.ssid,
                                    password = wifiState.wifiPassword,
                                    security = wifiState.securityMode
                                )
                                if (error != null) {
                                    validationError = error
                                } else {
                                    validationError = null
                                    showConfirmApplyDialog = true
                                }
                            },
                            enabled = !wifiState.isApplying,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("wifi_apply_button")
                        ) {
                            if (wifiState.isApplying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Enviando para ${config.host}…")
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Aplicar em ${config.host}",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        wifiState.lastApplyResponse?.let { resp ->
                            FeedbackBanner(
                                success = resp.success,
                                message = resp.message,
                                showWebFallback = resp.needsWebFallback,
                                onOpenWebAdmin = onOpenInWebAdmin
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val ssidToShare = wifiState.ssid.ifBlank { liveWifi?.ssid.orEmpty() }
                                if (ssidToShare.isBlank()) {
                                    onNotify("Preencha o nome da rede (SSID) para gerar o QR Code")
                                } else {
                                    showQrDialog = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wifi_show_qr_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Compartilhar via QR Code")
                        }

                        OutlinedButton(
                            onClick = onOpenInWebAdmin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wifi_open_web_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.wifi_open_in_web_admin))
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showConfirmApplyDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmApplyDialog = false },
            title = { Text(stringResource(R.string.wifi_confirm_apply_title)) },
            text = {
                Text(
                    text = stringResource(R.string.wifi_confirm_apply_msg, config.host) +
                        "\n\nSSID: ${wifiState.ssid}\nSegurança: ${wifiState.securityMode.label}" +
                        "\nBanda: ${wifiState.selectedBand.label}",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmApplyDialog = false
                        onApplyToGateway()
                    },
                    modifier = Modifier.testTag("wifi_confirm_apply_button")
                ) {
                    Text("Confirmar envio")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmApplyDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showQrDialog) {
        val qrSsid = wifiState.ssid.ifBlank { liveWifi?.ssid.orEmpty() }
        WifiQrCodeDialog(
            ssid = qrSsid,
            password = wifiState.wifiPassword,
            security = wifiState.securityMode,
            hidden = wifiState.hiddenSsid,
            onShareText = {
                val shareText = buildString {
                    appendLine("Rede Wi-Fi: $qrSsid")
                    appendLine("Segurança: ${wifiState.securityMode.label}")
                    if (wifiState.securityMode != WifiSecurityMode.OPEN && wifiState.wifiPassword.isNotEmpty()) {
                        appendLine("Senha: ${wifiState.wifiPassword}")
                    }
                }.trim()
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Acesso Wi-Fi - $qrSsid")
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(sendIntent, "Compartilhar Wi-Fi"))
                }
            },
            onDismiss = { showQrDialog = false }
        )
    }
}

@Composable
private fun FeedbackBanner(
    success: Boolean,
    message: String,
    showWebFallback: Boolean,
    onOpenWebAdmin: () -> Unit
) {
    Surface(
        color = if (success) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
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
                    imageVector = if (success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (success) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (success) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (showWebFallback) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onOpenWebAdmin) {
                        Text(
                            text = stringResource(R.string.wifi_open_in_web_admin),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

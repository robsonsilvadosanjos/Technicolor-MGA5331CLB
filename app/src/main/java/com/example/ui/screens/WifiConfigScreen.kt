package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RouterUiState
import com.example.model.WifiGatewayAuthType
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.GlassPillBadge
import com.example.ui.components.SectionTitle
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiConfigScreen(
    uiState: RouterUiState,
    onUpdateAdminUsername: (String) -> Unit,
    onUpdateAdminPassword: (String) -> Unit,
    onToggleRememberCredentials: (Boolean) -> Unit = {},
    onUpdateLoginEndpoint: (String) -> Unit = {},
    onUpdateReadEndpoint: (String) -> Unit = {},
    onDetectGateway: () -> Unit,
    onLoginToGateway: () -> Unit = {},
    onLogoutGateway: () -> Unit = {},
    onReadFromGateway: () -> Unit,
    onOpenInWebAdmin: () -> Unit,
    onPermissionUpdated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = uiState.config
    val wifiState = uiState.wifiConfigState
    val liveWifi = uiState.networkInfo.wifiDetails
    val profile = wifiState.gatewayProfile

    var showAdminPassword by remember { mutableStateOf(false) }
    var showAdvancedEndpoints by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionUpdated()
    }

    val fieldShape = RoundedCornerShape(14.dp)
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Live Wi-Fi snapshot from Android
            item {
                SectionTitle(
                    title = "Rede conectada agora",
                    icon = Icons.Default.Wifi
                )
                Spacer(modifier = Modifier.height(8.dp))
                val wifiConnected = !liveWifi?.ssid.isNullOrBlank()
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    accentColor = if (wifiConnected) MaterialTheme.colorScheme.primary else null,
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
                            GlassIconBadge(
                                icon = Icons.Default.Wifi,
                                accentColor = if (wifiConnected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                iconTint = if (wifiConnected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 44.dp,
                                iconSize = 22.dp
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = liveWifi?.ssid ?: "SSID indisponível sem permissão",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Gateway: ${config.host}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val metaChips = buildList {
                            liveWifi?.bandLabel?.let { add(it) }
                            liveWifi?.channel?.let { add("Canal $it") }
                            liveWifi?.wifiStandard?.let { add(it) }
                            liveWifi?.signalPercent?.let { add("Sinal $it%") }
                        }
                        if (metaChips.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                metaChips.forEach { label ->
                                    MetadataPill(
                                        text = label,
                                        color = MaterialTheme.colorScheme.primary
                                    )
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
                                shape = pillShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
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
                val authAccent = when {
                    wifiState.isAuthenticated -> MaterialTheme.colorScheme.secondary
                    profile.reachable -> MaterialTheme.colorScheme.primary
                    else -> null
                }
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    accentColor = authAccent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Header row: glowing icon, vendor info, status pill, and Detect pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val badgeColor = when {
                                wifiState.isAuthenticated -> MaterialTheme.colorScheme.secondary
                                profile.reachable -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            }
                            GlassIconBadge(
                                icon = if (wifiState.isAuthenticated) {
                                    Icons.Default.LockOpen
                                } else {
                                    Icons.Default.AdminPanelSettings
                                },
                                accentColor = badgeColor,
                                iconTint = if (wifiState.isAuthenticated || profile.reachable) {
                                    badgeColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 44.dp,
                                iconSize = 22.dp
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = profile.vendorLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    when {
                                        wifiState.isAuthenticated -> StatusPill(
                                            text = "Autenticado",
                                            color = MaterialTheme.colorScheme.secondary,
                                            icon = Icons.Default.CheckCircle
                                        )
                                        profile.reachable -> StatusPill(
                                            text = if (profile.authType != WifiGatewayAuthType.UNKNOWN) {
                                                profile.authType.label
                                            } else {
                                                "Online"
                                            },
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        else -> StatusPill(
                                            text = "Offline",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onDetectGateway,
                                enabled = !wifiState.isDetecting,
                                shape = pillShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("wifi_detect_gateway_button")
                            ) {
                                if (wifiState.isDetecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Router,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Detectar")
                                }
                            }
                        }

                        Text(
                            text = if (profile.statusMessage.isNotBlank()) {
                                profile.statusMessage
                            } else {
                                "Detecte o roteador e faça login em ${config.baseUrl} para consultar ou gerenciar o acesso."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Active session bar with cookie count & logout button
                        AnimatedVisibility(visible = wifiState.isAuthenticated) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Sessão ativa",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            val cookieLabel = when (wifiState.sessionCookieCount) {
                                                0 -> "Autenticação HTTP ativa"
                                                1 -> "1 cookie de sessão salvo"
                                                else -> "${wifiState.sessionCookieCount} cookies de sessão salvos"
                                            }
                                            Text(
                                                text = cookieLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = onLogoutGateway,
                                        shape = pillShape,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("wifi_logout_gateway_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Sair")
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // Full-width stacked credential inputs
                        OutlinedTextField(
                            value = wifiState.adminUsername,
                            onValueChange = onUpdateAdminUsername,
                            label = { Text("Usuário admin") },
                            placeholder = { Text("admin") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wifi_admin_user_input")
                        )

                        OutlinedTextField(
                            value = wifiState.adminPassword,
                            onValueChange = onUpdateAdminPassword,
                            label = { Text("Senha admin") },
                            placeholder = { Text("Digite a senha do roteador") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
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
                                .fillMaxWidth()
                                .testTag("wifi_admin_password_input")
                        )

                        // Save credentials toggle (persisted across app close & APK updates)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    Text(
                                        text = "Lembrar login e senha",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (wifiState.rememberCredentials) {
                                            "Salvo neste aparelho ao fechar ou atualizar o app."
                                        } else {
                                            "Apagado ao sair do aplicativo."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = wifiState.rememberCredentials,
                                    onCheckedChange = onToggleRememberCredentials,
                                    modifier = Modifier.testTag("wifi_remember_credentials_switch")
                                )
                            }
                        }

                        // Expandable advanced endpoint customization
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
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
                                            value = wifiState.loginEndpointPath,
                                            onValueChange = onUpdateLoginEndpoint,
                                            label = { Text("Caminho login (POST)") },
                                            placeholder = { Text("/login") },
                                            singleLine = true,
                                            shape = fieldShape,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("wifi_login_endpoint_input")
                                        )
                                        OutlinedTextField(
                                            value = wifiState.readEndpointPath,
                                            onValueChange = onUpdateReadEndpoint,
                                            label = { Text("Caminho leitura (GET)") },
                                            singleLine = true,
                                            shape = fieldShape,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Security note row
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = if (wifiState.rememberCredentials) {
                                    "Login e senha são salvos criptografados neste aparelho e enviados diretamente para ${config.baseUrl}."
                                } else {
                                    "As credenciais ficam apenas em memória durante a sessão e são enviadas diretamente para ${config.baseUrl}."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Primary login pill button
                        Button(
                            onClick = onLoginToGateway,
                            enabled = !wifiState.isLoggingIn && !wifiState.isReading,
                            shape = pillShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wifi_login_gateway_button")
                        ) {
                            if (wifiState.isLoggingIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Autenticando em ${config.host}…")
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (wifiState.isAuthenticated) {
                                        "Reconectar em ${config.host}"
                                    } else {
                                        "Fazer login"
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Secondary pill action row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onReadFromGateway,
                                enabled = !wifiState.isReading && !wifiState.isLoggingIn,
                                shape = pillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("wifi_read_router_button")
                            ) {
                                if (wifiState.isReading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Lendo…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Ler SSID e senha",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenInWebAdmin,
                                shape = pillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("wifi_login_web_fallback_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Painel no app",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (wifiState.authStatusMessage != null) {
                            FeedbackBanner(
                                success = wifiState.authStatusSuccess == true,
                                message = wifiState.authStatusMessage,
                                showWebFallback = wifiState.authStatusSuccess == false,
                                onOpenWebAdmin = onOpenInWebAdmin
                            )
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

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun MetadataPill(
    text: String,
    color: Color
) {
    GlassPillBadge(text = text, color = color)
}

@Composable
private fun StatusPill(
    text: String,
    color: Color,
    icon: ImageVector? = null
) {
    GlassPillBadge(text = text, color = color, icon = icon)
}

@Composable
private fun FeedbackBanner(
    success: Boolean,
    message: String,
    showWebFallback: Boolean,
    onOpenWebAdmin: () -> Unit
) {
    val accent = if (success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        accentColor = accent,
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
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            if (showWebFallback) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onOpenWebAdmin) {
                        Text(
                            text = "Fazer login no painel interno",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

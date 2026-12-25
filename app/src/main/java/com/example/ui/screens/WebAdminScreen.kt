package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.InAppDownloader
import com.example.data.RouterDiagnosticsEngine
import com.example.model.RouterConfig
import com.example.model.RouterProtocol
import com.example.ui.components.GlassCard
import com.example.ui.components.QuickEditIpDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIsDarkTheme

private data class PendingHttpAuth(
    val host: String,
    val realm: String?,
    val handler: HttpAuthHandler
)

private data class PendingSslPrompt(
    val host: String,
    val handler: SslErrorHandler
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAdminScreen(
    config: RouterConfig,
    isActiveTab: Boolean,
    hasLocalNetworkPermission: Boolean = true,
    onRequestLocalNetworkPermission: () -> Unit = {},
    clearCacheSignal: Int = 0,
    overrideUrl: String? = null,
    onOverrideUrlConsumed: () -> Unit = {},
    onToggleProtocol: () -> Unit,
    onUpdateIp: (String) -> Unit,
    onNotify: (String) -> Unit,
    savedUsername: String = "",
    savedPassword: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val baseUrl = config.baseUrl

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedBaseUrl by remember { mutableStateOf(baseUrl) }
    var currentUrl by remember { mutableStateOf(baseUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(config.desktopModeDefault) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var pendingAuth by remember { mutableStateOf<PendingHttpAuth?>(null) }
    var pendingSsl by remember { mutableStateOf<PendingSslPrompt?>(null) }
    var showEditIpDialog by remember { mutableStateOf(false) }

    val mobileUa = remember {
        runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("")
    }
    val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    // Reload when configured router base URL changes
    LaunchedEffect(baseUrl) {
        if (baseUrl != lastLoadedBaseUrl) {
            lastLoadedBaseUrl = baseUrl
            pageError = null
            currentUrl = baseUrl
            webViewRef?.loadUrl(baseUrl)
        }
    }

    // Automatically reload when Android 17 local network permission is granted
    LaunchedEffect(hasLocalNetworkPermission) {
        if (hasLocalNetworkPermission &&
            (pageError?.contains("ERR_LOCAL_NETWORK_PERMISSION_MISSING", ignoreCase = true) == true || pageError != null)
        ) {
            pageError = null
            val target = currentUrl.ifBlank { baseUrl }
            webViewRef?.loadUrl(target)
        }
    }

    // Clear live WebView cache/history/form data when requested from Settings
    LaunchedEffect(clearCacheSignal) {
        if (clearCacheSignal > 0) {
            webViewRef?.apply {
                clearCache(true)
                clearHistory()
                clearFormData()
                pageError = null
                loadUrl(baseUrl)
            }
        }
    }

    // Load specific URL inside the embedded WebView (or enqueue APK download directly)
    LaunchedEffect(overrideUrl) {
        if (!overrideUrl.isNullOrBlank()) {
            if (overrideUrl.substringBefore('?').endsWith(".apk", ignoreCase = true)) {
                val ok = InAppDownloader.enqueueDownload(
                    context = context,
                    url = overrideUrl,
                    description = "Baixando atualização dentro do Meu Roteador"
                )
                onNotify(
                    if (ok) "Download do APK iniciado (veja nas notificações / Downloads)"
                    else "Não foi possível iniciar o download do APK"
                )
            } else {
                pageError = null
                currentUrl = overrideUrl
                webViewRef?.loadUrl(overrideUrl)
            }
            onOverrideUrlConsumed()
        }
    }

    BackHandler(enabled = isActiveTab && canGoBack) {
        webViewRef?.goBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingAuth?.handler?.cancel()
            pendingSsl?.handler?.cancel()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val isDark = LocalIsDarkTheme.current
    Column(modifier = modifier.fillMaxSize()) {
        // Frosted Glass Address Bar & Toolbar
        val barShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
        GlassCard(
            shape = barShape,
            elevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = if (isDark) Color(0x99061020) else Color(0xCCF5FAFF),
                    shape = barShape
                )
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val isHttps = config.protocol == RouterProtocol.HTTPS
                    val protoAccent = if (isHttps) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        onClick = onToggleProtocol,
                        color = if (isHttps) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = if (isDark) 0.20f else 0.14f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        },
                        border = BorderStroke(
                            width = 0.9.dp,
                            color = protoAccent.copy(alpha = if (isHttps) 0.45f else 0.25f)
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("web_protocol_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = if (isHttps) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = stringResource(R.string.web_switch_protocol),
                                tint = protoAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = config.protocol.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        onClick = { showEditIpDialog = true },
                        color = if (isDark) Color(0x55020814) else Color(0xC8FFFFFF),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.9f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("web_address_bar")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = currentUrl,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.action_edit_ip),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            pageError = null
                            webViewRef?.reload()
                        },
                        modifier = Modifier.testTag("web_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.web_reload),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Compact Browser Toolbar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier.testTag("web_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.web_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { webViewRef?.goForward() },
                            enabled = canGoForward,
                            modifier = Modifier.testTag("web_forward_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.web_forward),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                pageError = null
                                currentUrl = baseUrl
                                webViewRef?.loadUrl(baseUrl)
                            },
                            modifier = Modifier.testTag("web_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = stringResource(R.string.web_home),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                desktopMode = !desktopMode
                                webViewRef?.settings?.apply {
                                    userAgentString = if (desktopMode) desktopUa else mobileUa.ifBlank { null }
                                    useWideViewPort = desktopMode
                                    loadWithOverviewMode = desktopMode
                                }
                                pageError = null
                                webViewRef?.reload()
                                onNotify(
                                    if (desktopMode) "Modo desktop ativado"
                                    else "Modo móvel ativado"
                                )
                            },
                            modifier = Modifier.testTag("web_desktop_toggle")
                        ) {
                            Icon(
                                imageVector = if (desktopMode) {
                                    Icons.Default.DesktopWindows
                                } else {
                                    Icons.Default.PhoneAndroid
                                },
                                contentDescription = stringResource(R.string.web_desktop_mode),
                                tint = if (desktopMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(currentUrl))
                                onNotify("Endereço copiado")
                            },
                            modifier = Modifier.testTag("web_copy_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.web_copy_url),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0.05f, 1f) },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }
        }

        // WebView + Offline overlay
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    runCatching {
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                useWideViewPort = desktopMode
                                loadWithOverviewMode = desktopMode
                                val ua = if (desktopMode) desktopUa else mobileUa
                                if (ua.isNotBlank()) userAgentString = ua
                                allowFileAccess = false
                                allowContentAccess = false
                                setSupportMultipleWindows(true)
                                javaScriptCanOpenWindowsAutomatically = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            }
                            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                val ok = InAppDownloader.enqueueDownload(
                                    context = ctx,
                                    url = url,
                                    userAgent = userAgent,
                                    contentDisposition = contentDisposition,
                                    mimeType = mimetype,
                                    description = "Baixando pelo Meu Roteador"
                                )
                                onNotify(
                                    if (ok) "Download iniciado em Downloads"
                                    else "Não foi possível baixar este arquivo"
                                )
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                    isLoading = newProgress < 100
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    val parentView = view ?: return false
                                    val hitUrl = parentView.hitTestResult?.extra
                                    if (!hitUrl.isNullOrBlank() &&
                                        (hitUrl.startsWith("http://", ignoreCase = true) ||
                                            hitUrl.startsWith("https://", ignoreCase = true))
                                    ) {
                                        parentView.loadUrl(hitUrl)
                                        return true
                                    }
                                    val tempView = WebView(parentView.context).apply {
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                popupView: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val target = request?.url?.toString()
                                                if (!target.isNullOrBlank() &&
                                                    (target.startsWith("http://", ignoreCase = true) ||
                                                        target.startsWith("https://", ignoreCase = true))
                                                ) {
                                                    parentView.loadUrl(target)
                                                }
                                                popupView?.destroy()
                                                return true
                                            }
                                        }
                                    }
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    transport.webView = tempView
                                    resultMsg.sendToTarget()
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val uri = request?.url ?: return false
                                    val scheme = uri.scheme?.lowercase().orEmpty()
                                    val urlStr = uri.toString()

                                    // Keep all HTTP/HTTPS links strictly inside this app's WebView
                                    if (scheme == "http" || scheme == "https") {
                                        if (urlStr.substringBefore('?').endsWith(".apk", ignoreCase = true)) {
                                            val ok = InAppDownloader.enqueueDownload(
                                                context = ctx,
                                                url = urlStr,
                                                description = "Baixando APK pelo Meu Roteador"
                                            )
                                            onNotify(
                                                if (ok) "Download do APK iniciado em Downloads"
                                                else "Não foi possível iniciar o download do APK"
                                            )
                                            return true
                                        }
                                        return false
                                    }

                                    // Prevent external browser/intent escapes
                                    onNotify("Link externo mantido fora para permanecer no app")
                                    return true
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    pageError = null
                                    if (url != null) currentUrl = url
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    if (url != null) currentUrl = url
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        pageError = error?.description?.toString()
                                            ?: "Sem resposta do roteador."
                                    }
                                }

                                override fun onReceivedHttpAuthRequest(
                                    view: WebView?,
                                    handler: HttpAuthHandler?,
                                    host: String?,
                                    realm: String?
                                ) {
                                    if (handler != null) {
                                        pendingAuth = PendingHttpAuth(
                                            host = host ?: config.host,
                                            realm = realm,
                                            handler = handler
                                        )
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    if (handler == null) return
                                    val host = runCatching { Uri.parse(error?.url).host }.getOrNull()
                                    if (RouterDiagnosticsEngine.isPrivateLanHost(host)) {
                                        pendingSsl = PendingSslPrompt(
                                            host = host ?: config.host,
                                            handler = handler
                                        )
                                    } else {
                                        handler.cancel()
                                    }
                                }
                            }
                            loadUrl(baseUrl)
                            webViewRef = this
                        }
                    }.getOrElse { err ->
                        isLoading = false
                        pageError = "Android System WebView indisponível (${err.localizedMessage ?: "erro ao inicializar"})."
                        android.view.View(ctx)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (pageError != null) {
                val isLocalPermError = !hasLocalNetworkPermission ||
                    pageError?.contains("ERR_LOCAL_NETWORK_PERMISSION_MISSING", ignoreCase = true) == true
                val errAccent = if (isLocalPermError) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.error
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
                        .padding(20.dp)
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(28.dp),
                        accentColor = errAccent,
                        elevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(errAccent.copy(alpha = if (isDark) 0.22f else 0.14f))
                                    .border(1.dp, errAccent.copy(alpha = 0.50f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (isLocalPermError) Icons.Default.Lock else Icons.Default.WifiOff,
                                    contentDescription = null,
                                    tint = errAccent,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                            Text(
                                text = if (isLocalPermError) {
                                    "Permissão de rede local necessária"
                                } else {
                                    stringResource(R.string.web_offline_title)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isLocalPermError) {
                                    "O Android 17 bloqueia o acesso a ${config.host} até você liberar a permissão \"Dispositivos próximos\" (rede local) para este app."
                                } else {
                                    stringResource(R.string.web_offline_hint, config.host)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                color = if (isDark) Color(0x66020814) else Color(0xC8FFFFFF),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = 0.8.dp,
                                    color = errAccent.copy(alpha = 0.30f)
                                )
                            ) {
                                Text(
                                    text = "$baseUrl\n${pageError.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(22.dp))
                            if (isLocalPermError) {
                                Button(
                                    onClick = onRequestLocalNetworkPermission,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth(0.88f)
                                        .height(48.dp)
                                        .testTag("web_grant_local_network_button")
                                ) {
                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Permitir rede local", fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                        runCatching { context.startActivity(intent) }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth(0.88f)
                                        .height(48.dp)
                                        .testTag("web_open_app_settings_button")
                                ) {
                                    Text("Abrir permissões do app")
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = {
                                        pageError = null
                                        webViewRef?.loadUrl(baseUrl)
                                    }
                                ) {
                                    Text(stringResource(R.string.retry))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        pageError = null
                                        webViewRef?.loadUrl(baseUrl)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(48.dp)
                                        .testTag("web_retry_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.retry), fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onToggleProtocol,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(48.dp)
                                        .testTag("web_switch_protocol_offline")
                                ) {
                                    val alt = if (config.protocol == RouterProtocol.HTTP) "HTTPS" else "HTTP"
                                    Text("Tentar com $alt")
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = {
                                        webViewRef?.clearCache(true)
                                        pageError = null
                                        webViewRef?.loadUrl(baseUrl)
                                        onNotify("Cache limpo. Tentando novamente…")
                                    },
                                    modifier = Modifier.testTag("web_clear_cache_retry_button")
                                ) {
                                    Text("Limpar cache e tentar novamente")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // HTTP Basic Auth Dialog
    pendingAuth?.let { auth ->
        var user by remember(auth) { mutableStateOf(savedUsername) }
        var password by remember(auth) { mutableStateOf(savedPassword) }
        AlertDialog(
            onDismissRequest = {
                auth.handler.cancel()
                pendingAuth = null
            },
            title = { Text(stringResource(R.string.web_auth_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = buildString {
                            append(auth.host)
                            if (!auth.realm.isNullOrBlank()) append(" (${auth.realm})")
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text(stringResource(R.string.web_auth_user)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.web_auth_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    auth.handler.proceed(user, password)
                    pendingAuth = null
                }) {
                    Text(stringResource(R.string.web_auth_login))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    auth.handler.cancel()
                    pendingAuth = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Self-signed LAN SSL Confirmation Dialog
    pendingSsl?.let { ssl ->
        AlertDialog(
            onDismissRequest = {
                ssl.handler.cancel()
                pendingSsl = null
            },
            title = { Text(stringResource(R.string.web_ssl_title)) },
            text = {
                Text(
                    text = stringResource(R.string.web_ssl_message, ssl.host),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    ssl.handler.proceed()
                    pendingSsl = null
                }) {
                    Text(stringResource(R.string.web_ssl_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    ssl.handler.cancel()
                    pendingSsl = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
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

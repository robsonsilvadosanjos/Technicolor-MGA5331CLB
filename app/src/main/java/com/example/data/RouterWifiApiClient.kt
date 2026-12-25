package com.example.data

import android.webkit.CookieManager
import com.example.model.RouterConfig
import com.example.model.WifiBand
import com.example.model.WifiGatewayAuthType
import com.example.model.WifiGatewayProfile
import com.example.model.WifiSecurityMode
import com.example.model.WifiUpdatePayload
import com.example.model.WifiUpdateResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import javax.net.ssl.SSLException

/**
 * Communicates directly with the local router gateway (default http://192.168.0.1)
 * using real HTTP requests, session cookies, and optional HTTP Basic Authentication.
 */
class RouterWifiApiClient {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val existing = cookieStore.getOrPut(url.host) { mutableListOf() }
            synchronized(existing) {
                for (cookie in cookies) {
                    existing.removeAll { it.name == cookie.name && it.path == cookie.path }
                    existing.add(cookie)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val existing = cookieStore[url.host] ?: return emptyList()
            return synchronized(existing) {
                existing.removeAll { it.expiresAt < now }
                existing.toList()
            }
        }
    }

    private val client: OkHttpClient = NetworkClientProvider.baseClient.newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    private fun clientFor(config: RouterConfig): OkHttpClient {
        return if (config.protocol == com.example.model.RouterProtocol.HTTPS &&
            RouterDiagnosticsEngine.isPrivateLanHost(config.host)
        ) {
            NetworkClientProvider.createLanClient(client, config.host)
        } else {
            client
        }
    }

    data class ReadWifiResult(
        val success: Boolean,
        val ssid: String? = null,
        val password: String? = null,
        val security: WifiSecurityMode? = null,
        val channel: String? = null,
        val hidden: Boolean? = null,
        val httpCode: Int? = null,
        val authRequired: Boolean = false,
        val message: String,
        val rawHint: String? = null
    )

    suspend fun detectGatewayProfile(config: RouterConfig): WifiGatewayProfile =
        withContext(Dispatchers.IO) {
            val baseUrl = config.baseUrl
            val request = Request.Builder()
                .url(baseUrl)
                .header("User-Agent", "MeuRoteadorApp/1.0")
                .build()

            try {
                clientFor(config).newCall(request).execute().use { response ->
                    val server = response.header("Server").orEmpty()
                    val wwwAuth = response.header("WWW-Authenticate").orEmpty()
                    val finalUrl = response.request.url.toString()
                    val body = readBodySnippet(response, 32_768)
                    val combined = "$server $wwwAuth $finalUrl $body".lowercase()

                    val authType = when {
                        wwwAuth.contains("basic", ignoreCase = true) || response.code == 401 ->
                            WifiGatewayAuthType.BASIC_AUTH
                        combined.contains("luci") || combined.contains("openwrt") ->
                            WifiGatewayAuthType.OPENWRT_LUCI
                        combined.contains("goahead") || combined.contains("goform") ||
                            combined.contains("tenda") || combined.contains("intelbras") ->
                            WifiGatewayAuthType.GOAHEAD_FORM
                        else -> WifiGatewayAuthType.WEB_FORM
                    }

                    val vendorHint = when {
                        combined.contains("mga5331") || combined.contains("technicolor") ||
                            combined.contains("vantiva") -> "Technicolor MGA5331CLB"
                        combined.contains("intelbras") -> "Intelbras"
                        combined.contains("tp-link") || combined.contains("tplink") -> "TP-Link"
                        combined.contains("mercusys") -> "Mercusys"
                        combined.contains("tenda") -> "Tenda"
                        combined.contains("d-link") || combined.contains("dlink") -> "D-Link"
                        combined.contains("openwrt") || combined.contains("luci") -> "OpenWrt / LuCI"
                        combined.contains("huawei") -> "Huawei"
                        combined.contains("fiberhome") -> "Fiberhome"
                        combined.contains("zte") -> "ZTE"
                        combined.contains("multilaser") -> "Multilaser"
                        server.isNotBlank() -> server.take(36)
                        else -> "Roteador HTTP"
                    }

                    val (defaultReadPath, defaultWritePath, webWifiPath) = when (authType) {
                        WifiGatewayAuthType.GOAHEAD_FORM -> Triple(
                            "/goform/getWifi",
                            "/goform/setWifi",
                            "/wireless.html"
                        )
                        WifiGatewayAuthType.OPENWRT_LUCI -> Triple(
                            "/cgi-bin/luci/admin/network/wireless",
                            "/cgi-bin/luci/admin/network/wireless",
                            "/cgi-bin/luci/admin/network/wireless"
                        )
                        else -> when {
                            vendorHint == "TP-Link" || vendorHint == "Mercusys" -> Triple(
                                "/userRpm/WlanNetworkRpm.htm",
                                "/userRpm/WlanNetworkRpm.htm",
                                "/userRpm/WlanNetworkRpm.htm"
                            )
                            vendorHint == "D-Link" -> Triple(
                                "/wireless.html",
                                "/wireless.html",
                                "/wireless.html"
                            )
                            else -> Triple(
                                "/goform/getWifi",
                                "/goform/setWifi",
                                "/"
                            )
                        }
                    }

                    WifiGatewayProfile(
                        reachable = true,
                        vendorLabel = vendorHint,
                        serverHeader = server.takeIf { it.isNotBlank() },
                        authType = authType,
                        httpCode = response.code,
                        suggestedReadPath = defaultReadPath,
                        suggestedWritePath = defaultWritePath,
                        suggestedWebPath = webWifiPath,
                        statusMessage = "Conectado a ${config.host} (HTTP ${response.code})"
                    )
                }
            } catch (e: SSLException) {
                WifiGatewayProfile(
                    reachable = false,
                    vendorLabel = "Certificado SSL local",
                    authType = WifiGatewayAuthType.WEB_FORM,
                    statusMessage = "O roteador respondeu com certificado HTTPS autoassinado. Use o Admin Web ou mude para HTTP.",
                    suggestedWebPath = "/"
                )
            } catch (e: IOException) {
                WifiGatewayProfile(
                    reachable = false,
                    vendorLabel = "Não detectado",
                    authType = WifiGatewayAuthType.UNKNOWN,
                    statusMessage = friendlyError(e, config.host)
                )
            }
        }

    data class GatewayLoginResult(
        val success: Boolean,
        val httpCode: Int? = null,
        val cookieCount: Int = 0,
        val authType: WifiGatewayAuthType = WifiGatewayAuthType.UNKNOWN,
        val message: String,
        val needsWebLogin: Boolean = false
    )

    fun logoutFromGateway(host: String) {
        cookieStore.remove(host.trim())
    }

    private fun syncCookiesToWebView(config: RouterConfig) {
        runCatching {
            val manager = CookieManager.getInstance()
            val cookies = cookieStore[config.host].orEmpty()
            val baseUrl = config.baseUrl
            for (cookie in cookies) {
                manager.setCookie(baseUrl, cookie.toString())
            }
            manager.flush()
        }
    }

    suspend fun loginToGateway(
        config: RouterConfig,
        username: String,
        password: String,
        loginPath: String = "/login"
    ): GatewayLoginResult = withContext(Dispatchers.IO) {
        val baseUrl = config.baseUrl
        val httpClient = clientFor(config)
        val trimmedUser = username.trim()

        if (trimmedUser.isBlank() && password.isBlank()) {
            return@withContext GatewayLoginResult(
                success = false,
                message = "Informe o usuário e a senha de administrador do roteador."
            )
        }

        // 1. Probe root with Basic Auth header first
        val probeReqBuilder = Request.Builder()
            .url(baseUrl)
            .header("User-Agent", "MeuRoteadorApp/1.0")
            .header("Accept", "text/html,application/json,*/*")
        if (trimmedUser.isNotBlank() || password.isNotBlank()) {
            probeReqBuilder.header("Authorization", Credentials.basic(trimmedUser, password))
        }

        try {
            val probeOutcome = httpClient.newCall(probeReqBuilder.build()).execute().use { resp ->
                val wwwAuth = resp.header("WWW-Authenticate").orEmpty()
                val body = readBodySnippet(resp, 32_768)
                val cookiesNow = cookieStore[config.host]?.size ?: 0
                Triple(resp.code, wwwAuth, body) to cookiesNow
            }
            val (code, wwwAuth, body) = probeOutcome.first
            val lower = body.lowercase()
            val requiresBasic = wwwAuth.contains("basic", ignoreCase = true)

            if (code == 401 || code == 403) {
                return@withContext GatewayLoginResult(
                    success = false,
                    httpCode = code,
                    authType = WifiGatewayAuthType.BASIC_AUTH,
                    message = "Usuário ou senha recusados por ${config.host} (HTTP $code)."
                )
            }

            if (requiresBasic && code in 200..299) {
                syncCookiesToWebView(config)
                return@withContext GatewayLoginResult(
                    success = true,
                    httpCode = code,
                    cookieCount = probeOutcome.second,
                    authType = WifiGatewayAuthType.BASIC_AUTH,
                    message = "Autenticado em ${config.host} via HTTP Basic Auth dentro do app."
                )
            }

            // 2. If root looks like an HTML login form, extract action & submit credentials
            val formLogin = lower.contains("type=\"password\"") || lower.contains("type='password'")
            val targetPaths = buildList {
                extractFormAction(body)?.let { add(it) }
                if (loginPath.isNotBlank()) add(loginPath.trim())
                add("/goform/login")
                add("/login")
                add("/cgi-bin/luci")
            }.distinct()

            if (!formLogin && code in 200..299) {
                syncCookiesToWebView(config)
                return@withContext GatewayLoginResult(
                    success = true,
                    httpCode = code,
                    cookieCount = probeOutcome.second,
                    authType = WifiGatewayAuthType.WEB_FORM,
                    message = "Acesso confirmado em ${config.host} dentro do app (HTTP $code)."
                )
            }

            val formBody = FormBody.Builder()
                .add("username", trimmedUser)
                .add("user", trimmedUser)
                .add("luci_username", trimmedUser)
                .add("password", password)
                .add("pass", password)
                .add("pwd", password)
                .add("luci_password", password)
                .build()

            var lastCode = code
            var sawRedirectToLogin = false

            for (path in targetPaths) {
                val targetUrl = joinUrl(baseUrl, path)
                val postReq = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", "MeuRoteadorApp/1.0")
                    .header("Referer", "$baseUrl/")
                    .header("Origin", baseUrl)
                    .header("Authorization", Credentials.basic(trimmedUser, password))
                    .post(formBody)
                    .build()

                val attempt = runCatching {
                    httpClient.newCall(postReq).execute().use { resp ->
                        val respBody = readBodySnippet(resp, 16_384)
                        val respLower = respBody.lowercase()
                        val hasSetCookie = resp.headers("Set-Cookie").isNotEmpty()
                        val totalCookies = cookieStore[config.host]?.size ?: 0
                        val rejected = resp.code == 401 || resp.code == 403 ||
                            "senha incorreta" in respLower ||
                            "invalid password" in respLower ||
                            "wrong password" in respLower ||
                            "login failed" in respLower ||
                            "incorrect" in respLower ||
                            "authentication failed" in respLower
                        val stillLoginPage = (respLower.contains("type=\"password\"") ||
                            respLower.contains("type='password'")) && !hasSetCookie
                        Triple(resp.code, rejected, stillLoginPage) to (hasSetCookie || totalCookies > 0) to totalCookies
                    }
                }.getOrNull() ?: continue

                val (statusTriple, hasCookie) = attempt.first
                val (respCode, rejected, stillLoginPage) = statusTriple
                val totalCookies = attempt.second
                lastCode = respCode

                if (rejected) {
                    return@withContext GatewayLoginResult(
                        success = false,
                        httpCode = respCode,
                        cookieCount = totalCookies,
                        authType = WifiGatewayAuthType.WEB_FORM,
                        message = "Credenciais recusadas por ${config.host} (HTTP $respCode). Confira usuário e senha.",
                        needsWebLogin = true
                    )
                }

                if (respCode in 200..399 && respCode != 404 && !stillLoginPage && hasCookie) {
                    syncCookiesToWebView(config)
                    return@withContext GatewayLoginResult(
                        success = true,
                        httpCode = respCode,
                        cookieCount = totalCookies,
                        authType = WifiGatewayAuthType.WEB_FORM,
                        message = "Login realizado em ${config.host} dentro do app ($totalCookies cookie(s) de sessão ativo(s))."
                    )
                }

                if (stillLoginPage) {
                    sawRedirectToLogin = true
                }
            }

            GatewayLoginResult(
                success = false,
                httpCode = lastCode,
                cookieCount = cookieStore[config.host]?.size ?: 0,
                authType = WifiGatewayAuthType.WEB_FORM,
                message = if (sawRedirectToLogin) {
                    "Este roteador exige login com JavaScript/token na página oficial. Use o botão \"Painel no app\" para autenticar sem sair do aplicativo."
                } else {
                    "Não foi possível concluir o login automático em ${config.host} (HTTP $lastCode). Use \"Painel no app\" para autenticar sem sair do aplicativo."
                },
                needsWebLogin = true
            )
        } catch (e: SSLException) {
            GatewayLoginResult(
                success = false,
                authType = WifiGatewayAuthType.WEB_FORM,
                message = "Erro SSL ao autenticar em ${config.host}. Use \"Painel no app\" para concluir o login sem sair do aplicativo.",
                needsWebLogin = true
            )
        } catch (e: IOException) {
            GatewayLoginResult(
                success = false,
                message = friendlyError(e, config.host)
            )
        }
    }

    private fun extractFormAction(html: String): String? {
        val pattern = Pattern.compile(
            """<form[^>]*action\s*=\s*["']([^"']{1,128})["']""",
            Pattern.CASE_INSENSITIVE
        )
        val matcher = pattern.matcher(html)
        if (matcher.find()) {
            return matcher.group(1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("#") }
        }
        return null
    }

    suspend fun readWifiConfigFromGateway(
        config: RouterConfig,
        endpointPath: String,
        username: String,
        password: String
    ): ReadWifiResult = withContext(Dispatchers.IO) {
        val url = joinUrl(config.baseUrl, endpointPath)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "MeuRoteadorApp/1.0")
            .header("Referer", "${config.baseUrl}/")
            .header("Accept", "application/json, text/html, */*")

        if (username.isNotBlank() || password.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(username, password))
        }

        try {
            clientFor(config).newCall(reqBuilder.build()).execute().use { response ->
                val body = readBodySnippet(response, 65_536)

                if (response.code == 401 || response.code == 403) {
                    return@withContext ReadWifiResult(
                        success = false,
                        httpCode = response.code,
                        authRequired = true,
                        message = "Acesso negado (HTTP ${response.code}). Verifique usuário e senha de administrador do roteador."
                    )
                }

                if (!response.isSuccessful) {
                    return@withContext ReadWifiResult(
                        success = false,
                        httpCode = response.code,
                        message = "O roteador não expôs o endpoint $endpointPath (HTTP ${response.code}). Use o Admin Web ou ajuste o caminho avançado."
                    )
                }

                val parsed = parseWifiFields(body)
                if (parsed.ssid != null || parsed.password != null) {
                    ReadWifiResult(
                        success = true,
                        ssid = parsed.ssid,
                        password = parsed.password,
                        security = parsed.security,
                        channel = parsed.channel,
                        hidden = parsed.hidden,
                        httpCode = response.code,
                        message = "Dados Wi-Fi lidos diretamente de ${config.host}."
                    )
                } else {
                    ReadWifiResult(
                        success = false,
                        httpCode = response.code,
                        message = "Resposta HTTP ${response.code} recebida, mas os campos SSID/senha não estavam em formato JSON/HTML compatível. Abra o Admin Web para visualizar.",
                        rawHint = body.take(160).replace("\\s+".toRegex(), " ").trim().takeIf { it.isNotBlank() }
                    )
                }
            }
        } catch (e: SSLException) {
            ReadWifiResult(
                success = false,
                message = "Erro SSL ao consultar ${config.host}. Alterne para HTTP ou use o Admin Web."
            )
        } catch (e: IOException) {
            ReadWifiResult(
                success = false,
                message = friendlyError(e, config.host)
            )
        }
    }

    suspend fun applyWifiConfigToGateway(
        config: RouterConfig,
        payload: WifiUpdatePayload,
        endpointPath: String,
        useJsonBody: Boolean,
        httpMethod: String,
        username: String,
        adminPassword: String
    ): WifiUpdateResponse = withContext(Dispatchers.IO) {
        val baseUrl = config.baseUrl
        val targetUrl = joinUrl(baseUrl, endpointPath)

        val requestBuilder = Request.Builder()
            .header("User-Agent", "MeuRoteadorApp/1.0")
            .header("Referer", "$baseUrl/")
            .header("Origin", baseUrl)

        if (username.isNotBlank() || adminPassword.isNotBlank()) {
            requestBuilder.header("Authorization", Credentials.basic(username, adminPassword))
        }

        val bandCode = if (payload.band == WifiBand.BAND_5GHZ) "5g" else "2.4g"
        val channelValue = if (payload.channel == "Automático") "0" else payload.channel
        val hiddenValue = if (payload.hiddenSsid) "1" else "0"

        val request = if (httpMethod.equals("GET", ignoreCase = true)) {
            val encodedSsid = URLEncoder.encode(payload.ssid, "UTF-8")
            val encodedPwd = URLEncoder.encode(payload.password, "UTF-8")
            val sep = if (targetUrl.contains("?")) "&" else "?"
            val fullUrl = "$targetUrl${sep}ssid=$encodedSsid&wifiSSID=$encodedSsid" +
                "&password=$encodedPwd&wifiPwd=$encodedPwd&wpaPsk=$encodedPwd" +
                "&security=${payload.security.apiValue}&band=$bandCode" +
                "&channel=$channelValue&hideSsid=$hiddenValue"
            requestBuilder.url(fullUrl).get().build()
        } else if (useJsonBody) {
            val json = JSONObject().apply {
                put("ssid", payload.ssid)
                put("wifiSSID", payload.ssid)
                put("password", payload.password)
                put("wifiPwd", payload.password)
                put("security", payload.security.apiValue)
                put("encryption", payload.security.encryptionValue)
                put("band", bandCode)
                put("channel", channelValue)
                put("hidden", payload.hiddenSsid)
            }
            requestBuilder
                .url(targetUrl)
                .post(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        } else {
            val form = FormBody.Builder()
                .add("ssid", payload.ssid)
                .add("wifiSSID", payload.ssid)
                .add("wlSsid", payload.ssid)
                .add("password", payload.password)
                .add("wifiPwd", payload.password)
                .add("wpaPsk", payload.password)
                .add("security", payload.security.apiValue)
                .add("wifiSecurityMode", payload.security.apiValue)
                .add("band", bandCode)
                .add("channel", channelValue)
                .add("hideSsid", hiddenValue)
                .add("wifiHideSSID", hiddenValue)
                .build()
            requestBuilder.url(targetUrl).post(form).build()
        }

        try {
            clientFor(config).newCall(request).execute().use { response ->
                val body = readBodySnippet(response, 16_384)
                val bodyLower = body.lowercase()
                val looksLikeLoginPage = bodyLower.contains("type=\"password\"") &&
                    bodyLower.contains("<form") &&
                    !bodyLower.contains("success") &&
                    !bodyLower.contains("ok")

                when {
                    response.code == 401 || response.code == 403 -> WifiUpdateResponse(
                        success = false,
                        httpCode = response.code,
                        needsWebFallback = true,
                        message = "Autenticação necessária ou recusada pelo roteador (HTTP ${response.code}). Confira usuário e senha ou aplique pelo Admin Web."
                    )
                    response.code == 404 || response.code == 405 -> WifiUpdateResponse(
                        success = false,
                        httpCode = response.code,
                        needsWebFallback = true,
                        message = "Este modelo de roteador não aceita o endpoint $endpointPath (HTTP ${response.code}). Toque em \"Abrir no Admin Web\" para aplicar diretamente na interface oficial."
                    )
                    response.isSuccessful && looksLikeLoginPage -> WifiUpdateResponse(
                        success = false,
                        httpCode = response.code,
                        needsWebFallback = true,
                        message = "O roteador redirecionou para a página de login web (sessão via navegador necessária). Toque em \"Abrir no Admin Web\" para concluir."
                    )
                    response.isSuccessful && (bodyLower.contains("\"errcode\"") && !bodyLower.contains("\"errcode\":0") && !bodyLower.contains("\"errcode\":\"0\"")) -> {
                        WifiUpdateResponse(
                            success = false,
                            httpCode = response.code,
                            needsWebFallback = true,
                            message = "O roteador retornou erro na aplicação das configurações. Confira o resultado no Admin Web."
                        )
                    }
                    response.isSuccessful -> WifiUpdateResponse(
                        success = true,
                        httpCode = response.code,
                        needsWebFallback = false,
                        message = "Solicitação enviada para ${config.host} (HTTP ${response.code}). O Wi-Fi pode reiniciar por alguns segundos."
                    )
                    else -> WifiUpdateResponse(
                        success = false,
                        httpCode = response.code,
                        needsWebFallback = true,
                        message = "O roteador respondeu com HTTP ${response.code}. Verifique as configurações ou conclua pelo Admin Web."
                    )
                }
            }
        } catch (e: SSLException) {
            WifiUpdateResponse(
                success = false,
                needsWebFallback = true,
                message = "Certificado HTTPS local não confiável ao enviar dados. Use o Admin Web ou mude para HTTP."
            )
        } catch (e: IOException) {
            WifiUpdateResponse(
                success = false,
                needsWebFallback = true,
                message = friendlyError(e, config.host)
            )
        }
    }

    private data class ParsedWifiFields(
        val ssid: String? = null,
        val password: String? = null,
        val security: WifiSecurityMode? = null,
        val channel: String? = null,
        val hidden: Boolean? = null
    )

    private fun parseWifiFields(raw: String): ParsedWifiFields {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            val json = runCatching { JSONObject(trimmed) }.getOrNull()
            if (json != null) {
                val ssid = json.optStringAny("ssid", "wifiSSID", "wifi_ssid", "wlSsid", "SSID")
                val pwd = json.optStringAny("password", "wifiPwd", "wifi_pwd", "wpaPsk", "psk", "key", "passphrase")
                val sec = json.optStringAny("security", "wifiSecurityMode", "encryption", "auth")
                val ch = json.optStringAny("channel", "wifiChannel", "wlChannel")
                val hiddenRaw = json.optStringAny("hideSsid", "wifiHideSSID", "hidden")
                return ParsedWifiFields(
                    ssid = ssid,
                    password = pwd,
                    security = mapSecurity(sec),
                    channel = ch?.takeIf { it.isNotBlank() && it != "0" },
                    hidden = hiddenRaw?.let { it == "1" || it.equals("true", true) }
                )
            }
        }

        // Simple HTML/JS fallback extraction
        val ssid = extractQuotedKey(raw, listOf("wifiSSID", "wlSsid", "ssid", "SSID"))
        val pwd = extractQuotedKey(raw, listOf("wifiPwd", "wpaPsk", "pskKey", "passphrase"))
        val sec = extractQuotedKey(raw, listOf("wifiSecurityMode", "security", "encryption"))
        val ch = extractQuotedKey(raw, listOf("wifiChannel", "wlChannel", "channel"))
        return ParsedWifiFields(
            ssid = ssid,
            password = pwd,
            security = mapSecurity(sec),
            channel = ch?.takeIf { it.isNotBlank() && it != "0" }
        )
    }

    private fun JSONObject.optStringAny(vararg keys: String): String? {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val v = optString(key).trim()
                if (v.isNotEmpty()) return v
            }
        }
        return null
    }

    private fun extractQuotedKey(content: String, keys: List<String>): String? {
        for (key in keys) {
            val pattern = Pattern.compile(
                """["']?$key["']?\s*[:=]\s*["']([^"']{1,64})["']""",
                Pattern.CASE_INSENSITIVE
            )
            val matcher = pattern.matcher(content)
            if (matcher.find()) {
                return matcher.group(1)?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    private fun mapSecurity(raw: String?): WifiSecurityMode? {
        val lower = raw?.lowercase() ?: return null
        return when {
            "wpa3" in lower && "wpa2" in lower -> WifiSecurityMode.WPA2_WPA3
            "wpa3" in lower || "sae" in lower -> WifiSecurityMode.WPA3_PSK
            "wpa" in lower || "psk" in lower || "aes" in lower -> WifiSecurityMode.WPA2_PSK
            "none" in lower || "open" in lower -> WifiSecurityMode.OPEN
            else -> null
        }
    }

    private fun readBodySnippet(response: okhttp3.Response, maxBytes: Long): String {
        return runCatching {
            val source = response.body?.source() ?: return@runCatching ""
            source.request(maxBytes)
            source.buffer.clone().readUtf8(minOf(source.buffer.size, maxBytes))
        }.getOrDefault("")
    }

    private fun joinUrl(baseUrl: String, path: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = path.trim()
        if (cleanPath.startsWith("http://") || cleanPath.startsWith("https://")) return cleanPath
        return if (cleanPath.startsWith("/")) "$cleanBase$cleanPath" else "$cleanBase/$cleanPath"
    }

    private fun friendlyError(e: IOException, host: String): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            "timed out" in msg -> "Tempo esgotado ao comunicar com $host. Confirme se está no Wi-Fi do roteador."
            "refused" in msg -> "Conexão recusada por $host. Verifique a porta ou o protocolo (HTTP/HTTPS)."
            "unreachable" in msg || "no route" in msg -> "Gateway $host inacessível na rede atual."
            else -> "Falha ao comunicar com $host: ${e.localizedMessage ?: "erro de rede"}"
        }
    }

    companion object {
        private val PASSWORD_CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*".toCharArray()

        fun generateStrongPassword(length: Int = 16): String {
            val random = SecureRandom()
            return buildString(length) {
                repeat(length) {
                    append(PASSWORD_CHARS[random.nextInt(PASSWORD_CHARS.size)])
                }
            }
        }

        fun validateSsidAndPassword(ssid: String, password: String, security: WifiSecurityMode): String? {
            val ssidBytes = ssid.toByteArray(Charsets.UTF_8).size
            if (ssid.isBlank() || ssidBytes !in 1..32) {
                return "O nome da rede (SSID) deve ter entre 1 e 32 bytes."
            }
            if (security != WifiSecurityMode.OPEN && password.length !in 8..63) {
                return "A senha Wi-Fi deve ter entre 8 e 63 caracteres."
            }
            return null
        }
    }
}

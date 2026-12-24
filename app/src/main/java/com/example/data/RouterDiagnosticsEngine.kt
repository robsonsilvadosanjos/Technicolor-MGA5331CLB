package com.example.data

import com.example.model.DnsCheckResult
import com.example.model.LanDevice
import com.example.model.PingSample
import com.example.model.PortScanResult
import com.example.model.ProbeStatus
import com.example.model.RouterConfig
import com.example.model.RouterProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.regex.Pattern
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

class RouterDiagnosticsEngine {

    private val httpClient: OkHttpClient = NetworkClientProvider.baseClient.newBuilder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val titleRegex = Pattern.compile(
        "<title[^>]*>(.*?)</title>",
        Pattern.CASE_INSENSITIVE or Pattern.DOTALL
    )

    suspend fun probeRouter(
        config: RouterConfig,
        hasNetwork: Boolean,
        timeoutMs: Int = 2500
    ): RouterProbeResult =
        withContext(Dispatchers.IO) {
            if (!hasNetwork) {
                return@withContext RouterProbeResult(
                    status = ProbeStatus.NO_NETWORK,
                    errorDetail = "Conecte-se a uma rede Wi-Fi para alcançar o roteador.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            }

            val safeTimeoutMs = timeoutMs.coerceIn(1000, 10000)
            val tcpQuickTimeout = (safeTimeoutMs * 0.55f).toInt().coerceIn(700, 4000)
            val host = config.host.trim()
            val port80Deferred = async { tcpConnectLatency(host, 80, tcpQuickTimeout) }
            val port443Deferred = async { tcpConnectLatency(host, 443, tcpQuickTimeout) }
            val tcpTargetLatency = tcpConnectLatency(host, config.effectivePort, safeTimeoutMs)

            val port80Latency = port80Deferred.await()
            val port443Latency = port443Deferred.await()
            val p80Open = port80Latency != null
            val p443Open = port443Latency != null

            val request = runCatching {
                Request.Builder()
                    .url(config.baseUrl)
                    .header("User-Agent", "MeuRoteadorApp/1.0")
                    .build()
            }.getOrElse {
                return@withContext RouterProbeResult(
                    status = ProbeStatus.UNREACHABLE,
                    openPort80 = p80Open,
                    openPort443 = p443Open,
                    errorDetail = "Endereço configurado inválido: ${config.baseUrl}",
                    checkedAtMillis = System.currentTimeMillis()
                )
            }

            val startNs = System.nanoTime()
            val timedClient = httpClient.newBuilder()
                .connectTimeout(safeTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(safeTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
            val probeClient = if (config.protocol == com.example.model.RouterProtocol.HTTPS && isPrivateLanHost(host)) {
                NetworkClientProvider.createLanClient(timedClient, host)
            } else {
                timedClient
            }
            try {
                probeClient.newCall(request).execute().use { response ->
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    val serverHeader = response.header("Server")
                        ?.takeIf { it.isNotBlank() }
                        ?: response.header("WWW-Authenticate")?.take(48)
                    val bodySnippet = runCatching {
                        val source = response.body?.source()
                        source?.request(16_384)
                        source?.buffer?.clone()?.readUtf8(
                            minOf(source.buffer.size, 16_384L)
                        )
                    }.getOrNull()
                    val title = bodySnippet?.let { extractHtmlTitle(it) }

                    RouterProbeResult(
                        status = ProbeStatus.ONLINE,
                        latencyMs = tcpTargetLatency ?: elapsedMs,
                        httpCode = response.code,
                        serverHeader = serverHeader,
                        pageTitle = title,
                        openPort80 = p80Open,
                        openPort443 = p443Open,
                        sslUntrusted = false,
                        errorDetail = null,
                        checkedAtMillis = System.currentTimeMillis()
                    )
                }
            } catch (e: SSLHandshakeException) {
                RouterProbeResult(
                    status = if (p443Open || p80Open) ProbeStatus.ONLINE else ProbeStatus.UNREACHABLE,
                    latencyMs = tcpTargetLatency ?: port443Latency ?: port80Latency,
                    openPort80 = p80Open,
                    openPort443 = p443Open,
                    sslUntrusted = true,
                    errorDetail = "Certificado HTTPS local autoassinado (comum em roteadores).",
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (e: SSLException) {
                RouterProbeResult(
                    status = if (p443Open || p80Open) ProbeStatus.ONLINE else ProbeStatus.UNREACHABLE,
                    latencyMs = tcpTargetLatency ?: port443Latency ?: port80Latency,
                    openPort80 = p80Open,
                    openPort443 = p443Open,
                    sslUntrusted = true,
                    errorDetail = "Falha TLS/SSL: ${e.localizedMessage ?: "certificado não confiável"}",
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (e: IOException) {
                if (p80Open || p443Open || tcpTargetLatency != null) {
                    RouterProbeResult(
                        status = ProbeStatus.ONLINE,
                        latencyMs = tcpTargetLatency ?: port80Latency ?: port443Latency,
                        openPort80 = p80Open,
                        openPort443 = p443Open,
                        errorDetail = e.localizedMessage ?: "Porta aberta, sem resposta HTTP padrão.",
                        checkedAtMillis = System.currentTimeMillis()
                    )
                } else {
                    RouterProbeResult(
                        status = ProbeStatus.UNREACHABLE,
                        openPort80 = false,
                        openPort443 = false,
                        errorDetail = friendlyNetworkError(e),
                        checkedAtMillis = System.currentTimeMillis()
                    )
                }
            } catch (e: Exception) {
                RouterProbeResult(
                    status = ProbeStatus.UNREACHABLE,
                    openPort80 = p80Open,
                    openPort443 = p443Open,
                    errorDetail = e.localizedMessage ?: "Não foi possível consultar o roteador.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            }
        }

    suspend fun pingTcp(host: String, port: Int, sequence: Int, timeoutMs: Int = 1500): PingSample =
        withContext(Dispatchers.IO) {
            val startNs = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                PingSample(
                    sequence = sequence,
                    host = host,
                    port = port,
                    latencyMs = elapsedMs,
                    success = true
                )
            } catch (e: IOException) {
                PingSample(
                    sequence = sequence,
                    host = host,
                    port = port,
                    latencyMs = null,
                    success = false,
                    error = friendlyNetworkError(e)
                )
            } catch (e: Exception) {
                PingSample(
                    sequence = sequence,
                    host = host,
                    port = port,
                    latencyMs = null,
                    success = false,
                    error = e.localizedMessage ?: "Falha de rede"
                )
            }
        }

    suspend fun scanCommonPorts(host: String): List<PortScanResult> = withContext(Dispatchers.IO) {
        val targets = listOf(
            Triple(22, "SSH", "Acesso remoto seguro"),
            Triple(23, "Telnet", "Terminal legado (evite aberto)"),
            Triple(53, "DNS", "Resolução de nomes"),
            Triple(80, "HTTP", "Painel web padrão"),
            Triple(443, "HTTPS", "Painel web seguro"),
            Triple(554, "RTSP", "Streaming / câmeras"),
            Triple(1900, "UPnP", "Descoberta de dispositivos"),
            Triple(8080, "HTTP Alt", "Painel web alternativo"),
            Triple(8443, "HTTPS Alt", "Painel seguro alternativo")
        )

        val semaphore = Semaphore(6)
        coroutineScope {
            targets.map { (port, service, desc) ->
                async {
                    semaphore.withPermit {
                        ensureActive()
                        val latency = tcpConnectLatency(host, port, 900)
                        PortScanResult(
                            port = port,
                            serviceName = service,
                            description = desc,
                            isOpen = latency != null,
                            latencyMs = latency
                        )
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun scanLanSubnet(
        subnetPrefix: String,
        routerIp: String,
        onProgress: (scanned: Int, total: Int) -> Unit,
        onDeviceFound: (LanDevice) -> Unit
    ) = withContext(Dispatchers.IO) {
        val total = 254
        val scannedCounter = AtomicInteger(0)
        val semaphore = Semaphore(28)
        val quickPorts = listOf(80, 443, 22, 445, 5353, 8080)

        coroutineScope {
            (1..total).map { hostSuffix ->
                async {
                    semaphore.withPermit {
                        ensureActive()
                        val ip = "$subnetPrefix.$hostSuffix"
                        val startNs = System.nanoTime()
                        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull()
                        var reachable = false
                        var latencyMs = 0L
                        val openPorts = mutableListOf<Int>()

                        if (addr != null) {
                            reachable = runCatching { addr.isReachable(350) }.getOrDefault(false)
                            if (reachable) {
                                latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                            }
                            for (port in quickPorts) {
                                val pLat = tcpConnectLatency(ip, port, 220)
                                if (pLat != null) {
                                    openPorts.add(port)
                                    if (!reachable) {
                                        reachable = true
                                        latencyMs = pLat
                                    }
                                }
                                if (reachable && openPorts.size >= 2) break
                            }
                            if (reachable) {
                                val canonical = runCatching { addr.canonicalHostName }.getOrNull()
                                val hostname = canonical?.takeIf { it.isNotBlank() && it != ip }
                                onDeviceFound(
                                    LanDevice(
                                        ip = ip,
                                        hostname = hostname,
                                        latencyMs = latencyMs.coerceAtLeast(1L),
                                        openPorts = openPorts,
                                        isRouter = ip == routerIp
                                    )
                                )
                            }
                        }
                        val done = scannedCounter.incrementAndGet()
                        onProgress(done, total)
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun checkDnsResolution(): List<DnsCheckResult> = withContext(Dispatchers.IO) {
        val domains = listOf(
            "google.com",
            "cloudflare.com",
            "uol.com.br",
            "github.com"
        )
        domains.map { domain ->
            val startNs = System.nanoTime()
            try {
                val ips = InetAddress.getAllByName(domain)
                    .mapNotNull { it.hostAddress }
                    .distinct()
                    .take(3)
                val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                DnsCheckResult(
                    domain = domain,
                    resolvedIps = ips,
                    latencyMs = elapsed,
                    success = ips.isNotEmpty()
                )
            } catch (e: IOException) {
                DnsCheckResult(
                    domain = domain,
                    resolvedIps = emptyList(),
                    latencyMs = null,
                    success = false,
                    error = e.localizedMessage ?: "Falha na resolução DNS"
                )
            }
        }
    }

    private fun tcpConnectLatency(host: String, port: Int, timeoutMs: Int): Long? {
        val startNs = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractHtmlTitle(html: String): String? {
        val matcher = titleRegex.matcher(html)
        if (!matcher.find()) return null
        return matcher.group(1)
            ?.replace("\\s+".toRegex(), " ")
            ?.replace("&amp;", "&")
            ?.replace("&nbsp;", " ")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.take(60)
    }

    private fun friendlyNetworkError(e: IOException): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            "timed out" in msg -> "Tempo esgotado ao aguardar resposta"
            "refused" in msg -> "Conexão recusada pelo roteador"
            "unreachable" in msg -> "Rede ou host inacessível"
            "no route" in msg -> "Sem rota até o endereço"
            "unknown" in msg -> "Endereço não encontrado"
            else -> e.localizedMessage ?: "Falha de rede"
        }
    }

    companion object {
        private val IPV4_REGEX = Regex(
            "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$"
        )
        private val HOSTNAME_REGEX = Regex(
            "^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$"
        )

        fun isValidHostOrIp(input: String): Boolean {
            val trimmed = input.trim()
            if (trimmed.isEmpty() || trimmed.length > 253) return false
            if (IPV4_REGEX.matches(trimmed)) return true
            // Reject invalid numeric-only dotted strings like 999.999.0.1
            val lastLabel = trimmed.substringAfterLast('.')
            if (lastLabel.all { it.isDigit() }) return false
            return HOSTNAME_REGEX.matches(trimmed)
        }

        fun isPrivateLanHost(host: String?): Boolean {
            val h = host?.trim()?.lowercase() ?: return false
            if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan")) return true
            if (!IPV4_REGEX.matches(h)) return false
            val parts = h.split(".").mapNotNull { it.toIntOrNull() }
            if (parts.size != 4) return false
            return (parts[0] == 10) ||
                (parts[0] == 192 && parts[1] == 168) ||
                (parts[0] == 172 && parts[1] in 16..31) ||
                (parts[0] == 127)
        }

        data class ParsedEndpointInput(
            val protocol: com.example.model.RouterProtocol?,
            val host: String,
            val port: Int?
        )

        /**
         * Parses user input like "192.168.0.1", "https://192.168.0.1", or "http://192.168.0.1:8080/".
         */
        fun parseEndpointInput(raw: String): ParsedEndpointInput? {
            var value = raw.trim()
            if (value.isEmpty()) return null

            var protocol: com.example.model.RouterProtocol? = null
            when {
                value.startsWith("https://", ignoreCase = true) -> {
                    protocol = com.example.model.RouterProtocol.HTTPS
                    value = value.substring(8)
                }
                value.startsWith("http://", ignoreCase = true) -> {
                    protocol = com.example.model.RouterProtocol.HTTP
                    value = value.substring(7)
                }
            }

            // Strip path/query/fragment if pasted from browser
            value = value.substringBefore('/').substringBefore('?').substringBefore('#').trim()
            if (value.isEmpty()) return null

            var port: Int? = null
            val hostPart = if (':' in value) {
                val idx = value.lastIndexOf(':')
                val portStr = value.substring(idx + 1)
                val parsedPort = portStr.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                port = parsedPort
                value.substring(0, idx).trim()
            } else {
                value
            }

            if (!isValidHostOrIp(hostPart)) return null
            return ParsedEndpointInput(protocol = protocol, host = hostPart, port = port)
        }

        fun deriveSubnetPrefix(primaryIp: String?, fallbackIp: String?): String {
            val candidate = listOfNotNull(primaryIp, fallbackIp)
                .firstOrNull { IPV4_REGEX.matches(it.trim()) }
                ?: RouterConfig.DEFAULT_ROUTER_IP
            val parts = candidate.trim().split(".")
            return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}" else "192.168.0"
        }
    }
}

package com.example.data

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Shared OkHttp pool so probes, Wi-Fi config requests, and diagnostics reuse
 * threads and TCP keep-alive sockets instead of spawning separate pools.
 */
object NetworkClientProvider {

    private val sharedConnectionPool = ConnectionPool(
        maxIdleConnections = 8,
        keepAliveDuration = 60,
        timeUnit = TimeUnit.SECONDS
    )

    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 24
        maxRequestsPerHost = 6
    }

    /**
     * Strict TLS client used for all public hosts (e.g. GitHub Releases update checks).
     */
    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .followRedirects(true)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Returns an OkHttpClient that accepts self-signed local router certificates
     * ONLY when communicating directly with a private LAN host (e.g. https://192.168.0.1).
     * Public hosts always use strict system CA verification.
     */
    fun createLanClient(base: OkHttpClient, targetHost: String): OkHttpClient {
        val cleanHost = targetHost.trim()
        if (!RouterDiagnosticsEngine.isPrivateLanHost(cleanHost)) {
            return base
        }

        val defaultTrustManager = runCatching {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as KeyStore?)
            tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
        }.getOrNull()

        val lanTrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTrustManager?.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                require(!chain.isNullOrEmpty()) { "Empty server certificate chain" }
                try {
                    defaultTrustManager?.checkServerTrusted(chain, authType)
                } catch (ex: Exception) {
                    // Allow self-signed certificates exclusively for the verified private LAN host.
                    if (!RouterDiagnosticsEngine.isPrivateLanHost(cleanHost)) {
                        throw ex
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> =
                defaultTrustManager?.acceptedIssuers ?: emptyArray()
        }

        return runCatching {
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf(lanTrustManager), SecureRandom())
            base.newBuilder()
                .sslSocketFactory(sslContext.socketFactory, lanTrustManager)
                .hostnameVerifier { hostname, _ ->
                    hostname.equals(cleanHost, ignoreCase = true) &&
                        RouterDiagnosticsEngine.isPrivateLanHost(hostname)
                }
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }.getOrDefault(base)
    }
}

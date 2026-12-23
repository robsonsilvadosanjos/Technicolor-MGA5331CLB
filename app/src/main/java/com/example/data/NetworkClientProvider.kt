package com.example.data

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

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

    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .followRedirects(true)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }
}

package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Manages notification channels and posts router outage and app update notifications.
 * Safely respects Android 13+ POST_NOTIFICATIONS runtime permission and system settings.
 */
object AppNotificationHelper {

    const val CHANNEL_UPDATES = "router_updates"
    const val CHANNEL_ALERTS = "router_alerts"
    const val EXTRA_OPEN_URL_IN_APP = "extra_open_url_in_app"

    private const val NOTIF_ID_UPDATE = 1001
    private const val NOTIF_ID_ROUTER_ALERT = 1002
    private const val NOTIF_ID_TEST = 1003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            "Atualizações do aplicativo",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisa quando uma nova versão do Meu Roteador é publicada no GitHub."
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Alertas do roteador",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Avisa quando o roteador perde conexão ou volta a ficar online."
        }

        manager.createNotificationChannel(updatesChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!runtimeOk) return false
        return runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun notifyUpdateAvailable(
        context: Context,
        latestVersion: String,
        apkUrl: String?,
        releaseUrl: String?
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val targetUrl = apkUrl ?: releaseUrl
        val contentIntent = if (!targetUrl.isNullOrBlank() && targetUrl.startsWith("https://")) {
            val openInAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_URL_IN_APP, targetUrl)
            }
            PendingIntent.getActivity(
                context,
                NOTIF_ID_UPDATE,
                openInAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            buildLaunchAppPendingIntent(context, NOTIF_ID_UPDATE)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_router_glyph)
            .setContentTitle("Nova versão disponível: $latestVersion")
            .setContentText(
                if (apkUrl != null) "Toque para abrir e baixar dentro do app."
                else "Toque para ver as novidades dentro do app."
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun notifyRouterOutage(context: Context, routerName: String, host: String): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_router_glyph)
            .setContentTitle("Roteador inacessível")
            .setContentText("Não foi possível alcançar $routerName ($host).")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(buildLaunchAppPendingIntent(context, NOTIF_ID_ROUTER_ALERT))
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_ROUTER_ALERT, notification)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun notifyRouterRecovered(
        context: Context,
        routerName: String,
        host: String,
        latencyMs: Long?
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val suffix = latencyMs?.let { " • ${it} ms" }.orEmpty()
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_router_glyph)
            .setContentTitle("Roteador online novamente")
            .setContentText("$routerName ($host) voltou a responder$suffix.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(buildLaunchAppPendingIntent(context, NOTIF_ID_ROUTER_ALERT))
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_ROUTER_ALERT, notification)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun notifyTest(context: Context): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_router_glyph)
            .setContentTitle("Notificações ativadas")
            .setContentText("Você receberá alertas de quedas e novas versões do Meu Roteador.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(buildLaunchAppPendingIntent(context, NOTIF_ID_TEST))
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_TEST, notification)
            true
        }.getOrDefault(false)
    }

    private fun buildLaunchAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

package com.example.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil

/**
 * Downloads APK updates and router backup files directly via Android's DownloadManager
 * without launching an external web browser.
 */
object InAppDownloader {

    fun enqueueDownload(
        context: Context,
        url: String,
        suggestedFileName: String? = null,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        title: String? = null,
        description: String? = null
    ): Boolean {
        val cleanUrl = url.trim()
        val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        val host = parsed.host

        // Allow HTTPS anywhere, or HTTP only on private LAN router hosts (e.g. router config backups)
        val allowed = scheme == "https" ||
            (scheme == "http" && RouterDiagnosticsEngine.isPrivateLanHost(host))
        if (!allowed) return false

        val manager = context.getSystemService(DownloadManager::class.java) ?: return false
        val rawFileName = suggestedFileName?.takeIf { it.isNotBlank() }
            ?: runCatching { URLUtil.guessFileName(cleanUrl, contentDisposition, mimeType) }.getOrNull()
            ?: "download_${System.currentTimeMillis()}"
        val safeFileName = rawFileName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(120)
            .ifBlank { "download" }

        val resolvedMime = when {
            safeFileName.endsWith(".apk", ignoreCase = true) ->
                "application/vnd.android.package-archive"
            !mimeType.isNullOrBlank() -> mimeType
            else -> null
        }

        return runCatching {
            val request = DownloadManager.Request(parsed).apply {
                setTitle(title ?: safeFileName)
                setDescription(description ?: "Baixando pelo Meu Roteador")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeFileName)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                if (!resolvedMime.isNullOrBlank()) {
                    setMimeType(resolvedMime)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
            }
            manager.enqueue(request)
            true
        }.getOrDefault(false)
    }
}

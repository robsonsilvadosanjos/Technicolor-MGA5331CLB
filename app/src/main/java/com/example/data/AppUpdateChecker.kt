package com.example.data

import com.example.BuildConfig
import com.example.model.AppUpdateCheckResult
import com.example.model.UpdateCheckStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Checks for published releases on a user-configured GitHub repository
 * using the official public GitHub Releases API.
 * Never downloads or executes binaries directly; opens the release page in the browser.
 */
class AppUpdateChecker {

    private val client: OkHttpClient = NetworkClientProvider.baseClient.newBuilder()
        .connectTimeout(4000, TimeUnit.MILLISECONDS)
        .readTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    suspend fun checkLatestRelease(repoSlug: String): AppUpdateCheckResult =
        withContext(Dispatchers.IO) {
            val cleanRepo = repoSlug.trim().removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trimEnd('/')
            val checkedAt = System.currentTimeMillis()
            val currentVersion = BuildConfig.VERSION_NAME

            if (cleanRepo.isEmpty()) {
                return@withContext AppUpdateCheckResult(
                    status = UpdateCheckStatus.NOT_CONFIGURED,
                    currentVersion = currentVersion,
                    message = "Informe o repositório GitHub (ex.: usuario/meu-roteador) para verificar novas versões.",
                    checkedAtMillis = checkedAt
                )
            }

            if (!isValidRepoSlug(cleanRepo)) {
                return@withContext AppUpdateCheckResult(
                    status = UpdateCheckStatus.ERROR,
                    currentVersion = currentVersion,
                    message = "Formato inválido. Use apenas usuario/repositorio.",
                    checkedAtMillis = checkedAt
                )
            }

            val url = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MeuRoteadorApp/$currentVersion")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    when (response.code) {
                        404 -> return@withContext AppUpdateCheckResult(
                            status = UpdateCheckStatus.NO_RELEASES,
                            currentVersion = currentVersion,
                            message = "Nenhuma versão publicada encontrada em $cleanRepo (ou repositório privado).",
                            checkedAtMillis = checkedAt
                        )
                        403, 429 -> return@withContext AppUpdateCheckResult(
                            status = UpdateCheckStatus.ERROR,
                            currentVersion = currentVersion,
                            message = "Limite de consultas da API do GitHub atingido (HTTP ${response.code}). Tente novamente mais tarde.",
                            checkedAtMillis = checkedAt
                        )
                    }

                    if (!response.isSuccessful) {
                        return@withContext AppUpdateCheckResult(
                            status = UpdateCheckStatus.ERROR,
                            currentVersion = currentVersion,
                            message = "Não foi possível consultar atualizações (HTTP ${response.code}).",
                            checkedAtMillis = checkedAt
                        )
                    }

                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val tagName = json.optString("tag_name").trim()
                    val releaseName = json.optString("name").trim().ifBlank { tagName }
                    val releaseNotes = json.optString("body").trim().take(600)
                    val htmlUrl = json.optString("html_url").trim()
                        .takeIf { it.startsWith("https://") }
                    val publishedAt = json.optString("published_at").trim().takeIf { it.isNotBlank() }

                    var apkUrl: String? = null
                    var apkName: String? = null
                    var apkSize: Long? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name").trim()
                            val downloadUrl = asset.optString("browser_download_url").trim()
                            if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.startsWith("https://")) {
                                apkUrl = downloadUrl
                                apkName = name
                                apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                                break
                            }
                        }
                    }

                    if (tagName.isBlank()) {
                        return@withContext AppUpdateCheckResult(
                            status = UpdateCheckStatus.NO_RELEASES,
                            currentVersion = currentVersion,
                            message = "A última release não informou um número de versão.",
                            checkedAtMillis = checkedAt
                        )
                    }

                    val isNewer = isVersionNewer(remote = tagName, current = currentVersion)
                    if (isNewer) {
                        AppUpdateCheckResult(
                            status = UpdateCheckStatus.UPDATE_AVAILABLE,
                            currentVersion = currentVersion,
                            latestVersion = tagName,
                            releaseTitle = releaseName,
                            releaseNotes = releaseNotes.takeIf { it.isNotBlank() },
                            releaseUrl = htmlUrl,
                            apkDownloadUrl = apkUrl,
                            apkFileName = apkName,
                            apkSizeBytes = apkSize,
                            publishedAt = publishedAt,
                            message = "Nova versão disponível: $tagName (instalada: v$currentVersion).",
                            checkedAtMillis = checkedAt
                        )
                    } else {
                        AppUpdateCheckResult(
                            status = UpdateCheckStatus.UP_TO_DATE,
                            currentVersion = currentVersion,
                            latestVersion = tagName,
                            releaseTitle = releaseName,
                            releaseUrl = htmlUrl,
                            apkDownloadUrl = apkUrl,
                            apkFileName = apkName,
                            apkSizeBytes = apkSize,
                            publishedAt = publishedAt,
                            message = "Você já está na versão mais recente (v$currentVersion).",
                            checkedAtMillis = checkedAt
                        )
                    }
                }
            } catch (e: IOException) {
                AppUpdateCheckResult(
                    status = UpdateCheckStatus.ERROR,
                    currentVersion = currentVersion,
                    message = "Sem conexão com a internet para verificar atualizações.",
                    checkedAtMillis = checkedAt
                )
            } catch (e: Exception) {
                AppUpdateCheckResult(
                    status = UpdateCheckStatus.ERROR,
                    currentVersion = currentVersion,
                    message = "Falha ao ler resposta de atualização.",
                    checkedAtMillis = checkedAt
                )
            }
        }

    companion object {
        const val DEFAULT_UPDATE_REPO = "robsonsilvadosanjos/Technicolor-MGA5331CLB"
        private val REPO_SLUG_REGEX = Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$")

        fun isValidRepoSlug(input: String): Boolean {
            val cleaned = input.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trimEnd('/')
            return REPO_SLUG_REGEX.matches(cleaned)
        }

        fun normalizeRepoSlug(input: String): String {
            return input.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trimEnd('/')
        }

        /**
         * Compares dotted numeric versions (ignoring leading 'v'/'V' and pre-release suffixes).
         * Returns true if [remote] is strictly newer than [current].
         */
        fun isVersionNewer(remote: String, current: String): Boolean {
            val rParts = parseVersionParts(remote)
            val cParts = parseVersionParts(current)
            val maxLen = maxOf(rParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseVersionParts(version: String): List<Int> {
            return version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
                .split('.')
                .mapNotNull { it.trim().toIntOrNull() }
        }
    }
}

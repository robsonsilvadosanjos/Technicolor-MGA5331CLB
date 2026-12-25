package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AutoRefreshInterval
import com.example.model.ConnectionTimeoutOption
import com.example.model.GlassEffectMode
import com.example.model.ProbeHistoryEntry
import com.example.model.ProbeStatus
import com.example.model.RouterConfig
import com.example.model.RouterProfile
import com.example.model.RouterProtocol
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.routerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "router_settings"
)

data class StoredPreferences(
    val config: RouterConfig,
    val profiles: List<RouterProfile> = emptyList(),
    val activeProfileId: String? = null,
    val themeMode: ThemeMode,
    val glassEffectMode: GlassEffectMode = GlassEffectMode.FULL,
    val autoRefreshInterval: AutoRefreshInterval = AutoRefreshInterval.MANUAL,
    val connectionTimeout: ConnectionTimeoutOption = ConnectionTimeoutOption.NORMAL,
    val autoCheckUpdates: Boolean = true,
    val notifyUpdates: Boolean = true,
    val notifyOutages: Boolean = true,
    val probeHistory: List<ProbeHistoryEntry> = emptyList(),
    val updateRepoSlug: String = "",
    val lastUpdateCheckMillis: Long = 0L,
    val gatewayUsername: String = "admin",
    val gatewayPassword: String = "",
    val gatewayLoginPath: String = "/login",
    val gatewayReadPath: String = "/goform/getWifi",
    val rememberGatewayCredentials: Boolean = true
)

class RouterPreferencesRepository(private val context: Context) {

    private object Keys {
        val ROUTER_NAME = stringPreferencesKey("router_name")
        val ROUTER_HOST = stringPreferencesKey("router_host")
        val ROUTER_PROTOCOL = stringPreferencesKey("router_protocol")
        val ROUTER_PORT = intPreferencesKey("router_port")
        val DESKTOP_MODE_DEFAULT = booleanPreferencesKey("desktop_mode_default")
        val ROUTER_PROFILES_JSON = stringPreferencesKey("router_profiles_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GLASS_EFFECT_MODE = stringPreferencesKey("glass_effect_mode")
        val AUTO_REFRESH_SECONDS = intPreferencesKey("auto_refresh_seconds")
        val CONNECTION_TIMEOUT_MS = intPreferencesKey("connection_timeout_ms")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val NOTIFY_UPDATES = booleanPreferencesKey("notify_updates")
        val NOTIFY_OUTAGES = booleanPreferencesKey("notify_outages")
        val PROBE_HISTORY_JSON = stringPreferencesKey("probe_history_json")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val LAST_UPDATE_CHECK_MILLIS = longPreferencesKey("last_update_check_millis")
        val GATEWAY_USERNAME = stringPreferencesKey("gateway_username")
        val GATEWAY_PASSWORD_ENC = stringPreferencesKey("gateway_password_enc")
        val GATEWAY_LOGIN_PATH = stringPreferencesKey("gateway_login_path")
        val GATEWAY_READ_PATH = stringPreferencesKey("gateway_read_path")
        val REMEMBER_GATEWAY_CREDENTIALS = booleanPreferencesKey("remember_gateway_credentials")
    }

    val preferencesFlow: Flow<StoredPreferences> = context.routerDataStore.data
        .catch { e ->
            if (e is kotlinx.coroutines.CancellationException) {
                throw e
            } else {
                emit(emptyPreferences())
            }
        }
        .map { prefs ->
            val protocolName = prefs[Keys.ROUTER_PROTOCOL] ?: RouterProtocol.HTTPS.name
            val protocol = runCatching { RouterProtocol.valueOf(protocolName) }
                .getOrDefault(RouterProtocol.HTTPS)
            val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
            val themeMode = runCatching { ThemeMode.valueOf(themeName) }
                .getOrDefault(ThemeMode.DARK)
            val glassName = prefs[Keys.GLASS_EFFECT_MODE] ?: GlassEffectMode.FULL.name
            val glassMode = runCatching { GlassEffectMode.valueOf(glassName) }
                .getOrDefault(GlassEffectMode.FULL)
            val refreshSeconds = prefs[Keys.AUTO_REFRESH_SECONDS] ?: AutoRefreshInterval.MANUAL.seconds
            val refreshInterval = AutoRefreshInterval.entries.firstOrNull { it.seconds == refreshSeconds }
                ?: AutoRefreshInterval.MANUAL
            val timeoutMs = prefs[Keys.CONNECTION_TIMEOUT_MS] ?: ConnectionTimeoutOption.NORMAL.timeoutMs
            val connectionTimeout = ConnectionTimeoutOption.entries.firstOrNull { it.timeoutMs == timeoutMs }
                ?: ConnectionTimeoutOption.NORMAL
            val storedPort = prefs[Keys.ROUTER_PORT]

            val currentConfig = RouterConfig(
                name = prefs[Keys.ROUTER_NAME]?.takeIf { it.isNotBlank() } ?: "Technicolor MGA5331CLB",
                host = prefs[Keys.ROUTER_HOST]?.takeIf { it.isNotBlank() } ?: RouterConfig.DEFAULT_ROUTER_IP,
                protocol = protocol,
                port = storedPort?.takeIf { it in 1..65535 },
                desktopModeDefault = prefs[Keys.DESKTOP_MODE_DEFAULT] ?: false
            )

            val parsedProfiles = parseProfiles(prefs[Keys.ROUTER_PROFILES_JSON])
                .ifEmpty { listOf(RouterProfile(id = DEFAULT_PROFILE_ID, config = currentConfig)) }
            val activeId = prefs[Keys.ACTIVE_PROFILE_ID]?.takeIf { id ->
                parsedProfiles.any { it.id == id }
            } ?: parsedProfiles.first().id

            val rememberCreds = prefs[Keys.REMEMBER_GATEWAY_CREDENTIALS] ?: true
            val storedUsername = if (rememberCreds) {
                prefs[Keys.GATEWAY_USERNAME] ?: "admin"
            } else {
                "admin"
            }
            val storedPassword = if (rememberCreds) {
                decryptSecret(prefs[Keys.GATEWAY_PASSWORD_ENC])
            } else {
                ""
            }

            StoredPreferences(
                config = currentConfig,
                profiles = parsedProfiles,
                activeProfileId = activeId,
                themeMode = themeMode,
                glassEffectMode = glassMode,
                autoRefreshInterval = refreshInterval,
                connectionTimeout = connectionTimeout,
                autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
                notifyUpdates = prefs[Keys.NOTIFY_UPDATES] ?: true,
                notifyOutages = prefs[Keys.NOTIFY_OUTAGES] ?: true,
                probeHistory = parseProbeHistory(prefs[Keys.PROBE_HISTORY_JSON]),
                updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG]?.takeIf { it.isNotBlank() }
                    ?: AppUpdateChecker.DEFAULT_UPDATE_REPO,
                lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK_MILLIS] ?: 0L,
                gatewayUsername = storedUsername,
                gatewayPassword = storedPassword,
                gatewayLoginPath = prefs[Keys.GATEWAY_LOGIN_PATH]?.takeIf { it.isNotBlank() } ?: "/login",
                gatewayReadPath = prefs[Keys.GATEWAY_READ_PATH]?.takeIf { it.isNotBlank() } ?: "/goform/getWifi",
                rememberGatewayCredentials = rememberCreds
            )
        }

    suspend fun saveRouterConfig(config: RouterConfig, updateActiveProfile: Boolean = true) {
        val cleanConfig = config.copy(
            name = config.name.trim().ifBlank { "Technicolor MGA5331CLB" },
            host = config.host.trim().ifBlank { RouterConfig.DEFAULT_ROUTER_IP },
            port = config.port?.takeIf { it in 1..65535 }
        )
        context.routerDataStore.edit { prefs ->
            writeActiveConfig(prefs, cleanConfig)
            if (updateActiveProfile) {
                val existing = parseProfiles(prefs[Keys.ROUTER_PROFILES_JSON])
                    .ifEmpty { listOf(RouterProfile(id = DEFAULT_PROFILE_ID, config = cleanConfig)) }
                val activeId = prefs[Keys.ACTIVE_PROFILE_ID]?.takeIf { id ->
                    existing.any { it.id == id }
                } ?: existing.first().id
                val updated = existing.map {
                    if (it.id == activeId) it.copy(config = cleanConfig) else it
                }
                prefs[Keys.ACTIVE_PROFILE_ID] = activeId
                prefs[Keys.ROUTER_PROFILES_JSON] = encodeProfiles(updated)
            }
        }
    }

    suspend fun saveNewProfile(config: RouterConfig): String {
        val newId = "profile_${System.currentTimeMillis()}"
        val cleanConfig = config.copy(
            name = config.name.trim().ifBlank { "Roteador ${config.host.trim()}" },
            host = config.host.trim().ifBlank { RouterConfig.DEFAULT_ROUTER_IP },
            port = config.port?.takeIf { it in 1..65535 }
        )
        context.routerDataStore.edit { prefs ->
            val currentList = parseProfiles(prefs[Keys.ROUTER_PROFILES_JSON]).ifEmpty {
                listOf(RouterProfile(id = DEFAULT_PROFILE_ID, config = readConfigFromPrefs(prefs)))
            }
            val updated = (currentList + RouterProfile(id = newId, config = cleanConfig)).takeLast(MAX_PROFILES)
            prefs[Keys.ROUTER_PROFILES_JSON] = encodeProfiles(updated)
            prefs[Keys.ACTIVE_PROFILE_ID] = newId
            writeActiveConfig(prefs, cleanConfig)
        }
        return newId
    }

    suspend fun selectProfile(profileId: String) {
        context.routerDataStore.edit { prefs ->
            val list = parseProfiles(prefs[Keys.ROUTER_PROFILES_JSON])
            val target = list.firstOrNull { it.id == profileId } ?: return@edit
            prefs[Keys.ACTIVE_PROFILE_ID] = target.id
            writeActiveConfig(prefs, target.config)
        }
    }

    suspend fun deleteProfile(profileId: String) {
        context.routerDataStore.edit { prefs ->
            val list = parseProfiles(prefs[Keys.ROUTER_PROFILES_JSON])
            if (list.size <= 1) return@edit
            val updated = list.filterNot { it.id == profileId }
            if (updated.isEmpty()) return@edit
            prefs[Keys.ROUTER_PROFILES_JSON] = encodeProfiles(updated)
            val currentActive = prefs[Keys.ACTIVE_PROFILE_ID]
            if (currentActive == profileId || updated.none { it.id == currentActive }) {
                val fallback = updated.first()
                prefs[Keys.ACTIVE_PROFILE_ID] = fallback.id
                writeActiveConfig(prefs, fallback.config)
            }
        }
    }

    suspend fun saveThemeMode(themeMode: ThemeMode) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun saveGlassEffectMode(mode: GlassEffectMode) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.GLASS_EFFECT_MODE] = mode.name
        }
    }

    suspend fun saveAutoRefreshInterval(interval: AutoRefreshInterval) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.AUTO_REFRESH_SECONDS] = interval.seconds
        }
    }

    suspend fun saveConnectionTimeout(option: ConnectionTimeoutOption) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.CONNECTION_TIMEOUT_MS] = option.timeoutMs
        }
    }

    suspend fun saveAutoCheckUpdates(enabled: Boolean) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    suspend fun saveNotifyUpdates(enabled: Boolean) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_UPDATES] = enabled
        }
    }

    suspend fun saveNotifyOutages(enabled: Boolean) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_OUTAGES] = enabled
        }
    }

    suspend fun saveProbeHistory(entries: List<ProbeHistoryEntry>) {
        val trimmed = entries.take(MAX_HISTORY_ENTRIES)
        context.routerDataStore.edit { prefs ->
            prefs[Keys.PROBE_HISTORY_JSON] = encodeProbeHistory(trimmed)
        }
    }

    suspend fun clearProbeHistory() {
        context.routerDataStore.edit { prefs ->
            prefs.remove(Keys.PROBE_HISTORY_JSON)
        }
    }

    suspend fun saveUpdateRepoSlug(slug: String) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.UPDATE_REPO_SLUG] = slug.trim()
        }
    }

    suspend fun saveLastUpdateCheckMillis(millis: Long) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MILLIS] = millis
        }
    }

    suspend fun saveGatewayCredentials(
        username: String,
        password: String,
        loginPath: String,
        readPath: String,
        remember: Boolean
    ) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_GATEWAY_CREDENTIALS] = remember
            prefs[Keys.GATEWAY_LOGIN_PATH] = loginPath.trim().ifBlank { "/login" }
            prefs[Keys.GATEWAY_READ_PATH] = readPath.trim().ifBlank { "/goform/getWifi" }
            if (remember) {
                prefs[Keys.GATEWAY_USERNAME] = username
                if (password.isNotEmpty()) {
                    prefs[Keys.GATEWAY_PASSWORD_ENC] = encryptSecret(password)
                } else {
                    prefs.remove(Keys.GATEWAY_PASSWORD_ENC)
                }
            } else {
                prefs.remove(Keys.GATEWAY_USERNAME)
                prefs.remove(Keys.GATEWAY_PASSWORD_ENC)
            }
        }
    }

    suspend fun clearGatewayCredentials() {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_GATEWAY_CREDENTIALS] = false
            prefs.remove(Keys.GATEWAY_USERNAME)
            prefs.remove(Keys.GATEWAY_PASSWORD_ENC)
        }
    }

    suspend fun resetRouterToDefault() {
        saveRouterConfig(RouterConfig())
    }

    private fun writeActiveConfig(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        config: RouterConfig
    ) {
        prefs[Keys.ROUTER_NAME] = config.name
        prefs[Keys.ROUTER_HOST] = config.host
        prefs[Keys.ROUTER_PROTOCOL] = config.protocol.name
        if (config.port != null && config.port in 1..65535) {
            prefs[Keys.ROUTER_PORT] = config.port
        } else {
            prefs.remove(Keys.ROUTER_PORT)
        }
        prefs[Keys.DESKTOP_MODE_DEFAULT] = config.desktopModeDefault
    }

    private fun readConfigFromPrefs(prefs: Preferences): RouterConfig {
        val protocolName = prefs[Keys.ROUTER_PROTOCOL] ?: RouterProtocol.HTTPS.name
        val protocol = runCatching { RouterProtocol.valueOf(protocolName) }
            .getOrDefault(RouterProtocol.HTTPS)
        return RouterConfig(
            name = prefs[Keys.ROUTER_NAME]?.takeIf { it.isNotBlank() } ?: "Technicolor MGA5331CLB",
            host = prefs[Keys.ROUTER_HOST]?.takeIf { it.isNotBlank() } ?: RouterConfig.DEFAULT_ROUTER_IP,
            protocol = protocol,
            port = prefs[Keys.ROUTER_PORT]?.takeIf { it in 1..65535 },
            desktopModeDefault = prefs[Keys.DESKTOP_MODE_DEFAULT] ?: false
        )
    }

    companion object {
        const val DEFAULT_PROFILE_ID = "default_router"
        private const val MAX_PROFILES = 8
        const val MAX_HISTORY_ENTRIES = 30
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "meu_roteador_gateway_creds_v1"
        private const val ENC_PREFIX = "enc_v1:"
        private const val FALLBACK_PREFIX = "b64_v1:"

        private fun getOrCreateAesKey(): SecretKey? {
            return runCatching {
                val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) return existing

                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()

                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                generator.init(spec)
                generator.generateKey()
            }.getOrNull()
        }

        private fun encryptSecret(plain: String): String {
            if (plain.isEmpty()) return ""
            val plainBytes = plain.toByteArray(StandardCharsets.UTF_8)
            val key = getOrCreateAesKey()
            if (key != null) {
                val encrypted = runCatching {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, key)
                    val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
                    val ctB64 = Base64.encodeToString(cipher.doFinal(plainBytes), Base64.NO_WRAP)
                    "$ENC_PREFIX$ivB64:$ctB64"
                }.getOrNull()
                if (encrypted != null) return encrypted
            }
            return FALLBACK_PREFIX + Base64.encodeToString(plainBytes, Base64.NO_WRAP)
        }

        private fun decryptSecret(stored: String?): String {
            if (stored.isNullOrBlank()) return ""
            if (stored.startsWith(ENC_PREFIX)) {
                val payload = stored.removePrefix(ENC_PREFIX)
                val parts = payload.split(':', limit = 2)
                if (parts.size != 2) return ""
                val key = getOrCreateAesKey() ?: return ""
                return runCatching {
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
                }.getOrDefault("")
            }
            if (stored.startsWith(FALLBACK_PREFIX)) {
                return runCatching {
                    val decoded = Base64.decode(stored.removePrefix(FALLBACK_PREFIX), Base64.NO_WRAP)
                    String(decoded, StandardCharsets.UTF_8)
                }.getOrDefault("")
            }
            return ""
        }

        private fun encodeProfiles(profiles: List<RouterProfile>): String {
            val array = JSONArray()
            profiles.forEach { profile ->
                val obj = JSONObject()
                obj.put("id", profile.id)
                obj.put("name", profile.config.name)
                obj.put("host", profile.config.host)
                obj.put("protocol", profile.config.protocol.name)
                if (profile.config.port != null) {
                    obj.put("port", profile.config.port)
                }
                obj.put("desktop", profile.config.desktopModeDefault)
                array.put(obj)
            }
            return array.toString()
        }

        private fun parseProfiles(raw: String?): List<RouterProfile> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val host = obj.optString("host").takeIf { it.isNotBlank() } ?: continue
                        val protocol = runCatching {
                            RouterProtocol.valueOf(obj.optString("protocol", RouterProtocol.HTTPS.name))
                        }.getOrDefault(RouterProtocol.HTTPS)
                        val port = if (obj.has("port") && !obj.isNull("port")) {
                            obj.optInt("port").takeIf { it in 1..65535 }
                        } else {
                            null
                        }
                        add(
                            RouterProfile(
                                id = id,
                                config = RouterConfig(
                                    name = obj.optString("name").ifBlank { host },
                                    host = host,
                                    protocol = protocol,
                                    port = port,
                                    desktopModeDefault = obj.optBoolean("desktop", false)
                                )
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun encodeProbeHistory(entries: List<ProbeHistoryEntry>): String {
            val array = JSONArray()
            entries.forEach { entry ->
                val obj = JSONObject()
                obj.put("ts", entry.timestampMillis)
                obj.put("host", entry.host)
                obj.put("status", entry.status.name)
                if (entry.latencyMs != null) obj.put("lat", entry.latencyMs)
                if (entry.httpCode != null) obj.put("code", entry.httpCode)
                array.put(obj)
            }
            return array.toString()
        }

        private fun parseProbeHistory(raw: String?): List<ProbeHistoryEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val ts = obj.optLong("ts", 0L)
                        if (ts <= 0L) continue
                        val status = runCatching {
                            ProbeStatus.valueOf(obj.optString("status", ProbeStatus.UNREACHABLE.name))
                        }.getOrDefault(ProbeStatus.UNREACHABLE)
                        val lat = if (obj.has("lat") && !obj.isNull("lat")) obj.optLong("lat") else null
                        val code = if (obj.has("code") && !obj.isNull("code")) obj.optInt("code") else null
                        add(
                            ProbeHistoryEntry(
                                timestampMillis = ts,
                                host = obj.optString("host").ifBlank { RouterConfig.DEFAULT_ROUTER_IP },
                                status = status,
                                latencyMs = lat,
                                httpCode = code
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

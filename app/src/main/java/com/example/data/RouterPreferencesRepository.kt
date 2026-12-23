package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RouterConfig
import com.example.model.RouterProtocol
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.routerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "router_settings"
)

data class StoredPreferences(
    val config: RouterConfig,
    val themeMode: ThemeMode,
    val updateRepoSlug: String = "",
    val lastUpdateCheckMillis: Long = 0L
)

class RouterPreferencesRepository(private val context: Context) {

    private object Keys {
        val ROUTER_NAME = stringPreferencesKey("router_name")
        val ROUTER_HOST = stringPreferencesKey("router_host")
        val ROUTER_PROTOCOL = stringPreferencesKey("router_protocol")
        val ROUTER_PORT = intPreferencesKey("router_port")
        val DESKTOP_MODE_DEFAULT = booleanPreferencesKey("desktop_mode_default")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val LAST_UPDATE_CHECK_MILLIS = androidx.datastore.preferences.core.longPreferencesKey("last_update_check_millis")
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
        val storedPort = prefs[Keys.ROUTER_PORT]

        StoredPreferences(
            config = RouterConfig(
                name = prefs[Keys.ROUTER_NAME]?.takeIf { it.isNotBlank() } ?: "Technicolor MGA5331CLB",
                host = prefs[Keys.ROUTER_HOST]?.takeIf { it.isNotBlank() } ?: RouterConfig.DEFAULT_ROUTER_IP,
                protocol = protocol,
                port = storedPort?.takeIf { it in 1..65535 },
                desktopModeDefault = prefs[Keys.DESKTOP_MODE_DEFAULT] ?: false
            ),
            themeMode = themeMode,
            updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG]?.takeIf { it.isNotBlank() }
                ?: AppUpdateChecker.DEFAULT_UPDATE_REPO,
            lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK_MILLIS] ?: 0L
        )
    }

    suspend fun saveRouterConfig(config: RouterConfig) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.ROUTER_NAME] = config.name.trim().ifBlank { "Technicolor MGA5331CLB" }
            prefs[Keys.ROUTER_HOST] = config.host.trim().ifBlank { RouterConfig.DEFAULT_ROUTER_IP }
            prefs[Keys.ROUTER_PROTOCOL] = config.protocol.name
            if (config.port != null && config.port in 1..65535) {
                prefs[Keys.ROUTER_PORT] = config.port
            } else {
                prefs.remove(Keys.ROUTER_PORT)
            }
            prefs[Keys.DESKTOP_MODE_DEFAULT] = config.desktopModeDefault
        }
    }

    suspend fun saveThemeMode(themeMode: ThemeMode) {
        context.routerDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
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

    suspend fun resetRouterToDefault() {
        saveRouterConfig(RouterConfig())
    }
}

package com.quickmerge.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.quickmerge.app.security.SecretCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "quickmerge")

data class AppSettings(
    val lockTimeoutSeconds: Int = 30,
    val secureScreen: Boolean = true,
    val vpnAppOnly: Boolean = true,
    val vpnAutoConnect: Boolean = false,
    val hasVpnConfig: Boolean = false,
    val clientCertAlias: String? = null,
)

class SettingsStore(private val context: Context, private val cipher: SecretCipher) {

    private object Keys {
        val serverType = stringPreferencesKey("server_type")
        val baseUrl = stringPreferencesKey("base_url")
        val username = stringPreferencesKey("username")
        val token = stringPreferencesKey("token_enc")
        val workspace = stringPreferencesKey("workspace")
        val lockTimeout = intPreferencesKey("lock_timeout")
        val secureScreen = booleanPreferencesKey("secure_screen")
        val vpnConfig = stringPreferencesKey("vpn_config_enc")
        val vpnAppOnly = booleanPreferencesKey("vpn_app_only")
        val vpnAutoConnect = booleanPreferencesKey("vpn_auto_connect")
        val ztnaHeaders = stringPreferencesKey("ztna_headers_enc")
        val clientCertAlias = stringPreferencesKey("client_cert_alias")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            lockTimeoutSeconds = p[Keys.lockTimeout] ?: 30,
            secureScreen = p[Keys.secureScreen] ?: true,
            vpnAppOnly = p[Keys.vpnAppOnly] ?: true,
            vpnAutoConnect = p[Keys.vpnAutoConnect] ?: false,
            hasVpnConfig = p[Keys.vpnConfig] != null,
            clientCertAlias = p[Keys.clientCertAlias],
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun loadAccount(): Account? {
        val p = context.dataStore.data.first()
        val type = p[Keys.serverType]?.let { runCatching { ServerType.valueOf(it) }.getOrNull() } ?: return null
        val token = p[Keys.token]?.let(cipher::decrypt) ?: return null
        return Account(
            type = type,
            baseUrl = p[Keys.baseUrl].orEmpty(),
            username = p[Keys.username].orEmpty(),
            token = token,
            workspace = p[Keys.workspace].orEmpty(),
        )
    }

    suspend fun saveAccount(account: Account) {
        context.dataStore.edit { p ->
            p[Keys.serverType] = account.type.name
            p[Keys.baseUrl] = account.baseUrl
            p[Keys.username] = account.username
            p[Keys.token] = cipher.encrypt(account.token)
            p[Keys.workspace] = account.workspace
        }
    }

    suspend fun clearAccount() {
        context.dataStore.edit { p ->
            listOf<Preferences.Key<*>>(Keys.serverType, Keys.baseUrl, Keys.username, Keys.token, Keys.workspace)
                .forEach { p.remove(it) }
        }
    }

    suspend fun setLockTimeout(seconds: Int) = context.dataStore.edit { it[Keys.lockTimeout] = seconds }
    suspend fun setSecureScreen(enabled: Boolean) = context.dataStore.edit { it[Keys.secureScreen] = enabled }
    suspend fun setVpnAppOnly(enabled: Boolean) = context.dataStore.edit { it[Keys.vpnAppOnly] = enabled }
    suspend fun setVpnAutoConnect(enabled: Boolean) = context.dataStore.edit { it[Keys.vpnAutoConnect] = enabled }

    suspend fun loadVpnConfig(): String? =
        context.dataStore.data.first()[Keys.vpnConfig]?.let(cipher::decrypt)

    suspend fun saveVpnConfig(config: String?) {
        context.dataStore.edit { p ->
            if (config == null) p.remove(Keys.vpnConfig) else p[Keys.vpnConfig] = cipher.encrypt(config)
        }
    }

    suspend fun loadZtnaHeaders(): Map<String, String> {
        val raw = context.dataStore.data.first()[Keys.ztnaHeaders]?.let(cipher::decrypt) ?: return emptyMap()
        return runCatching { Json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    suspend fun saveZtnaHeaders(headers: Map<String, String>) {
        context.dataStore.edit { p ->
            if (headers.isEmpty()) p.remove(Keys.ztnaHeaders)
            else p[Keys.ztnaHeaders] = cipher.encrypt(Json.encodeToString(headers))
        }
    }

    suspend fun setClientCertAlias(alias: String?) {
        context.dataStore.edit { p ->
            if (alias == null) p.remove(Keys.clientCertAlias) else p[Keys.clientCertAlias] = alias
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}

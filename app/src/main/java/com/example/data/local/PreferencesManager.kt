package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "codepocket_prefs")

data class AppSettings(
    val selectedProvider: String = "GROQ",
    val selectedModelId: String = "llama-3.3-70b-versatile",
    val customApiBaseUrl: String = "https://api.openai.com/v1",
    val customModelId: String = "gpt-4o-mini",
    val darkTheme: Boolean = true,
    val autoSendVoice: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val autoFailoverEnabled: Boolean = true,
    val routeAgentsViaGroq: Boolean = true
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val SELECTED_PROVIDER = stringPreferencesKey("selected_provider")
        val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
        val CUSTOM_API_BASE_URL = stringPreferencesKey("custom_api_base_url")
        val CUSTOM_MODEL_ID = stringPreferencesKey("custom_model_id")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_SEND_VOICE = booleanPreferencesKey("auto_send_voice")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val AUTO_FAILOVER_ENABLED = booleanPreferencesKey("auto_failover_enabled")
        val ROUTE_AGENTS_VIA_GROQ = booleanPreferencesKey("route_agents_via_groq")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            selectedProvider = prefs[Keys.SELECTED_PROVIDER] ?: "GROQ",
            selectedModelId = prefs[Keys.SELECTED_MODEL_ID] ?: "llama-3.3-70b-versatile",
            customApiBaseUrl = prefs[Keys.CUSTOM_API_BASE_URL] ?: "https://api.openai.com/v1",
            customModelId = prefs[Keys.CUSTOM_MODEL_ID] ?: "gpt-4o-mini",
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoSendVoice = prefs[Keys.AUTO_SEND_VOICE] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            autoFailoverEnabled = prefs[Keys.AUTO_FAILOVER_ENABLED] ?: true,
            routeAgentsViaGroq = prefs[Keys.ROUTE_AGENTS_VIA_GROQ] ?: true
        )
    }

    suspend fun setSelectedModel(providerId: String, modelId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_PROVIDER] = providerId
            prefs[Keys.SELECTED_MODEL_ID] = modelId
        }
    }

    suspend fun setCustomEndpoint(baseUrl: String, modelId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_API_BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.CUSTOM_MODEL_ID] = modelId.trim()
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoSendVoice(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SEND_VOICE] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setAutoFailoverEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_FAILOVER_ENABLED] = enabled }
    }

    suspend fun setRouteAgentsViaGroq(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ROUTE_AGENTS_VIA_GROQ] = enabled }
    }
}

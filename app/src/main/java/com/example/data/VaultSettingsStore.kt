package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.TelegramAccountConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore by preferencesDataStore(name = "televault_prefs")

class VaultSettingsStore(private val context: Context) {

    private object Keys {
        val API_ID = stringPreferencesKey("telegram_api_id")
        val API_HASH = stringPreferencesKey("telegram_api_hash")
        val PHONE_NUMBER = stringPreferencesKey("telegram_phone_number")
        val USERNAME = stringPreferencesKey("telegram_username")
        val DISPLAY_NAME = stringPreferencesKey("telegram_display_name")
        val SESSION_AUTHORIZED = booleanPreferencesKey("telegram_session_authorized")
        val DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
    }

    val configFlow: Flow<TelegramAccountConfig> = context.vaultDataStore.data.map { prefs ->
        val apiId = prefs[Keys.API_ID].orEmpty()
        val apiHash = prefs[Keys.API_HASH].orEmpty()
        val phoneNumber = prefs[Keys.PHONE_NUMBER].orEmpty()
        val username = prefs[Keys.USERNAME].orEmpty()
        val displayName = prefs[Keys.DISPLAY_NAME].orEmpty()
        val authorized = prefs[Keys.SESSION_AUTHORIZED] ?: false
        val demoMode = prefs[Keys.DEMO_MODE] ?: !authorized
        val darkTheme = prefs[Keys.DARK_THEME] ?: false

        TelegramAccountConfig(
            apiId = apiId,
            apiHash = apiHash,
            phoneNumber = phoneNumber,
            username = username,
            displayName = displayName,
            isSessionAuthorized = authorized,
            demoMode = demoMode,
            darkTheme = darkTheme
        )
    }

    suspend fun saveApiCredentials(apiId: String, apiHash: String, phoneNumber: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.API_ID] = apiId.trim()
            prefs[Keys.API_HASH] = apiHash.trim()
            prefs[Keys.PHONE_NUMBER] = phoneNumber.trim()
        }
    }

    suspend fun markSessionAuthorized(
        username: String,
        phoneNumber: String,
        displayName: String,
        enableConnectedMode: Boolean = true
    ) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.USERNAME] = username.trim()
            if (phoneNumber.isNotBlank()) prefs[Keys.PHONE_NUMBER] = phoneNumber.trim()
            prefs[Keys.DISPLAY_NAME] = displayName.trim()
            prefs[Keys.SESSION_AUTHORIZED] = true
            if (enableConnectedMode) {
                prefs[Keys.DEMO_MODE] = false
            }
        }
    }

    suspend fun clearSession() {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.USERNAME] = ""
            prefs[Keys.DISPLAY_NAME] = ""
            prefs[Keys.SESSION_AUTHORIZED] = false
            prefs[Keys.DEMO_MODE] = true
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEMO_MODE] = enabled
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = enabled
        }
    }
}

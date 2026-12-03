package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sogoPrefsDataStore by preferencesDataStore(name = "sogo_app_preferences")

class AppPreferencesStore(private val context: Context) {

    val themeMode: Flow<ThemeMode> = context.sogoPrefsDataStore.data.map { prefs ->
        ThemeMode.fromStored(prefs[KEY_THEME_MODE])
    }

    val uiLanguageCode: Flow<String> = context.sogoPrefsDataStore.data.map { prefs ->
        prefs[KEY_UI_LANGUAGE] ?: "en"
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sogoPrefsDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setUiLanguageCode(code: String) {
        val normalized = code.trim().lowercase().ifBlank { "en" }
        context.sogoPrefsDataStore.edit { prefs ->
            prefs[KEY_UI_LANGUAGE] = normalized
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_UI_LANGUAGE = stringPreferencesKey("ui_language_code")
    }
}

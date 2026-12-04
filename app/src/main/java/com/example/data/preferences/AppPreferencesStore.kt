package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.chat.MessageAppearanceConfig
import com.example.ui.chat.MessageFontSizeOption
import com.example.ui.chat.MessageTextColorPreset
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

    val messageAppearance: Flow<MessageAppearanceConfig> = context.sogoPrefsDataStore.data.map { prefs ->
        MessageAppearanceConfig(
            fontSize = MessageFontSizeOption.fromKey(prefs[KEY_MESSAGE_FONT_SIZE]),
            colorPreset = MessageTextColorPreset.fromKey(prefs[KEY_MESSAGE_TEXT_COLOR_PRESET]),
            customColorArgb = prefs[KEY_MESSAGE_CUSTOM_COLOR_ARGB] ?: 0xFFFFDF79.toInt()
        )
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

    suspend fun saveMessageAppearance(config: MessageAppearanceConfig) {
        context.sogoPrefsDataStore.edit { prefs ->
            prefs[KEY_MESSAGE_FONT_SIZE] = config.fontSize.key
            prefs[KEY_MESSAGE_TEXT_COLOR_PRESET] = config.colorPreset.key
            prefs[KEY_MESSAGE_CUSTOM_COLOR_ARGB] = config.customColorArgb
        }
    }

    suspend fun resetMessageAppearance() {
        saveMessageAppearance(MessageAppearanceConfig())
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_UI_LANGUAGE = stringPreferencesKey("ui_language_code")
        private val KEY_MESSAGE_FONT_SIZE = stringPreferencesKey("message_font_size")
        private val KEY_MESSAGE_TEXT_COLOR_PRESET = stringPreferencesKey("message_text_color_preset")
        private val KEY_MESSAGE_CUSTOM_COLOR_ARGB = intPreferencesKey("message_custom_color_argb")
    }
}

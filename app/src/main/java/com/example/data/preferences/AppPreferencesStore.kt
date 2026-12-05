package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.call.CallRingtoneConfig
import com.example.call.CallRingtonePreset
import com.example.ui.chat.MessageAppearanceConfig
import com.example.ui.chat.MessageFontSizeOption
import com.example.ui.chat.MessageTextColorPreset
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

    val callRingtoneConfig: Flow<CallRingtoneConfig> = context.sogoPrefsDataStore.data.map { prefs ->
        CallRingtoneConfig(
            ringtoneEnabled = prefs[KEY_RINGTONE_ENABLED] ?: true,
            vibrationEnabled = prefs[KEY_RINGTONE_VIBRATION_ENABLED] ?: true,
            ringtoneVolume = (prefs[KEY_RINGTONE_VOLUME] ?: 0.85f).coerceIn(0f, 1f),
            defaultPreset = CallRingtonePreset.fromKey(prefs[KEY_RINGTONE_DEFAULT_PRESET]),
            audioCallPreset = prefs[KEY_RINGTONE_AUDIO_PRESET]?.let { CallRingtonePreset.fromKey(it) }
                ?: CallRingtonePreset.SOGO_AUDIO_VELVET,
            videoCallPreset = prefs[KEY_RINGTONE_VIDEO_PRESET]?.let { CallRingtonePreset.fromKey(it) }
                ?: CallRingtonePreset.SOGO_VIDEO_CRYSTAL,
            useSeparateCallTypeRingtones = prefs[KEY_RINGTONE_SEPARATE_BY_TYPE] ?: true,
            customAudioUri = prefs[KEY_RINGTONE_CUSTOM_URI]?.takeIf { it.isNotBlank() },
            customAudioDisplayName = prefs[KEY_RINGTONE_CUSTOM_NAME]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getCallRingtoneConfigSnapshot(): CallRingtoneConfig = callRingtoneConfig.first()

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

    suspend fun saveCallRingtoneConfig(config: CallRingtoneConfig) {
        context.sogoPrefsDataStore.edit { prefs ->
            prefs[KEY_RINGTONE_ENABLED] = config.ringtoneEnabled
            prefs[KEY_RINGTONE_VIBRATION_ENABLED] = config.vibrationEnabled
            prefs[KEY_RINGTONE_VOLUME] = config.sanitizedVolume
            prefs[KEY_RINGTONE_DEFAULT_PRESET] = config.defaultPreset.key
            prefs[KEY_RINGTONE_AUDIO_PRESET] = config.audioCallPreset.key
            prefs[KEY_RINGTONE_VIDEO_PRESET] = config.videoCallPreset.key
            prefs[KEY_RINGTONE_SEPARATE_BY_TYPE] = config.useSeparateCallTypeRingtones
            val cleanUri = config.customAudioUri?.trim()?.takeIf { it.isNotBlank() }
            if (cleanUri != null) {
                prefs[KEY_RINGTONE_CUSTOM_URI] = cleanUri
            } else {
                prefs.remove(KEY_RINGTONE_CUSTOM_URI)
            }
            val cleanName = config.customAudioDisplayName?.trim()?.takeIf { it.isNotBlank() }
            if (cleanName != null) {
                prefs[KEY_RINGTONE_CUSTOM_NAME] = SogoEmojiTextHelper.safeTruncate(cleanName, 80)
            } else {
                prefs.remove(KEY_RINGTONE_CUSTOM_NAME)
            }
        }
    }

    suspend fun resetCallRingtoneConfig() {
        saveCallRingtoneConfig(CallRingtoneConfig())
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_UI_LANGUAGE = stringPreferencesKey("ui_language_code")
        private val KEY_MESSAGE_FONT_SIZE = stringPreferencesKey("message_font_size")
        private val KEY_MESSAGE_TEXT_COLOR_PRESET = stringPreferencesKey("message_text_color_preset")
        private val KEY_MESSAGE_CUSTOM_COLOR_ARGB = intPreferencesKey("message_custom_color_argb")

        private val KEY_RINGTONE_ENABLED = booleanPreferencesKey("call_ringtone_enabled")
        private val KEY_RINGTONE_VIBRATION_ENABLED = booleanPreferencesKey("call_ringtone_vibration_enabled")
        private val KEY_RINGTONE_VOLUME = floatPreferencesKey("call_ringtone_volume")
        private val KEY_RINGTONE_DEFAULT_PRESET = stringPreferencesKey("call_ringtone_default_preset")
        private val KEY_RINGTONE_AUDIO_PRESET = stringPreferencesKey("call_ringtone_audio_preset")
        private val KEY_RINGTONE_VIDEO_PRESET = stringPreferencesKey("call_ringtone_video_preset")
        private val KEY_RINGTONE_SEPARATE_BY_TYPE = booleanPreferencesKey("call_ringtone_separate_by_type")
        private val KEY_RINGTONE_CUSTOM_URI = stringPreferencesKey("call_ringtone_custom_uri")
        private val KEY_RINGTONE_CUSTOM_NAME = stringPreferencesKey("call_ringtone_custom_name")
    }
}

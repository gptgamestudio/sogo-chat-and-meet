package com.example.call

import com.example.R

enum class CallRingtonePreset(
    val key: String,
    val label: String,
    val subtitle: String,
    val rawResId: Int?
) {
    SOGO_DEFAULT(
        key = "sogo_default",
        label = "SOGO Signature Chime",
        subtitle = "Warm golden marimba chime",
        rawResId = R.raw.sogo_ringtone_default
    ),
    SOGO_AUDIO_VELVET(
        key = "sogo_audio_velvet",
        label = "Velvet Pulse",
        subtitle = "Distinct duet tone for voice calls",
        rawResId = R.raw.sogo_ringtone_audio
    ),
    SOGO_VIDEO_CRYSTAL(
        key = "sogo_video_crystal",
        label = "Crystal Sparkle",
        subtitle = "Bright chime for video calls",
        rawResId = R.raw.sogo_ringtone_video
    ),
    SOGO_GENTLE_BREEZE(
        key = "sogo_gentle_breeze",
        label = "Gentle Breeze",
        subtitle = "Soft ambient bell cadence",
        rawResId = R.raw.sogo_ringtone_gentle
    ),
    SYSTEM_DEFAULT(
        key = "system_default",
        label = "Phone Default Ringtone",
        subtitle = "Uses your device system ringtone",
        rawResId = null
    ),
    CUSTOM_DEVICE_AUDIO(
        key = "custom_device_audio",
        label = "Custom Audio / Music",
        subtitle = "Audio file picked from this device",
        rawResId = null
    );

    companion object {
        fun fromKey(raw: String?): CallRingtonePreset =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: SOGO_DEFAULT

        fun builtInPresets(): List<CallRingtonePreset> = listOf(
            SOGO_DEFAULT,
            SOGO_AUDIO_VELVET,
            SOGO_VIDEO_CRYSTAL,
            SOGO_GENTLE_BREEZE,
            SYSTEM_DEFAULT
        )
    }
}

data class CallRingtoneConfig(
    val ringtoneEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ringtoneVolume: Float = 0.85f,
    val defaultPreset: CallRingtonePreset = CallRingtonePreset.SOGO_DEFAULT,
    val audioCallPreset: CallRingtonePreset = CallRingtonePreset.SOGO_AUDIO_VELVET,
    val videoCallPreset: CallRingtonePreset = CallRingtonePreset.SOGO_VIDEO_CRYSTAL,
    val useSeparateCallTypeRingtones: Boolean = true,
    val customAudioUri: String? = null,
    val customAudioDisplayName: String? = null
) {
    val sanitizedVolume: Float
        get() = ringtoneVolume.coerceIn(0f, 1f)

    fun resolveEffectivePreset(callType: String): CallRingtonePreset {
        val candidate = if (!useSeparateCallTypeRingtones) {
            defaultPreset
        } else if (callType.equals("AUDIO", ignoreCase = true)) {
            audioCallPreset
        } else {
            videoCallPreset
        }
        return if (candidate == CallRingtonePreset.CUSTOM_DEVICE_AUDIO && customAudioUri.isNullOrBlank()) {
            val fallback = if (defaultPreset != CallRingtonePreset.CUSTOM_DEVICE_AUDIO) {
                defaultPreset
            } else {
                CallRingtonePreset.SOGO_DEFAULT
            }
            fallback
        } else {
            candidate
        }
    }
}

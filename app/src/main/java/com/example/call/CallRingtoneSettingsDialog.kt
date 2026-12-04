package com.example.call

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineGold
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallRingtoneSettingsDialog(
    currentConfig: CallRingtoneConfig,
    onDismiss: () -> Unit,
    onResetDefault: () -> Unit,
    onSave: (CallRingtoneConfig) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalSogoPalette.current
    val ringtonePlayer = remember(context) { CallRingtonePlayer.shared(context) }
    val playbackStatus by ringtonePlayer.playbackState.collectAsState()

    DisposableEffect(ringtonePlayer) {
        onDispose {
            if (ringtonePlayer.playbackState.value.isPreviewing) {
                ringtonePlayer.stopAll()
            }
        }
    }

    var ringtoneEnabled by remember(currentConfig) { mutableStateOf(currentConfig.ringtoneEnabled) }
    var vibrationEnabled by remember(currentConfig) { mutableStateOf(currentConfig.vibrationEnabled) }
    var volume by remember(currentConfig) { mutableFloatStateOf(currentConfig.sanitizedVolume) }
    var useSeparateByType by remember(currentConfig) {
        mutableStateOf(currentConfig.useSeparateCallTypeRingtones)
    }
    var selectedTargetTab by remember { mutableStateOf("DEFAULT") } // DEFAULT, AUDIO, VIDEO
    var defaultPreset by remember(currentConfig) { mutableStateOf(currentConfig.defaultPreset) }
    var audioPreset by remember(currentConfig) { mutableStateOf(currentConfig.audioCallPreset) }
    var videoPreset by remember(currentConfig) { mutableStateOf(currentConfig.videoCallPreset) }
    var customUri by remember(currentConfig) { mutableStateOf(currentConfig.customAudioUri) }
    var customDisplayName by remember(currentConfig) { mutableStateOf(currentConfig.customAudioDisplayName) }
    var pickerNotice by remember { mutableStateOf<String?>(null) }

    val activePresetForTab = when (selectedTargetTab) {
        "AUDIO" -> audioPreset
        "VIDEO" -> videoPreset
        else -> defaultPreset
    }

    fun assignPresetToCurrentTab(preset: CallRingtonePreset) {
        when (selectedTargetTab) {
            "AUDIO" -> audioPreset = preset
            "VIDEO" -> videoPreset = preset
            else -> {
                defaultPreset = preset
                if (!useSeparateByType) {
                    audioPreset = preset
                    videoPreset = preset
                }
            }
        }
    }

    val audioDocumentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val displayName = resolveAudioDisplayName(context, uri)
        customUri = uri.toString()
        customDisplayName = displayName
        assignPresetToCurrentTab(CallRingtonePreset.CUSTOM_DEVICE_AUDIO)
        pickerNotice = "Selected custom audio: $displayName"
    }

    val canUseFullScreen = remember(context) {
        IncomingCallNotificationHelper.canUseFullScreenIntent(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        titleContentColor = GoldLight,
        textContentColor = palette.textPrimary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = GoldAccent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Call Ringtones & Sound",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable incoming call ringtone", fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = ringtoneEnabled,
                        onCheckedChange = { ringtoneEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldLight, checkedTrackColor = BurgundyPrimary),
                        modifier = Modifier.testTag("ringtone_enabled_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vibrate on incoming call", fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = vibrationEnabled,
                        onCheckedChange = { vibrationEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldLight, checkedTrackColor = BurgundyPrimary),
                        modifier = Modifier.testTag("ringtone_vibration_switch")
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Ringtone Volume", color = palette.textMuted, fontSize = 12.sp)
                        Text(
                            text = "${(volume * 100f).roundToInt()}%",
                            color = GoldAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = volume,
                        onValueChange = { volume = it },
                        valueRange = 0f..1f,
                        enabled = ringtoneEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = GoldAccent,
                            activeTrackColor = BurgundyPrimary
                        ),
                        modifier = Modifier.testTag("ringtone_volume_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Distinct tone for Audio vs Video calls",
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = useSeparateByType,
                        onCheckedChange = {
                            useSeparateByType = it
                            if (!it) selectedTargetTab = "DEFAULT"
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldLight, checkedTrackColor = BurgundyPrimary),
                        modifier = Modifier.testTag("ringtone_separate_by_type_switch")
                    )
                }

                HorizontalDivider(color = palette.outline.copy(alpha = 0.4f))

                if (useSeparateByType) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "DEFAULT" to "Default",
                            "AUDIO" to "Voice Calls",
                            "VIDEO" to "Video Calls"
                        ).forEach { (tabKey, tabLabel) ->
                            FilterChip(
                                selected = selectedTargetTab == tabKey,
                                onClick = { selectedTargetTab = tabKey },
                                label = { Text(tabLabel, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BurgundyPrimary,
                                    selectedLabelColor = GoldLight
                                ),
                                modifier = Modifier.testTag("ringtone_tab_${tabKey.lowercase()}")
                            )
                        }
                    }
                }

                Text(
                    text = "Select Tone",
                    color = GoldAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { audioDocumentPicker.launch(arrayOf("audio/*")) },
                        border = BorderStroke(1.dp, OutlineGold),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ringtone_choose_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = "Choose custom audio file",
                            tint = GoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Choose Audio", color = GoldAccent, fontSize = 12.sp)
                    }

                    val isPreviewing = playbackStatus.isPreviewing
                    OutlinedButton(
                        onClick = {
                            if (isPreviewing) {
                                ringtonePlayer.stopAll()
                            } else {
                                val started = ringtonePlayer.startPreview(
                                    preset = activePresetForTab,
                                    volume = if (ringtoneEnabled) volume else 0.7f,
                                    customAudioUri = customUri
                                )
                                if (!started) {
                                    pickerNotice = "Unable to preview audio on this device right now."
                                }
                            }
                        },
                        border = BorderStroke(1.dp, if (isPreviewing) GoldLight else palette.outline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ringtone_preview_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = if (isPreviewing) "Stop preview" else "Preview ringtone",
                            tint = GoldLight,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPreviewing) "Stop" else "Preview", color = GoldLight, fontSize = 12.sp)
                    }
                }

                val choices = buildList {
                    addAll(CallRingtonePreset.builtInPresets())
                    if (!customUri.isNullOrBlank()) {
                        add(CallRingtonePreset.CUSTOM_DEVICE_AUDIO)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.forEach { preset ->
                        val isSelected = activePresetForTab == preset
                        val label = if (preset == CallRingtonePreset.CUSTOM_DEVICE_AUDIO && !customDisplayName.isNullOrBlank()) {
                            "Custom: $customDisplayName"
                        } else {
                            preset.label
                        }
                        Surface(
                            onClick = { assignPresetToCurrentTab(preset) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) BurgundyPrimary.copy(alpha = 0.25f) else palette.surfaceVariant,
                            border = BorderStroke(1.dp, if (isSelected) GoldAccent else palette.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ringtone_preset_${preset.key}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) GoldLight else palette.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        text = preset.subtitle,
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                if (isSelected) {
                                    Text(
                                        text = "Selected",
                                        color = OnlineGreen,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (!pickerNotice.isNullOrBlank()) {
                    Text(
                        text = pickerNotice.orEmpty(),
                        color = GoldLight,
                        fontSize = 11.sp
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !canUseFullScreen) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BurgundyPrimary.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, OutlineGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = GoldLight,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Full-Screen Lockscreen Call Alerts Disabled",
                                    color = GoldLight,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Heads-up call notifications still work. Enable Full-Screen Alerts in Android settings to wake the lock screen automatically.",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                            TextButton(
                                onClick = {
                                    IncomingCallNotificationHelper
                                        .buildManageFullScreenIntentSettingsIntent(context)
                                        ?.let { intent ->
                                            runCatching { context.startActivity(intent) }
                                        }
                                },
                                modifier = Modifier.testTag("open_fullscreen_intent_settings_button")
                            ) {
                                Text("Open Android Full-Screen Alert Settings", color = GoldAccent, fontSize = 12.sp)
                            }
                        }
                    }
                }

                TextButton(
                    onClick = {
                        ringtoneEnabled = true
                        vibrationEnabled = true
                        volume = 0.85f
                        useSeparateByType = true
                        defaultPreset = CallRingtonePreset.SOGO_DEFAULT
                        audioPreset = CallRingtonePreset.SOGO_AUDIO_VELVET
                        videoPreset = CallRingtonePreset.SOGO_VIDEO_CRYSTAL
                        customUri = null
                        customDisplayName = null
                        pickerNotice = "Restored default SOGO ringtones."
                        onResetDefault()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("ringtone_restore_default_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restore Default Ringtones", color = palette.textMuted, fontSize = 12.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textMuted)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    ringtonePlayer.stopAll()
                    onSave(
                        CallRingtoneConfig(
                            ringtoneEnabled = ringtoneEnabled,
                            vibrationEnabled = vibrationEnabled,
                            ringtoneVolume = volume.coerceIn(0f, 1f),
                            defaultPreset = defaultPreset,
                            audioCallPreset = audioPreset,
                            videoCallPreset = videoPreset,
                            useSeparateCallTypeRingtones = useSeparateByType,
                            customAudioUri = customUri,
                            customAudioDisplayName = customDisplayName
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary),
                modifier = Modifier.testTag("ringtone_save_button")
            ) {
                Text("Save", color = GoldLight, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun resolveAudioDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)?.trim()
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Custom Audio"
}

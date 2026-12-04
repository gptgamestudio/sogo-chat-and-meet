package com.example.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextWhite

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageAppearanceDialog(
    currentConfig: MessageAppearanceConfig,
    onDismiss: () -> Unit,
    onResetDefault: () -> Unit,
    onSave: (MessageAppearanceConfig) -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) GoldLight else BurgundyPrimary

    var selectedFontSize by remember(currentConfig) { mutableStateOf(currentConfig.fontSize) }
    var selectedPreset by remember(currentConfig) { mutableStateOf(currentConfig.colorPreset) }
    var customArgb by remember(currentConfig) { mutableIntStateOf(currentConfig.customColorArgb) }

    val initialColor = Color(customArgb)
    var redChannel by remember(customArgb) { mutableFloatStateOf(initialColor.red) }
    var greenChannel by remember(customArgb) { mutableFloatStateOf(initialColor.green) }
    var blueChannel by remember(customArgb) { mutableFloatStateOf(initialColor.blue) }

    val draftConfig = MessageAppearanceConfig(
        fontSize = selectedFontSize,
        colorPreset = selectedPreset,
        customColorArgb = customArgb
    )
    val requestedColor = draftConfig.resolveRequestedColor()
    val incomingPreviewColors = MessageAppearanceContrast.resolveReadableColors(
        requestedTextColor = requestedColor,
        defaultBubbleColor = palette.card,
        defaultTextColor = palette.textPrimary
    )
    val outgoingPreviewColors = MessageAppearanceContrast.resolveReadableColors(
        requestedTextColor = requestedColor,
        defaultBubbleColor = BurgundyPrimary,
        defaultTextColor = TextWhite
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("message_appearance_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, OutlineGold)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Chat Text & Color",
                                color = accentHeader,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Personalize how messages look on your device",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close appearance settings",
                            tint = palette.textMuted
                        )
                    }
                }

                // Live Preview Section
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.background,
                    border = BorderStroke(1.dp, palette.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("message_appearance_live_preview")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "LIVE PREVIEW (${selectedFontSize.label} • ${selectedFontSize.fontSizeSp.toInt()}sp)",
                            color = accentHeader,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )

                        // Incoming bubble sample
                        Surface(
                            shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                            color = incomingPreviewColors.bubbleBackground,
                            border = BorderStroke(1.dp, palette.outline),
                            modifier = Modifier.fillMaxWidth(0.86f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Kumusta! Looking forward to our coffee chat ☕",
                                    color = incomingPreviewColors.textColor,
                                    fontSize = selectedFontSize.fontSizeSp.sp,
                                    lineHeight = selectedFontSize.lineHeightSp.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "2:14 PM",
                                        color = if (incomingPreviewColors.bubbleBackground.luminance() < 0.35f) {
                                            GoldLight.copy(alpha = 0.8f)
                                        } else {
                                            palette.textDim
                                        },
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        // Outgoing bubble sample
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Surface(
                                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                                color = outgoingPreviewColors.bubbleBackground,
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth(0.86f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Sounds great! See you at 4 PM ✨",
                                        color = outgoingPreviewColors.textColor,
                                        fontSize = selectedFontSize.fontSizeSp.sp,
                                        lineHeight = selectedFontSize.lineHeightSp.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "2:15 PM",
                                            color = if (outgoingPreviewColors.bubbleBackground.luminance() < 0.35f) {
                                                GoldLight.copy(alpha = 0.8f)
                                            } else {
                                                palette.textDim
                                            },
                                            fontSize = 10.sp
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.DoneAll,
                                            contentDescription = "Read",
                                            tint = if (outgoingPreviewColors.bubbleBackground.luminance() < 0.35f) {
                                                GoldLight
                                            } else {
                                                BurgundyPrimary
                                            },
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (incomingPreviewColors.contrastAdjusted || outgoingPreviewColors.contrastAdjusted) {
                            Text(
                                text = "Auto-contrast protection active so text stays readable.",
                                color = OnlineGreen,
                                fontSize = 11.sp,
                                modifier = Modifier.testTag("message_appearance_contrast_notice")
                            )
                        }
                    }
                }

                // Font Size Selector
                Text(
                    text = "MESSAGE FONT SIZE",
                    color = accentHeader,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MessageFontSizeOption.entries.forEach { option ->
                        val isSelected = selectedFontSize == option
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFontSize = option },
                            label = {
                                Text(
                                    text = option.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BurgundyPrimary,
                                selectedLabelColor = GoldLight
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("font_size_option_${option.key.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = palette.outline.copy(alpha = 0.5f))

                // Font Color Swatches
                Text(
                    text = "MESSAGE TEXT COLOR",
                    color = accentHeader,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MessageTextColorPreset.entries.forEach { preset ->
                        val isSelected = selectedPreset == preset
                        val swatchColor = when (preset) {
                            MessageTextColorPreset.DEFAULT_AUTO -> palette.textPrimary
                            MessageTextColorPreset.CUSTOM -> Color(customArgb)
                            else -> preset.colorArgb?.let { Color(it) } ?: palette.textPrimary
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedPreset = preset }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("color_preset_${preset.key.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) GoldAccent else palette.outline,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected ${preset.label}",
                                        tint = if (swatchColor.luminance() > 0.45f) Color.Black else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = preset.label,
                                color = if (isSelected) accentHeader else palette.textMuted,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Custom Color Picker Sliders
                if (selectedPreset == MessageTextColorPreset.CUSTOM) {
                    val hexString = remember(customArgb) {
                        "#%06X".format(0xFFFFFF and customArgb)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_color_picker_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Custom Color Picker",
                                    color = accentHeader,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = hexString,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            RgbSliderRow("R", redChannel, Color(0xFFFF5252), palette.textMuted) {
                                redChannel = it
                                customArgb = Color(redChannel, greenChannel, blueChannel, 1f).toArgb()
                            }
                            RgbSliderRow("G", greenChannel, Color(0xFF4CAF50), palette.textMuted) {
                                greenChannel = it
                                customArgb = Color(redChannel, greenChannel, blueChannel, 1f).toArgb()
                            }
                            RgbSliderRow("B", blueChannel, Color(0xFF448AFF), palette.textMuted) {
                                blueChannel = it
                                customArgb = Color(redChannel, greenChannel, blueChannel, 1f).toArgb()
                            }
                        }
                    }
                }

                // Actions: Reset Default, Cancel, Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedFontSize = MessageFontSizeOption.MEDIUM
                            selectedPreset = MessageTextColorPreset.DEFAULT_AUTO
                            customArgb = 0xFFFFDF79.toInt()
                            onResetDefault()
                        },
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("message_appearance_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset to default",
                            tint = accentHeader,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", color = palette.textPrimary, fontSize = 12.sp)
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("message_appearance_cancel_button")
                    ) {
                        Text("Cancel", color = palette.textMuted)
                    }

                    Button(
                        onClick = { onSave(draftConfig) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BurgundyPrimary,
                            contentColor = TextWhite
                        ),
                        border = BorderStroke(1.dp, GoldAccent),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("message_appearance_save_button")
                    ) {
                        Text("Save", color = GoldLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RgbSliderRow(
    channelLabel: String,
    value: Float,
    trackColor: Color,
    labelColor: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$channelLabel ${(value * 255).toInt()}",
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(44.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = trackColor,
                activeTrackColor = trackColor
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

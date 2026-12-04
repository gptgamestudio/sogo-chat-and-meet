package com.example.ui.chat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

enum class MessageFontSizeOption(
    val key: String,
    val label: String,
    val fontSizeSp: Float,
    val lineHeightSp: Float
) {
    EXTRA_SMALL("EXTRA_SMALL", "Extra Small", 12f, 17f),
    SMALL("SMALL", "Small", 13f, 18.5f),
    MEDIUM("MEDIUM", "Medium", 14f, 20f),
    LARGE("LARGE", "Large", 16f, 23f),
    EXTRA_LARGE("EXTRA_LARGE", "Extra Large", 19f, 27f);

    companion object {
        fun fromKey(value: String?): MessageFontSizeOption =
            entries.firstOrNull { it.key.equals(value, ignoreCase = true) } ?: MEDIUM
    }
}

enum class MessageTextColorPreset(
    val key: String,
    val label: String,
    val colorArgb: Int?
) {
    DEFAULT_AUTO("DEFAULT_AUTO", "Default", null),
    WHITE("WHITE", "White", 0xFFFFFFFF.toInt()),
    BLACK("BLACK", "Black", 0xFF141216.toInt()),
    RED("RED", "Red", 0xFFFF6B6B.toInt()),
    BLUE("BLUE", "Blue", 0xFF5FA8FF.toInt()),
    GREEN("GREEN", "Green", 0xFF39D98A.toInt()),
    YELLOW("YELLOW", "Yellow", 0xFFFFDF79.toInt()),
    PINK("PINK", "Pink", 0xFFFF80B5.toInt()),
    PURPLE("PURPLE", "Purple", 0xFFC792EA.toInt()),
    CUSTOM("CUSTOM", "Custom", null);

    companion object {
        fun fromKey(value: String?): MessageTextColorPreset =
            entries.firstOrNull { it.key.equals(value, ignoreCase = true) } ?: DEFAULT_AUTO
    }
}

data class MessageAppearanceConfig(
    val fontSize: MessageFontSizeOption = MessageFontSizeOption.MEDIUM,
    val colorPreset: MessageTextColorPreset = MessageTextColorPreset.DEFAULT_AUTO,
    val customColorArgb: Int = 0xFFFFDF79.toInt()
) {
    fun resolveRequestedColor(): Color? = when (colorPreset) {
        MessageTextColorPreset.DEFAULT_AUTO -> null
        MessageTextColorPreset.CUSTOM -> Color(customColorArgb)
        else -> colorPreset.colorArgb?.let { Color(it) }
    }
}

data class ReadableBubbleColors(
    val bubbleBackground: Color,
    val textColor: Color,
    val contrastAdjusted: Boolean
)

object MessageAppearanceContrast {
    const val MIN_READABLE_CONTRAST_RATIO = 4.5f

    fun contrastRatio(foreground: Color, background: Color): Float {
        val lumA = foreground.luminance()
        val lumB = background.luminance()
        val lighter = maxOf(lumA, lumB)
        val darker = minOf(lumA, lumB)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    /**
     * Resolves a readable text + bubble background combination. If the user's chosen text
     * color would have insufficient WCAG contrast against the default bubble surface (for instance,
     * White or Yellow on Warm Ivory light-mode incoming bubbles, or Black on dark Burgundy outgoing
     * bubbles), the bubble surface or text brightness is safely adapted so text never becomes invisible.
     */
    fun resolveReadableColors(
        requestedTextColor: Color?,
        defaultBubbleColor: Color,
        defaultTextColor: Color
    ): ReadableBubbleColors {
        if (requestedTextColor == null) {
            return ReadableBubbleColors(
                bubbleBackground = defaultBubbleColor,
                textColor = defaultTextColor,
                contrastAdjusted = false
            )
        }

        val initialRatio = contrastRatio(requestedTextColor, defaultBubbleColor)
        if (initialRatio >= MIN_READABLE_CONTRAST_RATIO) {
            return ReadableBubbleColors(
                bubbleBackground = defaultBubbleColor,
                textColor = requestedTextColor,
                contrastAdjusted = false
            )
        }

        // Light text on bright bubble -> darken incoming bubble container safely to preserve text color
        if (requestedTextColor.luminance() > 0.45f) {
            val darkSurfaceCandidate = Color(0xFF1E1B24)
            if (contrastRatio(requestedTextColor, darkSurfaceCandidate) >= MIN_READABLE_CONTRAST_RATIO) {
                return ReadableBubbleColors(
                    bubbleBackground = darkSurfaceCandidate,
                    textColor = requestedTextColor,
                    contrastAdjusted = true
                )
            }
        } else {
            // Very dark text (e.g. Black) on dark outgoing bubble -> brighten bubble softly
            val lightRoseCandidate = Color(0xFFF3DCE2)
            if (contrastRatio(requestedTextColor, lightRoseCandidate) >= MIN_READABLE_CONTRAST_RATIO) {
                return ReadableBubbleColors(
                    bubbleBackground = lightRoseCandidate,
                    textColor = requestedTextColor,
                    contrastAdjusted = true
                )
            }
        }

        // Mid-luminance accent color failing contrast -> boost brightness or darkness of text
        val isDarkBubble = defaultBubbleColor.luminance() < 0.35f
        val shifted = shiftColorForContrast(requestedTextColor, defaultBubbleColor, preferLighter = isDarkBubble)
        return ReadableBubbleColors(
            bubbleBackground = defaultBubbleColor,
            textColor = shifted,
            contrastAdjusted = shifted.toArgb() != requestedTextColor.toArgb()
        )
    }

    private fun shiftColorForContrast(color: Color, background: Color, preferLighter: Boolean): Color {
        var r = color.red
        var g = color.green
        var b = color.blue
        for (step in 1..10) {
            val factor = step / 10f
            val candR = if (preferLighter) r + (1f - r) * factor else r * (1f - factor)
            val candG = if (preferLighter) g + (1f - g) * factor else g * (1f - factor)
            val candB = if (preferLighter) b + (1f - b) * factor else b * (1f - factor)
            val candidate = Color(candR, candG, candB, 1f)
            if (contrastRatio(candidate, background) >= MIN_READABLE_CONTRAST_RATIO) {
                return candidate
            }
        }
        return if (preferLighter) Color.White else Color(0xFF141216)
    }
}

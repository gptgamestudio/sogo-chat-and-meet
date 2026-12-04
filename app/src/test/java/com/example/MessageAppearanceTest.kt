package com.example

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferencesStore
import com.example.ui.chat.MessageAppearanceConfig
import com.example.ui.chat.MessageAppearanceContrast
import com.example.ui.chat.MessageFontSizeOption
import com.example.ui.chat.MessageTextColorPreset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class MessageAppearanceTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun fontSizeOptions_scaleMonotonicallyAndFallbackToMedium() {
        val sizes = MessageFontSizeOption.entries.map { it.fontSizeSp }
        assertEquals(listOf(12f, 13f, 14f, 16f, 19f), sizes)
        assertEquals(MessageFontSizeOption.MEDIUM, MessageFontSizeOption.fromKey(null))
        assertEquals(MessageFontSizeOption.MEDIUM, MessageFontSizeOption.fromKey("UNKNOWN"))
        assertEquals(MessageFontSizeOption.EXTRA_LARGE, MessageFontSizeOption.fromKey("extra_large"))
    }

    @Test
    fun colorPresets_resolveExpectedColorsIncludingCustomArgb() {
        val defaultConfig = MessageAppearanceConfig()
        assertNull(defaultConfig.resolveRequestedColor())

        val pinkConfig = MessageAppearanceConfig(colorPreset = MessageTextColorPreset.PINK)
        assertEquals(Color(0xFFFF80B5.toInt()), pinkConfig.resolveRequestedColor())

        val customArgb = 0xFF22D3EE.toInt()
        val customConfig = MessageAppearanceConfig(
            colorPreset = MessageTextColorPreset.CUSTOM,
            customColorArgb = customArgb
        )
        assertEquals(Color(customArgb), customConfig.resolveRequestedColor())
    }

    @Test
    fun contrastProtection_guaranteesWcagReadabilityAcrossLightAndDarkBubbles() {
        val bubbles = listOf(
            "Light Incoming (Warm Ivory)" to (Color(0xFFFAF5F2) to Color(0xFF1C1618)),
            "Light Outgoing (Burgundy)" to (Color(0xFF8B162C) to Color.White),
            "Dark Incoming (Matte Black)" to (Color(0xFF17161B) to Color(0xFFF3EFEA)),
            "Dark Outgoing (Burgundy)" to (Color(0xFF800020) to Color.White)
        )

        bubbles.forEach { (label, pair) ->
            val (bubbleBg, defaultText) = pair

            // Default auto preserves exact theme styling
            val autoResolved = MessageAppearanceContrast.resolveReadableColors(
                requestedTextColor = null,
                defaultBubbleColor = bubbleBg,
                defaultTextColor = defaultText
            )
            assertFalse(autoResolved.contrastAdjusted)
            assertEquals(bubbleBg, autoResolved.bubbleBackground)
            assertEquals(defaultText, autoResolved.textColor)

            // Every color preset + sample custom mid-tone must meet WCAG >= 4.5:1 ratio
            val testColors = MessageTextColorPreset.entries
                .mapNotNull { it.colorArgb?.let { argb -> Color(argb) } } +
                listOf(Color(0xFF111111), Color(0xFFFFFFFF), Color(0xFF7B61FF))

            testColors.forEach { requested ->
                val resolved = MessageAppearanceContrast.resolveReadableColors(
                    requestedTextColor = requested,
                    defaultBubbleColor = bubbleBg,
                    defaultTextColor = defaultText
                )
                val ratio = MessageAppearanceContrast.contrastRatio(
                    foreground = resolved.textColor,
                    background = resolved.bubbleBackground
                )
                assertTrue(
                    "Low contrast ($ratio) on $label for color=$requested",
                    ratio >= MessageAppearanceContrast.MIN_READABLE_CONTRAST_RATIO
                )
            }
        }
    }

    @Test
    fun appPreferencesStore_persistsAndResetsMessageAppearanceAcrossInstances() = runTest {
        val storeA = AppPreferencesStore(app)
        val savedConfig = MessageAppearanceConfig(
            fontSize = MessageFontSizeOption.EXTRA_LARGE,
            colorPreset = MessageTextColorPreset.CUSTOM,
            customColorArgb = 0xFF38BDF8.toInt()
        )
        storeA.saveMessageAppearance(savedConfig)

        // Fresh AppPreferencesStore instance simulates app restart
        val storeB = AppPreferencesStore(app)
        val restored = storeB.messageAppearance.first()
        assertEquals(MessageFontSizeOption.EXTRA_LARGE, restored.fontSize)
        assertEquals(MessageTextColorPreset.CUSTOM, restored.colorPreset)
        assertEquals(0xFF38BDF8.toInt(), restored.customColorArgb)

        storeB.resetMessageAppearance()
        val afterReset = AppPreferencesStore(app).messageAppearance.first()
        assertEquals(MessageFontSizeOption.MEDIUM, afterReset.fontSize)
        assertEquals(MessageTextColorPreset.DEFAULT_AUTO, afterReset.colorPreset)
    }
}

package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT;

    companion object {
        fun fromStored(value: String?): ThemeMode = when (value?.uppercase()) {
            "LIGHT" -> LIGHT
            "DARK" -> DARK
            else -> SYSTEM
        }
    }
}

@Immutable
data class SogoPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val surfaceVariant: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val textDim: Color,
    val outline: Color,
    val gold: Color,
    val goldSoft: Color,
    val goldContainer: Color,
    val burgundy: Color,
    val burgundyContainer: Color,
    val navBarBackground: Color
)

private val DarkSogoPalette = SogoPalette(
    isDark = true,
    background = MatteBlackBackground,
    surface = MatteBlackSurface,
    card = MatteBlackCard,
    surfaceVariant = MatteBlackSurfaceVariant,
    textPrimary = TextWhite,
    textMuted = TextMuted,
    textDim = TextDim,
    outline = OutlineSubtle,
    gold = GoldAccent,
    goldSoft = GoldLight,
    goldContainer = GoldContainer,
    burgundy = BurgundyPrimary,
    burgundyContainer = BurgundyContainer,
    navBarBackground = Color(0xFF141318)
)

private val LightSogoPalette = SogoPalette(
    isDark = false,
    background = WarmIvoryBackground,
    surface = WarmIvorySurface,
    card = WarmIvoryCard,
    surfaceVariant = WarmIvorySurfaceVariant,
    textPrimary = TextCharcoal,
    textMuted = TextCharcoalMuted,
    textDim = TextCharcoalDim,
    outline = OutlineWarmSubtle,
    gold = GoldDark,
    goldSoft = GoldAccent,
    goldContainer = GoldLightContainer,
    burgundy = BurgundyPrimary,
    burgundyContainer = BurgundyLightContainer,
    navBarBackground = WarmIvorySurface
)

val LocalSogoPalette = staticCompositionLocalOf { DarkSogoPalette }

private val SogoDarkColorScheme = darkColorScheme(
    primary = BurgundyPrimary,
    onPrimary = TextWhite,
    primaryContainer = BurgundyContainer,
    onPrimaryContainer = GoldLight,
    secondary = GoldAccent,
    onSecondary = MatteBlackBackground,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = GoldLight,
    tertiary = BurgundyLight,
    onTertiary = TextWhite,
    background = MatteBlackBackground,
    onBackground = TextWhite,
    surface = MatteBlackSurface,
    onSurface = TextWhite,
    surfaceVariant = MatteBlackSurfaceVariant,
    onSurfaceVariant = TextMuted,
    outline = OutlineSubtle,
    error = AlertRed,
    onError = TextWhite
)

private val SogoLightColorScheme = lightColorScheme(
    primary = BurgundyPrimary,
    onPrimary = TextWhite,
    primaryContainer = BurgundyLightContainer,
    onPrimaryContainer = BurgundyDark,
    secondary = GoldDark,
    onSecondary = TextWhite,
    secondaryContainer = GoldLightContainer,
    onSecondaryContainer = TextCharcoal,
    tertiary = BurgundyLight,
    onTertiary = TextWhite,
    background = WarmIvoryBackground,
    onBackground = TextCharcoal,
    surface = WarmIvorySurface,
    onSurface = TextCharcoal,
    surfaceVariant = WarmIvorySurfaceVariant,
    onSurfaceVariant = TextCharcoalMuted,
    outline = OutlineWarmSubtle,
    error = AlertRed,
    onError = TextWhite
)

@Composable
fun SogoChatTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> darkTheme
    }
    val palette = if (useDark) DarkSogoPalette else LightSogoPalette
    val colorScheme = if (useDark) SogoDarkColorScheme else SogoLightColorScheme

    CompositionLocalProvider(LocalSogoPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

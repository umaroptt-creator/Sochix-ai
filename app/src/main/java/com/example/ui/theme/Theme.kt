package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

private val SochixDarkColorScheme = darkColorScheme(
    primary = GeminiBlueDark,
    onPrimary = OnGeminiBlueDark,
    primaryContainer = GeminiBlueContainerDark,
    onPrimaryContainer = OnGeminiBlueContainerDark,
    secondary = GeminiVioletDark,
    onSecondary = OnGeminiVioletDark,
    secondaryContainer = GeminiVioletContainerDark,
    onSecondaryContainer = OnGeminiVioletContainerDark,
    tertiary = GeminiCyanDark,
    onTertiary = OnGeminiCyanDark,
    tertiaryContainer = GeminiCyanContainerDark,
    onTertiaryContainer = OnGeminiCyanContainerDark,
    background = ObsidianBackground,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = ObsidianSurfaceVariant,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val SochixLightColorScheme = lightColorScheme(
    primary = GeminiBlueLight,
    onPrimary = OnGeminiBlueLight,
    primaryContainer = GeminiBlueContainerLight,
    onPrimaryContainer = OnGeminiBlueContainerLight,
    secondary = GeminiVioletLight,
    onSecondary = OnGeminiVioletLight,
    secondaryContainer = GeminiVioletContainerLight,
    onSecondaryContainer = OnGeminiVioletContainerLight,
    tertiary = GeminiCyanLight,
    onTertiary = OnGeminiCyanLight,
    tertiaryContainer = GeminiCyanContainerLight,
    onTertiaryContainer = OnGeminiCyanContainerLight,
    background = PorcelainBackground,
    onBackground = PorcelainOnSurface,
    surface = PorcelainSurface,
    onSurface = PorcelainOnSurface,
    surfaceVariant = PorcelainSurfaceVariant,
    onSurfaceVariant = PorcelainOnSurfaceVariant,
    surfaceContainerLowest = PorcelainSurface,
    surfaceContainerLow = PorcelainSurfaceContainerLow,
    surfaceContainer = PorcelainSurfaceContainer,
    surfaceContainerHigh = PorcelainSurfaceContainerHigh,
    surfaceContainerHighest = PorcelainSurfaceVariant,
    outline = PorcelainOutline,
    outlineVariant = PorcelainOutlineVariant,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

val SochixShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SochixTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (useDarkTheme) SochixDarkColorScheme else SochixLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SochixTypography,
        shapes = SochixShapes,
        content = content
    )
}

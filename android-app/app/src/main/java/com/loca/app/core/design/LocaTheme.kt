package com.loca.app.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = LocaColors.PrimaryBlue,
    onPrimary = Color.White,
    secondary = LocaColors.SafetyGreen,
    onSecondary = Color.White,
    tertiary = LocaColors.WarningAmber,
    error = LocaColors.EmergencyRed,
    onError = Color.White,
    background = LocaColors.BackgroundDark,
    onBackground = LocaColors.TextPrimary,
    surface = LocaColors.BackgroundDarkSecondary,
    onSurface = LocaColors.TextPrimary,
    surfaceVariant = LocaColors.GlassSurfaceDark,
    onSurfaceVariant = LocaColors.TextSecondary
)

private val LightColorScheme = lightColorScheme(
    primary = LocaColors.PrimaryBlue,
    onPrimary = Color.White,
    secondary = LocaColors.SafetyGreen,
    onSecondary = Color.White,
    tertiary = LocaColors.WarningAmber,
    error = LocaColors.EmergencyRed,
    onError = Color.White,
    background = LocaColors.BackgroundLight,
    onBackground = LocaColors.TextPrimaryLight,
    surface = LocaColors.GlassSurfaceLight,
    onSurface = LocaColors.TextPrimaryLight,
    surfaceVariant = LocaColors.GlassSurfaceLight,
    onSurfaceVariant = LocaColors.TextSecondaryLight
)

@Composable
fun LocaTheme(
    darkTheme: Boolean = true, // Loca defaults to sleek high-contrast dark safety theme
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LocaTypography,
        shapes = LocaShapes,
        content = content
    )
}

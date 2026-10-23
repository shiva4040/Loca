package com.loca.app.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * High-Contrast Life360 Signature Light Design System
 */
private val Life360ColorScheme = lightColorScheme(
    primary = LocaColors.Life360Purple,
    onPrimary = Color.White,
    secondary = LocaColors.SafetyGreen,
    onSecondary = Color.White,
    tertiary = LocaColors.Life360Orange,
    error = LocaColors.EmergencyRed,
    onError = Color.White,
    background = Color(0xFFEFF3F8),
    onBackground = LocaColors.TextDark,
    surface = Color(0xFFF8FAFD),
    onSurface = LocaColors.TextDark,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = LocaColors.TextDarkSecondary
)

@Composable
fun LocaTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = Life360ColorScheme,
        typography = LocaTypography,
        shapes = LocaShapes,
        content = content
    )
}

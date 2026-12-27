package com.loca.app.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Loca Obsidian Dark Design System
 * Premium, minimal, high-contrast dark theme inspired by Linear, Arc, and Apple.
 */
private val LocaObsidianColorScheme = darkColorScheme(
    primary = LocaColors.VioletCore,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2E1065),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = LocaColors.SafetyGreen,
    onSecondary = Color(0xFF04130D),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = LocaColors.WarningAmber,
    onTertiary = Color(0xFF1C1003),
    error = LocaColors.EmergencyRed,
    onError = Color.White,
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
    background = LocaColors.ObsidianBg,
    onBackground = LocaColors.TextPrimary,
    surface = LocaColors.ObsidianSurface,
    onSurface = LocaColors.TextPrimary,
    surfaceVariant = LocaColors.ObsidianElevated,
    onSurfaceVariant = LocaColors.TextSecondary,
    outline = LocaColors.Hairline,
    outlineVariant = LocaColors.HairlineSubtle,
    scrim = Color(0xCC000000)
)

@Composable
fun LocaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    // Muted by default — sound effects only play on user interaction when toggled ON
    var soundEnabled by remember { mutableStateOf(false) }
    val soundController = remember(soundEnabled) {
        LocaSoundController(
            enabled = soundEnabled,
            onToggle = { soundEnabled = !soundEnabled }
        )
    }

    CompositionLocalProvider(LocalLocaSound provides soundController) {
        MaterialTheme(
            colorScheme = LocaObsidianColorScheme,
            typography = LocaTypography,
            shapes = LocaShapes,
            content = content
        )
    }
}

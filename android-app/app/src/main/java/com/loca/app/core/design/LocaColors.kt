package com.loca.app.core.design

import androidx.compose.ui.graphics.Color

/**
 * Loca Obsidian Design System — Color Tokens
 * Vibe: Premium, dark, minimal (Linear / Arc / Apple).
 * Palette: Obsidian black background, crisp white typography, electric violet accent.
 *
 * All legacy token names are preserved so existing logic/UI references compile seamlessly.
 */
object LocaColors {
    // Core Obsidian Canvas & Layered Surfaces
    val ObsidianVoid = Color(0xFF050507)
    val ObsidianBg = Color(0xFF09090B)
    val ObsidianSurface = Color(0xFF111114)
    val ObsidianElevated = Color(0xFF18181C)
    val ObsidianHover = Color(0xFF202026)
    val ObsidianOverlay = Color(0xE609090B)

    // Hairline Borders
    val HairlineSubtle = Color(0x14FFFFFF) // 8% white
    val Hairline = Color(0x1FFFFFFF)       // 12% white
    val HairlineStrong = Color(0x33FFFFFF) // 20% white
    val VioletBorder = Color(0x558B5CF6)

    // Electric Violet Brand Palette (replaces legacy purple tokens)
    val Life360Purple = Color(0xFF8B5CF6)
    val Life360PurpleDark = Color(0xFF4C1D95)
    val Life360PurpleLight = Color(0x248B5CF6)
    val Life360PurpleMuted = Color(0x40A78BFA)
    val Life360Orange = Color(0xFFF59E0B)
    val Life360Lime = Color(0xFFA78BFA)

    val VioletCore = Color(0xFF8B5CF6)
    val VioletBright = Color(0xFFA78BFA)
    val VioletDeep = Color(0xFF6D28D9)
    val VioletSoftBg = Color(0x1F8B5CF6)
    val VioletGlow = Color(0x4D8B5CF6)

    // Clean Dark Surfaces (mapped from legacy light names so zero screens stay white)
    val SurfaceWhite = Color(0xFF111114)
    val SurfaceLight = Color(0xFF151519)
    val SurfaceGray = Color(0xFF1C1C22)
    val SurfaceCardLight = Color(0xFF111114)
    val BorderLight = Color(0x1AFFFFFF)
    val BorderSubtle = Color(0x12FFFFFF)

    // Canvas & Card Tokens
    val BackgroundDark = Color(0xFF09090B)
    val BackgroundDarkSecondary = Color(0xFF111114)
    val BackgroundDarkTertiary = Color(0xFF18181C)

    val GlassSurfaceDark = Color(0xCC111114)
    val GlassSurfaceCard = Color(0xE6111114)
    val GlassSurfaceSheet = Color(0xF50E0E12)
    val GlassBorder = Color(0x1FFFFFFF)
    val GlassBorderLight = Color(0x24FFFFFF)
    val GlassBorderHighlight = Color(0x33A78BFA)

    // Primary Accents
    val PrimaryPurple = Color(0xFF8B5CF6)
    val PrimaryBlue = Color(0xFF8B5CF6)
    val PrimaryBlueHover = Color(0xFFA78BFA)
    val PrimaryBlueGlow = Color(0x4D8B5CF6)

    // Semantic Safety & Status Colors
    val SafetyGreen = Color(0xFF10B981)
    val SafetyGreenLight = Color(0xFF34D399)
    val SafetyGreenGlow = Color(0x4010B981)
    val SafetyGreenBg = Color(0x1A10B981)

    val WarningAmber = Color(0xFFF59E0B)
    val WarningAmberLight = Color(0xFFFBBF24)
    val WarningAmberGlow = Color(0x40F59E0B)
    val WarningAmberBg = Color(0x1AF59E0B)

    val EmergencyRed = Color(0xFFEF4444)
    val EmergencyRedLight = Color(0xFFF87171)
    val EmergencyRedDark = Color(0xFFDC2626)
    val EmergencyRedGlow = Color(0x66EF4444)
    val EmergencyRedBg = Color(0x1FEF4444)

    val GeofencePurple = Color(0xFF8B5CF6)
    val GeofencePurpleLight = Color(0xFFC4B5FD)

    // Driving Metric Card Colors (dark obsidian tinted wells)
    val MetricSpeedingBg = Color(0x1FEF4444)
    val MetricSpeedingText = Color(0xFFF87171)
    val MetricDistractedBg = Color(0x1F38BDF8)
    val MetricDistractedText = Color(0xFF7DD3FC)
    val MetricAccelBg = Color(0x1F8B5CF6)
    val MetricAccelText = Color(0xFFC4B5FD)
    val MetricBrakingBg = Color(0x1FF59E0B)
    val MetricBrakingText = Color(0xFFFCD34D)

    // Typography Colors (crisp high-contrast white/zinc on dark)
    val TextDark = Color(0xFFFAFAFA)
    val TextDarkSecondary = Color(0xFFA1A1AA)
    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextTertiary = Color(0xFF71717A)
    val TextMuted = Color(0xFF71717A)

    val TextLightPrimary = Color(0xFFFAFAFA)
    val TextLightSecondary = Color(0xFFA1A1AA)

    // Secondary equivalents kept dark for unified system
    val BackgroundLight = Color(0xFF09090B)
    val GlassSurfaceLight = Color(0xFF141418)
    val TextPrimaryLight = Color(0xFFFAFAFA)
    val TextSecondaryLight = Color(0xFFA1A1AA)
}

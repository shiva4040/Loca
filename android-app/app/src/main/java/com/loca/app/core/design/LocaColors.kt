package com.loca.app.core.design

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color

object LocaColors {
    // Life360 Signature Brand Palette
    val Life360Purple = Color(0xFF6B38FB)
    val Life360PurpleDark = Color(0xFF240047)
    val Life360PurpleLight = Color(0xFFEDE9FE)
    val Life360PurpleMuted = Color(0xFFDDD6FE)
    val Life360Orange = Color(0xFFFF8C00)
    val Life360Lime = Color(0xFFFFF550)

    // Neu-Skeuomorphic Backgrounds & Tactile Ceramic Surfaces
    val SurfaceWhite = Color(0xFFFFFFFF)
    val SurfaceLight = Color(0xFFF4F7FB)
    val SurfaceGray = Color(0xFFEFF3F8)
    val SurfaceCardLight = Color(0xFFFFFFFF)
    val BorderLight = Color(0xFFCBD5E1)
    val BorderSubtle = Color(0xFFE2E8F0)

    // Soft Neu Canvas (Alabaster neutral tone that makes white specular highlights gleam)
    val BackgroundDark = Color(0xFFEFF3F8)
    val BackgroundDarkSecondary = Color(0xFFF8FAFD)
    val BackgroundDarkTertiary = Color(0xFFE2E8F0)

    val GlassSurfaceDark = Color(0xFFF8FAFD)
    val GlassSurfaceCard = Color(0xFFFFFFFF)
    val GlassSurfaceSheet = Color(0xFFFDFEFE)
    val GlassBorder = Color(0xFFCBD5E1)
    val GlassBorderLight = Color(0xEEFFFFFF)
    val GlassBorderHighlight = Color(0xFFFFFFFF)

    // Primary Accents (mapped to Life360 signature purple)
    val PrimaryPurple = Color(0xFF6B38FB)
    val PrimaryBlue = Color(0xFF6B38FB) // Maps existing primary references directly to Life360 electric purple
    val PrimaryBlueHover = Color(0xFF8652FF)
    val PrimaryBlueGlow = Color(0x476B38FB)

    // Safety & Metric Colors
    val SafetyGreen = Color(0xFF10B981)
    val SafetyGreenLight = Color(0xFF34D399)
    val SafetyGreenGlow = Color(0x4010B981)

    val WarningAmber = Color(0xFFF59E0B)
    val WarningAmberLight = Color(0xFFFBBF24)
    val WarningAmberGlow = Color(0x40F59E0B)

    val EmergencyRed = Color(0xFFEF4444)
    val EmergencyRedLight = Color(0xFFF87171)
    val EmergencyRedDark = Color(0xFFDC2626)
    val EmergencyRedGlow = Color(0x73EF4444)

    val GeofencePurple = Color(0xFF6B38FB)
    val GeofencePurpleLight = Color(0xFFC084FC)

    // Driving Metric Card Colors (Life360 Weekly Report)
    val MetricSpeedingBg = Color(0xFFFEE2E2)
    val MetricSpeedingText = Color(0xFFEF4444)
    val MetricDistractedBg = Color(0xFFE0F2FE)
    val MetricDistractedText = Color(0xFF0284C7)
    val MetricAccelBg = Color(0xFFF3E8FF)
    val MetricAccelText = Color(0xFF9333EA)
    val MetricBrakingBg = Color(0xFFFEF3C7)
    val MetricBrakingText = Color(0xFFD97706)

    // Typography Colors
    val TextDark = Color(0xFF18181B)
    val TextDarkSecondary = Color(0xFF71717A)
    val TextPrimary = Color(0xFF18181B)
    val TextSecondary = Color(0xFF71717A)
    val TextTertiary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)

    // High-contrast text on dark surfaces
    val TextLightPrimary = Color(0xFFF8FAFC)
    val TextLightSecondary = Color(0xFF94A3B8)

    // Light Theme Equivalents
    val BackgroundLight = Color(0xFFF9FAFB)
    val GlassSurfaceLight = Color(0xFFFFFFFF)
    val TextPrimaryLight = Color(0xFF18181B)
    val TextSecondaryLight = Color(0xFF71717A)
}

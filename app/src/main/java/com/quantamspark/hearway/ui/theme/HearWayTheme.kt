package com.quantamspark.hearway.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HearWayPalette {
    // Brand & Primary Navigation Guidance (Highway Cobalt)
    val BrandBlue = Color(0xFF0284C7)
    val BrandBlueLight = Color(0xFFE0F2FE)
    val BrandNavyDark = Color(0xFF0B132B)
    val BrandNavyHeader = Color(0xFF0F172A)

    // Cockpit Instrumentation Surface Tones
    val CockpitDark = Color(0xFF0B132B)
    val CockpitHeader = Color(0xFF0F172A)
    val CockpitCard = Color(0xFF1E293B)

    // Threat Tier & Hazard Colors (Automotive Signal Hierarchy)
    val ThreatRed = Color(0xFFDC2626)
    val ThreatRedSoft = Color(0xFFFEE2E2)
    val ThreatYellow = Color(0xFFD97706)
    val ThreatYellowSoft = Color(0xFFFEF3C7)
    val ThreatBlue = Color(0xFF0284C7)
    val ThreatBlueSoft = Color(0xFFE0F2FE)

    // Status & Live Verification
    val LiveGreen = Color(0xFF059669)
    val LiveGreenSoft = Color(0xFFDCFCE7)

    // Neutral Surfaces & Typography
    val BackgroundLight = Color(0xFFF8FAFC)
    val SurfaceWhite = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF64748B)
    val TextTertiary = Color(0xFF94A3B8)
    val DividerSubtle = Color(0xFFE2E8F0)

    // Night / Zero-Glare Overlay Surfaces
    val AlertPitchBlack = Color(0xFF060911)
    val AlertCrimsonGlow = Color(0xFF450A0A)
}

object HearWayColors {
    val GlassSurface = Color(0xF2FFFFFF)
    val ThreatBlue = Color(0xFF0284C7)
    val ThreatYellow = Color(0xFFD97706)
    val ThreatRed = Color(0xFFDC2626)
    val VerifiedEmerald = Color(0xFF059669)
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF64748B)
    val Background = Color(0xFFF8FAFC)
}

typealias ThreatLevelClassifier = com.quantamspark.hearway.ui.ThreatLevelClassifier

private val HearWayLightColors = lightColorScheme(
    primary = HearWayPalette.BrandBlue,
    onPrimary = Color.White,
    secondary = HearWayPalette.LiveGreen,
    onSecondary = Color.White,
    error = HearWayPalette.ThreatRed,
    background = HearWayPalette.BackgroundLight,
    onBackground = HearWayPalette.TextPrimary,
    surface = HearWayPalette.SurfaceWhite,
    onSurface = HearWayPalette.TextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = HearWayPalette.TextSecondary
)

private val HearWayDarkColors = darkColorScheme(
    primary = HearWayPalette.BrandBlue,
    onPrimary = Color.White,
    secondary = HearWayPalette.LiveGreen,
    onSecondary = Color.White,
    error = HearWayPalette.ThreatRed,
    background = HearWayPalette.BrandNavyDark,
    onBackground = Color.White,
    surface = HearWayPalette.BrandNavyHeader,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8)
)

@Composable
fun HearWayTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) HearWayDarkColors else HearWayLightColors,
        content = content
    )
}

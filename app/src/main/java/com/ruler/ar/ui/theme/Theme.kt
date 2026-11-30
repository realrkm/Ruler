package com.ruler.ar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Core Precision-Instrument Palette
val RulerObsidian = Color(0xFF0B1120)
val RulerSlateDark = Color(0xFF0F172A)
val RulerGlassSurface = Color(0xFF162033)
val RulerSlateSurface = Color(0xFF1E293B)
val RulerGlassElevated = Color(0xFF24324A)

// Accent & Telemetry Colors
val RulerCyan = Color(0xFF38BDF8)
val RulerEmerald = Color(0xFF10B981)
val RulerAmber = Color(0xFFF59E0B)
val RulerTapeYellow = Color(0xFFFFD600)
val RulerTapeYellowGlow = Color(0x55FFD600)
val RulerSummaryViolet = Color(0xFF6366F1)
val RulerWallScanBlue = Color(0xFF3B82F6)
val RulerOrange = Color(0xFFFF6D00)
val RulerOrangeGlow = Color(0x55FF6D00)
val RulerRed = Color(0xFFEF4444)

// Subtle Borders, Highlights & Glows
val RulerGlassBorder = Color(0x2694A3B8)
val RulerGlassHighlight = Color(0x2EFFFFFF)
val RulerCyanGlow = Color(0x3338BDF8)
val RulerEmeraldGlow = Color(0x3310B981)
val RulerAmberGlow = Color(0x33F59E0B)

// Typography Hierarchy
val RulerTextPrimary = Color(0xFFF8FAFC)
val RulerTextSecondary = Color(0xFF94A3B8)
val RulerTextMuted = Color(0xFF64748B)

private val RulerDarkColorScheme = darkColorScheme(
    primary = RulerCyan,
    onPrimary = Color(0xFF082F49),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = RulerEmerald,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = RulerAmber,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = RulerObsidian,
    onBackground = RulerTextPrimary,
    surface = RulerGlassSurface,
    onSurface = RulerTextPrimary,
    surfaceVariant = RulerSlateSurface,
    onSurfaceVariant = RulerTextSecondary,
    outline = Color(0xFF334155),
    outlineVariant = RulerGlassBorder,
    error = RulerRed,
    onError = Color(0xFF450A0A)
)

val RulerTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp
    )
)

@Composable
fun RulerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RulerDarkColorScheme,
        typography = RulerTypography,
        content = content
    )
}

package com.ruler.ar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RulerCyan = Color(0xFF38BDF8)
val RulerEmerald = Color(0xFF10B981)
val RulerAmber = Color(0xFFF59E0B)
val RulerRed = Color(0xFFEF4444)
val RulerSlateDark = Color(0xFF0F172A)
val RulerSlateSurface = Color(0xFF1E293B)

private val RulerDarkColorScheme = darkColorScheme(
    primary = RulerCyan,
    onPrimary = Color(0xFF082F49),
    secondary = RulerEmerald,
    onSecondary = Color(0xFF022C22),
    tertiary = RulerAmber,
    background = RulerSlateDark,
    onBackground = Color(0xFFF8FAFC),
    surface = RulerSlateSurface,
    onSurface = Color(0xFFF8FAFC),
    error = RulerRed
)

@Composable
fun RulerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RulerDarkColorScheme,
        content = content
    )
}

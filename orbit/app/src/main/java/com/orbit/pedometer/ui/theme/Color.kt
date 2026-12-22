package com.orbit.pedometer.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class OrbitPalette(
    val background: Color,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceGlass: Color,
    val outline: Color,
    val cyan: Color,
    val violet: Color,
    val turquoise: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val ringTrack: Color,
    val success: Color,
    val warning: Color,
    val onAccent: Color,
    val isDark: Boolean,
)

val DarkOrbitPalette = OrbitPalette(
    background = Color(0xFF05070E),
    backgroundTop = Color(0xFF0A1424),
    backgroundBottom = Color(0xFF04060C),
    surface = Color(0xFF0C1222),
    surfaceHigh = Color(0xFF141C31),
    surfaceGlass = Color(0xFF111A2C),
    outline = Color(0xFF223050),
    cyan = Color(0xFF35E3FF),
    violet = Color(0xFF9B7BFF),
    turquoise = Color(0xFF3BEBC0),
    textPrimary = Color(0xFFF3F7FF),
    textSecondary = Color(0xFF9AA8C7),
    textMuted = Color(0xFF6B7899),
    ringTrack = Color(0xFF1A2338),
    success = Color(0xFF3BEBC0),
    warning = Color(0xFFFFC46B),
    onAccent = Color(0xFF04070F),
    isDark = true,
)

val LightOrbitPalette = OrbitPalette(
    background = Color(0xFFF2F6FD),
    backgroundTop = Color(0xFFE8F1FF),
    backgroundBottom = Color(0xFFF7F9FE),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE9EFFA),
    surfaceGlass = Color(0xFFF4F8FF),
    outline = Color(0xFFD3DEF0),
    cyan = Color(0xFF006E96),
    violet = Color(0xFF5B3FD1),
    turquoise = Color(0xFF0B7F6C),
    textPrimary = Color(0xFF0A1020),
    textSecondary = Color(0xFF3F4C6B),
    textMuted = Color(0xFF5A6782),
    ringTrack = Color(0xFFDCE6F6),
    success = Color(0xFF0E9E86),
    warning = Color(0xFFB26A00),
    onAccent = Color(0xFFFFFFFF),
    isDark = false,
)

val LocalOrbitPalette = staticCompositionLocalOf { DarkOrbitPalette }

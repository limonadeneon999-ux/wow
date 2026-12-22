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

val DarkOrbitPalette =
    OrbitPalette(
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
        textMuted = Color(0xFF7A88AB),
        ringTrack = Color(0xFF1A2338),
        success = Color(0xFF3BEBC0),
        warning = Color(0xFFFFC46B),
        onAccent = Color(0xFF04070F),
        isDark = true,
    )

val LightOrbitPalette =
    OrbitPalette(
        background = Color(0xFFF2F6FD),
        backgroundTop = Color(0xFFE8F1FF),
        backgroundBottom = Color(0xFFF7F9FE),
        surface = Color(0xFFFFFFFF),
        surfaceHigh = Color(0xFFE9EFFA),
        surfaceGlass = Color(0xFFF4F8FF),
        outline = Color(0xFFD3DEF0),
        cyan = Color(0xFF006E96),
        violet = Color(0xFF5B3FD1),
        turquoise = Color(0xFF0A7A69),
        textPrimary = Color(0xFF0A1020),
        textSecondary = Color(0xFF3F4C6B),
        textMuted = Color(0xFF5A6782),
        ringTrack = Color(0xFFDCE6F6),
        success = Color(0xFF0E9E86),
        warning = Color(0xFF8F5400),
        onAccent = Color(0xFFFFFFFF),
        isDark = false,
    )

val LocalOrbitPalette = staticCompositionLocalOf { DarkOrbitPalette }

/** Variante « contraste élevé » : texte AAA (≥ 7:1) sur les trois fonds. */
val HighContrastDarkOrbitPalette =
    OrbitPalette(
        background = Color(0xFF000000),
        backgroundTop = Color(0xFF05080F),
        backgroundBottom = Color(0xFF000000),
        surface = Color(0xFF0A0E18),
        surfaceHigh = Color(0xFF141C2E),
        surfaceGlass = Color(0xFF0E1421),
        outline = Color(0xFF46587F),
        cyan = Color(0xFF4DE8FF),
        violet = Color(0xFFB39BFF),
        turquoise = Color(0xFF4DFFD2),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFC7D3EA),
        textMuted = Color(0xFFA3B0CC),
        ringTrack = Color(0xFF2A3450),
        success = Color(0xFF4DFFD2),
        warning = Color(0xFFFFD08A),
        onAccent = Color(0xFF000000),
        isDark = true,
    )

val HighContrastLightOrbitPalette =
    OrbitPalette(
        background = Color(0xFFFFFFFF),
        backgroundTop = Color(0xFFFFFFFF),
        backgroundBottom = Color(0xFFF6F8FD),
        surface = Color(0xFFFFFFFF),
        surfaceHigh = Color(0xFFE4EAF6),
        surfaceGlass = Color(0xFFF1F5FC),
        outline = Color(0xFF8A99B8),
        cyan = Color(0xFF005C7D),
        violet = Color(0xFF4A2FB8),
        turquoise = Color(0xFF06695A),
        textPrimary = Color(0xFF000000),
        textSecondary = Color(0xFF1F2A44),
        textMuted = Color(0xFF333F5C),
        ringTrack = Color(0xFFC9D4E8),
        success = Color(0xFF06695A),
        warning = Color(0xFF7A4700),
        onAccent = Color(0xFFFFFFFF),
        isDark = false,
    )

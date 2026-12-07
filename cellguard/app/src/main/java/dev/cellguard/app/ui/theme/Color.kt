package dev.cellguard.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

object CgAccents {
    val Turquoise = Color(0xFF2EE6C5)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFF8B5CF6)
    val Mint = Color(0xFF6EE7B7)
    val Amber = Color(0xFFF5B84D)
    val Coral = Color(0xFFFF6B6B)
    val Emerald = Color(0xFF34D399)
}

@Immutable
data class CgPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundDeep: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSunken: Color,
    val outline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentAlt: Color,
    val accentTertiary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val trackOff: Color,
)

val DarkPalette = CgPalette(
    isDark = true,
    background = Color(0xFF05070C),
    backgroundDeep = Color(0xFF020306),
    surface = Color(0xFF0C1119),
    surfaceElevated = Color(0xFF131A24),
    surfaceSunken = Color(0xFF080C13),
    outline = Color(0xFF1E2735),
    textPrimary = Color(0xFFE9EEF6),
    textSecondary = Color(0xFF9AA6BA),
    textMuted = Color(0xFF6B7789),
    accent = CgAccents.Turquoise,
    accentAlt = CgAccents.Cyan,
    accentTertiary = CgAccents.Violet,
    success = CgAccents.Emerald,
    warning = CgAccents.Amber,
    danger = CgAccents.Coral,
    trackOff = Color(0xFF232C3A),
)

val LightPalette = CgPalette(
    isDark = false,
    background = Color(0xFFF4F7FB),
    backgroundDeep = Color(0xFFE8EEF7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF7F9FD),
    surfaceSunken = Color(0xFFEDF2F9),
    outline = Color(0xFFDCE4EF),
    textPrimary = Color(0xFF0B1220),
    textSecondary = Color(0xFF53617A),
    textMuted = Color(0xFF7C8798),
    accent = Color(0xFF0FBFA4),
    accentAlt = Color(0xFF1E9FD8),
    accentTertiary = Color(0xFF7C5CF0),
    success = Color(0xFF10A37F),
    warning = Color(0xFFB7791F),
    danger = Color(0xFFD94848),
    trackOff = Color(0xFFD7E0EC),
)

val LocalCgPalette = staticCompositionLocalOf { DarkPalette }

val CgGradient = listOf(CgAccents.Turquoise, CgAccents.Cyan, CgAccents.Violet)

package dev.cellguard.app.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.cellguard.app.core.model.ThemeMode

val CgShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private fun darkScheme(p: CgPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = Color(0xFF03201B),
    primaryContainer = p.accent.copy(alpha = 0.16f),
    onPrimaryContainer = p.accent,
    secondary = p.accentAlt,
    onSecondary = Color(0xFF031E29),
    secondaryContainer = p.accentAlt.copy(alpha = 0.16f),
    onSecondaryContainer = p.accentAlt,
    tertiary = p.accentTertiary,
    onTertiary = Color(0xFF160C28),
    background = p.background,
    onBackground = p.textPrimary,
    surface = p.surface,
    onSurface = p.textPrimary,
    surfaceVariant = p.surfaceElevated,
    onSurfaceVariant = p.textSecondary,
    surfaceContainer = p.surfaceElevated,
    surfaceContainerHigh = p.surfaceElevated,
    surfaceContainerHighest = p.surfaceElevated,
    surfaceContainerLow = p.surface,
    surfaceContainerLowest = p.background,
    outline = p.outline,
    outlineVariant = p.outline.copy(alpha = 0.6f),
    error = p.danger,
    onError = Color.White,
)

private fun lightScheme(p: CgPalette) = lightColorScheme(
    primary = p.accent,
    onPrimary = Color.White,
    primaryContainer = p.accent.copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF07403A),
    secondary = p.accentAlt,
    onSecondary = Color.White,
    secondaryContainer = p.accentAlt.copy(alpha = 0.14f),
    onSecondaryContainer = Color(0xFF073248),
    tertiary = p.accentTertiary,
    onTertiary = Color.White,
    background = p.background,
    onBackground = p.textPrimary,
    surface = p.surface,
    onSurface = p.textPrimary,
    surfaceVariant = p.surfaceElevated,
    onSurfaceVariant = p.textSecondary,
    surfaceContainer = p.surfaceElevated,
    surfaceContainerHigh = p.surfaceElevated,
    surfaceContainerHighest = p.surfaceElevated,
    surfaceContainerLow = p.surface,
    surfaceContainerLowest = p.background,
    outline = p.outline,
    outlineVariant = p.outline.copy(alpha = 0.7f),
    error = p.danger,
    onError = Color.White,
)

@Composable
fun CellGuardTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (dark) DarkPalette else LightPalette
    val context = LocalContext.current
    val scheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) darkScheme(palette) else lightScheme(palette)
    }
    CompositionLocalProvider(LocalCgPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = CgTypography,
            shapes = CgShapes,
            content = content,
        )
    }
}

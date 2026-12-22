package com.orbit.pedometer.ui.theme

import android.app.Activity
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.orbit.pedometer.ui.components.LocalReduceMotion

private val OrbitShapes =
    Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(34.dp),
    )

@Composable
fun OrbitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    dynamicColor: Boolean = false,
    forceReduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val systemScheme =
        if (supportsDynamic && dynamicColor) {
            if (darkTheme) {
                dynamicDarkColorScheme(LocalContext.current)
            } else {
                dynamicLightColorScheme(LocalContext.current)
            }
        } else {
            null
        }
    val basePalette = resolvePalette(darkTheme, highContrast)
    val palette =
        if (systemScheme == null) {
            basePalette
        } else {
            basePalette.withDynamicAccents(
                cyan = systemScheme.primary,
                violet = systemScheme.secondary,
                turquoise = systemScheme.tertiary,
            )
        }

    val scheme =
        if (darkTheme) {
            darkColorScheme(
                primary = palette.cyan,
                onPrimary = palette.onAccent,
                secondary = palette.violet,
                onSecondary = palette.onAccent,
                tertiary = palette.turquoise,
                onTertiary = palette.onAccent,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceHigh,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.outline,
                error = palette.warning,
            )
        } else {
            lightColorScheme(
                primary = palette.cyan,
                onPrimary = palette.onAccent,
                secondary = palette.violet,
                onSecondary = palette.onAccent,
                tertiary = palette.turquoise,
                onTertiary = palette.onAccent,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceHigh,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.outline,
                error = palette.warning,
            )
        }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val context = LocalContext.current
    val reduceMotion =
        remember(context) {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f
            }.getOrDefault(false)
        }

    CompositionLocalProvider(
        LocalOrbitPalette provides palette,
        LocalReduceMotion provides resolveReduceMotion(reduceMotion, forceReduceMotion),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OrbitTypography,
            shapes = OrbitShapes,
            content = content,
        )
    }
}

/**
 * Le réglage interne ne peut qu'ajouter une réduction : il ne réactive jamais
 * les animations que le système demande de supprimer.
 */
fun resolveReduceMotion(
    systemReduce: Boolean,
    appReduce: Boolean,
): Boolean = systemReduce || appReduce

/** Palette ORBIT pour un thème donné : contraste élevé prioritaire. */
fun resolvePalette(
    darkTheme: Boolean,
    highContrast: Boolean,
): OrbitPalette =
    when {
        highContrast && darkTheme -> HighContrastDarkOrbitPalette
        highContrast -> HighContrastLightOrbitPalette
        darkTheme -> DarkOrbitPalette
        else -> LightOrbitPalette
    }

/**
 * Remplace seulement les accents par ceux du système (Matériau You) : les fonds,
 * textes et contours ORBIT restent inchangés pour préserver l'identité et les
 * contrastes mesurés.
 */
fun OrbitPalette.withDynamicAccents(
    cyan: Color,
    violet: Color,
    turquoise: Color,
): OrbitPalette = copy(cyan = cyan, violet = violet, turquoise = turquoise)

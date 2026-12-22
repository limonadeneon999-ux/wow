package com.orbit.pedometer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fond spatial : dégradé profond, nébuleuses qui dérivent, arcs orbitaux et
 * poussière d'étoiles. Tout est peint à l'écran, aucun réveil processeur.
 */
@Composable
fun OrbitBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalOrbitPalette.current
    val transition = rememberInfiniteTransition(label = "fond")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(22000, easing = LinearEasing), RepeatMode.Reverse),
        label = "derive",
    )

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(palette.backgroundTop, palette.background, palette.backgroundBottom),
            ),
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val topCenter = Offset(size.width * (0.16f + 0.04f * drift), size.height * 0.06f)
            val topRadius = size.maxDimension * 0.72f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.cyan.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                        Color.Transparent,
                    ),
                    center = topCenter,
                    radius = topRadius,
                ),
                radius = topRadius,
                center = topCenter,
            )

            val bottomCenter = Offset(size.width * (0.94f - 0.05f * drift), size.height * 0.78f)
            val bottomRadius = size.maxDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.violet.copy(alpha = if (palette.isDark) 0.13f else 0.09f),
                        Color.Transparent,
                    ),
                    center = bottomCenter,
                    radius = bottomRadius,
                ),
                radius = bottomRadius,
                center = bottomCenter,
            )

            val accentCenter = Offset(size.width * 0.05f, size.height * 0.42f)
            val accentRadius = size.maxDimension * 0.34f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.turquoise.copy(alpha = if (palette.isDark) 0.06f else 0.05f),
                        Color.Transparent,
                    ),
                    center = accentCenter,
                    radius = accentRadius,
                ),
                radius = accentRadius,
                center = accentCenter,
            )

            val orbitCenter = Offset(size.width * 0.5f, -size.width * 0.32f)
            repeat(3) { index ->
                drawCircle(
                    color = palette.cyan.copy(alpha = 0.055f - index * 0.012f),
                    radius = size.width * (0.72f + index * 0.22f),
                    center = orbitCenter,
                    style = Stroke(width = 1.2f),
                )
            }
            repeat(12) { index ->
                val angle = Math.toRadians(index * 30.0)
                val radius = size.width * 1.02f
                drawLine(
                    color = palette.violet.copy(alpha = 0.035f),
                    start = orbitCenter,
                    end = Offset(
                        orbitCenter.x + (cos(angle) * radius).toFloat(),
                        orbitCenter.y + (sin(angle) * radius).toFloat(),
                    ),
                    strokeWidth = 1f,
                )
            }
        }
        Starfield(Modifier.fillMaxSize())
        content()
    }
}

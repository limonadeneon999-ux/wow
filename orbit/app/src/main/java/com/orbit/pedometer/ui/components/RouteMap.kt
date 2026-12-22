package com.orbit.pedometer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.RouteProjection
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Tracé du parcours dessiné entièrement hors ligne (aucune tuile, aucun appel
 * réseau). Nord en haut, échelle réelle, départ et position actuelle marqués.
 */
@Composable
fun RouteMap(
    route: List<GeoPoint>,
    modifier: Modifier = Modifier,
    live: Boolean = true,
    showScale: Boolean = true,
    showGrid: Boolean = true,
    radar: Boolean = false,
) {
    val palette = LocalOrbitPalette.current
    val projection = remember(route) { RouteProjection(route) }
    val density = LocalDensity.current
    val transition = rememberInfiniteTransition(label = "tracé")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "pouls",
    )

    BoxWithConstraints(modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val paddingPx = with(density) { 18.dp.toPx() }
        val targetBarPx = with(density) { 84.dp.toPx() }
        val metersPerPixel =
            remember(route, widthPx, heightPx) {
                if (projection.usable) projection.metersPerPixel(widthPx, heightPx, paddingPx) else 0.0
            }
        val scaleMeters = remember(metersPerPixel) { niceScale(metersPerPixel * targetBarPx) }

        Canvas(Modifier.fillMaxSize()) {
            if (showGrid) {
                val step = 42.dp.toPx()
                var x = 0f
                while (x <= size.width) {
                    drawLine(
                        color = palette.outline.copy(alpha = 0.16f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f,
                    )
                    x += step
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(
                        color = palette.outline.copy(alpha = 0.16f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f,
                    )
                    y += step
                }
            }

            if (radar) {
                val radarCenter =
                    if (projection.usable) {
                        val last = route.last()
                        val projected = projection.project(last, size.width, size.height, paddingPx)
                        Offset(projected.x, projected.y)
                    } else {
                        center
                    }
                repeat(3) { index ->
                    drawCircle(
                        color = palette.cyan.copy(alpha = 0.12f - index * 0.025f),
                        radius = 38.dp.toPx() * (index + 1),
                        center = radarCenter,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                val sweepRadius = 116.dp.toPx()
                rotate(pulse * 360f, pivot = radarCenter) {
                    drawArc(
                        brush =
                            Brush.sweepGradient(
                                listOf(Color.Transparent, palette.cyan.copy(alpha = 0.20f)),
                                center = radarCenter,
                            ),
                        startAngle = 0f,
                        sweepAngle = 62f,
                        useCenter = true,
                        topLeft = Offset(radarCenter.x - sweepRadius, radarCenter.y - sweepRadius),
                        size = Size(sweepRadius * 2f, sweepRadius * 2f),
                    )
                }
            }

            if (!projection.usable) {
                val halo = (26.dp.toPx() * (0.65f + 0.35f * pulse))
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            listOf(palette.cyan.copy(alpha = 0.20f), Color.Transparent),
                            center = center,
                            radius = halo * 1.6f,
                        ),
                    radius = halo * 1.6f,
                    center = center,
                )
                drawCircle(
                    color = palette.cyan.copy(alpha = (1f - pulse) * 0.55f),
                    radius = (10.dp.toPx() + 26.dp.toPx() * pulse),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(color = palette.cyan, radius = 5.dp.toPx(), center = center)
                return@Canvas
            }

            val points =
                route.map {
                    val projected = projection.project(it, size.width, size.height, paddingPx)
                    Offset(projected.x, projected.y)
                }
            val path = Path()
            points.forEachIndexed { index, point ->
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }

            drawPath(
                path = path,
                color = palette.cyan.copy(alpha = 0.10f),
                style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = path,
                color = palette.cyan.copy(alpha = 0.24f),
                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = path,
                brush =
                    Brush.linearGradient(
                        listOf(palette.cyan, palette.violet, palette.turquoise),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                    ),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            val start = points.first()
            drawCircle(color = palette.surface, radius = 7.dp.toPx(), center = start)
            drawCircle(color = palette.turquoise, radius = 4.dp.toPx(), center = start)

            val current = points.last()
            if (live) {
                drawCircle(
                    color = palette.cyan.copy(alpha = (1f - pulse) * 0.45f),
                    radius = 8.dp.toPx() + 18.dp.toPx() * pulse,
                    center = current,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            drawCircle(color = palette.surface, radius = 7.5.dp.toPx(), center = current)
            drawCircle(color = palette.cyan, radius = 4.5.dp.toPx(), center = current)

            if (showScale && metersPerPixel > 0.0) {
                val barPx = (scaleMeters / metersPerPixel).toFloat()
                val yBar = size.height - 18.dp.toPx()
                val xBar = 16.dp.toPx()
                val tick = 5.dp.toPx()
                drawLine(
                    color = palette.textSecondary.copy(alpha = 0.85f),
                    start = Offset(xBar, yBar),
                    end = Offset(xBar + barPx, yBar),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = palette.textSecondary.copy(alpha = 0.85f),
                    start = Offset(xBar, yBar - tick),
                    end = Offset(xBar, yBar + tick),
                    strokeWidth = 2.dp.toPx(),
                )
                drawLine(
                    color = palette.textSecondary.copy(alpha = 0.85f),
                    start = Offset(xBar + barPx, yBar - tick),
                    end = Offset(xBar + barPx, yBar + tick),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }

        if (showScale && metersPerPixel > 0.0) {
            Text(
                text = formatScale(scaleMeters),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 26.dp),
            )
        }

        if (projection.usable) {
            Text(
                text = "N",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 14.dp),
            )
        }
    }
}

private val SCALE_STEPS = listOf(5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0)

private fun niceScale(meters: Double): Double {
    if (meters <= 0.0 || !meters.isFinite()) return 100.0
    return SCALE_STEPS.firstOrNull { it >= meters } ?: SCALE_STEPS.last()
}

private fun formatScale(meters: Double): String =
    when {
        meters >= 1_000.0 -> {
            val km = meters / 1_000.0
            val rounded = (km * 10).roundToInt() / 10.0
            String.format(Locale.CANADA_FRENCH, "%.1f km", rounded)
        }
        else -> "${meters.roundToInt()} m"
    }

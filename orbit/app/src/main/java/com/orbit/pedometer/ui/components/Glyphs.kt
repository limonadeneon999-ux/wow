package com.orbit.pedometer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Jeu de pictogrammes dessinés à la main, cohérent avec l'identité ORBIT. */
enum class Glyph {
    HOME,
    STATS,
    HISTORY,
    ACHIEVEMENTS,
    WALK,
    ROUTE,
    CLOCK,
    TARGET,
    STAR,
    CALENDAR,
    EXPORT,
    IMPORT,
    TRASH,
    INFO,
    CHECK,
    PAUSE,
    PLAY,
    FLAME,
    RESET,
}

@Composable
fun GlyphIcon(
    glyph: Glyph,
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp),
    strokeWidth: Float = 1.7f,
) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(width = strokeWidth * unit, cap = StrokeCap.Round)
        when (glyph) {
            Glyph.RESET -> {
                // Flèche circulaire ouverte, dans le style au trait du jeu d'icônes.
                drawArc(
                    color = tint,
                    startAngle = 40f,
                    sweepAngle = 280f,
                    useCenter = false,
                    topLeft = Offset(4.4f * unit, 4.4f * unit),
                    size = Size(15.2f * unit, 15.2f * unit),
                    style = stroke,
                )
                val head =
                    Path().apply {
                        moveTo(19.6f * unit, 3.2f * unit)
                        lineTo(19.6f * unit, 8.4f * unit)
                        lineTo(14.4f * unit, 8.4f * unit)
                    }
                drawPath(head, tint, style = stroke)
            }
            Glyph.FLAME -> {
                val flame =
                    Path().apply {
                        moveTo(12f * unit, 3.2f * unit)
                        cubicTo(15.2f * unit, 7.6f * unit, 17.6f * unit, 10.6f * unit, 17.6f * unit, 14f * unit)
                        cubicTo(17.6f * unit, 18.2f * unit, 15f * unit, 20.6f * unit, 12f * unit, 20.6f * unit)
                        cubicTo(9f * unit, 20.6f * unit, 6.4f * unit, 18.2f * unit, 6.4f * unit, 14f * unit)
                        cubicTo(6.4f * unit, 11.4f * unit, 7.9f * unit, 9.4f * unit, 9.4f * unit, 7.9f * unit)
                        cubicTo(9.7f * unit, 10.1f * unit, 10.7f * unit, 11.2f * unit, 11.9f * unit, 11.6f * unit)
                        cubicTo(11.5f * unit, 8.9f * unit, 11.5f * unit, 5.8f * unit, 12f * unit, 3.2f * unit)
                        close()
                    }
                drawPath(flame, tint)
            }
            Glyph.HOME -> {
                drawCircle(tint, radius = 8f * unit, center = center, style = stroke)
                drawCircle(tint, radius = 2.6f * unit, center = center)
                drawCircle(tint, radius = 1.5f * unit, center = Offset(center.x + 6.6f * unit, center.y - 6.6f * unit))
            }
            Glyph.STATS -> {
                val base = size.height - 5f * unit
                val bars = listOf(4f to 7f, 11f to 12f, 18f to 9f)
                bars.forEach { (x, h) ->
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(x * unit, base - h * unit),
                        size = Size(3.4f * unit, h * unit),
                        cornerRadius = CornerRadius(1.7f * unit, 1.7f * unit),
                    )
                }
            }
            Glyph.HISTORY -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(4f * unit, 5f * unit),
                    size = Size(16f * unit, 15f * unit),
                    cornerRadius = CornerRadius(3.4f * unit, 3.4f * unit),
                    style = stroke,
                )
                drawLine(
                    color = tint,
                    start = Offset(4f * unit, 10f * unit),
                    end = Offset(20f * unit, 10f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                listOf(8.5f, 12f, 15.5f).forEach { x ->
                    drawCircle(tint, radius = 1.1f * unit, center = Offset(x * unit, 15f * unit))
                }
            }
            Glyph.ACHIEVEMENTS -> drawStar(tint, filled = strokeWidth > 2f, stroke = stroke, unit = unit)
            Glyph.WALK -> {
                // Silhouette en marche : tête, buste, bras, jambes. Tracé au trait
                // pour rester lisible à 21 dp comme les autres icônes.
                drawCircle(
                    color = tint,
                    radius = 2.1f * unit,
                    center = Offset(13.6f * unit, 4.6f * unit),
                    style = Stroke(width = strokeWidth * unit),
                )
                drawLine(tint, Offset(12.8f * unit, 7.4f * unit), Offset(11.6f * unit, 13.2f * unit), strokeWidth * unit, StrokeCap.Round)
                drawLine(tint, Offset(12.5f * unit, 9.0f * unit), Offset(15.8f * unit, 11.2f * unit), strokeWidth * unit, StrokeCap.Round)
                drawLine(tint, Offset(12.0f * unit, 9.4f * unit), Offset(8.6f * unit, 10.8f * unit), strokeWidth * unit, StrokeCap.Round)
                drawLine(tint, Offset(11.6f * unit, 13.2f * unit), Offset(14.2f * unit, 16.2f * unit), strokeWidth * unit, StrokeCap.Round)
                drawLine(tint, Offset(14.2f * unit, 16.2f * unit), Offset(13.4f * unit, 20.0f * unit), strokeWidth * unit, StrokeCap.Round)
                drawLine(tint, Offset(11.6f * unit, 13.2f * unit), Offset(9.0f * unit, 16.4f * unit), strokeWidth * unit, StrokeCap.Round)
                drawLine(tint, Offset(9.0f * unit, 16.4f * unit), Offset(7.2f * unit, 19.2f * unit), strokeWidth * unit, StrokeCap.Round)
            }

            Glyph.ROUTE -> {
                val path =
                    Path().apply {
                        moveTo(4f * unit, 18f * unit)
                        cubicTo(
                            9f * unit,
                            18f * unit,
                            9f * unit,
                            7f * unit,
                            14f * unit,
                            7f * unit,
                        )
                        cubicTo(
                            18f * unit,
                            7f * unit,
                            18f * unit,
                            14f * unit,
                            20f * unit,
                            14f * unit,
                        )
                    }
                drawPath(
                    path = path,
                    color = tint,
                    style =
                        Stroke(
                            width = strokeWidth * unit,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.4f * unit, 2.6f * unit)),
                        ),
                )
                drawCircle(tint, radius = 2f * unit, center = Offset(4f * unit, 18f * unit))
                drawCircle(tint, radius = 1.6f * unit, center = Offset(20f * unit, 14f * unit))
            }
            Glyph.CLOCK -> {
                drawCircle(tint, radius = 8f * unit, center = center, style = stroke)
                drawLine(
                    color = tint,
                    start = center,
                    end = Offset(center.x, center.y - 4.6f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = center,
                    end = Offset(center.x + 3.4f * unit, center.y + 1.6f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
            }
            Glyph.TARGET -> {
                drawCircle(tint, radius = 8f * unit, center = center, style = stroke)
                drawCircle(tint, radius = 4.2f * unit, center = center, style = stroke)
                drawCircle(tint, radius = 1.5f * unit, center = center)
            }
            Glyph.STAR -> drawStar(tint, filled = false, stroke = stroke, unit = unit)
            Glyph.CALENDAR -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(3.5f * unit, 5f * unit),
                    size = Size(17f * unit, 15.5f * unit),
                    cornerRadius = CornerRadius(3f * unit, 3f * unit),
                    style = stroke,
                )
                drawLine(
                    color = tint,
                    start = Offset(3.5f * unit, 10f * unit),
                    end = Offset(20.5f * unit, 10f * unit),
                    strokeWidth = strokeWidth * unit,
                )
                drawLine(
                    color = tint,
                    start = Offset(8f * unit, 3f * unit),
                    end = Offset(8f * unit, 6.5f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(16f * unit, 3f * unit),
                    end = Offset(16f * unit, 6.5f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
            }
            Glyph.IMPORT -> {
                // Même flèche que l'export, retournée vers le bas : le sens se lit d'un coup d'œil.
                drawLine(
                    color = tint,
                    start = Offset(12f * unit, 4f * unit),
                    end = Offset(12f * unit, 15f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(8f * unit, 11f * unit),
                    end = Offset(12f * unit, 15f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(16f * unit, 11f * unit),
                    end = Offset(12f * unit, 15f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(5f * unit, 19f * unit),
                    end = Offset(19f * unit, 19f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
            }
            Glyph.EXPORT -> {
                drawLine(
                    color = tint,
                    start = Offset(12f * unit, 15f * unit),
                    end = Offset(12f * unit, 4f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(8f * unit, 8f * unit),
                    end = Offset(12f * unit, 4f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(16f * unit, 8f * unit),
                    end = Offset(12f * unit, 4f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path =
                        Path().apply {
                            moveTo(5f * unit, 13f * unit)
                            lineTo(5f * unit, 19f * unit)
                            lineTo(19f * unit, 19f * unit)
                            lineTo(19f * unit, 13f * unit)
                        },
                    color = tint,
                    style = Stroke(width = strokeWidth * unit, cap = StrokeCap.Round),
                )
            }
            Glyph.TRASH -> {
                drawLine(
                    color = tint,
                    start = Offset(4f * unit, 7f * unit),
                    end = Offset(20f * unit, 7f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(6.5f * unit, 7f * unit),
                    size = Size(11f * unit, 13f * unit),
                    cornerRadius = CornerRadius(2.4f * unit, 2.4f * unit),
                    style = stroke,
                )
                drawLine(
                    color = tint,
                    start = Offset(10f * unit, 4f * unit),
                    end = Offset(14f * unit, 4f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(10.5f * unit, 11f * unit),
                    end = Offset(10.5f * unit, 16.5f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(13.5f * unit, 11f * unit),
                    end = Offset(13.5f * unit, 16.5f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
            }
            Glyph.INFO -> {
                drawCircle(tint, radius = 8.4f * unit, center = center, style = stroke)
                drawCircle(tint, radius = 1.2f * unit, center = Offset(center.x, center.y - 4f * unit))
                drawLine(
                    color = tint,
                    start = Offset(center.x, center.y - 0.5f * unit),
                    end = Offset(center.x, center.y + 4.6f * unit),
                    strokeWidth = strokeWidth * unit,
                    cap = StrokeCap.Round,
                )
            }
            Glyph.CHECK -> {
                drawPath(
                    path =
                        Path().apply {
                            moveTo(5f * unit, 12.5f * unit)
                            lineTo(10f * unit, 17.5f * unit)
                            lineTo(19f * unit, 6.5f * unit)
                        },
                    color = tint,
                    style = Stroke(width = strokeWidth * 1.25f * unit, cap = StrokeCap.Round),
                )
            }
            Glyph.PAUSE -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(8f * unit, 5f * unit),
                    size = Size(3f * unit, 14f * unit),
                    cornerRadius = CornerRadius(1.5f * unit, 1.5f * unit),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(13.5f * unit, 5f * unit),
                    size = Size(3f * unit, 14f * unit),
                    cornerRadius = CornerRadius(1.5f * unit, 1.5f * unit),
                )
            }
            Glyph.PLAY -> {
                drawPath(
                    path =
                        Path().apply {
                            moveTo(8f * unit, 5.5f * unit)
                            lineTo(18.5f * unit, 12f * unit)
                            lineTo(8f * unit, 18.5f * unit)
                            close()
                        },
                    color = tint,
                )
            }
        }
    }
}

private fun DrawScope.drawStar(
    tint: Color,
    filled: Boolean,
    stroke: Stroke,
    unit: Float,
) {
    val path = Path()
    val outer = 9.2f * unit
    val inner = 4.1f * unit
    for (index in 0 until 10) {
        val radius = if (index % 2 == 0) outer else inner
        val angle = -PI / 2 + index * PI / 5
        val point =
            Offset(
                center.x + (cos(angle) * radius).toFloat(),
                center.y + (sin(angle) * radius).toFloat(),
            )
        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    path.close()
    if (filled) drawPath(path, tint) else drawPath(path, tint, style = stroke)
}

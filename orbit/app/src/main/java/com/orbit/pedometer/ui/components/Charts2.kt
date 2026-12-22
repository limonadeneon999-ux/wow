package com.orbit.pedometer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.DayPoint
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.Insights
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Graphique en aires lissées avec ligne d'objectif, points réels et halo sur
 * la dernière journée mesurée.
 */
@Composable
fun AreaChart(
    points: List<DayPoint>,
    goal: Int,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 148.dp,
    showLabels: Boolean = true,
) {
    val palette = LocalOrbitPalette.current
    var started by remember(points.size) { mutableStateOf(false) }
    LaunchedEffect(points.size) { started = true }
    val growth by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(1000, easing = FastOutSlowInEasing),
        label = "aire",
    )
    val maxValue = max(points.maxOfOrNull { it.steps } ?: 0L, goal.toLong()).coerceAtLeast(1L)
    val measured = points.filter { it.hasData }
    val description =
        if (measured.isEmpty()) {
            stringResource(R.string.chart_area_empty)
        } else {
            stringResource(
                R.string.chart_area_description,
                measured.size,
                Fr.number(measured.minOf { it.steps }),
                Fr.number(measured.maxOf { it.steps }),
                Fr.number(goal),
            )
        }

    Column(modifier = modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .semantics { contentDescription = description },
        ) {
            val topPadding = 12.dp.toPx()
            val baseline = size.height - 8.dp.toPx()
            val slot = size.width / points.size.coerceAtLeast(1)
            val usable = baseline - topPadding

            repeat(3) { index ->
                val y = baseline - usable * (index + 1) / 3f
                drawLine(
                    color = palette.outline.copy(alpha = 0.28f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
            }

            if (goal > 0) {
                val goalY = baseline - usable * (goal.toFloat() / maxValue).coerceIn(0f, 1f)
                drawLine(
                    color = palette.textMuted.copy(alpha = 0.55f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f), 0f),
                )
            }

            val linePath = Path()
            var first: Offset? = null
            var previous: Offset? = null
            val plotted = ArrayList<Offset>()

            points.forEachIndexed { index, point ->
                if (!point.hasData) return@forEachIndexed
                val x = slot * index + slot / 2f
                val y = baseline - usable * (point.steps.toFloat() / maxValue).coerceIn(0f, 1f) * growth
                val current = Offset(x, y)
                if (previous == null) {
                    linePath.moveTo(current.x, current.y)
                    first = current
                } else {
                    val midX = (previous!!.x + current.x) / 2f
                    linePath.cubicTo(midX, previous!!.y, midX, current.y, current.x, current.y)
                }
                previous = current
                plotted += current
            }

            if (first != null && previous != null && plotted.size >= 2) {
                val fillPath =
                    Path().apply {
                        addPath(linePath)
                        lineTo(previous!!.x, baseline)
                        lineTo(first!!.x, baseline)
                        close()
                    }
                drawPath(
                    path = fillPath,
                    brush =
                        Brush.verticalGradient(
                            listOf(
                                palette.cyan.copy(alpha = 0.34f),
                                palette.violet.copy(alpha = 0.10f),
                                Color.Transparent,
                            ),
                            startY = topPadding,
                            endY = baseline,
                        ),
                )
                drawPath(
                    path = linePath,
                    brush =
                        Brush.horizontalGradient(
                            listOf(palette.cyan, palette.violet, palette.turquoise),
                        ),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            plotted.forEach { point ->
                drawCircle(color = palette.surface, radius = 4.2.dp.toPx(), center = point)
                drawCircle(color = palette.cyan, radius = 2.6.dp.toPx(), center = point)
            }
            plotted.lastOrNull()?.let { last ->
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            listOf(palette.cyan.copy(alpha = 0.45f), Color.Transparent),
                            center = last,
                            radius = 16.dp.toPx(),
                        ),
                    radius = 16.dp.toPx(),
                    center = last,
                )
                drawCircle(color = Color.White, radius = 3.4.dp.toPx(), center = last)
            }
        }

        if (showLabels) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                points.forEach { point ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = Fr.weekdayInitial(point.date),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (point.hasData) compactSteps(point.steps) else "—",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (point.hasData) palette.textSecondary else palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

data class DonutSegment(val label: String, val value: Float, val color: Color)

/** Donut animé avec libellé central. */
@Composable
fun DonutChart(
    segments: List<DonutSegment>,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 18.dp,
) {
    val palette = LocalOrbitPalette.current
    var started by remember(segments.size) { mutableStateOf(false) }
    LaunchedEffect(segments.size) { started = true }
    val growth by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "donut",
    )
    val total = segments.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(0.0001f)
    val description =
        com.orbit.pedometer.domain.ChartA11y.donut(
            segments = segments.map { it.label to it.value },
            centerLabel = centerLabel,
        )

    Box(
        modifier = modifier.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val diameter = size.minDimension - stroke
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            drawArc(
                color = palette.ringTrack.copy(alpha = 0.75f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            var startAngle = -90f
            val gap = if (segments.size > 1) 4f else 0f
            segments.forEach { segment ->
                val sweep = (segment.value / total) * 360f * growth
                if (sweep > 0.5f) {
                    drawArc(
                        brush =
                            Brush.sweepGradient(
                                listOf(segment.color, segment.color.copy(alpha = 0.65f), segment.color),
                                center = center,
                            ),
                        startAngle = startAngle,
                        sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                startAngle += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                maxLines = 1,
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Constellation de 12 semaines : chaque case est une journée réellement
 * mesurée, l'intensité reflète la progression vers l'objectif.
 */
@Composable
fun HeatmapConstellation(
    days: Map<LocalDate, Long>,
    today: LocalDate,
    goal: Int,
    modifier: Modifier = Modifier,
    weeks: Int = 12,
) {
    val palette = LocalOrbitPalette.current
    val lastMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val firstMonday = lastMonday.minusDays(((weeks - 1) * 7).toLong())
    val description =
        stringResource(
            R.string.heatmap_description,
            Fr.number(days.values.sum()),
        )

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(112.dp)
                .semantics { contentDescription = description },
    ) {
        val gap = 3.dp.toPx()
        val cell = ((size.width - gap * (weeks - 1)) / weeks).coerceAtMost((size.height - gap * 6) / 7f)
        val offsetX = (size.width - (cell * weeks + gap * (weeks - 1))) / 2f

        for (column in 0 until weeks) {
            for (row in 0 until 7) {
                val date = firstMonday.plusDays((column * 7 + row).toLong())
                val left = offsetX + column * (cell + gap)
                val top = row * (cell + gap)
                val steps = days[date]
                val color =
                    when {
                        date.isAfter(today) -> palette.outline.copy(alpha = 0.12f)
                        steps == null -> palette.outline.copy(alpha = 0.35f)
                        steps == 0L -> palette.outline.copy(alpha = 0.55f)
                        else -> {
                            val ratio = (steps.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
                            palette.cyan.copy(alpha = 0.16f + 0.74f * ratio)
                        }
                    }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(cell, cell),
                    cornerRadius = CornerRadius(cell * 0.28f),
                )
            }
        }
    }
}

/** Médaille dessinée pour les records. */
@Composable
fun MedalIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val ribbonTop = 2f * unit
        val ribbonWidth = 4.2f * unit
        listOf(-1f, 1f).forEach { direction ->
            val path =
                Path().apply {
                    moveTo(center.x + direction * 2.4f * unit, 7f * unit)
                    lineTo(center.x + direction * 6.2f * unit, 2f * unit)
                    lineTo(center.x + direction * 8.6f * unit, 2f * unit)
                    lineTo(center.x + direction * 5.4f * unit, 10.6f * unit)
                    close()
                }
            drawPath(path, tint.copy(alpha = 0.45f))
        }
        drawCircle(color = tint, radius = 7.2f * unit, center = Offset(center.x, 14.6f * unit))
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = 5.2f * unit,
            center = Offset(center.x, 14.6f * unit),
        )
        drawStarShape(
            center = Offset(center.x, 14.6f * unit),
            outer = 4.4f * unit,
            inner = 1.9f * unit,
            color = Color.White,
        )
        drawCircle(
            color = tint.copy(alpha = 0.3f),
            radius = ribbonWidth,
            center = Offset(center.x, ribbonTop),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarShape(
    center: Offset,
    outer: Float,
    inner: Float,
    color: Color,
) {
    val path = Path()
    for (index in 0 until 10) {
        val radius = if (index % 2 == 0) outer else inner
        val angle = -PI / 2 + index * PI / 5
        val x = center.x + (cos(angle) * radius).toFloat()
        val y = center.y + (sin(angle) * radius).toFloat()
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

/** Légende de distribution : pastille + libellé. */
@Composable
fun DistributionRow(
    segments: List<DonutSegment>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        segments.forEach { segment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(segment.color),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "${segment.label} ${Fr.number(segment.value.toLong())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

/** Sept barres : moyenne réelle de chaque jour de la semaine, aujourd'hui en cyan. */
@Composable
fun WeekdayProfileChart(
    profile: List<Insights.WeekdayStat>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val maxAverage = (profile.maxOfOrNull { it.averageSteps } ?: 0L).coerceAtLeast(1L)
    val description =
        stringResource(
            R.string.weekday_profile_description,
            profile.filter { it.hasData }
                .joinToString(", ") { "${Fr.weekdayName(it.dayOfWeek)} ${Fr.number(it.averageSteps)}" },
        )

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(122.dp)
                .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        profile.forEach { stat ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (stat.hasData) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight((stat.averageSteps.toFloat() / maxAverage).coerceIn(0.06f, 1f))
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                    .background(
                                        if (stat.isToday) {
                                            Brush.verticalGradient(listOf(palette.cyan, palette.cyan.copy(alpha = 0.55f)))
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(palette.violet.copy(alpha = 0.85f), palette.violet.copy(alpha = 0.35f)),
                                            )
                                        },
                                    ),
                        )
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.surfaceHigh),
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    text = WEEKDAY_INITIALS[stat.dayOfWeek.value - 1],
                    style = MaterialTheme.typography.labelSmall,
                    color = if (stat.isToday) palette.cyan else palette.textMuted,
                )
            }
        }
    }
}

/** Initiales françaises, lundi → dimanche (deux « M » assumés, comme le calendrier). */
private val WEEKDAY_INITIALS = listOf("L", "M", "M", "J", "V", "S", "D")

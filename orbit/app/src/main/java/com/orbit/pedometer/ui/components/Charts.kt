package com.orbit.pedometer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.domain.DayPoint
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.roundToInt

/** Barres des sept derniers jours avec ligne d'objectif pointillée. */
@Composable
fun WeekBarChart(
    points: List<DayPoint>,
    goal: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    var started by remember(points.size) { mutableStateOf(false) }
    LaunchedEffect(points.size) { started = true }
    val growth by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "barres",
    )
    val maxValue =
        max(
            points.maxOfOrNull { it.steps } ?: 0L,
            goal.toLong(),
        ).coerceAtLeast(1L)

    val description = com.orbit.pedometer.domain.ChartA11y.week(points, goal)
    Column(modifier = modifier) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .semantics { contentDescription = description },
        ) {
            val slot = size.width / points.size.coerceAtLeast(1)
            val barWidth = slot * 0.44f
            val baseline = size.height - 4.dp.toPx()

            if (goal > 0) {
                val goalY = baseline - (baseline) * (goal.toFloat() / maxValue)
                drawLine(
                    color = palette.textMuted.copy(alpha = 0.55f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 9f), 0f),
                )
            }

            points.forEachIndexed { index, point ->
                val fraction =
                    if (point.hasData) {
                        (point.steps.toFloat() / maxValue).coerceIn(0f, 1f) * growth
                    } else {
                        0f
                    }
                val left = slot * index + (slot - barWidth) / 2f
                val height = baseline * fraction
                if (point.hasData && height > 1f) {
                    val isToday = index == points.lastIndex
                    val brush =
                        if (isToday) {
                            Brush.verticalGradient(listOf(palette.cyan, palette.violet))
                        } else {
                            Brush.verticalGradient(
                                listOf(palette.cyan.copy(alpha = 0.75f), palette.violet.copy(alpha = 0.45f)),
                            )
                        }
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(left, baseline - height),
                        size = Size(barWidth, height),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                } else {
                    drawRoundRect(
                        color = palette.ringTrack.copy(alpha = 0.85f),
                        topLeft = Offset(left, baseline - barWidth * 0.5f),
                        size = Size(barWidth, barWidth * 0.5f),
                        cornerRadius = CornerRadius(barWidth / 4f, barWidth / 4f),
                    )
                }
            }
        }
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

/** Trente barres fines : vue mensuelle compacte. */
@Composable
fun MonthBarChart(
    points: List<DayPoint>,
    goal: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    var started by remember(points.size) { mutableStateOf(false) }
    LaunchedEffect(points.size) { started = true }
    val growth by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(1000, easing = FastOutSlowInEasing),
        label = "barresMois",
    )
    val maxValue = max(points.maxOfOrNull { it.steps } ?: 0L, goal.toLong()).coerceAtLeast(1L)

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(108.dp),
    ) {
        val slot = size.width / points.size.coerceAtLeast(1)
        val barWidth = slot * 0.62f
        val baseline = size.height - 2.dp.toPx()

        if (goal > 0) {
            val goalY = baseline - baseline * (goal.toFloat() / maxValue)
            drawLine(
                color = palette.textMuted.copy(alpha = 0.45f),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f),
            )
        }

        points.forEachIndexed { index, point ->
            val left = slot * index + (slot - barWidth) / 2f
            if (point.hasData) {
                val height = (baseline * (point.steps.toFloat() / maxValue).coerceIn(0f, 1f)) * growth
                drawRoundRect(
                    brush =
                        Brush.verticalGradient(
                            listOf(
                                palette.turquoise.copy(alpha = 0.9f),
                                palette.cyan.copy(alpha = 0.55f),
                            ),
                        ),
                    topLeft = Offset(left, baseline - height.coerceAtLeast(1.5f)),
                    size = Size(barWidth, height.coerceAtLeast(1.5f)),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            } else {
                drawRoundRect(
                    color = palette.ringTrack.copy(alpha = 0.7f),
                    topLeft = Offset(left, baseline - 1.5f),
                    size = Size(barWidth, 1.5f),
                    cornerRadius = CornerRadius(1f, 1f),
                )
            }
        }
    }
}

/** Petit anneau de progression (réussites, cartes). */
@Composable
fun MiniRing(
    progress: Float,
    modifier: Modifier = Modifier,
    unlocked: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalOrbitPalette.current
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "miniAnneau",
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.085f
            val inset = stroke
            val diameter = size.minDimension - inset * 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(diameter, diameter)
            drawArc(
                color = palette.ringTrack,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (animated > 0.004f) {
                drawArc(
                    brush =
                        Brush.sweepGradient(
                            0f to palette.cyan,
                            0.5f to palette.violet,
                            1f to if (unlocked) palette.turquoise else palette.cyan,
                            center = center,
                        ),
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

/** Puces des jalons de la journée. */
@Composable
fun MilestoneRow(
    reached: List<Long>,
    next: Long?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        reached.forEach { milestone ->
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.turquoise.copy(alpha = 0.14f))
                        .border(1.dp, palette.turquoise.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.turquoise,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = Fr.number(milestone),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.turquoise,
                )
            }
        }
        if (next != null) {
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, palette.outline, RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "→ ${Fr.number(next)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textMuted,
                )
            }
        }
    }
}

/**
 * Calendrier mensuel : intensité réelle des pas, objectif atteint signalé par
 * un point, aucune couleur pour les journées sans donnée.
 */
@Composable
fun MonthCalendar(
    month: YearMonth,
    days: Map<LocalDate, DaySteps>,
    selected: LocalDate?,
    today: LocalDate,
    maxSteps: Long,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val first = month.atDay(1)
    val leading = first.dayOfWeek.value - 1
    val total = leading + month.lengthOfMonth()
    val weeks = (total + 6) / 7
    val scale = max(maxSteps, 1L)
    val measured = days.values.count { it.steps > 0L }
    val reached = days.values.count { it.goalReached }
    val description = com.orbit.pedometer.domain.ChartA11y.calendar(month, measured, reached)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
    ) {
        Row(Modifier.fillMaxWidth()) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        repeat(weeks) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val dayNumber = row * 7 + column - leading + 1
                    if (dayNumber in 1..month.lengthOfMonth()) {
                        val date = month.atDay(dayNumber)
                        DayCell(
                            date = date,
                            record = days[date],
                            isSelected = date == selected,
                            isToday = date == today,
                            isFuture = date.isAfter(today),
                            intensity = ((days[date]?.steps ?: 0L).toFloat() / scale).coerceIn(0f, 1f),
                            onClick = { onSelect(date) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    record: DaySteps?,
    isSelected: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    intensity: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val fillAlpha = if (record == null) 0f else (0.08f + 0.42f * intensity)
    val background =
        when {
            record == null -> Color.Transparent
            else -> palette.cyan.copy(alpha = fillAlpha)
        }
    val borderColor =
        when {
            isSelected -> palette.cyan
            isToday -> palette.violet.copy(alpha = 0.7f)
            else -> Color.Transparent
        }
    // La zone tactile couvre toute la cellule ; le retrait de 3 dp ne concerne
    // que le dessin, pour garder un espace visuel entre les cases.
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .clickable(role = Role.Button, enabled = !isFuture, onClick = onClick)
                .padding(3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(background)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                color =
                    when {
                        isFuture -> palette.textMuted.copy(alpha = 0.45f)
                        record != null -> palette.textPrimary
                        else -> palette.textMuted
                    },
            )
            if (record != null && record.goalReached) {
                Box(
                    modifier =
                        Modifier
                            .padding(top = 2.dp)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(palette.turquoise),
                )
            }
        }
    }
}

/** Représentation compacte : 8 400 → « 8,4 k ». */
fun compactSteps(steps: Long): String =
    when {
        steps < 1_000L -> steps.toString()
        steps < 10_000L -> "${(steps / 100.0).roundToInt() / 10.0}".replace('.', ',') + " k"
        steps < 1_000_000L -> "${(steps / 1_000.0).roundToInt()} k"
        else -> "${(steps / 1_000_000.0).roundToInt()} M"
    }

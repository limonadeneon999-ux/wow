package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.DateSearch
import com.orbit.pedometer.domain.DayLabel
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.Insights
import com.orbit.pedometer.ui.OrbitUiState
import com.orbit.pedometer.ui.components.Divider
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.components.KeyValueRow
import com.orbit.pedometer.ui.components.MonthCalendar
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitIconButton
import com.orbit.pedometer.ui.components.OrbitTextField
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HistoryScreen(
    state: OrbitUiState,
    modifier: Modifier = Modifier,
    onSetDayLabel: (LocalDate, DayLabel?) -> Unit = { _, _ -> },
    onToggleCompare: (LocalDate) -> Unit = {},
    onClearComparison: () -> Unit = {},
) {
    val palette = LocalOrbitPalette.current
    val currentMonth = YearMonth.from(state.today)
    var month by remember { mutableStateOf(currentMonth) }
    var selected by remember { mutableStateOf<LocalDate?>(state.today) }
    var query by remember { mutableStateOf("") }
    var searchFailed by remember { mutableStateOf(false) }

    val daysMap = remember(state.stats.days) { state.stats.days.associateBy { it.date } }
    val maxSteps =
        remember(state.stats.days, state.goal) {
            maxOf(state.stats.days.maxOfOrNull { it.steps } ?: 0L, state.goal.toLong())
        }
    val selectedRecord = selected?.let { daysMap[it] }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineLarge,
            color = palette.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.history_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )

        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OrbitTextField(
                value = query,
                onValueChange = {
                    query = it
                    searchFailed = false
                },
                label = stringResource(R.string.history_search_label),
                isError = searchFailed,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            OrbitButton(
                text = stringResource(R.string.history_search_action),
                onClick = {
                    val found = DateSearch.parse(query, state.today)
                    if (found == null) {
                        searchFailed = true
                    } else {
                        month = YearMonth.from(found)
                        selected = found
                        searchFailed = false
                    }
                },
                filled = false,
            )
        }
        if (searchFailed) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.history_search_error),
                style = MaterialTheme.typography.bodySmall,
                color = palette.warning,
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard(contentPadding = PaddingValues(horizontal = 15.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OrbitIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.previous_month),
                    onClick = {
                        month = month.minusMonths(1)
                        selected = selected?.takeIf { YearMonth.from(it) == month }
                    },
                    enabled = month.isAfter(currentMonth.minusMonths(24)),
                    tint = palette.textSecondary,
                )
                Text(
                    text = Fr.monthYear(month),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                OrbitIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.next_month),
                    onClick = {
                        month = month.plusMonths(1)
                        selected = selected?.takeIf { YearMonth.from(it) == month }
                    },
                    enabled = month.isBefore(currentMonth),
                    tint = palette.textSecondary,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.history_shortcuts),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrbitButton(
                    text = stringResource(R.string.history_quick_week),
                    onClick = {
                        month = YearMonth.from(state.today)
                        selected = state.today.minusDays((state.today.dayOfWeek.value - 1).toLong())
                    },
                    filled = false,
                )
                OrbitButton(
                    text = stringResource(R.string.history_quick_month),
                    onClick = {
                        month = YearMonth.from(state.today)
                        selected = state.today
                    },
                    filled = false,
                )
                OrbitButton(
                    text = stringResource(R.string.history_quick_year),
                    onClick = {
                        month = YearMonth.of(state.today.year, 1)
                        selected = null
                    },
                    filled = false,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (month != currentMonth || selected != state.today) {
                OrbitButton(
                    text = stringResource(R.string.history_today_shortcut),
                    onClick = {
                        month = currentMonth
                        selected = state.today
                    },
                    filled = false,
                    icon = null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
            val summary = remember(state.stats.days, month) { Insights.monthSummary(state.stats, month) }
            Row(modifier = Modifier.fillMaxWidth()) {
                MonthMetric(
                    value = Fr.number(summary.totalSteps),
                    label = stringResource(R.string.month_total),
                    modifier = Modifier.weight(1f),
                )
                MonthMetric(
                    value = if (summary.trackedDays == 0) "—" else Fr.number(summary.averageSteps),
                    label = stringResource(R.string.month_average),
                    modifier = Modifier.weight(1f),
                )
                MonthMetric(
                    value = if (summary.trackedDays == 0) "—" else "${summary.goalDays}/${summary.trackedDays}",
                    label = stringResource(R.string.month_goals),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            MonthCalendar(
                month = month,
                days = daysMap,
                selected = selected,
                today = state.today,
                maxSteps = maxSteps,
                onSelect = { selected = it },
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.intensity_legend),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.15f, 0.35f, 0.55f, 0.8f).forEach { alpha ->
                        Box(
                            modifier =
                                Modifier
                                    .size(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.cyan.copy(alpha = alpha)),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            KeyValueRow(
                label = stringResource(R.string.history_best_day_month),
                value = summary.bestDay?.let { "${Fr.number(it.steps)} · ${Fr.shortDate(it.date)}" } ?: "—",
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.select_day_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        WeekZoomCard(state = state)

        Spacer(Modifier.height(14.dp))

        ComparisonCard(
            state = state,
            selected = selected,
            onToggleCompare = onToggleCompare,
            onClearComparison = onClearComparison,
        )

        Spacer(Modifier.height(14.dp))

        val day = selected
        if (day == null) {
            OrbitCard {
                EmptyState(
                    title = stringResource(R.string.select_day_hint),
                    body = stringResource(R.string.no_data_day_body),
                )
            }
        } else if (selectedRecord == null) {
            OrbitCard {
                SectionHeader(title = Fr.longDate(day))
                EmptyState(
                    title = stringResource(R.string.no_data_day),
                    body = stringResource(R.string.no_data_day_body),
                )
            }
        } else {
            OrbitCard(highlighted = true) {
                SectionHeader(title = Fr.longDate(day))
                Spacer(Modifier.height(10.dp))
                Text(
                    text = Fr.number(selectedRecord.steps),
                    style = MaterialTheme.typography.displayMedium,
                    color = palette.textPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selectedRecord.goalReached) {
                                        palette.turquoise.copy(alpha = 0.18f)
                                    } else {
                                        palette.surfaceHigh
                                    },
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text =
                                if (selectedRecord.goalReached) {
                                    stringResource(R.string.goal_reached)
                                } else {
                                    stringResource(R.string.goal_not_reached)
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedRecord.goalReached) palette.turquoise else palette.textSecondary,
                        )
                    }
                    if (state.stats.bestDay?.date == selectedRecord.date) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier =
                                Modifier
                                    .clip(CircleShape)
                                    .background(palette.warning.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.record_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.warning,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                KeyValueRow(
                    label = stringResource(R.string.distance_label),
                    value = Fr.kilometers(Distance.kilometers(selectedRecord.steps, state.settings.strideMeters)),
                )
                Divider()
                KeyValueRow(
                    label = stringResource(R.string.active_time_label),
                    value = Fr.minutes(selectedRecord.activeMinutes),
                )
                Divider()
                KeyValueRow(
                    label = stringResource(R.string.goal_label),
                    value = "${Fr.number(selectedRecord.steps)} / ${Fr.number(selectedRecord.goal)}",
                )
                if (selectedRecord.approximate) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.approximate_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning,
                    )
                }
                Spacer(Modifier.height(14.dp))
                DayLabelPicker(
                    labels = state.dayLabels,
                    selected = day,
                    onSetLabel = onSetDayLabel,
                )
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

/** Zoom sur la semaine en cours : sept journées réelles, aucune extrapolation. */
@Composable
private fun WeekZoomCard(state: OrbitUiState) {
    val palette = LocalOrbitPalette.current
    OrbitCard {
        SectionHeader(title = stringResource(R.string.history_week_zoom))
        Spacer(Modifier.height(8.dp))
        state.weekDays.forEach { point ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = Fr.weekday(point.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (point.date == state.today) palette.cyan else palette.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (point.hasData) Fr.number(point.steps) else "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (point.hasData && state.goal > 0 && point.steps >= state.goal) "✓" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.turquoise,
                )
            }
        }
    }
}

/** Comparaison de deux journées choisies, sans jugement ni moyenne inventée. */
@Composable
private fun ComparisonCard(
    state: OrbitUiState,
    selected: LocalDate?,
    onToggleCompare: (LocalDate) -> Unit,
    onClearComparison: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    OrbitCard {
        SectionHeader(title = stringResource(R.string.history_compare_title))
        Spacer(Modifier.height(8.dp))
        val dates = state.compareDates
        Text(
            text =
                if (dates.isEmpty()) {
                    stringResource(R.string.history_compare_hint)
                } else {
                    dates.joinToString(" · ") { Fr.shortDate(it) }
                },
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )
        val comparison = state.comparison
        if (comparison != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = comparison.sentence(),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            comparison.percentChange?.let { percent ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Fr.signedPercent(percent),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (percent >= 0) palette.turquoise else palette.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrbitButton(
                text = stringResource(R.string.history_compare_add),
                onClick = { selected?.let(onToggleCompare) },
                filled = false,
                modifier = Modifier.weight(1f),
            )
            OrbitButton(
                text = stringResource(R.string.history_compare_clear),
                onClick = onClearComparison,
                filled = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Étiquettes locales d'une journée : travail, vacances, maladie, repos, déplacement. */
@Composable
private fun DayLabelPicker(
    labels: Map<LocalDate, DayLabel>,
    selected: LocalDate,
    onSetLabel: (LocalDate, DayLabel?) -> Unit,
) {
    val palette = LocalOrbitPalette.current
    val current = labels[selected]
    Text(
        text = stringResource(R.string.day_label_title),
        style = MaterialTheme.typography.labelLarge,
        color = palette.textSecondary,
    )
    Spacer(Modifier.height(6.dp))
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DayLabel.entries.forEach { label ->
            val active = current == label
            Box(
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(if (active) palette.cyan.copy(alpha = 0.22f) else palette.surfaceHigh)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clickable { onSetLabel(selected, if (active) null else label) },
            ) {
                Text(
                    text = label.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) palette.cyan else palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun MonthMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Column(modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )
    }
}

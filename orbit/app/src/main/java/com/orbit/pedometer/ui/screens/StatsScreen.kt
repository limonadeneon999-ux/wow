package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.Insights
import com.orbit.pedometer.ui.OrbitUiState
import com.orbit.pedometer.ui.components.AreaChart
import com.orbit.pedometer.ui.components.DistributionRow
import com.orbit.pedometer.ui.components.Divider
import com.orbit.pedometer.ui.components.DonutChart
import com.orbit.pedometer.ui.components.DonutSegment
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.HeatmapConstellation
import com.orbit.pedometer.ui.components.HeroPanel
import com.orbit.pedometer.ui.components.KeyValueRow
import com.orbit.pedometer.ui.components.MedalIcon
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitSegmented
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.components.StatTile
import com.orbit.pedometer.ui.components.ThinProgress
import com.orbit.pedometer.ui.components.WeekBarChart
import com.orbit.pedometer.ui.components.WeekdayProfileChart
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.YearMonth
import kotlin.math.roundToInt

private val WINDOW_OPTIONS = listOf(7, 30, 90)

@Composable
fun StatsScreen(
    state: OrbitUiState,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val stats = state.stats
    var windowIndex by rememberSaveable { mutableIntStateOf(0) }
    val windowDays = WINDOW_OPTIONS[windowIndex]
    val trend7 = remember(stats.days, state.today) { Insights.trend7(stats.days, state.today) }
    val rollingMedian =
        remember(stats.days, state.today) {
            Insights.rollingMedian7(stats.days, state.today)
        }
    val reached = stats.goalReachedDays.toFloat()
    val missed = (stats.daysTracked - stats.goalReachedDays).coerceAtLeast(0).toFloat()
    val ratio = if (stats.daysTracked == 0) 0f else reached / stats.daysTracked

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.stats_title),
            style = MaterialTheme.typography.headlineLarge,
            color = palette.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.stats_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )

        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroPanel(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                animatedBorder = false,
            ) {
                Text(
                    text = stringResource(R.string.today).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.cyan,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = Fr.number(stats.todaySteps),
                    style = MaterialTheme.typography.displaySmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.goal_of, Fr.number(state.goal)),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                )
            }
            OrbitCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = stringResource(R.string.yesterday).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.violet,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stats.yesterdaySteps?.let { Fr.number(it) } ?: "—",
                    style = MaterialTheme.typography.displaySmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text =
                        stats.yesterdayRecord?.let { record ->
                            if (record.goalReached) {
                                stringResource(R.string.goal_reached)
                            } else {
                                // Pourcentage factuel plutôt qu'un verdict négatif.
                                stringResource(
                                    R.string.percent_of_goal,
                                    Fr.percent((record.steps.toFloat() / state.goal).coerceIn(0f, 0.99f)),
                                )
                            }
                        } ?: stringResource(R.string.no_data_yet),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                value = Fr.number(stats.weekTotal),
                label = stringResource(R.string.week_short),
                glyph = { tint -> GlyphIcon(Glyph.STATS, tint) },
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = Fr.number(stats.averageSteps.roundToInt().toLong()),
                label = stringResource(R.string.average_short),
                glyph = { tint -> GlyphIcon(Glyph.ROUTE, tint) },
                accent = palette.turquoise,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                value = stats.bestDay?.let { Fr.number(it.steps) } ?: "—",
                label = stringResource(R.string.best_day_short),
                glyph = { tint -> MedalIcon(tint, Modifier.size(20.dp)) },
                accent = palette.warning,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = Fr.number(stats.daysTracked),
                label = stringResource(R.string.days_tracked),
                glyph = { tint -> GlyphIcon(Glyph.CALENDAR, tint) },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        val regularity =
            remember(stats.days, state.today) {
                Insights.regularityPercent(stats.days, state.today, 30)
            }
        val activeLast30 =
            remember(stats.days, state.today) {
                Insights.activeDays(stats.days, state.today, 30)
            }
        val monthDelta =
            remember(stats.days, state.today) {
                Insights.monthOverMonth(stats, YearMonth.from(state.today))
            }
        val trackedSince = remember(stats.days) { Insights.daysSinceFirst(stats.days) }

        OrbitCard {
            KeyValueRow(
                label = stringResource(R.string.regularity_label),
                value = stringResource(R.string.regularity_detail, activeLast30),
            )
            Spacer(Modifier.height(8.dp))
            ThinProgress(progress = regularity / 100f)
            if (trackedSince != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.tracking_since, trackedSince),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
            if (monthDelta != null) {
                Divider()
                KeyValueRow(
                    label = stringResource(R.string.month_over_month),
                    value = Fr.signedPercent(monthDelta),
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        if (stats.daysTracked == 0) {
            OrbitCard {
                EmptyState(
                    title = stringResource(R.string.no_data_yet),
                    body = stringResource(R.string.no_history_body),
                )
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        OrbitCard {
            SectionHeader(title = stringResource(R.string.goal_success_title))
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(
                    segments =
                        listOf(
                            DonutSegment(
                                label = stringResource(R.string.goal_reached_days),
                                value = reached.coerceAtLeast(0.0001f),
                                color = palette.turquoise,
                            ),
                            DonutSegment(
                                label = stringResource(R.string.goal_not_reached),
                                value = missed.coerceAtLeast(0.0001f),
                                color = palette.violet,
                            ),
                        ),
                    centerValue = "${(ratio * 100f).roundToInt()} %",
                    centerLabel = stringResource(R.string.goal_success_center),
                    modifier = Modifier.size(148.dp),
                )
                Spacer(Modifier.size(18.dp))
                Column(Modifier.weight(1f)) {
                    DonutLegendRow(palette.turquoise, stringResource(R.string.goal_reached_days), reached.toLong())
                    Spacer(Modifier.height(10.dp))
                    DonutLegendRow(palette.violet, stringResource(R.string.goal_not_reached), missed.toLong())
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.goal_success_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        HeroPanel(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(18.dp),
            animatedBorder = false,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.week_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = Fr.number(stats.weekTotal),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
            }
            Spacer(Modifier.height(16.dp))
            OrbitSegmented(
                options =
                    listOf(
                        stringResource(R.string.range_7),
                        stringResource(R.string.range_30),
                        stringResource(R.string.range_90),
                    ),
                selectedIndex = windowIndex,
                onSelect = { windowIndex = it },
            )
            Spacer(Modifier.height(16.dp))
            AreaChart(points = stats.series(windowDays), goal = state.goal)
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.goal_line_legend),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.month_title))
            Spacer(Modifier.height(14.dp))
            WeekBarChart(points = stats.series(windowDays), goal = state.goal)
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.typical_day_title))
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.typical_day_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            Spacer(Modifier.height(14.dp))
            val median = remember(stats.days) { Insights.medianSteps(stats.days) }
            Text(
                text =
                    if (median == null) {
                        stringResource(R.string.no_data_yet)
                    } else {
                        stringResource(R.string.typical_day_median, Fr.number(median))
                    },
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(16.dp))
            val profile =
                remember(stats.days, state.today) {
                    Insights.weekdayProfile(stats.days, state.today)
                }
            val deltas =
                remember(stats.days, state.today) {
                    Insights.weekdayDeltas(stats.days, state.today)
                }
            WeekdayProfileChart(profile = profile)
            if (deltas.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.stats_weekday_delta),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text =
                        deltas.joinToString(" · ") {
                            "${Fr.weekdayName(it.dayOfWeek).take(3)} ${Fr.signedPercent(it.percent)}"
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            rollingMedian?.let { median ->
                Spacer(Modifier.height(8.dp))
                KeyValueRow(
                    label = stringResource(R.string.stats_rolling_median),
                    value = Fr.number(median),
                )
            }
            trend7?.let { percent ->
                Spacer(Modifier.height(8.dp))
                KeyValueRow(
                    label = stringResource(R.string.stats_trend7),
                    value = Fr.signedPercent(percent),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.constellation_title))
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.constellation_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            Spacer(Modifier.height(16.dp))
            HeatmapConstellation(
                days = stats.days.associate { it.date to it.steps },
                today = state.today,
                goal = state.goal,
            )
            Spacer(Modifier.height(10.dp))
            DistributionRow(
                segments =
                    listOf(
                        DonutSegment("Moins", 1f, palette.outline),
                        DonutSegment("Objectif", 1f, palette.cyan),
                    ),
            )
        }

        Spacer(Modifier.height(14.dp))

        val weekSummary =
            remember(stats.days, state.today) {
                Insights.weekSummary(stats.days, state.today)
            }
        if (weekSummary != null) {
            OrbitCard {
                SectionHeader(title = stringResource(R.string.week_summary_title))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = weekSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }

            Spacer(Modifier.height(14.dp))
        }

        val bestWeek = remember(stats.days) { Insights.bestWeekRange(stats.days) }
        val mostActive =
            remember(stats.days, state.today) {
                Insights.mostActiveWeekday(stats.days, state.today)
            }
        val projection =
            remember(stats.days, state.today) {
                Insights.monthProjection(stats, YearMonth.from(state.today), state.today)
            }
        val variability = remember(stats.days) { Insights.stepVariability(stats.days) }
        val bestMonth = remember(stats.days) { Insights.bestMonthMonth(stats) }
        val bestQuarter = remember(stats.days) { Insights.bestQuarter(stats.days) }
        val yearOverYear =
            remember(stats.days, state.today) {
                Insights.yearOverYear(stats, YearMonth.from(state.today))
            }
        val leastActive =
            remember(stats.days, state.today) {
                Insights.leastActiveWeekday(stats.days, state.today)
            }
        val bestStreak = remember(stats.days, state.goal) { Insights.bestGoalStreak(stats.days, state.goal) }
        val belowStreak =
            remember(stats.days, state.today, state.goal) {
                Insights.daysBelowGoalStreak(stats.days, state.today, state.goal)
            }
        val goalHitRate =
            remember(stats.days, state.today, state.goal) {
                Insights.goalHitRate(stats.days, state.today, state.goal)
            }
        val newRecordsThisMonth =
            remember(stats.days, state.today) {
                Insights.newRecordsIn(stats.days, YearMonth.from(state.today))
            }

        if (bestWeek != null || mostActive != null || projection != null || variability != null) {
            OrbitCard {
                SectionHeader(title = stringResource(R.string.markers_title))
                Spacer(Modifier.height(10.dp))
                if (bestWeek != null) {
                    KeyValueRow(
                        label = stringResource(R.string.markers_best_week),
                        value = "${Fr.shortDate(bestWeek.start)} – ${Fr.shortDate(bestWeek.endInclusive)}",
                    )
                }
                mostActive?.let {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_most_active_day),
                        value = Fr.weekdayName(it.dayOfWeek),
                    )
                }
                projection?.let {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_projection),
                        value = Fr.compactNumber(it),
                    )
                }
                variability?.let {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_variability),
                        value = stringResource(R.string.markers_variability_value, Fr.number(it)),
                    )
                }
                if (newRecordsThisMonth > 0) {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_records_month),
                        value = Fr.number(newRecordsThisMonth.toLong()),
                    )
                }
                if (stats.totalSteps > 0L) {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_total),
                        value = Fr.compactNumber(stats.totalSteps),
                    )
                }
                bestMonth?.let { month ->
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_best_month),
                        value =
                            stringResource(
                                R.string.markers_month_value,
                                Fr.monthName(month.monthValue),
                                Fr.compactNumber(Insights.monthSummary(stats, month).totalSteps),
                            ),
                    )
                }
                bestQuarter?.let { quarter ->
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_best_quarter),
                        value =
                            stringResource(
                                R.string.markers_quarter_value,
                                Fr.monthName(quarter.firstMonth.monthValue),
                                // dernier mois du trimestre : premier + 2
                                Fr.monthName(((quarter.firstMonth.monthValue + 1) % 12) + 1),
                            ),
                    )
                }
                yearOverYear?.let { percent ->
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_year_over_year),
                        value = Fr.signedPercent(percent),
                    )
                }
                leastActive?.let { stat ->
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_least_active_day),
                        value = Fr.weekdayName(stat.dayOfWeek),
                    )
                }
                if (goalHitRate > 0) {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_goal_hit_rate),
                        value = stringResource(R.string.stat_value_percent, goalHitRate),
                    )
                }
                if (bestStreak > 0) {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_best_streak),
                        value = stringResource(R.string.markers_days_count, bestStreak),
                    )
                }
                if (belowStreak > 0) {
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.markers_below_streak),
                        value = stringResource(R.string.markers_days_count, belowStreak),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
        }

        val weeklySteps =
            remember(stats.days, state.today) {
                Insights.weeklyProgress(stats.days, state.today)
            }
        val weeklyGoal = state.settings.weeklyGoal
        OrbitCard {
            SectionHeader(title = stringResource(R.string.stats_weekly_title))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = Fr.compactNumber(weeklySteps),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text =
                        stringResource(
                            R.string.stats_weekly_value,
                            Fr.number(weeklySteps),
                            Fr.number(weeklyGoal.toLong()),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${Insights.weeklyPercent(weeklySteps, weeklyGoal)} %",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.cyan,
                )
            }
            Spacer(Modifier.height(10.dp))
            ThinProgress(
                progress =
                    if (weeklyGoal <= 0) {
                        0f
                    } else {
                        (weeklySteps.toFloat() / weeklyGoal).coerceIn(0f, 1f)
                    },
            )
        }

        Spacer(Modifier.height(14.dp))

        val bands =
            remember(stats.days, state.goal) {
                Insights.goalBands(stats.days, state.goal)
            }
        if (bands.sum() > 0) {
            OrbitCard {
                SectionHeader(title = stringResource(R.string.stats_distribution_title))
                Spacer(Modifier.height(10.dp))
                val bandLabels =
                    listOf(
                        stringResource(R.string.stats_distribution_band_one),
                        stringResource(R.string.stats_distribution_band_two),
                        stringResource(R.string.stats_distribution_band_three),
                        stringResource(R.string.stats_distribution_band_four),
                    )
                val bandColors = listOf(palette.textMuted, palette.violet, palette.cyan, palette.turquoise)
                val maxCount = bands.max().coerceAtLeast(1)
                bandLabels.forEachIndexed { index, label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.width(118.dp),
                        )
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(9.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.ringTrack),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth(bands[index].toFloat() / maxCount)
                                        .height(9.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(bandColors[index]),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = Fr.number(bands[index].toLong()),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                        )
                    }
                    if (index < bandLabels.lastIndex) Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(14.dp))
        }

        OrbitCard {
            SectionHeader(title = stringResource(R.string.top_days_title))
            Spacer(Modifier.height(10.dp))
            val top = remember(stats.days) { Insights.topDays(stats.days, 5) }
            if (top.isEmpty()) {
                Text(
                    text = stringResource(R.string.top_days_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            } else {
                top.forEachIndexed { index, day ->
                    if (index > 0) Divider()
                    KeyValueRow(
                        label = "${index + 1}. ${Fr.shortDate(day.date)}",
                        value = Fr.compactNumber(day.steps),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val walkStats = state.walkStats
        OrbitCard {
            SectionHeader(title = stringResource(R.string.records_walks_title))
            Spacer(Modifier.height(6.dp))
            if (walkStats.totalWalks == 0) {
                Text(
                    text = stringResource(R.string.records_walk_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            } else {
                KeyValueRow(
                    label = stringResource(R.string.records_walk_count),
                    value = Fr.number(walkStats.totalWalks.toLong()),
                )
                Divider()
                KeyValueRow(
                    label = stringResource(R.string.records_walk_distance),
                    value = Fr.kilometers(walkStats.totalKilometers),
                )
                walkStats.longestWalk?.let { longest ->
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.records_walk_longest),
                        value = Fr.kilometers(longest.distanceKm),
                    )
                }
                walkStats.bestSpeedWalk?.let { best ->
                    Divider()
                    KeyValueRow(
                        label = stringResource(R.string.records_walk_best_speed),
                        value = "${Fr.decimal(best.averageSpeedKmh, 1)} km/h",
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.records_title))
            Spacer(Modifier.height(6.dp))
            KeyValueRow(
                label = stringResource(R.string.best_day),
                value = stats.bestDay?.let { "${Fr.number(it.steps)} · ${Fr.shortDate(it.date)}" } ?: "—",
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.best_week),
                value = Fr.number(stats.bestWeek()),
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.best_streak),
                value = stringResource(R.string.streak_days, stats.bestStreak()),
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.current_streak),
                value = stringResource(R.string.streak_days, stats.currentStreak()),
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.current_goal_streak),
                value = stringResource(R.string.streak_days, stats.currentGoalStreak()),
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.goal_reached_days),
                value = Fr.number(stats.goalReachedDays),
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.total_steps_label),
                value = Fr.number(stats.totalSteps),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.average_explanation),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun DonutLegendRow(
    color: Color,
    label: String,
    value: Long,
) {
    val palette = LocalOrbitPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color),
        )
        Spacer(Modifier.size(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            Text(
                text = Fr.number(value),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
            )
        }
    }
}

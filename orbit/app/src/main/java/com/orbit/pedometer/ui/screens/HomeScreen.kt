package com.orbit.pedometer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.Insights
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.OrbitUiState
import com.orbit.pedometer.ui.components.ConstancyGrid
import com.orbit.pedometer.ui.components.Divider
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.InfoBanner
import com.orbit.pedometer.ui.components.KeyValueRow
import com.orbit.pedometer.ui.components.MilestoneRow
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitRing
import com.orbit.pedometer.ui.components.OrbitWordmark
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.components.Shockwave
import com.orbit.pedometer.ui.components.StatTile
import com.orbit.pedometer.ui.components.StreakPill
import com.orbit.pedometer.ui.components.ThinProgress
import com.orbit.pedometer.ui.components.WeekBarChart
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: OrbitUiState,
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onResumeTracking: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenWalk: () -> Unit = {},
    onShareDay: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    onOpenFocus: () -> Unit = {},
    walkActive: Boolean = false,
    celebrationTick: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val haptics = LocalHapticFeedback.current
    val focusLabel = stringResource(R.string.focus_open)
    var celebrate by remember { mutableStateOf(false) }

    LaunchedEffect(celebrationTick) {
        if (celebrationTick > 0) {
            celebrate = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(1700)
            celebrate = false
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrbitWordmark(Modifier.weight(1f))
            IconButton(
                onClick = onOpenFocus,
                modifier =
                    Modifier
                        .size(48.dp)
                        .semantics { contentDescription = focusLabel },
            ) {
                Text(
                    text = "⛶",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textSecondary,
                )
            }
            IconButton(onClick = onShareDay, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.share_day),
                    tint = palette.textSecondary,
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.open_settings),
                    tint = palette.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        // À 200 % de police, la pastille ne tient plus à côté de la date : on empile
        // plutôt que de laisser le texte passer sous la pastille.
        val stackedHeader = LocalDensity.current.fontScale >= 1.5f
        Column(modifier = Modifier.semantics { traversalIndex = 0f }) {
            if (stackedHeader) {
                Text(
                    text = "${Insights.greeting(state.hour)} · ${Fr.weekdayDate(state.today)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.cyan.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                StreakPill(days = state.stats.currentStreak())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${Insights.greeting(state.hour)} · ${Fr.weekdayDate(state.today)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.cyan.copy(alpha = 0.9f),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(10.dp))
                    StreakPill(days = state.stats.currentStreak())
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = Fr.dayMessage(state.todaySteps, state.goal, state.hasRecordToday),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
        )

        Fr.trackingLine(
            paused = state.settings.trackingPaused,
            pausedAtMillis = state.settings.pausedAtMillis,
            lastReadingAtMillis = state.lastReadingAt,
            nowMillis = state.nowMillis,
        )?.let { line ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
            )
        }

        if (walkActive) {
            Spacer(Modifier.height(12.dp))
            OrbitCard(onClick = onOpenWalk, highlighted = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.cyan.copy(alpha = 0.16f))
                                .border(1.dp, palette.cyan.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlyphIcon(Glyph.WALK, palette.cyan, Modifier.size(21.dp), strokeWidth = 2f)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.walk_banner_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.walk_banner_body),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    }
                    GlyphIcon(Glyph.PLAY, palette.turquoise, Modifier.size(18.dp), strokeWidth = 2f)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        state.updateBanner?.let { banner ->
            InfoBanner(
                title = stringResource(R.string.milestone_title),
                body = banner,
                accent = palette.turquoise,
                action = {
                    OrbitButton(
                        text = stringResource(R.string.update_banner_dismiss),
                        onClick = onDismissUpdateBanner,
                        filled = false,
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
        }

        when (state.trackingStatus) {
            TrackingStatus.PERMISSION_REQUIRED ->
                InfoBanner(
                    title = stringResource(R.string.permission_title),
                    body = com.orbit.pedometer.domain.PermissionEscalation.message(state.permissionAction),
                    icon = Icons.Filled.Warning,
                    action = {
                        Column {
                            OrbitButton(
                                text = stringResource(R.string.permission_action),
                                onClick = onRequestPermission,
                            )
                            Spacer(Modifier.height(8.dp))
                            OrbitButton(
                                text = stringResource(R.string.permission_settings),
                                onClick = onOpenSystemSettings,
                                filled = false,
                            )
                        }
                    },
                )
            TrackingStatus.SENSOR_UNAVAILABLE ->
                InfoBanner(
                    title = stringResource(R.string.sensor_missing_title),
                    body = stringResource(R.string.sensor_missing_body),
                    icon = Icons.Filled.Warning,
                )
            TrackingStatus.PAUSED ->
                InfoBanner(
                    title = stringResource(R.string.paused_title),
                    body = stringResource(R.string.paused_body),
                    icon = Icons.Filled.Warning,
                    accent = palette.cyan,
                    action = {
                        OrbitButton(
                            text = stringResource(R.string.resume_tracking),
                            onClick = onResumeTracking,
                        )
                    },
                )
            TrackingStatus.ACTIVE -> Unit
        }

        if (state.trackingStatus != TrackingStatus.ACTIVE) {
            Spacer(Modifier.height(14.dp))
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            OrbitRing(
                steps = state.todaySteps,
                goal = state.goal,
                celebrate = celebrate,
                modifier =
                    Modifier
                        .fillMaxWidth(0.96f)
                        .aspectRatio(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        if (state.milestoneReached) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 6.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Shockwave(play = true, modifier = Modifier.size(26.dp), color = palette.cyan)
                    GlyphIcon(Glyph.STAR, palette.cyan, Modifier.size(18.dp), strokeWidth = 2f)
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    text = state.milestoneTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.cyan,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.goalReached) {
                Row(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(palette.turquoise.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(Glyph.CHECK, palette.turquoise, Modifier.size(14.dp), strokeWidth = 2.2f)
                    Spacer(Modifier.size(7.dp))
                    Text(
                        text = stringResource(R.string.goal_celebration),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.turquoise,
                    )
                }
            } else {
                Text(
                    text =
                        stringResource(
                            R.string.goal_caption_remaining,
                            Fr.number(Insights.remainingToGoal(state.todaySteps, state.goal)),
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary,
                )
            }
            val yesterday = state.stats.yesterdaySteps
            val trend = yesterday?.let { Insights.trendPercent(state.todaySteps, it) }
            if (trend != null && trend != 0) {
                Spacer(Modifier.size(10.dp))
                Text(
                    text = stringResource(R.string.goal_caption_trend, Fr.signedPercent(trend)),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (trend > 0) palette.turquoise else palette.violet,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Trois tuiles côte à côte ne tiennent pas à 200 % de police : on empile.
        if (LocalDensity.current.fontScale >= 1.5f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(
                    value = Fr.kilometers(state.distanceKm),
                    label = stringResource(R.string.distance_label),
                    glyph = { tint -> GlyphIcon(Glyph.ROUTE, tint) },
                    modifier = Modifier.fillMaxWidth(),
                )
                StatTile(
                    value = Fr.minutes(state.activeMinutes),
                    label = stringResource(R.string.active_time_label),
                    glyph = { tint -> GlyphIcon(Glyph.CLOCK, tint) },
                    accent = palette.violet,
                    modifier = Modifier.fillMaxWidth(),
                )
                StatTile(
                    value = "${(state.progress * 100f).roundToInt()} %",
                    label = stringResource(R.string.goal_label),
                    glyph = { tint -> GlyphIcon(Glyph.TARGET, tint) },
                    accent = palette.turquoise,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    value = Fr.kilometers(state.distanceKm),
                    label = stringResource(R.string.distance_label),
                    glyph = { tint -> GlyphIcon(Glyph.ROUTE, tint) },
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = Fr.minutes(state.activeMinutes),
                    label = stringResource(R.string.active_time_label),
                    glyph = { tint -> GlyphIcon(Glyph.CLOCK, tint) },
                    accent = palette.violet,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = "${(state.progress * 100f).roundToInt()} %",
                    label = stringResource(R.string.goal_label),
                    glyph = { tint -> GlyphIcon(Glyph.TARGET, tint) },
                    accent = palette.turquoise,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.estimation_footer),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )

        if (state.approximateToday) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.approximate_note),
                style = MaterialTheme.typography.bodySmall,
                color = palette.warning,
            )
        }

        Spacer(Modifier.height(18.dp))

        if (state.stats.daysTracked == 0) {
            OrbitCard {
                EmptyState(
                    title = stringResource(R.string.no_data_yet),
                    body = stringResource(R.string.no_data_body),
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        OrbitCard(onClick = onOpenStats) {
            SectionHeader(title = stringResource(R.string.week_title))
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.week_total, Fr.number(state.stats.weekTotal)),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            val average = state.stats.averageSteps
            if (average >= 100.0 && state.todaySteps > 0) {
                val difference = ((state.todaySteps - average) / average * 100.0).roundToInt()
                Spacer(Modifier.height(4.dp))
                Text(
                    text =
                        when {
                            difference > 0 -> stringResource(R.string.vs_average_more, difference)
                            difference < 0 -> stringResource(R.string.vs_average_less, -difference)
                            else -> stringResource(R.string.vs_average_same)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text =
                    when (val delta = state.stats.weekDeltaPercent) {
                        null -> stringResource(R.string.week_no_previous)
                        in 1..Int.MAX_VALUE -> stringResource(R.string.week_vs_previous_more, delta)
                        in Int.MIN_VALUE..-1 -> stringResource(R.string.week_vs_previous_less, -delta)
                        else -> stringResource(R.string.week_vs_previous_same)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            Spacer(Modifier.height(16.dp))
            WeekBarChart(points = state.stats.series(7), goal = state.goal)
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.constancy_title))
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.constancy_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            Spacer(Modifier.height(14.dp))
            val grid =
                remember(state.stats.days, state.today) {
                    Insights.constancy(state.stats.days, state.today)
                }
            ConstancyGrid(grid = grid)
            if (state.stats.daysTracked == 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.constancy_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.records_title))
            Spacer(Modifier.height(4.dp))
            KeyValueRow(
                label = stringResource(R.string.best_day),
                value = state.stats.bestDay?.let { "${Fr.number(it.steps)} · ${Fr.shortDate(it.date)}" } ?: "—",
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.current_streak),
                value = streakLabel(state.stats.currentStreak()),
            )
            Divider()
            KeyValueRow(
                label = stringResource(R.string.total_steps),
                value = Fr.number(state.stats.totalSteps),
            )
        }

        Spacer(Modifier.height(14.dp))

        val context = LocalContext.current
        val summaryText =
            remember(state.today, state.todaySteps, state.goal, state.distanceKm) {
                Insights.dailySummaryText(
                    date = state.today,
                    steps = state.todaySteps,
                    goal = state.goal,
                    distanceKm = state.distanceKm,
                    streak = state.stats.currentStreak(),
                )
            }
        OrbitCard {
            SectionHeader(title = stringResource(R.string.day_summary_title))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OrbitButton(
                    text = stringResource(R.string.day_summary_share),
                    onClick = {
                        val intent =
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summaryText)
                            }
                        context.startActivity(Intent.createChooser(intent, null))
                    },
                    modifier = Modifier.weight(1f),
                )
                OrbitButton(
                    text = stringResource(R.string.day_summary_copy),
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("ORBIT", summaryText))
                    },
                    filled = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.milestones_title))
            Spacer(Modifier.height(12.dp))
            MilestoneRow(
                reached = state.dailyMilestones,
                next = state.nextMilestone,
            )
            state.nextMilestone?.let { next ->
                val previous = state.dailyMilestones.lastOrNull() ?: 0L
                val span = (next - previous).coerceAtLeast(1L)
                Spacer(Modifier.height(14.dp))
                ThinProgress(
                    progress =
                        ((state.todaySteps - previous).toFloat() / span.toFloat())
                            .coerceIn(0f, 1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text =
                    state.nextMilestone?.let {
                        stringResource(R.string.milestones_next, Fr.number(it))
                    } ?: stringResource(R.string.milestones_all),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                textAlign = TextAlign.Start,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun streakLabel(days: Int): String = if (days <= 1) stringResource(R.string.streak_day, days) else stringResource(R.string.streak_days, days)

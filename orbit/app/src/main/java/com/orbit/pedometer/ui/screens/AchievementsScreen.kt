package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Achievement
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.ui.OrbitUiState
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.KeyValueRow
import com.orbit.pedometer.ui.components.MiniRing
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.LocalDate

@Composable
fun AchievementsScreen(
    state: OrbitUiState,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val total = state.achievements.size
    val unlocked = state.achievements.count { it.unlocked }
    val ratio = if (total == 0) 0f else unlocked.toFloat() / total

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.achievements_title),
            style = MaterialTheme.typography.headlineLarge,
            color = palette.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.achievements_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )

        if (state.achievementsByMonth.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            OrbitCard {
                SectionHeader(title = stringResource(R.string.achievements_by_month))
                Spacer(Modifier.height(8.dp))
                state.achievementsByMonth.take(6).forEach { month ->
                    KeyValueRow(
                        label = Fr.monthYear(month.month),
                        value = Fr.number(month.count.toLong()),
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        OrbitCard(highlighted = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniRing(
                    progress = ratio,
                    unlocked = unlocked > 0,
                    modifier = Modifier.size(64.dp),
                ) {
                    GlyphIcon(Glyph.ACHIEVEMENTS, palette.cyan, Modifier.size(24.dp), strokeWidth = 1.9f)
                }
                Spacer(Modifier.size(16.dp))
                Column {
                    Text(
                        text = stringResource(R.string.achievements_count, unlocked, total),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.achievements_encouragement),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
            }
        }

        val nearCount = state.achievements.count { !it.unlocked && it.progress >= 0.8f }
        if (nearCount > 0) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.achievements_near_count, nearCount),
                style = MaterialTheme.typography.bodySmall,
                color = palette.cyan,
            )
        }
        Spacer(Modifier.height(12.dp))
        var nearFirst by remember { mutableStateOf(false) }
        OrbitButton(
            text = stringResource(R.string.achievements_sort_near),
            onClick = { nearFirst = !nearFirst },
            filled = nearFirst,
        )

        Spacer(Modifier.height(16.dp))

        if (state.achievements.isEmpty()) {
            OrbitCard {
                EmptyState(
                    title = stringResource(R.string.no_data_yet),
                    body = stringResource(R.string.achievements_empty),
                )
            }
        } else {
            val ordered =
                if (nearFirst) {
                    state.achievements.sortedWith(
                        compareByDescending<Achievement> { it.unlocked }.thenByDescending { it.progress },
                    )
                } else {
                    state.achievements
                }
            ordered.chunked(2).forEach { row ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { achievement ->
                        AchievementCard(
                            achievement = achievement,
                            unlockedAt = state.unlockDates[achievement.id]?.let { LocalDate.ofEpochDay(it) },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun AchievementCard(
    achievement: Achievement,
    unlockedAt: LocalDate?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val description =
        buildString {
            append(achievement.title).append(". ").append(achievement.description)
            if (achievement.unlocked) {
                append(". ").append(stringResource(R.string.achievement_unlocked))
            } else {
                append(". ")
                append(
                    stringResource(
                        R.string.achievement_progress,
                        Fr.number(achievement.current),
                        Fr.number(achievement.target),
                        achievement.unit,
                    ),
                )
            }
        }
    OrbitCard(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        highlighted = achievement.unlocked,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(15.dp),
    ) {
        MiniRing(
            progress = achievement.progress,
            unlocked = achievement.unlocked,
            modifier = Modifier.size(44.dp),
        ) {
            GlyphIcon(
                glyph = if (achievement.unlocked) Glyph.CHECK else Glyph.STAR,
                tint = if (achievement.unlocked) palette.turquoise else palette.textMuted,
                modifier = Modifier.size(17.dp),
                strokeWidth = 2f,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = achievement.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (achievement.unlocked) palette.textPrimary else palette.textSecondary,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = achievement.description,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )
        Spacer(Modifier.height(10.dp))
        if (achievement.unlocked) {
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.turquoise.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text =
                        unlockedAt?.let {
                            stringResource(R.string.achievement_unlocked_on, Fr.shortDate(it))
                        } ?: stringResource(R.string.achievement_unlocked),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.turquoise,
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        stringResource(
                            R.string.achievement_progress,
                            Fr.number(achievement.current),
                            Fr.number(achievement.target),
                            achievement.unit,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (achievement.progress >= 0.8f) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.cyan.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.achievement_near),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.cyan,
                        )
                    }
                }
            }
        }
    }
}

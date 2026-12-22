package com.orbit.pedometer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Insights
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import com.orbit.pedometer.ui.theme.OrbitPalette

/** Pastille « série » discrète : uniquement affichée à partir de deux jours. */
@Composable
fun StreakPill(
    days: Int,
    modifier: Modifier = Modifier,
) {
    if (days < 2) return
    val palette = LocalOrbitPalette.current
    val label =
        if (days == 1) {
            stringResource(R.string.streak_pill_day, days)
        } else {
            stringResource(R.string.streak_pill_days, days)
        }
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                .background(palette.cyan.copy(alpha = 0.12f))
                .padding(start = 9.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
                .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(Glyph.FLAME, palette.cyan, Modifier.size(13.dp), strokeWidth = 0f)
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.cyan,
        )
    }
}

/**
 * Grille de constance : une colonne par semaine, une case par jour.
 * Aucune case n'est remplie sans mesure réelle.
 */
@Composable
fun ConstancyGrid(
    grid: List<List<Insights.ConstancyDay>>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val tracked = Insights.trackedIn(grid)
    val goals = Insights.goalsIn(grid)
    val description = stringResource(R.string.constancy_description, tracked, goals)

    val reduceMotion = LocalReduceMotion.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible || reduceMotion,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(420)),
        modifier = modifier,
    ) {
        Column(Modifier.semantics { contentDescription = description }) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                grid.forEach { column ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        repeat(7) { row ->
                            val cell = column.getOrNull(row)
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(cellColor(palette, cell)),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.constancy_less),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    (0..4).forEach { level ->
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(levelColor(palette, level)),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.constancy_more),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
        }
    }
}

private fun cellColor(
    palette: OrbitPalette,
    cell: Insights.ConstancyDay?,
): androidx.compose.ui.graphics.Color =
    when {
        cell == null -> palette.surfaceHigh.copy(alpha = 0.35f)
        !cell.hasData -> palette.surfaceHigh.copy(alpha = 0.6f)
        cell.steps <= 0L -> palette.outline.copy(alpha = 0.45f)
        else -> levelColor(palette, cell.level)
    }

private fun levelColor(
    palette: OrbitPalette,
    level: Int,
): androidx.compose.ui.graphics.Color =
    when (level) {
        1 -> palette.cyan.copy(alpha = 0.22f)
        2 -> palette.cyan.copy(alpha = 0.42f)
        3 -> palette.cyan.copy(alpha = 0.68f)
        4 -> palette.turquoise
        else -> palette.surfaceHigh
    }

/** Barre de progression fine, animée sauf si les animations sont réduites. */
@Composable
fun ThinProgress(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val reduceMotion = LocalReduceMotion.current
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else tween(700),
        label = "progressionFine",
    )
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(palette.surfaceHigh),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(animated)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(palette.cyan, palette.violet),
                        ),
                    ),
        )
    }
}

package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSplit
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.HeroPanel
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitIconButton
import com.orbit.pedometer.ui.components.RouteMap
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.theme.LocalOrbitPalette

@Composable
fun WalkDetailScreen(
    record: WalkRecord?,
    online: Boolean,
    onBack: () -> Unit,
    mapContent: WalkMapSlot? = null,
    onRename: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var renaming by remember { mutableStateOf(false) }
    val palette = LocalOrbitPalette.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceHigh.copy(alpha = 0.9f))
                        .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.back),
                    tint = palette.textPrimary,
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text =
                        record?.title?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.walk_detail_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                )
                if (record != null) {
                    Text(
                        text = formatWalkDate(record.startedAtMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
            }
            if (record != null) {
                OrbitIconButton(
                    icon = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.walk_rename_action),
                    onClick = { renaming = true },
                    tint = palette.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        if (record == null) {
            OrbitCard {
                EmptyState(
                    title = stringResource(R.string.walk_recent_empty),
                    body = stringResource(R.string.walk_recent_empty_body),
                )
            }
            return@Column
        }

        OrbitCard(contentPadding = PaddingValues(0.dp)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(280.dp),
            ) {
                if (record.route.size >= 2 && online && mapContent != null) {
                    mapContent(Modifier.fillMaxSize(), false) {}
                } else {
                    RouteMap(
                        route = record.route,
                        modifier = Modifier.fillMaxSize(),
                        live = false,
                        radar = record.route.size < 2,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.walk_route_caption),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
        )

        Spacer(Modifier.height(14.dp))
        HeroPanel(modifier = Modifier.fillMaxWidth()) {
            Row {
                DetailMetric(
                    value = Fr.kilometers(record.distanceKm),
                    label = stringResource(R.string.walk_distance),
                    modifier = Modifier.weight(1f),
                )
                DetailMetric(
                    value = Fr.number(record.steps),
                    label = stringResource(R.string.walk_steps),
                    modifier = Modifier.weight(1f),
                )
                DetailMetric(
                    value = WalkMath.formatDuration(record.durationMillis),
                    label = stringResource(R.string.walk_duration),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row {
                DetailMetric(
                    value = Fr.decimal(record.averageSpeedKmh, 1),
                    label = stringResource(R.string.walk_avg_speed_short),
                    modifier = Modifier.weight(1f),
                )
                DetailMetric(
                    value = WalkMath.formatPace(record.averageSpeedMps),
                    label = stringResource(R.string.walk_pace),
                    modifier = Modifier.weight(1f),
                )
                DetailMetric(
                    value = Fr.decimal(record.maxSpeedKmh, 1),
                    label = stringResource(R.string.walk_max_short),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.STATS, palette.cyan, Modifier.size(16.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.walk_cadence_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = com.orbit.pedometer.domain.WalkCadence.label(record.steps, record.durationMillis),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.cyan,
                )
            }
            if (record.movingMillis > 0L) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.CLOCK, palette.turquoise, Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.walk_moving_time),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = WalkMath.formatDuration(record.movingMillis),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.turquoise,
                    )
                }
            }
        }

        val splits = WalkMath.splits(record.route)
        if (splits.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            SectionHeader(title = stringResource(R.string.walk_splits_title))
            Spacer(Modifier.height(10.dp))
            val fastestSplit = splits.maxByOrNull { it.speedMps }
            val longestSplit = splits.maxOf { it.durationMillis }
            OrbitCard {
                splits.forEach { split ->
                    SplitRow(
                        split = split,
                        fastest = split == fastestSplit,
                        maxDuration = longestSplit,
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }

    if (renaming && record != null) {
        var draft by remember(record.id) { mutableStateOf(record.title.orEmpty()) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.walk_rename_title)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(48) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.walk_rename_hint)) },
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        onRename(draft.trim().ifBlank { null })
                        renaming = false
                    },
                ) { Text(stringResource(R.string.walk_rename_confirm)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { renaming = false }) {
                    Text(stringResource(R.string.backup_password_cancel))
                }
            },
        )
    }
}

@Composable
private fun DetailMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SplitRow(
    split: WalkSplit,
    fastest: Boolean,
    maxDuration: Long,
) {
    val palette = LocalOrbitPalette.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (fastest) palette.turquoise.copy(alpha = 0.18f) else palette.surfaceHigh,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = split.index.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (fastest) palette.turquoise else palette.textSecondary,
                )
            }
            Spacer(Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.walk_split_km, split.index),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = WalkMath.formatPace(split.speedMps),
                style = MaterialTheme.typography.titleSmall,
                color = if (fastest) palette.turquoise else palette.textSecondary,
            )
        }
        Spacer(Modifier.height(6.dp))
        SplitBar(split = split, maxDuration = maxDuration)
    }
}

@Composable
private fun SplitBar(
    split: WalkSplit,
    maxDuration: Long,
) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(palette.outline.copy(alpha = 0.5f)),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(
                        (split.durationMillis.toFloat() / maxDuration.toFloat().coerceAtLeast(1f))
                            .coerceIn(0.05f, 1f),
                    )
                    .height(4.dp)
                    .background(palette.cyan),
        )
    }
}

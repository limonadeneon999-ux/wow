package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.MapMode
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.components.GlowDot
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.HeroPanel
import com.orbit.pedometer.ui.components.InfoBanner
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.PrimaryActionButton
import com.orbit.pedometer.ui.components.RouteMap
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/** Emplacement de carte injecté par l'activité (MapLibre), absent en test. */
typealias WalkMapSlot = @Composable (Modifier, Boolean, () -> Unit) -> Unit

/** Carte statique utilisée dans les résumés : aucune interaction. */

@Composable
fun WalkScreen(
    snapshot: WalkSnapshot,
    recentWalks: List<WalkRecord>,
    trackingReady: Boolean,
    locationGranted: Boolean,
    mapMode: MapMode,
    onSetMapMode: (MapMode) -> Unit,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenWalk: (Long) -> Unit = {},
    summary: WalkRecord? = null,
    onDismissSummary: () -> Unit = {},
    online: Boolean = true,
    mapContent: WalkMapSlot? = null,
    modifier: Modifier = Modifier,
) {
    if (summary != null) {
        WalkSummary(
            record = summary,
            dark = LocalOrbitPalette.current.isDark,
            online = online,
            mapContent = mapContent,
            onDismiss = onDismissSummary,
            modifier = modifier,
        )
        return
    }

    if (snapshot.active) {
        ActiveWalkContent(
            snapshot = snapshot,
            locationGranted = locationGranted,
            mapMode = mapMode,
            onSetMapMode = onSetMapMode,
            online = online,
            mapContent = mapContent,
            onBack = onBack,
            onPause = onPause,
            onResume = onResume,
            onStop = onStop,
            onRequestLocation = onRequestLocation,
            modifier = modifier,
        )
    } else {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            WalkHeader(onBack = onBack, snapshot = snapshot)
            Spacer(Modifier.height(12.dp))
            IdleWalkContent(
                trackingReady = trackingReady,
                locationGranted = locationGranted,
                recentWalks = recentWalks,
                onStart = onStart,
                onRequestLocation = onRequestLocation,
                onOpenWalk = onOpenWalk,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun WalkHeader(
    onBack: () -> Unit,
    snapshot: WalkSnapshot,
) {
    val palette = LocalOrbitPalette.current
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
                text = stringResource(R.string.walk_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
            )
            Text(
                text =
                    if (snapshot.active) {
                        stringResource(R.string.walk_in_progress)
                    } else {
                        stringResource(R.string.walk_idle_subtitle)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }
    }
}

@Composable
private fun StatusPill(paused: Boolean) {
    val palette = LocalOrbitPalette.current
    val tint = if (paused) palette.warning else palette.turquoise
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(tint.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlowDot(color = tint, size = 7.dp)
        Spacer(Modifier.size(7.dp))
        Text(
            text = stringResource(if (paused) R.string.walk_paused else R.string.walk_in_progress),
            style = MaterialTheme.typography.labelMedium,
            color = tint,
        )
    }
}

@Composable
private fun IdleWalkContent(
    trackingReady: Boolean,
    locationGranted: Boolean,
    recentWalks: List<WalkRecord>,
    onStart: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenWalk: (Long) -> Unit,
) {
    val palette = LocalOrbitPalette.current
    val haptics = LocalHapticFeedback.current

    HeroPanel(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(palette.cyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(Glyph.ROUTE, palette.cyan, Modifier.size(24.dp))
            }
            Spacer(Modifier.size(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.walk_idle_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                )
                Text(
                    text = stringResource(R.string.walk_idle_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.walk_idle_body),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        Spacer(Modifier.height(18.dp))
        PrimaryActionButton(
            text = stringResource(R.string.walk_start),
            glyph = Glyph.PLAY,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onStart()
            },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.walk_gps_note),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
        )
    }

    if (!trackingReady) {
        Spacer(Modifier.height(14.dp))
        InfoBanner(
            title = stringResource(R.string.permission_title),
            body = stringResource(R.string.walk_requires_tracking),
            icon = Icons.Filled.Warning,
        )
    }

    if (!locationGranted) {
        Spacer(Modifier.height(14.dp))
        OrbitCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.TARGET, palette.warning, Modifier.size(20.dp))
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.walk_gps_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.walk_gps_denied),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OrbitButton(
                text = stringResource(R.string.walk_gps_enable),
                onClick = onRequestLocation,
                filled = false,
            )
        }
    }

    Spacer(Modifier.height(20.dp))
    SectionHeader(title = stringResource(R.string.walk_recent_title))
    Spacer(Modifier.height(10.dp))

    if (recentWalks.isEmpty()) {
        OrbitCard {
            EmptyState(
                title = stringResource(R.string.walk_recent_empty),
                body = stringResource(R.string.walk_recent_empty_body),
            )
        }
    } else {
        recentWalks.forEach { record ->
            WalkHistoryCard(record = record, onClick = { onOpenWalk(record.id) })
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ActiveWalkContent(
    snapshot: WalkSnapshot,
    locationGranted: Boolean,
    mapMode: MapMode,
    onSetMapMode: (MapMode) -> Unit,
    online: Boolean,
    mapContent: WalkMapSlot?,
    onBack: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val haptics = LocalHapticFeedback.current
    var follow by remember { mutableStateOf(true) }
    var confirmStop by remember { mutableStateOf(false) }
    val useMap = mapMode == MapMode.MAP && mapContent != null && online
    val timerStyle =
        MaterialTheme.typography.displaySmall.copy(
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.Light,
            letterSpacing = (-1).sp,
        )

    Box(modifier = modifier.fillMaxSize()) {
        if (useMap) {
            mapContent?.invoke(Modifier.fillMaxSize(), follow) { follow = false }
        } else {
            RouteMap(
                route = snapshot.route,
                modifier = Modifier.fillMaxSize(),
                live = true,
                radar = true,
            )
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(palette.background.copy(alpha = 0.94f), Color.Transparent),
                        ),
                    ),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, palette.background.copy(alpha = 0.96f)),
                        ),
                    ),
        )

        Column(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            WalkHeader(onBack = onBack, snapshot = snapshot)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(paused = snapshot.paused)
                Spacer(Modifier.size(8.dp))
                GpsPill(snapshot = snapshot, locationGranted = locationGranted)
                Spacer(Modifier.weight(1f))
                MapModeSwitch(
                    mode = if (useMap) MapMode.MAP else MapMode.RADAR,
                    enabled = mapContent != null && online,
                    onChange = onSetMapMode,
                )
            }
            if (useMap && !follow) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundChip(
                        glyph = Glyph.TARGET,
                        text = stringResource(R.string.map_recenter),
                        onClick = { follow = true },
                    )
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            HeroPanel(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(18.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = WalkMath.formatDuration(snapshot.elapsedMillis),
                        style = timerStyle,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.walk_duration).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text =
                                stringResource(
                                    R.string.walk_pace_line,
                                    WalkMath.formatPace(snapshot.averageSpeedMps).removeSuffix(" /km"),
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DashMetric(
                        value = Fr.kilometers(snapshot.distanceKm),
                        label = stringResource(R.string.walk_distance),
                        accent = palette.cyan,
                        modifier = Modifier.weight(1f),
                    )
                    DashDivider()
                    DashMetric(
                        value = Fr.number(snapshot.steps),
                        label = stringResource(R.string.walk_steps),
                        accent = palette.violet,
                        modifier = Modifier.weight(1f),
                    )
                    DashDivider()
                    DashMetric(
                        value = Fr.decimal(snapshot.currentSpeedKmh, 1),
                        label = stringResource(R.string.walk_current_speed_short),
                        accent = palette.warning,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DashMetric(
                        value = Fr.decimal(snapshot.averageSpeedKmh, 1),
                        label = stringResource(R.string.walk_avg_speed_short),
                        accent = palette.turquoise,
                        modifier = Modifier.weight(1f),
                    )
                    DashDivider()
                    DashMetric(
                        value = Fr.decimal(snapshot.maxSpeedKmh, 1),
                        label = stringResource(R.string.walk_max_short),
                        accent = palette.cyan,
                        modifier = Modifier.weight(1f),
                    )
                    DashDivider()
                    DashMetric(
                        value = WalkMath.formatDuration(snapshot.movingMillis),
                        label = stringResource(R.string.walk_moving_short),
                        accent = palette.violet,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OrbitButton(
                        text =
                            stringResource(
                                if (snapshot.paused) R.string.walk_resume else R.string.walk_pause,
                            ),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (snapshot.paused) onResume() else onPause()
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                    OrbitButton(
                        text = stringResource(R.string.walk_stop),
                        onClick = { confirmStop = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!locationGranted) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surface.copy(alpha = 0.92f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(Glyph.TARGET, palette.warning, Modifier.size(16.dp))
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = stringResource(R.string.walk_gps_denied),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.walk_gps_enable),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.cyan,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button, onClick = onRequestLocation)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            if (useMap) {
                Text(
                    text = stringResource(R.string.map_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }

    if (confirmStop) {
        ConfirmStopDialog(
            onConfirm = {
                confirmStop = false
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onStop()
            },
            onDismiss = { confirmStop = false },
        )
    }
}

@Composable
private fun GpsPill(
    snapshot: WalkSnapshot,
    locationGranted: Boolean,
) {
    val palette = LocalOrbitPalette.current
    val (text, tint) =
        when {
            !locationGranted -> stringResource(R.string.walk_gps_title) to palette.warning
            !snapshot.usingGps -> stringResource(R.string.walk_gps_waiting) to palette.textMuted
            snapshot.gpsAccuracyMeters > 0f ->
                stringResource(
                    R.string.walk_gps_accuracy,
                    snapshot.gpsAccuracyMeters.roundToInt().toString(),
                ) to palette.cyan
            else -> stringResource(R.string.walk_gps_waiting) to palette.textMuted
        }
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.surface.copy(alpha = 0.85f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlowDot(color = tint, size = 6.dp)
        Spacer(Modifier.size(6.dp))
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun MapModeSwitch(
    mode: MapMode,
    enabled: Boolean,
    onChange: (MapMode) -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.surface.copy(alpha = 0.9f))
                .padding(3.dp),
    ) {
        listOf(
            MapMode.MAP to stringResource(R.string.map_mode_map),
            MapMode.RADAR to stringResource(R.string.map_mode_radar),
        ).forEach { (target, label) ->
            val selected = mode == target
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) palette.cyan.copy(alpha = 0.22f) else Color.Transparent)
                        .selectable(
                            selected = selected,
                            enabled = target != MapMode.MAP || enabled,
                            role = Role.Tab,
                            onClick = { onChange(target) },
                        )
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        when {
                            selected -> palette.cyan
                            target == MapMode.MAP && !enabled -> palette.textMuted.copy(alpha = 0.5f)
                            else -> palette.textSecondary
                        },
                )
            }
        }
    }
}

@Composable
private fun RoundChip(
    glyph: Glyph,
    text: String,
    onClick: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.surface.copy(alpha = 0.92f))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(glyph, palette.cyan, Modifier.size(16.dp))
        Spacer(Modifier.size(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = palette.cyan,
        )
    }
}

@Composable
private fun ConfirmStopDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        contentAlignment = Alignment.Center,
    ) {
        OrbitCard(modifier = Modifier.padding(horizontal = 26.dp)) {
            Text(
                text = stringResource(R.string.walk_confirm_stop_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.walk_confirm_stop_body),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OrbitButton(
                    text = stringResource(R.string.walk_cancel),
                    onClick = onDismiss,
                    filled = false,
                    modifier = Modifier.weight(1f),
                )
                OrbitButton(
                    text = stringResource(R.string.walk_confirm_stop_yes),
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DashMetric(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent.copy(alpha = 0.9f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DashDivider() {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            Modifier
                .size(width = 1.dp, height = 26.dp)
                .background(palette.outline),
    )
}

@Composable
private fun WalkHistoryCard(
    record: WalkRecord,
    onClick: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    OrbitCard(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (record.route.size >= 2) {
                RouteMap(
                    route = record.route,
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                    live = false,
                    showScale = false,
                    showGrid = false,
                )
                Spacer(Modifier.size(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = record.title?.takeIf { it.isNotBlank() } ?: formatWalkDate(record.startedAtMillis),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text =
                        stringResource(
                            R.string.walk_history_line,
                            Fr.kilometers(record.distanceKm),
                            WalkMath.formatDuration(record.durationMillis),
                            Fr.number(record.steps),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Fr.decimal(record.averageSpeedKmh, 1),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.cyan,
                )
                Text(
                    text = "km/h",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
            }
        }
    }
}

@Composable
private fun WalkSummary(
    record: WalkRecord,
    dark: Boolean,
    online: Boolean,
    mapContent: WalkMapSlot?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.walk_summary_title),
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
        )
        Text(
            text = formatWalkDate(record.startedAtMillis),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )
        Spacer(Modifier.height(16.dp))

        OrbitCard(contentPadding = PaddingValues(0.dp)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(240.dp),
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

        Spacer(Modifier.height(14.dp))
        HeroPanel(modifier = Modifier.fillMaxWidth()) {
            Row {
                SummaryMetric(
                    value = Fr.kilometers(record.distanceKm),
                    label = stringResource(R.string.walk_distance),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    value = Fr.number(record.steps),
                    label = stringResource(R.string.walk_steps),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    value = WalkMath.formatDuration(record.durationMillis),
                    label = stringResource(R.string.walk_duration),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row {
                SummaryMetric(
                    value = Fr.decimal(record.averageSpeedKmh, 1),
                    label = stringResource(R.string.walk_avg_speed_short),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    value = WalkMath.formatPace(record.averageSpeedMps),
                    label = stringResource(R.string.walk_pace),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    value = Fr.decimal(record.maxSpeedKmh, 1),
                    label = stringResource(R.string.walk_max_short),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        PrimaryActionButton(
            text = stringResource(R.string.walk_summary_close),
            glyph = Glyph.CHECK,
            modifier = Modifier.fillMaxWidth(),
            onClick = onDismiss,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SummaryMetric(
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

internal fun formatWalkDate(millis: Long): String {
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm", Locale.CANADA_FRENCH))
}

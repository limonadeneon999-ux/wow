package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.R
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
import com.orbit.pedometer.ui.components.pressScale
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WalkScreen(
    snapshot: WalkSnapshot,
    recentWalks: List<WalkRecord>,
    trackingReady: Boolean,
    locationGranted: Boolean,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (snapshot.active) {
        ActiveWalkContent(
            snapshot = snapshot,
            locationGranted = locationGranted,
            onBack = onBack,
            onPause = onPause,
            onResume = onResume,
            onStop = onStop,
            onRequestLocation = onRequestLocation,
            modifier = modifier,
        )
    } else {
        Column(
            modifier = modifier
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
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun WalkHeader(onBack: () -> Unit, snapshot: WalkSnapshot) {
    val palette = LocalOrbitPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .pressScale(interaction, pressedScale = 0.9f)
                .size(48.dp)
                .clip(CircleShape)
                .background(palette.surface.copy(alpha = if (palette.isDark) 0.75f else 1f))
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onBack,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.back),
                tint = palette.textPrimary,
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            text = stringResource(R.string.walk_title),
            style = MaterialTheme.typography.headlineSmall,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (snapshot.active) {
            StatusPill(paused = snapshot.paused)
        }
    }
}

@Composable
private fun StatusPill(paused: Boolean) {
    val palette = LocalOrbitPalette.current
    val tint = if (paused) palette.warning else palette.turquoise
    Row(
        modifier = Modifier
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
) {
    val palette = LocalOrbitPalette.current
    val haptics = LocalHapticFeedback.current

    HeroPanel(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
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
            WalkHistoryCard(record)
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ActiveWalkContent(
    snapshot: WalkSnapshot,
    locationGranted: Boolean,
    onBack: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val timerStyle = MaterialTheme.typography.displaySmall.copy(
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Light,
        letterSpacing = (-1).sp,
    )

    Box(modifier = modifier.fillMaxSize()) {
        RouteMap(
            route = snapshot.route,
            modifier = Modifier.fillMaxSize(),
            live = true,
            radar = true,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(palette.background.copy(alpha = 0.92f), Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(280.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, palette.background.copy(alpha = 0.94f)),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            WalkHeader(onBack = onBack, snapshot = snapshot)
        }

        Column(
            modifier = Modifier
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
                            text = stringResource(R.string.walk_pace_line, formatPace(snapshot.averageSpeedMps)),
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
                        value = Fr.decimal(snapshot.averageSpeedKmh, 1),
                        label = stringResource(R.string.walk_avg_speed_short),
                        accent = palette.turquoise,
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
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OrbitButton(
                        text = stringResource(
                            if (snapshot.paused) R.string.walk_resume else R.string.walk_pause,
                        ),
                        onClick = if (snapshot.paused) onResume else onPause,
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                    OrbitButton(
                        text = stringResource(R.string.walk_stop),
                        onClick = onStop,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!locationGranted) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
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
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onRequestLocation)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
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
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = accent.copy(alpha = 0.9f),
            maxLines = 1,
        )
    }
}

@Composable
private fun DashDivider() {
    val palette = LocalOrbitPalette.current
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(26.dp)
            .background(palette.outline.copy(alpha = 0.6f)),
    )
}

@Composable
private fun WalkHistoryCard(record: WalkRecord) {
    val palette = LocalOrbitPalette.current
    val date = Instant.ofEpochMilli(record.startedAtMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()

    OrbitCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surfaceHigh.copy(alpha = 0.6f)),
            ) {
                if (record.route.size >= 2) {
                    RouteMap(
                        route = record.route,
                        modifier = Modifier.fillMaxSize(),
                        live = false,
                        showScale = false,
                        showGrid = false,
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        GlyphIcon(Glyph.ROUTE, palette.textMuted, Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = Fr.shortDate(date),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(
                        R.string.walk_history_line,
                        Fr.kilometers(record.distanceKm),
                        WalkMath.formatDuration(record.durationMillis),
                        Fr.number(record.steps),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.walk_history_speed,
                        Fr.decimal(record.averageSpeedKmh, 1),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
            }
        }
    }
}

/** Allure en minutes par kilomètre, calculée depuis la vitesse moyenne réelle. */
private fun formatPace(metersPerSecond: Double): String {
    if (metersPerSecond < 0.2) return "—"
    val secondsPerKm = 1_000.0 / metersPerSecond
    val minutes = (secondsPerKm / 60).toInt()
    val seconds = (secondsPerKm % 60).roundToInt().coerceAtMost(59)
    return String.format(Locale.CANADA_FRENCH, "%d:%02d", minutes, seconds)
}

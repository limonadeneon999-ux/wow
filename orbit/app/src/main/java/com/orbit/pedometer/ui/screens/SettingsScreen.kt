package com.orbit.pedometer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.BuildConfig
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.MapMode
import com.orbit.pedometer.data.prefs.ThemeMode
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Diagnostics
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.Licence
import com.orbit.pedometer.domain.Licences
import com.orbit.pedometer.domain.formatFileSize
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.OrbitUiState
import com.orbit.pedometer.ui.components.Divider
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitIconButton
import com.orbit.pedometer.ui.components.SectionHeader
import com.orbit.pedometer.ui.components.SegmentedControl
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: OrbitUiState,
    onBack: () -> Unit,
    onSetGoal: (Int) -> Unit,
    onSetWeeklyGoal: (Int) -> Unit = {},
    onSetTheme: (ThemeMode) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSetHighContrast: (Boolean) -> Unit = {},
    onSetDynamicColor: (Boolean) -> Unit = {},
    onSetReduceMotion: (Boolean) -> Unit = {},
    onSetSummaryHour: (Int) -> Unit = {},
    onSetStride: (Double) -> Unit,
    onSetPaused: (Boolean) -> Unit,
    onExport: () -> Unit,
    onExportWalks: () -> Unit = {},
    onExportJson: () -> Unit = {},
    onExportGpx: () -> Unit = {},
    onImport: () -> Unit = {},
    onRunMaintenance: () -> Unit = {},
    onDeleteAll: () -> Unit,
    onResetPreferences: () -> Unit,
    onSetMapMode: (MapMode) -> Unit = {},
    onSetRetention: (Int) -> Unit = {},
    onSetMaxStoredDays: (Int) -> Unit = {},
    onResetAchievements: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onSetAutoWalk: (Boolean) -> Unit = {},
    onSetLongWalkAlert: (Boolean) -> Unit = {},
    onExportEncrypted: () -> Unit = {},
    onImportEncrypted: () -> Unit = {},
    onExportJournal: () -> Unit = {},
    /** Empreinte SHA-256 de l'APK installé, vide si indisponible. */
    apkFingerprint: String = "",
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showResetPrefsDialog by remember { mutableStateOf(false) }
    val settings = state.settings

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrbitIconButton(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_goal_section))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(
                    increase = false,
                    contentDescription = stringResource(R.string.settings_goal_decrease),
                    enabled = settings.dailyGoal > UserSettings.MIN_GOAL,
                    onClick = { onSetGoal(settings.dailyGoal - UserSettings.GOAL_STEP) },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = Fr.number(settings.dailyGoal),
                        style = MaterialTheme.typography.displaySmall,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.settings_steps_per_day),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
                StepButton(
                    increase = true,
                    contentDescription = stringResource(R.string.settings_goal_increase),
                    enabled = settings.dailyGoal < UserSettings.MAX_GOAL,
                    onClick = { onSetGoal(settings.dailyGoal + UserSettings.GOAL_STEP) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Slider(
                value = settings.dailyGoal.coerceIn(500, 30_000).toFloat(),
                onValueChange = { raw ->
                    val rounded = (raw / UserSettings.GOAL_STEP).roundToInt() * UserSettings.GOAL_STEP
                    onSetGoal(rounded)
                },
                valueRange = 500f..30_000f,
                thumb = {
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(palette.cyan),
                    )
                },
                colors =
                    SliderDefaults.colors(
                        thumbColor = palette.cyan,
                        activeTrackColor = palette.cyan,
                        inactiveTrackColor = palette.ringTrack,
                    ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5_000, 8_000, 10_000, 12_500).forEach { preset ->
                    PresetChip(
                        value = preset,
                        selected = settings.dailyGoal == preset,
                        onClick = { onSetGoal(preset) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_goal_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_weekly_section))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(
                    increase = false,
                    contentDescription = stringResource(R.string.settings_weekly_decrease),
                    enabled = settings.weeklyGoal > UserSettings.MIN_WEEKLY_GOAL,
                    onClick = { onSetWeeklyGoal(settings.weeklyGoal - UserSettings.WEEKLY_GOAL_STEP) },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = Fr.number(settings.weeklyGoal),
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.settings_weekly_unit),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
                StepButton(
                    increase = true,
                    contentDescription = stringResource(R.string.settings_weekly_increase),
                    enabled = settings.weeklyGoal < UserSettings.MAX_WEEKLY_GOAL,
                    onClick = { onSetWeeklyGoal(settings.weeklyGoal + UserSettings.WEEKLY_GOAL_STEP) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_weekly_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_theme_section))
            Spacer(Modifier.height(12.dp))
            SegmentedControl(
                options =
                    listOf(
                        ThemeMode.DARK to stringResource(R.string.theme_dark),
                        ThemeMode.LIGHT to stringResource(R.string.theme_light),
                        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                    ),
                selected = settings.theme,
                onSelect = onSetTheme,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_theme_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_map_mode))
            Spacer(Modifier.height(12.dp))
            SegmentedControl(
                options =
                    listOf(
                        MapMode.MAP to stringResource(R.string.map_mode_map),
                        MapMode.RADAR to stringResource(R.string.map_mode_radar),
                    ),
                selected = settings.mapMode,
                onSelect = onSetMapMode,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_map_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_tracking_section))
            Spacer(Modifier.height(6.dp))
            ToggleRow(
                title = stringResource(R.string.settings_pause),
                subtitle = stringResource(R.string.settings_pause_hint),
                checked = settings.trackingPaused,
                onCheckedChange = onSetPaused,
            )
            Divider()
            ToggleRow(
                title = stringResource(R.string.settings_notifications),
                subtitle = stringResource(R.string.settings_notifications_hint),
                checked = settings.notificationsEnabled,
                onCheckedChange = onSetNotifications,
            )
            Divider()
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_sensor_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = state.sensorLabel.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.sensorLabel == SensorLabel.NONE) palette.warning else palette.cyan,
                )
            }
            if (settings.notificationsEnabled && !state.systemNotificationsEnabled) {
                Text(
                    text = stringResource(R.string.settings_notifications_blocked),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warning,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
                )
            }
            Divider()
            ToggleRow(
                title = stringResource(R.string.settings_auto_walk_title),
                subtitle = stringResource(R.string.settings_auto_walk_body),
                checked = settings.autoWalkEnabled,
                onCheckedChange = onSetAutoWalk,
            )
            Divider()
            ToggleRow(
                title = stringResource(R.string.settings_long_walk_title),
                subtitle = stringResource(R.string.settings_long_walk_body),
                checked = settings.longWalkAlertEnabled,
                onCheckedChange = onSetLongWalkAlert,
            )
            Divider()
            HourRow(
                title = stringResource(R.string.settings_summary_hour),
                subtitle = stringResource(R.string.settings_summary_hour_hint),
                hour = settings.summaryHour,
                onChange = onSetSummaryHour,
            )
            Divider()
            ToggleRow(
                title = stringResource(R.string.settings_reduce_motion),
                subtitle = stringResource(R.string.settings_reduce_motion_hint),
                checked = settings.reduceMotion,
                onCheckedChange = onSetReduceMotion,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Divider()
                ToggleRow(
                    title = stringResource(R.string.settings_dynamic_color),
                    subtitle = stringResource(R.string.settings_dynamic_color_hint),
                    checked = settings.dynamicColor,
                    onCheckedChange = onSetDynamicColor,
                )
            }
            Divider()
            ToggleRow(
                title = stringResource(R.string.settings_high_contrast),
                subtitle = stringResource(R.string.settings_high_contrast_hint),
                checked = settings.highContrast,
                onCheckedChange = onSetHighContrast,
            )
            Divider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.settings_sensor_status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = sensorStatusLabel(state.trackingStatus),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (state.trackingStatus == TrackingStatus.ACTIVE) palette.turquoise else palette.warning,
                )
            }
            state.sensorNote?.let { note ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warning,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_stride_section))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = stringResource(R.string.stride_value, Fr.decimal(settings.strideMeters, 2)),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text =
                        stringResource(
                            R.string.stride_goal_preview,
                            Fr.kilometers(Distance.kilometers(settings.dailyGoal.toLong(), settings.strideMeters)),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
            Slider(
                value = settings.strideMeters.toFloat(),
                onValueChange = { onSetStride((it * 100f).roundToInt() / 100.0) },
                valueRange = Distance.MIN_STRIDE_METERS.toFloat()..Distance.MAX_STRIDE_METERS.toFloat(),
                colors =
                    SliderDefaults.colors(
                        thumbColor = palette.violet,
                        activeTrackColor = palette.violet,
                        inactiveTrackColor = palette.ringTrack,
                    ),
            )
            Text(
                text = stringResource(R.string.settings_stride_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            if (settings.strideMeters != Distance.DEFAULT_STRIDE_METERS) {
                Spacer(Modifier.height(10.dp))
                OrbitButton(
                    text =
                        stringResource(
                            R.string.stride_reset,
                            Fr.decimal(Distance.DEFAULT_STRIDE_METERS, 2),
                        ),
                    onClick = { onSetStride(Distance.DEFAULT_STRIDE_METERS) },
                    filled = false,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_data_section))
            Spacer(Modifier.height(8.dp))
            ActionRow(
                glyph = Glyph.EXPORT,
                title = stringResource(R.string.settings_export),
                subtitle = stringResource(R.string.settings_export_hint),
                tint = palette.cyan,
                onClick = onExport,
            )
            Divider()
            ActionRow(
                glyph = Glyph.ROUTE,
                title = stringResource(R.string.settings_export_walks),
                subtitle = stringResource(R.string.settings_export_walks_hint),
                tint = palette.violet,
                onClick = onExportWalks,
            )
            Divider()
            ActionRow(
                glyph = Glyph.EXPORT,
                title = stringResource(R.string.settings_export_json),
                subtitle = stringResource(R.string.settings_export_json_hint),
                tint = palette.cyan,
                onClick = onExportJson,
            )
            Divider()
            ActionRow(
                glyph = Glyph.ROUTE,
                title = stringResource(R.string.settings_export_gpx),
                subtitle = stringResource(R.string.settings_export_gpx_hint),
                tint = palette.violet,
                onClick = onExportGpx,
            )
            Divider()
            ActionRow(
                glyph = Glyph.IMPORT,
                title = stringResource(R.string.settings_import),
                subtitle = stringResource(R.string.settings_import_hint),
                tint = palette.violet,
                onClick = onImport,
            )
            Divider()
            ActionRow(
                glyph = Glyph.EXPORT,
                title = stringResource(R.string.settings_backup_export),
                subtitle = stringResource(R.string.settings_backup_body),
                tint = palette.turquoise,
                onClick = onExportEncrypted,
            )
            Divider()
            ActionRow(
                glyph = Glyph.IMPORT,
                title = stringResource(R.string.settings_backup_import),
                subtitle = stringResource(R.string.settings_backup_body),
                tint = palette.turquoise,
                onClick = onImportEncrypted,
            )
            if (com.orbit.pedometer.BuildConfig.DEBUG) {
                Divider()
                ActionRow(
                    glyph = Glyph.INFO,
                    title = stringResource(R.string.settings_journal_title),
                    subtitle = stringResource(R.string.settings_journal_body),
                    tint = palette.textSecondary,
                    onClick = onExportJournal,
                )
            }
            Divider()
            ActionRow(
                glyph = Glyph.RESET,
                title = stringResource(R.string.settings_maintenance),
                subtitle = stringResource(R.string.settings_maintenance_hint),
                tint = palette.textSecondary,
                onClick = onRunMaintenance,
            )
            Divider()
            ActionRow(
                glyph = Glyph.CALENDAR,
                title = stringResource(R.string.settings_retention_label),
                subtitle =
                    if (settings.retentionYears == 0) {
                        stringResource(R.string.settings_retention_unlimited)
                    } else {
                        stringResource(R.string.settings_retention_years, settings.retentionYears)
                    },
                tint = palette.cyan,
                onClick = {
                    val options = UserSettings.RETENTION_OPTIONS
                    val next = options[(options.indexOf(settings.retentionYears) + 1) % options.size]
                    onSetRetention(next)
                },
            )
            Divider()
            ActionRow(
                glyph = Glyph.CALENDAR,
                title = stringResource(R.string.settings_storage_label),
                subtitle =
                    if (settings.maxStoredDays == 0) {
                        stringResource(R.string.settings_storage_unlimited)
                    } else {
                        stringResource(R.string.settings_storage_cap_days, settings.maxStoredDays)
                    },
                tint = palette.cyan,
                onClick = {
                    val options = UserSettings.STORAGE_OPTIONS
                    val next = options[(options.indexOf(settings.maxStoredDays) + 1) % options.size]
                    onSetMaxStoredDays(next)
                },
            )
            Divider()
            ActionRow(
                glyph = Glyph.STAR,
                title = stringResource(R.string.settings_reset_achievements),
                subtitle = stringResource(R.string.settings_reset_achievements_hint),
                tint = palette.cyan,
                onClick = onResetAchievements,
            )
            Divider()
            ActionRow(
                glyph = Glyph.RESET,
                title = stringResource(R.string.settings_reset_prefs),
                subtitle = stringResource(R.string.settings_reset_prefs_hint),
                tint = palette.textSecondary,
                onClick = { showResetPrefsDialog = true },
            )
            Divider()
            ActionRow(
                glyph = Glyph.TRASH,
                title = stringResource(R.string.settings_delete),
                subtitle = stringResource(R.string.settings_delete_hint),
                tint = palette.warning,
                onClick = { showDeleteDialog = true },
            )
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_about_section))
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(12.dp))
            val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
            var diagnosticCopied by remember { mutableStateOf(false) }
            OrbitButton(
                text =
                    if (diagnosticCopied) {
                        stringResource(R.string.diagnostics_copied)
                    } else {
                        stringResource(R.string.diagnostics_copy)
                    },
                onClick = {
                    val text =
                        Diagnostics.summary(
                            versionName = BuildConfig.VERSION_NAME,
                            versionCode = BuildConfig.VERSION_CODE,
                            sdkInt = Build.VERSION.SDK_INT,
                            device = "${Build.MANUFACTURER} ${Build.MODEL}",
                            status = state.trackingStatus,
                            daysTracked = state.stats.daysTracked,
                        )
                    clipboard?.setPrimaryClip(ClipData.newPlainText("ORBIT", text))
                    diagnosticCopied = true
                },
                filled = false,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text =
                    stringResource(
                        R.string.storage_summary,
                        state.storage.days,
                        formatFileSize(state.storage.totalBytes),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
            if (apkFingerprint.isNotBlank()) {
                Text(
                    text = stringResource(R.string.about_fingerprint, apkFingerprint),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
            }
            Spacer(Modifier.height(12.dp))
            OrbitButton(
                text = stringResource(R.string.privacy_action),
                onClick = onOpenPrivacy,
                filled = false,
            )
            Spacer(Modifier.height(8.dp))
            OrbitButton(
                text = stringResource(R.string.changelog_action),
                onClick = onOpenChangelog,
                filled = false,
            )
            Spacer(Modifier.height(14.dp))
            AboutBlock(
                glyph = Glyph.INFO,
                title = stringResource(R.string.about_privacy_title),
                body = stringResource(R.string.about_privacy_body),
            )
            Spacer(Modifier.height(12.dp))
            AboutBlock(
                glyph = Glyph.ROUTE,
                title = stringResource(R.string.about_technical_title),
                body = stringResource(R.string.about_technical_body),
            )
            Spacer(Modifier.height(12.dp))
            AboutBlock(
                glyph = Glyph.CLOCK,
                title = stringResource(R.string.about_battery_title),
                body = stringResource(R.string.about_battery_body),
            )
            Spacer(Modifier.height(12.dp))
            AboutBlock(
                glyph = Glyph.TARGET,
                title = stringResource(R.string.about_limitations_title),
                body = stringResource(R.string.about_limitations_body),
            )
            Spacer(Modifier.height(16.dp))
            Divider()
            Spacer(Modifier.height(12.dp))
            SectionHeader(title = stringResource(R.string.settings_licences_section))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.licences_intro),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Licences.all.forEach { licence ->
                LicenceRow(licence)
            }
        }

        Spacer(Modifier.height(14.dp))

        OrbitCard {
            SectionHeader(title = stringResource(R.string.settings_faq_section))
            Spacer(Modifier.height(6.dp))
            FaqRow(stringResource(R.string.faq_q1), stringResource(R.string.faq_a1))
            Divider()
            FaqRow(stringResource(R.string.faq_q2), stringResource(R.string.faq_a2))
            Divider()
            FaqRow(stringResource(R.string.faq_q3), stringResource(R.string.faq_a3))
            Divider()
            FaqRow(stringResource(R.string.faq_q4), stringResource(R.string.faq_a4))
            Divider()
            FaqRow(stringResource(R.string.faq_q5), stringResource(R.string.faq_a5))
        }

        Spacer(Modifier.height(30.dp))
    }

    if (showResetPrefsDialog) {
        AlertDialog(
            onDismissRequest = { showResetPrefsDialog = false },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(stringResource(R.string.reset_prefs_dialog_title)) },
            text = { Text(stringResource(R.string.reset_prefs_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetPrefsDialog = false
                        onResetPreferences()
                    },
                ) {
                    Text(stringResource(R.string.reset_prefs_confirm), color = palette.cyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetPrefsDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.textSecondary)
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = { Text(stringResource(R.string.delete_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAll()
                    },
                ) {
                    Text(stringResource(R.string.delete_confirm), color = palette.warning)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun StepButton(
    increase: Boolean,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(palette.surfaceHigh)
                .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f)
        Canvas(Modifier.size(18.dp)) {
            val bar = 2.dp.toPx()
            drawLine(tint, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), bar, StrokeCap.Round)
            if (increase) {
                drawLine(tint, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), bar, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun PresetChip(
    value: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            Modifier
                .height(40.dp)
                .defaultMinSize(minWidth = 64.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) palette.cyan.copy(alpha = 0.16f) else Color.Transparent)
                .clickable(role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = Fr.number(value),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.cyan else palette.textMuted,
        )
    }
}

/** Choix de l'heure du bilan, au pas d'une heure, annoncé par TalkBack. */
@Composable
private fun HourRow(
    title: String,
    subtitle: String,
    hour: Int,
    onChange: (Int) -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
        StepButton(
            increase = false,
            contentDescription = stringResource(R.string.settings_summary_hour_less),
            enabled = hour > 0,
            onClick = { onChange(hour - 1) },
        )
        Text(
            text = "%02d h".format(hour),
            style = MaterialTheme.typography.titleMedium,
            color = palette.cyan,
            modifier =
                Modifier
                    .padding(horizontal = 10.dp)
                    .semantics { stateDescription = "%02d h".format(hour) },
        )
        StepButton(
            increase = true,
            contentDescription = stringResource(R.string.settings_summary_hour_more),
            enabled = hour < 23,
            onClick = { onChange(hour + 1) },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalOrbitPalette.current
    // Toute la ligne bascule l'interrupteur : TalkBack annonce alors le libellé
    // avec l'état, au lieu d'un « interrupteur » muet.
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.cyan,
                    uncheckedThumbColor = palette.textMuted,
                    uncheckedTrackColor = palette.surfaceHigh,
                ),
        )
    }
}

@Composable
private fun LicenceRow(licence: Licence) {
    val palette = LocalOrbitPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = licence.name,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
        )
        Text(
            text = licence.terms,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
        licence.note?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.labelSmall,
                color = palette.cyan,
            )
        }
    }
}

@Composable
private fun ActionRow(
    glyph: Glyph,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(glyph, tint, Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
    }
}

@Composable
private fun AboutBlock(
    glyph: Glyph,
    title: String,
    body: String,
) {
    val palette = LocalOrbitPalette.current
    Row(verticalAlignment = Alignment.Top) {
        GlyphIcon(glyph, palette.cyan, Modifier.padding(top = 2.dp).size(16.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
    }
}

@Composable
private fun sensorStatusLabel(status: TrackingStatus): String =
    when (status) {
        TrackingStatus.ACTIVE -> stringResource(R.string.sensor_status_active)
        TrackingStatus.PAUSED -> stringResource(R.string.sensor_status_paused)
        TrackingStatus.PERMISSION_REQUIRED -> stringResource(R.string.sensor_status_permission)
        TrackingStatus.SENSOR_UNAVAILABLE -> stringResource(R.string.sensor_status_missing)
    }

/** Question dépliable : la réponse n'est affichée qu'après un appui explicite. */
@Composable
private fun FaqRow(
    question: String,
    answer: String,
) {
    val palette = LocalOrbitPalette.current
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = question,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (expanded) "\u25BE" else "\u25B8",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.cyan,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = answer,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
    }
}

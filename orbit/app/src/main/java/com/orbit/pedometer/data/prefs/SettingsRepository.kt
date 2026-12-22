package com.orbit.pedometer.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.SummaryPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

class SettingsRepository(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<UserSettings> =
        dataStore.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .map { it.toSettings() }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setDailyGoal(goal: Int) {
        val sanitized = UserSettings.sanitizeGoal(goal)
        dataStore.edit { it[Keys.DAILY_GOAL] = sanitized }
    }

    suspend fun setTheme(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME] = mode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setStrideMeters(meters: Double) {
        dataStore.edit { it[Keys.STRIDE] = Distance.sanitizeStride(meters) }
    }

    /** Programme la reprise automatique à la fin de la pause temporaire. */
    suspend fun setPausedUntil(untilMillis: Long) = dataStore.edit { it[Keys.PAUSED_UNTIL] = untilMillis }

    suspend fun setSummaryHour(hour: Int) =
        dataStore.edit {
            it[Keys.SUMMARY_HOUR] = hour.coerceIn(0, 23)
        }

    suspend fun setTrackingPaused(
        paused: Boolean,
        atMillis: Long = System.currentTimeMillis(),
    ) {
        dataStore.edit {
            it[Keys.PAUSED] = paused
            if (paused) it[Keys.PAUSED_AT] = atMillis else it.remove(Keys.PAUSED_AT)
            if (!paused) it.remove(Keys.PAUSED_UNTIL)
        }
    }

    /** Étiquettes de journée posées par l'utilisateur (locales, facultatives). */
    val dayLabels: Flow<Map<java.time.LocalDate, com.orbit.pedometer.domain.DayLabel>> =
        dataStore.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .map { com.orbit.pedometer.domain.DayLabelCodec.decode(it[Keys.DAY_LABELS]) }

    suspend fun setDayLabel(
        date: java.time.LocalDate,
        label: com.orbit.pedometer.domain.DayLabel?,
    ) {
        val current = dayLabels.first().toMutableMap()
        if (label == null) current.remove(date) else current[date] = label
        val encoded = com.orbit.pedometer.domain.DayLabelCodec.encode(current)
        dataStore.edit { if (encoded.isEmpty()) it.remove(Keys.DAY_LABELS) else it[Keys.DAY_LABELS] = encoded }
    }

    /** Limite de taille de l'historique, en journées (0 = illimité). */
    suspend fun setMaxStoredDays(days: Int) = dataStore.edit { it[Keys.MAX_STORED_DAYS] = UserSettings.sanitizeMaxDays(days) }

    suspend fun lastSummaryNotifiedDay(): String? = dataStore.data.first()[Keys.LAST_SUMMARY]

    suspend fun setLastSummaryNotifiedDay(day: String) {
        dataStore.edit { it[Keys.LAST_SUMMARY] = day }
    }

    suspend fun setWeeklyGoal(goal: Int) {
        val sanitized = UserSettings.sanitizeWeeklyGoal(goal)
        dataStore.edit { it[Keys.WEEKLY_GOAL] = sanitized }
    }

    suspend fun setHighContrast(enabled: Boolean) {
        dataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun setRetentionYears(years: Int) {
        dataStore.edit { it[Keys.RETENTION_YEARS] = UserSettings.sanitizeRetention(years) }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setMapMode(mode: MapMode) {
        dataStore.edit { it[Keys.MAP_MODE] = mode.name }
    }

    /** Remet toutes les préférences à leurs valeurs par défaut, sans toucher aux données. */
    suspend fun resetToDefaults() {
        dataStore.edit { it.clear() }
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_SEEN] = seen }
    }

    suspend fun setLastGoalNotifiedDay(day: String) {
        dataStore.edit { it[Keys.LAST_GOAL_NOTIFIED] = day }
    }

    suspend fun setLastSeenVersion(version: String?) {
        dataStore.edit { prefs ->
            if (version == null) prefs.remove(Keys.LAST_SEEN_VERSION) else prefs[Keys.LAST_SEEN_VERSION] = version
        }
    }

    suspend fun setPermissionDenials(count: Int) {
        dataStore.edit { it[Keys.PERMISSION_DENIALS] = count.coerceAtLeast(0) }
    }

    suspend fun setAutoWalkEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_WALK] = enabled }
    }

    suspend fun setLongWalkAlertEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LONG_WALK_ALERT] = enabled }
    }

    suspend fun setLanguageTag(tag: String) {
        dataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    private fun Preferences.toSettings(): UserSettings =
        UserSettings(
            dailyGoal = UserSettings.sanitizeGoal(this[Keys.DAILY_GOAL] ?: UserSettings.DEFAULT_DAILY_GOAL),
            theme =
                this[Keys.THEME]?.let { stored ->
                    ThemeMode.entries.firstOrNull { it.name == stored }
                } ?: ThemeMode.DARK,
            notificationsEnabled = this[Keys.NOTIFICATIONS] ?: true,
            strideMeters = Distance.sanitizeStride(this[Keys.STRIDE] ?: Distance.DEFAULT_STRIDE_METERS),
            trackingPaused = this[Keys.PAUSED] ?: false,
            pausedAtMillis = this[Keys.PAUSED_AT] ?: 0L,
            pausedUntilMillis = this[Keys.PAUSED_UNTIL] ?: 0L,
            summaryHour = (this[Keys.SUMMARY_HOUR] ?: SummaryPolicy.SUMMARY_HOUR).coerceIn(0, 23),
            lastGoalNotifiedDay = this[Keys.LAST_GOAL_NOTIFIED],
            mapMode =
                this[Keys.MAP_MODE]?.let { stored ->
                    MapMode.entries.firstOrNull { it.name == stored }
                } ?: MapMode.MAP,
            lastSummaryNotifiedDay = this[Keys.LAST_SUMMARY],
            weeklyGoal =
                UserSettings.sanitizeWeeklyGoal(
                    this[Keys.WEEKLY_GOAL] ?: UserSettings.DEFAULT_WEEKLY_GOAL,
                ),
            highContrast = this[Keys.HIGH_CONTRAST] ?: false,
            dynamicColor = this[Keys.DYNAMIC_COLOR] ?: false,
            reduceMotion = this[Keys.REDUCE_MOTION] ?: false,
            retentionYears = UserSettings.sanitizeRetention(this[Keys.RETENTION_YEARS] ?: 0),
            maxStoredDays = UserSettings.sanitizeMaxDays(this[Keys.MAX_STORED_DAYS] ?: 0),
            onboardingSeen = this[Keys.ONBOARDING_SEEN] ?: false,
            lastSeenVersion = this[Keys.LAST_SEEN_VERSION],
            permissionDenials = this[Keys.PERMISSION_DENIALS] ?: 0,
            autoWalkEnabled = this[Keys.AUTO_WALK] ?: false,
            longWalkAlertEnabled = this[Keys.LONG_WALK_ALERT] ?: true,
            languageTag = this[Keys.LANGUAGE_TAG] ?: "",
        )

    private object Keys {
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val WEEKLY_GOAL = intPreferencesKey("weekly_goal")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val RETENTION_YEARS = intPreferencesKey("retention_years")
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val THEME = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val STRIDE = doublePreferencesKey("stride_meters")
        val PAUSED = booleanPreferencesKey("tracking_paused")
        val PAUSED_AT = longPreferencesKey("tracking_paused_at")
        val PAUSED_UNTIL = longPreferencesKey("tracking_paused_until")
        val SUMMARY_HOUR = intPreferencesKey("summary_hour")
        val LAST_GOAL_NOTIFIED = stringPreferencesKey("last_goal_notified_day")
        val MAP_MODE = stringPreferencesKey("map_mode")
        val LAST_SUMMARY = stringPreferencesKey("last_summary_notified_day")
        val DAY_LABELS = stringPreferencesKey("day_labels")
        val MAX_STORED_DAYS = intPreferencesKey("max_stored_days")
        val LAST_SEEN_VERSION = stringPreferencesKey("last_seen_version")
        val PERMISSION_DENIALS = intPreferencesKey("permission_denials")
        val AUTO_WALK = booleanPreferencesKey("auto_walk")
        val LONG_WALK_ALERT = booleanPreferencesKey("long_walk_alert")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
    }
}

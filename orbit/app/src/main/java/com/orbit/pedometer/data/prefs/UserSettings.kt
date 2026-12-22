package com.orbit.pedometer.data.prefs

import com.orbit.pedometer.domain.Distance

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** Fond affiché pendant une marche : carte réelle ou radar ORBIT. */
enum class MapMode { MAP, RADAR }

data class UserSettings(
    val dailyGoal: Int = DEFAULT_DAILY_GOAL,
    val weeklyGoal: Int = DEFAULT_WEEKLY_GOAL,
    val theme: ThemeMode = ThemeMode.DARK,
    val notificationsEnabled: Boolean = true,
    val strideMeters: Double = Distance.DEFAULT_STRIDE_METERS,
    val trackingPaused: Boolean = false,
    /** Instant de la mise en pause, 0 si le suivi est actif. */
    val pausedAtMillis: Long = 0L,
    /** Fin d'une pause temporaire demandée depuis la notification (0 = aucune). */
    val pausedUntilMillis: Long = 0L,
    /** Heure du bilan du soir, de 0 à 23. */
    val summaryHour: Int = 20,
    val lastGoalNotifiedDay: String? = null,
    val mapMode: MapMode = MapMode.MAP,
    val lastSummaryNotifiedDay: String? = null,
    val highContrast: Boolean = false,
    val dynamicColor: Boolean = false,
    val reduceMotion: Boolean = false,
    /** 0 = historique illimité ; sinon purge au-delà de N années. */
    val retentionYears: Int = 0,
    /** 0 = pas de plafond ; sinon nombre maximal de journées conservées. */
    val maxStoredDays: Int = 0,
    /** L'écran de bienvenue a déjà été présenté. */
    val onboardingSeen: Boolean = false,
    /** Dernière version dont la bannière de nouveautés a été fermée. */
    val lastSeenVersion: String? = null,
    /** Nombre de refus consécutifs de la reconnaissance d'activité. */
    val permissionDenials: Int = 0,
    /** Démarrage automatique d'une marche après une cadence soutenue. */
    val autoWalkEnabled: Boolean = false,
    /** Alerte discrète après deux heures de marche. */
    val longWalkAlertEnabled: Boolean = true,
    /** Langue choisie dans l'application (code ISO), vide = langue du système. */
    val languageTag: String = "",
) {
    companion object {
        const val DEFAULT_DAILY_GOAL = 8_000
        const val MIN_GOAL = 500
        const val MAX_GOAL = 60_000
        const val GOAL_STEP = 500
        const val DEFAULT_WEEKLY_GOAL = 50_000
        const val MIN_WEEKLY_GOAL = 3_500
        const val MAX_WEEKLY_GOAL = 420_000
        const val WEEKLY_GOAL_STEP = 3_500

        fun sanitizeGoal(goal: Int): Int = goal.coerceIn(MIN_GOAL, MAX_GOAL)

        fun sanitizeWeeklyGoal(goal: Int): Int = goal.coerceIn(MIN_WEEKLY_GOAL, MAX_WEEKLY_GOAL)

        val RETENTION_OPTIONS = listOf(0, 1, 2, 5, 10)

        val STORAGE_OPTIONS = listOf(0, 90, 180, 365, 730, 1_825)

        fun sanitizeMaxDays(days: Int): Int =
            if (days in STORAGE_OPTIONS) days else 0

        fun sanitizeRetention(years: Int): Int = if (years in RETENTION_OPTIONS) years else 0
    }
}

package com.orbit.pedometer.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Rappel après une longue absence de données. Volontairement limité : un seul
 * rappel, jamais culpabilisant, jamais si l'utilisateur a coupé les rappels.
 */
object DataGapReminder {
    const val SILENT_DAYS = 3

    fun daysWithoutData(
        lastDay: LocalDate?,
        today: LocalDate,
    ): Long =
        if (lastDay == null) {
            Long.MAX_VALUE
        } else {
            ChronoUnit.DAYS.between(lastDay, today).coerceAtLeast(0)
        }

    fun shouldRemind(
        lastDay: LocalDate?,
        today: LocalDate,
        enabled: Boolean,
    ): Boolean {
        if (!enabled) return false
        val gap = daysWithoutData(lastDay, today)
        return gap in SILENT_DAYS.toLong()..(SILENT_DAYS + 4).toLong()
    }

    fun message(gap: Long): String =
        when {
            gap >= Long.MAX_VALUE || gap <= 0 -> "ORBIT n'a pas encore de pas enregistrés."
            gap < SILENT_DAYS -> "Dernier relevé : il y a $gap jour(s)."
            else -> "Aucun pas enregistré depuis $gap jours. Ouvrez ORBIT pour vérifier le suivi."
        }
}

/** Détection d'une horloge incohérente : le capteur ne recule jamais tout seul. */
object ClockCoherence {
    /** Tolérance sur un événement légèrement antérieur (fusion de capteurs). */
    const val BACKWARD_TOLERANCE_MILLIS = 2_000L

    fun isEventBackwards(
        previousEventMillis: Long,
        eventMillis: Long,
    ): Boolean =
        previousEventMillis > 0L &&
            eventMillis < previousEventMillis - BACKWARD_TOLERANCE_MILLIS

    /** Le capteur cumulatif ne peut pas dépasser cette valeur sans redémarrage. */
    fun isImpossibleReading(
        value: Float,
        maxStepsPerDay: Long,
    ): Boolean = !value.isFinite() || value < 0f || value > maxStepsPerDay * 2.0f
}

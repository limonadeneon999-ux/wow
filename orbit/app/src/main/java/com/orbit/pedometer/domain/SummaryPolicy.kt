package com.orbit.pedometer.domain

/**
 * Décide si le bilan du soir doit être posté. Une seule fois par jour, à
 * l'heure choisie (20 h par défaut), uniquement si les notifications sont
 * voulues, si la personne a réellement marché et si l'objectif n'est pas déjà
 * atteint : inutile de relancer quelqu'un qui a terminé sa journée.
 */
object SummaryPolicy {

    const val SUMMARY_HOUR = 20

    fun shouldNotify(
        hour: Int,
        steps: Long,
        notificationsEnabled: Boolean,
        lastNotifiedDay: String?,
        today: String,
        summaryHour: Int = SUMMARY_HOUR,
        goal: Int = 0,
    ): Boolean {
        if (!notificationsEnabled) return false
        if (steps <= 0L) return false
        if (goal > 0 && steps >= goal) return false
        if (hour < summaryHour.coerceIn(0, 23)) return false
        return lastNotifiedDay != today
    }
}

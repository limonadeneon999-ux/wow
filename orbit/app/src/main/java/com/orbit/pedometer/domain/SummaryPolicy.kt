package com.orbit.pedometer.domain

/**
 * Décide si le bilan du soir doit être posté. Une seule fois par jour, après
 * [SUMMARY_HOUR], uniquement si les notifications sont voulues et si la
 * personne a réellement marché.
 */
object SummaryPolicy {

    const val SUMMARY_HOUR = 20

    fun shouldNotify(
        hour: Int,
        steps: Long,
        notificationsEnabled: Boolean,
        lastNotifiedDay: String?,
        today: String,
    ): Boolean {
        if (!notificationsEnabled) return false
        if (steps <= 0L) return false
        if (hour < SUMMARY_HOUR) return false
        return lastNotifiedDay != today
    }
}

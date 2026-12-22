package com.orbit.pedometer.domain

/**
 * Pause temporaire demandée depuis la notification (« suspendre 1 h »).
 * La pause reste une préférence : si l'application meurt avant la reprise,
 * le calcul se refait au démarrage suivant, sans alarme ni wakelock.
 */
object PauseWindow {
    const val SNOOZE_MINUTES = 60
    private const val MINUTE_MS = 60_000L

    fun until(
        nowMillis: Long,
        minutes: Int = SNOOZE_MINUTES,
    ): Long = nowMillis + minutes.coerceIn(1, 720) * MINUTE_MS

    fun shouldResume(
        paused: Boolean,
        pausedUntilMillis: Long,
        nowMillis: Long,
    ): Boolean = paused && pausedUntilMillis > 0L && nowMillis >= pausedUntilMillis
}

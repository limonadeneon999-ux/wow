package com.orbit.pedometer.widget

/**
 * Le widget n'est redessiné que s'il peut être vu : une diffusion par minute
 * pendant une marche téléphone en poche réveillerait le lanceur pour rien.
 */
object WidgetRefreshPolicy {
    const val MIN_INTERVAL_MS = 60_000L

    fun shouldBroadcast(
        force: Boolean,
        screenOn: Boolean,
        elapsedSinceLastMillis: Long,
        minIntervalMillis: Long = MIN_INTERVAL_MS,
    ): Boolean {
        if (force) return true
        if (!screenOn) return false
        return elapsedSinceLastMillis >= minIntervalMillis
    }
}

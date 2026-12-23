package com.orbit.pedometer.domain

/**
 * Regroupe les lectures du capteur avant écriture.
 *
 * Le compteur matériel est cumulatif : ne garder que la dernière valeur ne perd
 * aucun pas, alors qu'écrire à chaque événement ouvre une transaction Room par
 * seconde pendant toute la marche. L'écriture est donc différée, sauf quand le
 * lot devient assez gros pour que l'affichage doive suivre.
 */
class ReadingCoalescer(
    private val maxIntervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    private val maxBatchSteps: Long = DEFAULT_BATCH_STEPS,
) {
    private var lastFlushAtMillis = 0L
    private var pendingSteps = 0L
    private var started = false

    /** `true` : écrire tout de suite. `false` : garder la dernière valeur pour plus tard. */
    fun onReading(
        stepsDelta: Long,
        nowMillis: Long,
    ): Boolean {
        pendingSteps += stepsDelta.coerceAtLeast(0L)
        if (!started) {
            started = true
            lastFlushAtMillis = nowMillis
            return true
        }
        if (pendingSteps >= maxBatchSteps || nowMillis - lastFlushAtMillis >= maxIntervalMillis) {
            markFlushed(nowMillis)
            return true
        }
        return false
    }

    fun isDue(nowMillis: Long): Boolean = started && nowMillis - lastFlushAtMillis >= maxIntervalMillis

    fun millisUntilDue(nowMillis: Long): Long = (lastFlushAtMillis + maxIntervalMillis - nowMillis).coerceAtLeast(0L)

    fun markFlushed(nowMillis: Long) {
        pendingSteps = 0L
        lastFlushAtMillis = nowMillis
        started = true
    }

    fun reset() {
        pendingSteps = 0L
        lastFlushAtMillis = 0L
        started = false
    }

    companion object {
        const val DEFAULT_INTERVAL_MILLIS = 5_000L
        const val DEFAULT_BATCH_STEPS = 50L
    }
}

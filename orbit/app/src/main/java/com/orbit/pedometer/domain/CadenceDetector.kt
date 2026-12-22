package com.orbit.pedometer.domain

/**
 * Cadence glissante calculée sur les pas réels du compteur matériel.
 *
 * Aucune accélérométrie n'est relue : chaque valeur du capteur ajoute un pas
 * horodaté, et la fenêtre glisse. Sert au démarrage automatique d'une marche.
 */
class CadenceDetector(private val windowMillis: Long = 20_000L, private val maxPoints: Int = 40) {
    private val stamps = ArrayDeque<Long>()

    fun reset() {
        stamps.clear()
        movingSince = null
        lastStepAt = null
    }

    fun onSteps(
        totalSteps: Long,
        nowMillis: Long,
    ): Double {
        val previous = lastTotal
        lastTotal = totalSteps
        val delta = if (previous == null) 0L else totalSteps - previous
        if (delta <= 0L) return cadence(nowMillis)
        val previousStep = lastStepAt
        // Une marche commence au premier pas après un silence : la durée de
        // mouvement n'est pas bornée par la fenêtre de cadence.
        if (movingSince == null || previousStep == null || nowMillis - previousStep > 30_000L) {
            movingSince = nowMillis
        }
        lastStepAt = nowMillis
        repeat(delta.coerceAtMost(200L).toInt()) { stamps.addLast(nowMillis) }
        trim(nowMillis)
        return cadence(nowMillis)
    }

    fun cadence(nowMillis: Long): Double {
        trim(nowMillis)
        if (stamps.size < 2) return 0.0
        val span = (stamps.last() - stamps.first()).toDouble()
        if (span < 1_000.0) return 0.0
        return (stamps.size - 1) * 60_000.0 / span
    }

    fun movingForMillis(nowMillis: Long): Long {
        val since = movingSince ?: return 0L
        return (nowMillis - since).coerceAtLeast(0L)
    }

    private fun trim(nowMillis: Long) {
        while (stamps.isNotEmpty() && nowMillis - stamps.first() > windowMillis) stamps.removeFirst()
        while (stamps.size > maxPoints) stamps.removeFirst()
    }

    private var lastTotal: Long? = null
    private var lastStepAt: Long? = null
    private var movingSince: Long? = null
}

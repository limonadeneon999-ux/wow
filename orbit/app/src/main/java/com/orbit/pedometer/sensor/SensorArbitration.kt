package com.orbit.pedometer.sensor

import kotlin.math.abs

/**
 * Arbitrage entre les deux capteurs de pas.
 *
 * Règle : le compteur matériel est cumulatif et fiable, il fait référence.
 * Le détecteur (un événement par pas) sert uniquement de contrôle : s'il
 * contredit fortement le compteur, on le signale au lieu de mélanger les deux
 * sources, ce qui produirait des doubles comptages.
 */
object SensorArbitration {
    enum class Source { COUNTER, DETECTOR, NONE }

    data class Decision(
        val source: Source,
        val trusted: Boolean,
        val note: String,
    )

    /** Écart toléré entre les deux sources sur une même fenêtre. */
    fun disagreement(
        counterDelta: Long,
        detectorDelta: Long,
    ): Double {
        if (counterDelta <= 0L && detectorDelta <= 0L) return 0.0
        val reference = maxOf(counterDelta, detectorDelta).toDouble()
        return abs(counterDelta - detectorDelta) / reference
    }

    fun decide(
        hasCounter: Boolean,
        hasDetector: Boolean,
    ): Decision =
        when {
            hasCounter && hasDetector ->
                Decision(
                    Source.COUNTER,
                    true,
                    "Compteur utilisé, détecteur en contrôle.",
                )
            hasCounter -> Decision(Source.COUNTER, true, "Compteur utilisé.")
            hasDetector ->
                Decision(
                    Source.DETECTOR,
                    true,
                    "Compteur absent : chaque pas est compté par le détecteur.",
                )
            else -> Decision(Source.NONE, false, "Aucun capteur de pas sur cet appareil.")
        }
}

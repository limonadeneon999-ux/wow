package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.walk.WalkRecord

/**
 * Records calculés à partir des marches réellement enregistrées.
 * Une marche n'est retenue comme référence de vitesse que si elle dure assez
 * longtemps pour que la moyenne ait un sens.
 */
class WalkStats(val walks: List<WalkRecord>) {
    val totalWalks: Int get() = walks.size

    val totalMeters: Double get() = walks.sumOf { it.distanceMeters }

    val totalKilometers: Double get() = totalMeters / 1000.0

    val longestWalk: WalkRecord?
        get() = walks.maxByOrNull { it.distanceMeters }

    val longestDuration: WalkRecord?
        get() = walks.maxByOrNull { it.durationMillis }

    /** Meilleure vitesse moyenne sur une marche d'au moins [MIN_REFERENCE_MILLIS]. */
    val bestSpeedWalk: WalkRecord?
        get() =
            walks
                .filter { it.durationMillis >= MIN_REFERENCE_MILLIS && it.distanceMeters >= MIN_REFERENCE_METERS }
                .maxByOrNull { it.averageSpeedMps }

    val fastestKilometersPerHour: Double get() = bestSpeedWalk?.averageSpeedKmh ?: 0.0

    val averageMeters: Double
        get() = if (walks.isEmpty()) 0.0 else totalMeters / walks.size

    companion object {
        const val MIN_REFERENCE_MILLIS = 10 * 60 * 1000L
        const val MIN_REFERENCE_METERS = 300.0

        fun empty() = WalkStats(emptyList())
    }
}

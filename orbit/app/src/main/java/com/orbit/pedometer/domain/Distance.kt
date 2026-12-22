package com.orbit.pedometer.domain

import kotlin.math.roundToLong

/**
 * Distance estimée à partir du nombre de pas et d'une longueur de foulée
 * configurable. Aucune position GPS n'est demandée.
 */
object Distance {
    const val MIN_STRIDE_METERS = 0.40
    const val MAX_STRIDE_METERS = 1.20
    const val DEFAULT_STRIDE_METERS = 0.75

    fun kilometers(
        steps: Long,
        strideMeters: Double,
    ): Double {
        if (steps <= 0L || strideMeters <= 0.0) return 0.0
        return steps * strideMeters / 1000.0
    }

    fun meters(
        steps: Long,
        strideMeters: Double,
    ): Double = steps * strideMeters

    fun strideFromHeightCm(heightCm: Int): Double {
        // Formule anthropométrique usuelle (~0,415 x taille), bornée.
        val estimate = heightCm * 0.415 / 100.0
        return estimate.coerceIn(MIN_STRIDE_METERS, MAX_STRIDE_METERS)
    }

    fun sanitizeStride(strideMeters: Double): Double {
        if (!strideMeters.isFinite()) return DEFAULT_STRIDE_METERS
        return strideMeters.coerceIn(MIN_STRIDE_METERS, MAX_STRIDE_METERS)
    }

    fun stepsForKilometers(
        km: Double,
        strideMeters: Double,
    ): Long {
        if (km <= 0.0 || strideMeters <= 0.0) return 0L
        return (km * 1000.0 / strideMeters).roundToLong()
    }
}

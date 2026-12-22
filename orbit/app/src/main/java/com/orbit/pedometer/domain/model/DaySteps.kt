package com.orbit.pedometer.domain.model

import java.time.LocalDate

/** Une journée réellement mesurée par le capteur de pas. */
data class DaySteps(
    val date: LocalDate,
    val steps: Long,
    val goal: Int,
    val activeMillis: Long,
    /**
     * Vrai lorsque la journée contient une portion estimée (longue interruption
     * de suivi, redémarrage du capteur). L'interface le signale explicitement.
     */
    val approximate: Boolean = false,
) {
    val goalReached: Boolean get() = goal > 0 && steps >= goal

    val progress: Float
        get() = if (goal <= 0) 0f else (steps.toFloat() / goal.toFloat()).coerceIn(0f, 1f)

    val activeMinutes: Int get() = (activeMillis / 60_000L).toInt()
}

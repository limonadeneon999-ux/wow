package com.orbit.pedometer.sensor

import com.orbit.pedometer.domain.ClockCoherence
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * État persistant du moteur de comptage.
 *
 * [lastSensorValue] est la dernière valeur brute lue sur `TYPE_STEP_COUNTER`
 * (compteur cumulatif depuis le démarrage du téléphone). [todaySteps] est le
 * nombre de pas réellement attribués à la journée [day].
 */
data class TrackerState(
    val day: LocalDate,
    val todaySteps: Long = 0L,
    val activeMillis: Long = 0L,
    val lastSensorValue: Float? = null,
    val lastEventEpochMillis: Long = 0L,
    val bootMarker: Long? = null,
    val approximateToday: Boolean = false,
)

/** Une lecture du capteur matériel de pas. */
data class SensorReading(
    /** Valeur cumulée depuis le démarrage (TYPE_STEP_COUNTER). */
    val value: Float,
    val eventEpochMillis: Long,
    /** `now - elapsedRealtime` : identifie le démarrage courant du téléphone. */
    val bootMarker: Long,
)

/** Journée clôturée, à écrire dans l'historique. */
data class ClosedDay(
    val date: LocalDate,
    val steps: Long,
    val activeMillis: Long,
    val approximate: Boolean,
)

enum class IgnoreReason { INVALID_VALUE, NO_CHANGE }

data class StepUpdate(
    val state: TrackerState,
    val delta: Long,
    val closedDays: List<ClosedDay>,
    val sensorReset: Boolean,
    val approximate: Boolean,
    val ignored: IgnoreReason? = null,
)

/**
 * Moteur de comptage pur (sans Android) : transforme les valeurs cumulatives du
 * capteur en pas par journée.
 *
 * Règles :
 *  - première lecture : sert uniquement de référence (aucun pas inventé) ;
 *  - valeur identique : aucun pas ajouté (idempotent) ;
 *  - valeur croissante : delta = nouvelle valeur - ancienne valeur ;
 *  - valeur décroissante ou redémarrage détecté : le capteur est reparti de zéro,
 *    la nouvelle valeur correspond aux pas effectués depuis ce redémarrage ;
 *  - changement de date : la journée précédente est clôturée et conservée.
 *
 * Limite documentée : les pas effectués entre un redémarrage du téléphone et la
 * première lecture suivante ne peuvent pas être récupérés par le capteur.
 */
class StepCounterEngine(
    /** Pas maximum plausible par jour et par personne (garde-fou anti-valeur aberrante). */
    private val maxStepsPerDay: Long = 45_000L,
    /** Nombre de pas minimal pour qu'un intervalle compte comme du temps actif. */
    private val minStepsForActive: Long = 3L,
    /** Cadence minimale (pas/minute) pour considérer l'intervalle comme actif. */
    private val minCadenceSpm: Double = 55.0,
    /** Durée maximale d'activité attribuée à une seule lecture. */
    private val maxActiveMsPerReading: Long = 4 * 60 * 60 * 1000L,
    /** Au-delà, l'intervalle est traité comme une interruption du suivi. */
    private val gapThresholdMs: Long = 120_000L,
    /** Au-delà, la journée est marquée comme partiellement estimée. */
    private val longGapMs: Long = 6 * 60 * 60 * 1000L,
    /** Tolérance sur la signature de démarrage (dérive d'horloge). */
    private val bootToleranceMs: Long = 60_000L,
    /**
     * En deçà de ce nombre de pas, une reprise après un long silence n'est pas
     * signalée comme estimée : le badge perdrait son sens s'il apparaissait
     * chaque matin pour quelques pas.
     */
    private val crossDayGapMinSteps: Long = 500L,
) {
    private val millisPerStepEstimate = 1_000L

    companion object {
        /** Au-delà, une valeur cumulée n'est pas crédible (protection 277). */
        const val MAX_STEPS_PER_DAY = 200_000L
    }

    fun onReading(
        state: TrackerState,
        reading: SensorReading,
        today: LocalDate,
    ): StepUpdate {
        if (!reading.value.isFinite() || reading.value < 0f) {
            return StepUpdate(state, 0L, emptyList(), false, false, IgnoreReason.INVALID_VALUE)
        }

        val lastEventBeforeRollover = state.lastEventEpochMillis
        val (closedDays, rolled) = rollover(state, today)
        var work = rolled
        var approximate = false

        val bootChanged =
            work.bootMarker != null &&
                abs(reading.bootMarker - work.bootMarker!!) > bootToleranceMs

        val previous = work.lastSensorValue
        // Une valeur cumulée au-delà du double du maximum quotidien ne peut pas
        // être une lecture continue : elle est traitée comme une remise à zéro
        // (puis plafonnée), plutôt que de gonfler le compteur du jour.
        val impossible = ClockCoherence.isImpossibleReading(reading.value, MAX_STEPS_PER_DAY)
        var reset = false
        var rawDelta: Long = 0L
        when {
            previous == null -> rawDelta = 0L
            impossible -> {
                rawDelta = reading.value.roundToLong()
                reset = true
                approximate = true
            }
            // Après un redémarrage, la valeur cumulée couvre une période que
            // l'on ne connaît pas : elle est comptée, mais marquée estimée.
            bootChanged -> {
                rawDelta = reading.value.roundToLong()
                reset = true
                approximate = true
            }
            reading.value < previous -> {
                rawDelta = reading.value.roundToLong()
                reset = true
                approximate = true
            }
            else -> rawDelta = (reading.value - previous).roundToLong()
        }

        val elapsed =
            if (work.lastEventEpochMillis > 0L && reading.eventEpochMillis > work.lastEventEpochMillis) {
                reading.eventEpochMillis - work.lastEventEpochMillis
            } else {
                0L
            }

        val gapDays = (elapsed / 86_400_000L).toInt() + 1
        val maxPlausible = (maxStepsPerDay * gapDays).coerceAtMost(500_000L)
        val delta =
            when {
                rawDelta <= 0L -> 0L
                rawDelta > maxPlausible -> {
                    approximate = true
                    maxPlausible
                }
                else -> rawDelta
            }

        // La journée a changé pendant l'interruption : le délai depuis la
        // dernière lecture n'est plus mesurable dans l'état remis à zéro, mais
        // un rattrapage volumineux ne peut pas être attribué honnêtement à la
        // seule journée en cours.
        if (closedDays.isNotEmpty() && lastEventBeforeRollover > 0L &&
            reading.eventEpochMillis > lastEventBeforeRollover &&
            reading.eventEpochMillis - lastEventBeforeRollover > longGapMs &&
            delta >= crossDayGapMinSteps
        ) {
            approximate = true
        }

        var activeAdd = 0L
        if (delta >= minStepsForActive && elapsed > 0L) {
            activeAdd =
                if (elapsed <= gapThresholdMs) {
                    val cadence = delta * 60_000.0 / elapsed.toDouble()
                    if (cadence >= minCadenceSpm) min(elapsed, delta * 1_500L) else 0L
                } else {
                    min(delta * millisPerStepEstimate, elapsed)
                }
            if (elapsed > longGapMs) approximate = true
            activeAdd = activeAdd.coerceIn(0L, maxActiveMsPerReading)
        }

        work =
            work.copy(
                todaySteps = (work.todaySteps + delta).coerceAtLeast(0L),
                activeMillis = work.activeMillis + activeAdd,
                lastSensorValue = reading.value,
                lastEventEpochMillis = reading.eventEpochMillis,
                bootMarker = reading.bootMarker,
                approximateToday = work.approximateToday || approximate,
            )

        return StepUpdate(
            state = work,
            delta = delta,
            closedDays = closedDays,
            sensorReset = reset,
            approximate = approximate,
            ignored = if (delta == 0L) IgnoreReason.NO_CHANGE else null,
        )
    }

    /**
     * Clôture les journées dépassées sans nouvelle lecture (tâche de minuit).
     * Retourne les journées à archiver et l'état remis à zéro pour aujourd'hui.
     */
    fun onDayChange(
        state: TrackerState,
        today: LocalDate,
    ): Pair<List<ClosedDay>, TrackerState> = rollover(state, today)

    private fun rollover(
        state: TrackerState,
        today: LocalDate,
    ): Pair<List<ClosedDay>, TrackerState> {
        if (!today.isAfter(state.day)) return emptyList<ClosedDay>() to state
        val closed =
            listOf(
                ClosedDay(state.day, state.todaySteps, state.activeMillis, state.approximateToday),
            )
        val reset =
            state.copy(
                day = today,
                todaySteps = 0L,
                activeMillis = 0L,
                lastEventEpochMillis = 0L,
                approximateToday = false,
            )
        return closed to reset
    }
}

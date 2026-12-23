package com.orbit.pedometer.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Calcul du prochain passage de minuit, en heure locale.
 *
 * Le service de suivi ne doit pas se réveiller toutes les quinze minutes pour
 * vérifier la date : une seule alarme par jour suffit. La petite marge évite de
 * déclencher juste avant minuit à cause d'une horloge imprécise.
 */
object DayBoundary {
    const val GRACE_MILLIS = 5_000L

    fun nextTriggerMillis(
        nowMillis: Long,
        zone: ZoneId,
    ): Long {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return LocalDate.of(today.year, today.monthValue, today.dayOfMonth)
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli() + GRACE_MILLIS
    }

    fun millisUntilNext(
        nowMillis: Long,
        zone: ZoneId,
    ): Long = (nextTriggerMillis(nowMillis, zone) - nowMillis).coerceAtLeast(1_000L)

    /**
     * Prochain instant où le service doit se réveiller : minuit, ou l'heure du
     * bilan du soir si elle tombe avant. Deux vérifications par jour suffisent,
     * contre quatre-vingt-seize auparavant.
     */
    fun nextCheckMillis(
        nowMillis: Long,
        zone: ZoneId,
        summaryHour: Int,
    ): Long {
        val zoned = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val today = zoned.toLocalDate()
        val hour = summaryHour.coerceIn(0, 23)
        val summaryToday = today.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val summary =
            if (summaryToday > nowMillis) {
                summaryToday
            } else {
                today.plusDays(1).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
            }
        return minOf(nextTriggerMillis(nowMillis, zone), summary)
    }

    fun millisUntilNextCheck(
        nowMillis: Long,
        zone: ZoneId,
        summaryHour: Int,
    ): Long = (nextCheckMillis(nowMillis, zone, summaryHour) - nowMillis).coerceAtLeast(1_000L)
}

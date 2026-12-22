package com.orbit.pedometer.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Abstraction du temps : permet de tester le changement de journée et les
 * interruptions de processus sans dépendre de l'horloge réelle.
 */
interface Clock {
    fun nowMillis(): Long

    fun zone(): ZoneId

    fun today(): LocalDate = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis()), zone()).toLocalDate()
}

class SystemClock(private val zoneId: ZoneId = ZoneId.systemDefault()) : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun zone(): ZoneId = zoneId
}

/** Horloge pilotable pour les tests. */
class FixedClock(
    private var millis: Long,
    private val zoneId: ZoneId = ZoneId.of("America/Toronto"),
) : Clock {
    override fun nowMillis(): Long = millis

    override fun zone(): ZoneId = zoneId

    fun advanceBy(millisDelta: Long) {
        millis += millisDelta
    }

    fun setNow(newMillis: Long) {
        millis = newMillis
    }
}

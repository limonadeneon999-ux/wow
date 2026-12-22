package com.orbit.pedometer.ui

import com.orbit.pedometer.core.FixedClock
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** L'état doit suivre l'horloge : heure affichée et bascule de journée à minuit. */
class UiStateRefreshTest {
    private val zone: ZoneId = ZoneId.of("America/Toronto")

    private fun millisAt(dateTime: String): Long = LocalDateTime.parse(dateTime).atZone(zone).toInstant().toEpochMilli()

    private fun state() =
        OrbitUiState(
            loading = false,
            today = LocalDate.parse("2026-12-22"),
            todaySteps = 4_200L,
            stats =
                HistoryStats(
                    listOf(DaySteps(LocalDate.parse("2026-12-21"), 9_000L, 10_000, 3_600_000L)),
                    LocalDate.parse("2026-12-22"),
                ),
            hour = 23,
        )

    @Test
    fun `une minute sans changement conserve l instance`() {
        val clock = FixedClock(millisAt("2026-12-22T23:30"), zone)
        val before = state()

        assertSame(before, before.refreshedAt(clock))
    }

    @Test
    fun `le passage d heure met a jour la salutation sans toucher aux donnees`() {
        val clock = FixedClock(millisAt("2026-12-22T23:59"), zone)
        val before = state()

        val after = before.refreshedAt(clock)

        assertEquals(23, after.hour)
        assertEquals(before.today, after.today)
        assertEquals(before.todaySteps, after.todaySteps)
    }

    @Test
    fun `minuit bascule la journee et remet le compteur du jour a zero`() {
        val clock = FixedClock(millisAt("2026-12-23T00:01"), zone)
        val before = state()

        val after = before.refreshedAt(clock)

        assertEquals(LocalDate.parse("2026-12-23"), after.today)
        assertEquals(0, after.hour)
        assertEquals(0L, after.todaySteps)
        assertEquals(1, after.stats.days.size)
        assertEquals(9_000L, after.stats.totalSteps)
    }
}

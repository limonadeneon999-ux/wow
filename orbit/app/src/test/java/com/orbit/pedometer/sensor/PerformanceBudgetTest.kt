package com.orbit.pedometer.sensor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Budget de performance du moteur : une lecture de capteur doit rester
 * quasi gratuite (elle arrive à chaque pas, écran éteint, pendant des heures).
 * Le seuil est volontairement large : il détecte une régression algorithmique
 * (boucle imbriquée, allocation massive), pas une variation de machine.
 */
class PerformanceBudgetTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val engine = StepCounterEngine()

    @Test
    fun `dix mille lectures restent sous le budget`() {
        var state = TrackerState(day = today)
        var value = 0f
        val start = System.nanoTime()
        repeat(10_000) {
            value += 1f
            state =
                engine.onReading(
                    state,
                    SensorReading(
                        value = value,
                        eventEpochMillis = 1_700_000_000_000L + it * 1_000L,
                        bootMarker = 1_600_000_000_000L,
                    ),
                    today,
                ).state
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertTrue("10 000 lectures ont pris $elapsedMs ms", elapsedMs < 2_000)
        assertTrue(state.todaySteps > 0L)
    }

    @Test
    fun `cent calculs de statistiques restent sous le budget`() {
        val days =
            (0L until 365L).map {
                com.orbit.pedometer.domain.model.DaySteps(
                    date = today.minusDays(it),
                    steps = 5_000L + it,
                    goal = 8_000,
                    activeMillis = 1_800_000L,
                )
            }
        val start = System.nanoTime()
        repeat(100) { com.orbit.pedometer.domain.HistoryStats(days, today).averageSteps }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertTrue("100 calculs ont pris $elapsedMs ms", elapsedMs < 1_000)
    }
}

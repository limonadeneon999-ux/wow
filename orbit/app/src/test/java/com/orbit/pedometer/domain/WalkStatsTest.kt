package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.WalkRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WalkStatsTest {
    private fun walk(
        id: Long,
        meters: Double,
        minutes: Long,
    ): WalkRecord {
        val duration = minutes * 60_000L
        return WalkRecord(
            id = id,
            startedAtMillis = 0L,
            endedAtMillis = duration,
            steps = (meters / 0.75).toLong(),
            distanceMeters = meters,
            durationMillis = duration,
            averageSpeedMps = if (duration > 0) meters / (duration / 1000.0) else 0.0,
            route = emptyList(),
        )
    }

    @Test
    fun `sans marche les records restent vides`() {
        val stats = WalkStats.empty()
        assertEquals(0, stats.totalWalks)
        assertEquals(0.0, stats.totalKilometers, 0.0)
        assertNull(stats.longestWalk)
        assertNull(stats.bestSpeedWalk)
        assertEquals(0.0, stats.averageMeters, 0.0)
    }

    @Test
    fun `la distance totale additionne uniquement les marches reelles`() {
        val stats = WalkStats(listOf(walk(1, 1_200.0, 15), walk(2, 800.0, 10)))
        assertEquals(2, stats.totalWalks)
        assertEquals(2_000.0, stats.totalMeters, 0.001)
        assertEquals(2.0, stats.totalKilometers, 0.001)
        assertEquals(1_000.0, stats.averageMeters, 0.001)
    }

    @Test
    fun `la plus longue marche est celle qui couvre le plus de metres`() {
        val stats = WalkStats(listOf(walk(1, 1_200.0, 15), walk(2, 4_000.0, 50)))
        assertEquals(2L, stats.longestWalk?.id)
    }

    @Test
    fun `une marche trop courte ne sert pas de reference de vitesse`() {
        val stats =
            WalkStats(
                listOf(
                    walk(1, 900.0, 2),
                    walk(2, 900.0, 20),
                ),
            )
        assertEquals(2L, stats.bestSpeedWalk?.id)
    }

    @Test
    fun `une marche trop courte en distance ne sert pas de reference`() {
        val stats =
            WalkStats(
                listOf(
                    walk(1, 40.0, 12),
                    walk(2, 600.0, 12),
                ),
            )
        assertEquals(2L, stats.bestSpeedWalk?.id)
    }

    @Test
    fun `la vitesse de reference ne depasse pas les valeurs reelles`() {
        val stats = WalkStats(listOf(walk(1, 1_000.0, 10)))
        assertEquals(6.0, stats.fastestKilometersPerHour, 0.01)
    }
}

class WeeklyComparisonTest {
    private fun day(
        offsetFromToday: Long,
        steps: Long,
        today: LocalDate,
    ) = DaySteps(
        date = today.minusDays(offsetFromToday),
        steps = steps,
        goal = 10_000,
        activeMillis = 0L,
        approximate = false,
    )

    private val today = LocalDate.of(2026, 12, 22)

    @Test
    fun `sans semaine precedente aucun pourcentage n'est affiche`() {
        val stats = HistoryStats(listOf(day(0, 5_000, today)), today)
        assertEquals(0L, stats.previousWeekTotal)
        assertNull(stats.weekDeltaPercent)
    }

    @Test
    fun `la progression compare les sept derniers jours aux sept precedents`() {
        val days =
            listOf(
                day(0, 10_000, today),
                day(1, 10_000, today),
                day(8, 5_000, today),
                day(9, 5_000, today),
            )
        val stats = HistoryStats(days, today)
        assertEquals(20_000L, stats.weekTotal)
        assertEquals(10_000L, stats.previousWeekTotal)
        assertEquals(100, stats.weekDeltaPercent)
        assertEquals(2, stats.previousWeekDays)
    }

    @Test
    fun `une baisse est exprimee en negatif`() {
        val days =
            listOf(
                day(0, 2_500, today),
                day(7, 5_000, today),
            )
        val stats = HistoryStats(days, today)
        assertEquals(-50, stats.weekDeltaPercent)
    }

    @Test
    fun `les journees hors fenetre ne comptent pas`() {
        val days =
            listOf(
                day(0, 1_000, today),
                day(14, 99_000, today),
            )
        val stats = HistoryStats(days, today)
        assertEquals(1_000L, stats.weekTotal)
        assertEquals(0L, stats.previousWeekTotal)
        assertTrue(stats.weekDeltaPercent == null)
    }
}

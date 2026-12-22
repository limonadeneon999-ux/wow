package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/**
 * Les totaux de plage reposent sur des sommes cumulées : ces tests comparent
 * la version optimisée à un calcul naïf de référence, puis mesurent le coût
 * sur un historique de plusieurs années.
 */
class HistoryStatsPrefixTest {
    private val today = LocalDate.of(2026, 3, 15)

    private fun naive(
        days: List<DaySteps>,
        from: LocalDate,
        to: LocalDate,
    ): Long = days.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sumOf { it.steps }

    private fun randomHistory(
        size: Int,
        seed: Int,
    ): List<DaySteps> {
        val random = Random(seed)
        return (0 until size).map { offset ->
            val date = today.minusDays(offset.toLong())
            DaySteps(
                date = date,
                steps = random.nextLong(0, 25_000),
                goal = 8_000,
                activeMillis = random.nextLong(0, 7_200_000),
            )
        }
    }

    @Test
    fun `les totaux de plage correspondent au calcul naif`() {
        val days = randomHistory(400, seed = 7)
        val stats = HistoryStats(days, today)

        val windows =
            listOf(
                today.minusDays(6) to today,
                today.minusDays(13) to today.minusDays(7),
                today.minusDays(399) to today,
                today to today,
                today.minusDays(100) to today.minusDays(100),
                today.minusDays(5) to today.minusDays(9),
                today.minusDays(400) to today.minusDays(401),
            )
        for ((from, to) in windows) {
            assertEquals("$from → $to", naive(days, from, to), stats.totalBetween(from, to))
        }
    }

    @Test
    fun `la semaine glissante et le total general restent exacts`() {
        val days = randomHistory(200, seed = 11)
        val stats = HistoryStats(days, today)

        assertEquals(naive(days, today.minusDays(6), today), stats.weekTotal)
        assertEquals(naive(days, today.minusDays(13), today.minusDays(7)), stats.previousWeekTotal)
        assertEquals(days.sumOf { it.steps }, stats.totalSteps)
        assertEquals(naive(days, today.minusDays(6), today), stats.bestWeek())
    }

    @Test
    fun `un historique trie a l envers donne le meme resultat`() {
        val days = randomHistory(120, seed = 3)
        val ascending = HistoryStats(days.sortedBy { it.date }, today)
        val descending = HistoryStats(days.sortedByDescending { it.date }, today)

        assertEquals(ascending.weekTotal, descending.weekTotal)
        assertEquals(ascending.bestWeek(), descending.bestWeek())
        assertEquals(ascending.totalSteps, descending.totalSteps)
    }

    @Test
    fun `cinq ans d historique restent calculables en moins d une seconde`() {
        val days = randomHistory(1_830, seed = 5)
        val stats = HistoryStats(days, today)

        val started = System.nanoTime()
        var accumulator = 0L
        repeat(2_000) {
            accumulator += stats.totalBetween(today.minusDays(30), today)
            accumulator += stats.weekTotal
        }
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000

        assertTrue(accumulator > 0)
        assertTrue("4 000 agrégats ont pris $elapsedMillis ms", elapsedMillis < 1_000)
    }
}

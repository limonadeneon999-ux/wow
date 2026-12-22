package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/**
 * Compteurs neutres autour de l'objectif : ils informent sans culpabiliser.
 */
class GoalGapStatsTest {
    private val today = LocalDate.of(2026, 3, 15)

    private fun day(
        date: LocalDate,
        steps: Long,
        goal: Int = 8_000,
    ) = DaySteps(
        date = date,
        steps = steps,
        goal = goal,
        activeMillis = 0L,
        approximate = false,
    )

    @Test
    fun `sans objectif atteint aucun compteur n est expose`() {
        val stats = HistoryStats(listOf(day(today, 1_000)), today)
        assertNull(stats.daysSinceLastGoalReached())
        assertEquals(1, stats.consecutiveDaysWithoutGoal())
    }

    @Test
    fun `le nombre de jours depuis le dernier objectif est exact`() {
        val stats =
            HistoryStats(
                listOf(
                    day(today.minusDays(5), 9_000),
                    day(today.minusDays(4), 2_000),
                    day(today.minusDays(3), 1_000),
                ),
                today,
            )
        assertEquals(5, stats.daysSinceLastGoalReached())
    }

    @Test
    fun `un objectif atteint aujourd hui remet le compteur a zero`() {
        val stats = HistoryStats(listOf(day(today, 8_500)), today)
        assertEquals(0, stats.daysSinceLastGoalReached())
        assertEquals(0, stats.consecutiveDaysWithoutGoal())
    }

    @Test
    fun `un jour manquant interrompt la serie sans la fausser`() {
        val stats =
            HistoryStats(
                listOf(
                    day(today, 3_000),
                    day(today.minusDays(1), 4_000),
                    // today-2 manquant
                    day(today.minusDays(3), 5_000),
                ),
                today,
            )
        assertEquals(2, stats.consecutiveDaysWithoutGoal())
        assertEquals(2, stats.currentStreak())
    }

    @Test
    fun `le compteur s arrete des qu un objectif est atteint`() {
        val stats =
            HistoryStats(
                listOf(
                    day(today, 1_000),
                    day(today.minusDays(1), 8_200),
                    day(today.minusDays(2), 1_000),
                ),
                today,
            )
        assertEquals(1, stats.consecutiveDaysWithoutGoal())
        // La série de jours actifs, elle, continue : aucun jour à zéro pas.
        assertEquals(3, stats.currentStreak())
    }

    @Test
    fun `un jour a zero pas ne compte pas comme actif`() {
        val stats =
            HistoryStats(
                listOf(day(today, 1_000), day(today.minusDays(1), 0), day(today.minusDays(2), 1_000)),
                today,
            )
        assertEquals(3, stats.consecutiveDaysWithoutGoal())
        assertEquals(1, stats.currentStreak())
    }

    @Test
    fun `une journee manquante au milieu interrompt la serie`() {
        val stats =
            HistoryStats(
                listOf(day(today, 500), day(today.minusDays(2), 4_000), day(today.minusDays(3), 4_000)),
                today,
            )
        // Hier n'a aucune mesure : la série s'arrête à aujourd'hui.
        assertEquals(1, stats.currentStreak())
        assertEquals(1, stats.consecutiveDaysWithoutGoal())
    }

    @Test
    fun `la serie repart apres un trou sans effacer les anciennes donnees`() {
        val stats =
            HistoryStats(
                listOf(day(today, 500), day(today.minusDays(1), 600), day(today.minusDays(4), 7_000)),
                today,
            )
        assertEquals(2, stats.currentStreak())
        assertEquals(3, stats.days.size)
    }
}

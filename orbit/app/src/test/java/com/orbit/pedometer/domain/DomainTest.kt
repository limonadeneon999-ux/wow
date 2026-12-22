package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

class DistanceTest {
    @Test
    fun `distance calculee a partir de la foulee`() {
        assertEquals(7.5, Distance.kilometers(10_000, 0.75), 0.0001)
        assertEquals(0.0, Distance.kilometers(0, 0.75), 0.0001)
        assertEquals(0.0, Distance.kilometers(-10, 0.75), 0.0001)
    }

    @Test
    fun `foulee bornee entre 0 40 et 1 20`() {
        assertEquals(Distance.MIN_STRIDE_METERS, Distance.sanitizeStride(0.1), 0.0001)
        assertEquals(Distance.MAX_STRIDE_METERS, Distance.sanitizeStride(3.0), 0.0001)
        assertEquals(0.75, Distance.sanitizeStride(Double.NaN), 0.0001)
    }

    @Test
    fun `estimation depuis la taille`() {
        assertEquals(0.7055, Distance.strideFromHeightCm(170), 0.0001)
        assertEquals(Distance.MIN_STRIDE_METERS, Distance.strideFromHeightCm(50), 0.0001)
        assertEquals(Distance.MAX_STRIDE_METERS, Distance.strideFromHeightCm(400), 0.0001)
    }

    @Test
    fun `conversion inverse coherente`() {
        assertEquals(10_000L, Distance.stepsForKilometers(7.5, 0.75))
    }
}

class HistoryStatsTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun day(
        offset: Long,
        steps: Long,
        goal: Int = 8_000,
        active: Long = 0L,
    ) = DaySteps(
        date = today.minusDays(offset),
        steps = steps,
        goal = goal,
        activeMillis = active,
    )

    @Test
    fun `aucune donnee ne produit aucun agregat`() {
        val stats = HistoryStats.empty(today)
        assertEquals(0L, stats.todaySteps)
        assertNull(stats.yesterdaySteps)
        assertEquals(0L, stats.weekTotal)
        assertEquals(0.0, stats.averageSteps, 0.0001)
        assertNull(stats.bestDay)
        assertEquals(0, stats.currentStreak())
        assertFalse(stats.series(7).any { it.hasData })
    }

    @Test
    fun `series distingue les journees sans donnee`() {
        val stats = HistoryStats(listOf(day(0, 1_200), day(2, 4_000)), today)
        val series = stats.series(7)

        assertEquals(7, series.size)
        assertTrue(series.last().hasData)
        assertFalse(series[5].hasData)
        assertTrue(series[4].hasData)
    }

    @Test
    fun `total de la semaine et moyenne`() {
        val stats = HistoryStats(listOf(day(0, 2_000), day(1, 4_000), day(2, 6_000)), today)

        assertEquals(12_000L, stats.weekTotal)
        // Moyenne sur les journées complètes : (4000 + 6000) / 2
        assertEquals(5_000.0, stats.averageSteps, 0.0001)
        assertEquals(6_000L, stats.bestDay?.steps)
    }

    @Test
    fun `meilleure journee conserve la date`() {
        val stats = HistoryStats(listOf(day(0, 9_000), day(1, 3_000), day(2, 9_000)), today)
        assertEquals(9_000L, stats.bestDay?.steps)
        assertEquals(today, stats.bestDay?.date)
    }

    @Test
    fun `serie en cours et meilleure serie`() {
        val stats =
            HistoryStats(
                listOf(day(0, 3_000), day(1, 2_000), day(2, 1_000), day(4, 5_000), day(5, 5_000)),
                today,
            )
        assertEquals(3, stats.currentStreak())
        assertEquals(3, stats.bestStreak())
    }

    @Test
    fun `serie terminee hier reste valide`() {
        val stats = HistoryStats(listOf(day(1, 3_000), day(2, 2_000)), today)
        assertEquals(2, stats.currentStreak())
    }

    @Test
    fun `meilleure semaine glissante`() {
        val days = (0L..9L).map { day(it, 2_000) }
        val stats = HistoryStats(days, today)
        assertEquals(14_000L, stats.bestWeek())
    }

    @Test
    fun `objectifs atteints et serie d objectifs`() {
        val stats =
            HistoryStats(
                listOf(
                    day(0, 9_000),
                    day(1, 8_500),
                    day(2, 7_000),
                ),
                today,
            )
        assertEquals(2, stats.goalReachedDays)
        assertEquals(2, stats.currentGoalStreak())
    }

    @Test
    fun `moyenne sans journee complete retombe sur aujourd hui`() {
        val stats = HistoryStats(listOf(day(0, 3_000)), today)
        assertEquals(3_000.0, stats.averageSteps, 0.0001)
    }

    @Test
    fun `progression d une journee`() {
        val record = day(0, 4_000, goal = 8_000)
        assertEquals(0.5f, record.progress, 0.0001f)
        assertFalse(record.goalReached)
        assertTrue(record.copy(steps = 8_000).goalReached)
        assertEquals(0f, record.copy(goal = 0).progress, 0.0001f)
    }
}

class AchievementsTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun day(
        offset: Long,
        steps: Long,
        goal: Int = 8_000,
    ) = DaySteps(
        date = today.minusDays(offset),
        steps = steps,
        goal = goal,
        activeMillis = 0L,
    )

    private fun achievement(
        stats: HistoryStats,
        id: String,
    ) = Achievements.evaluate(stats).first { it.id == id }

    @Test
    fun `aucune reussite sans donnee`() {
        val list = Achievements.evaluate(HistoryStats.empty(today))
        assertTrue(list.none { it.unlocked })
        assertEquals(12, list.size)
    }

    @Test
    fun `premiere journee et premiere mise en orbite`() {
        val stats = HistoryStats(listOf(day(0, 1_200)), today)
        assertTrue(achievement(stats, Achievements.FIRST_DAY).unlocked)
        assertTrue(achievement(stats, Achievements.EARLY_BIRD).unlocked)
        assertFalse(achievement(stats, Achievements.FIRST_GOAL).unlocked)
    }

    @Test
    fun `objectif atteint debloque la reussite dediee`() {
        val stats = HistoryStats(listOf(day(0, 8_400)), today)
        assertTrue(achievement(stats, Achievements.FIRST_GOAL).unlocked)
        assertTrue(achievement(stats, Achievements.STEPS_5K).unlocked)
        assertFalse(achievement(stats, Achievements.GOAL_THREE_DAYS).unlocked)
    }

    @Test
    fun `trois objectifs atteints`() {
        val stats = HistoryStats(listOf(day(0, 9_000), day(1, 8_500), day(2, 8_100)), today)
        assertTrue(achievement(stats, Achievements.GOAL_THREE_DAYS).unlocked)
    }

    @Test
    fun `progression intermediaire exacte`() {
        val stats = HistoryStats(listOf(day(0, 3_000)), today)
        val fiveK = achievement(stats, Achievements.STEPS_5K)
        assertEquals(3_000L, fiveK.current)
        assertEquals(5_000L, fiveK.target)
        assertTrue(abs(fiveK.progress - 0.6f) < 0.001f)
    }

    @Test
    fun `jalons quotidiens`() {
        assertEquals(listOf(1_000L, 2_500L), Achievements.reachedMilestones(3_200))
        assertEquals(5_000L, Achievements.nextMilestone(3_200))
        assertNull(Achievements.nextMilestone(30_000))
    }
}

class FormattersTest {
    @Test
    fun `nombres avec espaces insecables`() {
        assertEquals("8\u00A0000", Fr.number(8_000))
        assertEquals("1\u00A0234\u00A0567", Fr.number(1_234_567))
        assertEquals("0", Fr.number(0))
        assertEquals("999", Fr.number(999))
        assertEquals("-1\u00A0000", Fr.number(-1_000))
    }

    @Test
    fun `decimales a la francaise`() {
        assertEquals("4,52", Fr.decimal(4.521, 2))
        assertEquals("0,75", Fr.decimal(0.75, 2))
        assertEquals("12,0", Fr.decimal(12.0, 1))
        assertEquals("0,00", Fr.decimal(0.0, 2))
    }

    @Test
    fun `distance et duree`() {
        assertEquals("7,50 km", Fr.kilometers(7.5))
        assertEquals("0,00 km", Fr.kilometers(0.0))
        assertEquals("45 min", Fr.minutes(45))
        assertEquals("1 h 30", Fr.minutes(90))
        assertEquals("2 h", Fr.minutes(120))
    }

    @Test
    fun `pourcentage arrondi`() {
        assertEquals("79 %", Fr.percent(0.786f))
        assertEquals("0 %", Fr.percent(0f))
        assertEquals("100 %", Fr.percent(1f))
    }

    @Test
    fun `nombres compacts en k et M`() {
        assertEquals("9\u00A0800", Fr.compactNumber(9_800))
        assertEquals("12,4 k", Fr.compactNumber(12_400))
        assertEquals("1,3 M", Fr.compactNumber(1_250_000))
        assertEquals("0", Fr.compactNumber(0))
    }

    @Test
    fun `pourcentage signe avec signe moins typographique`() {
        assertEquals("+12\u00A0%", Fr.signedPercent(12))
        assertEquals("\u22128\u00A0%", Fr.signedPercent(-8))
        assertEquals("0\u00A0%", Fr.signedPercent(0))
        assertEquals("—", Fr.signedPercent(null))
    }

    @Test
    fun `dates en francais canadien`() {
        val date = LocalDate.of(2026, 12, 22)
        assertEquals("Mardi 22 décembre 2026", Fr.longDate(date))
        assertEquals("22 déc.", Fr.shortDate(date))
        assertEquals("Décembre 2026", Fr.monthYear(java.time.YearMonth.of(2026, 12)))
        assertEquals("M", Fr.weekdayInitial(date))
    }

    @Test
    fun `message dynamique selon la progression reelle`() {
        assertEquals("En attente de vos premiers pas", Fr.dayMessage(0, 8_000, hasSensorData = false))
        assertEquals("Votre journée commence ici", Fr.dayMessage(0, 8_000, hasSensorData = true))
        assertEquals("Chaque pas compte", Fr.dayMessage(1_000, 8_000, true))
        assertEquals("Belle progression", Fr.dayMessage(4_000, 8_000, true))
        assertEquals("Vous y êtes presque", Fr.dayMessage(6_500, 8_000, true))
        assertEquals("Objectif atteint, belle journée", Fr.dayMessage(8_200, 8_000, true))
        assertEquals("Journée exceptionnelle", Fr.dayMessage(17_000, 8_000, true))
    }

    @Test
    fun `l objectif hebdomadaire est borne`() {
        assertEquals(
            com.orbit.pedometer.data.prefs.UserSettings.MIN_WEEKLY_GOAL,
            com.orbit.pedometer.data.prefs.UserSettings.sanitizeWeeklyGoal(0),
        )
        assertEquals(
            com.orbit.pedometer.data.prefs.UserSettings.MAX_WEEKLY_GOAL,
            com.orbit.pedometer.data.prefs.UserSettings.sanitizeWeeklyGoal(999_999),
        )
        assertEquals(50_000, com.orbit.pedometer.data.prefs.UserSettings.sanitizeWeeklyGoal(50_000))
        assertEquals(50_000, com.orbit.pedometer.data.prefs.UserSettings.DEFAULT_WEEKLY_GOAL)
    }

    @Test
    fun `les messages restent neutres au-dela de l objectif`() {
        assertEquals("Objectif largement dépassé, sans pression", Fr.dayMessage(15_000, 10_000, true))
        assertEquals("Journée exceptionnelle", Fr.dayMessage(20_000, 10_000, true))
        assertEquals("Objectif atteint, belle journée", Fr.dayMessage(10_000, 10_000, true))
        assertEquals("Chaque pas compte", Fr.dayMessage(1_000, 10_000, true))
        assertEquals("En attente de vos premiers pas", Fr.dayMessage(0, 10_000, false))
    }
}

package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {

    @Test
    fun `les salutations couvrent toute la journee`() {
        assertEquals("Bonne nuit", Insights.greeting(0))
        assertEquals("Bonne nuit", Insights.greeting(4))
        assertEquals("Bonjour", Insights.greeting(5))
        assertEquals("Bonjour", Insights.greeting(11))
        assertEquals("Bon après-midi", Insights.greeting(12))
        assertEquals("Bon après-midi", Insights.greeting(17))
        assertEquals("Bonsoir", Insights.greeting(18))
        assertEquals("Bonsoir", Insights.greeting(22))
        assertEquals("Bonne nuit", Insights.greeting(23))
    }

    @Test
    fun `une heure hors bornes est ramenee dans la plage`() {
        assertEquals("Bonne nuit", Insights.greeting(-3))
        assertEquals("Bonne nuit", Insights.greeting(42))
    }

    @Test
    fun `la tendance est nulle sans reference`() {
        assertNull(Insights.trendPercent(current = 500, previous = 0))
        assertNull(Insights.trendPercent(current = 0, previous = 0))
    }

    @Test
    fun `la tendance se calcule en pourcentage signe`() {
        assertEquals(50, Insights.trendPercent(1_500, 1_000))
        assertEquals(-25, Insights.trendPercent(750, 1_000))
        assertEquals(0, Insights.trendPercent(1_000, 1_000))
    }

    @Test
    fun `les niveaux de constance suivent l objectif`() {
        assertEquals(0, Insights.level(0, 10_000))
        assertEquals(1, Insights.level(1, 10_000))
        assertEquals(1, Insights.level(2_499, 10_000))
        assertEquals(2, Insights.level(2_500, 10_000))
        assertEquals(3, Insights.level(5_000, 10_000))
        assertEquals(4, Insights.level(8_000, 10_000))
        assertEquals(4, Insights.level(20_000, 10_000))
    }

    @Test
    fun `un objectif absent ne bloque pas le niveau`() {
        assertEquals(1, Insights.level(500, 0))
        assertEquals(0, Insights.level(0, 0))
    }

    private fun day(date: String, steps: Long, goal: Int = 10_000) =
        DaySteps(LocalDate.parse(date), steps, goal, activeMillis = steps * 400)

    @Test
    fun `la grille couvre douze semaines et se termine aujourd hui`() {
        val today = LocalDate.parse("2026-12-22") // mardi
        val grid = Insights.constancy(emptyList(), today, weeks = 12)

        assertEquals(12, grid.size)
        assertTrue(grid.dropLast(1).all { it.size == 7 })
        val last = grid.last()
        assertEquals(today, last.last().date)
        assertEquals(LocalDate.parse("2026-12-21"), last.first().date)
    }

    @Test
    fun `les jours a venir sont omis`() {
        val today = LocalDate.parse("2026-12-23") // mercredi
        val grid = Insights.constancy(emptyList(), today, weeks = 4)

        val last = grid.last()
        assertEquals(3, last.size)
        assertTrue(last.none { it.date.isAfter(today) })
    }

    @Test
    fun `les valeurs mesurees alimentent les niveaux`() {
        val today = LocalDate.parse("2026-12-22")
        val days = listOf(
            day("2026-12-20", 0),
            day("2026-12-21", 9_000),
            day("2026-12-22", 12_000),
        )
        val grid = Insights.constancy(days, today, weeks = 2)

        val cells = grid.flatten().associateBy { it.date }
        assertEquals(0, cells.getValue(LocalDate.parse("2026-12-20")).level)
        assertTrue(cells.getValue(LocalDate.parse("2026-12-20")).hasData)
        assertEquals(4, cells.getValue(LocalDate.parse("2026-12-21")).level)
        assertEquals(4, cells.getValue(LocalDate.parse("2026-12-22")).level)
        assertEquals(3, Insights.trackedIn(grid))
        assertEquals(2, Insights.goalsIn(grid))
    }

    @Test
    fun `une journee sans mesure reste vide`() {
        val today = LocalDate.parse("2026-12-22")
        val grid = Insights.constancy(listOf(day("2026-12-22", 1_000)), today, weeks = 1)

        val cell = grid.flatten().first { it.date == LocalDate.parse("2026-12-21") }
        assertFalse(cell.hasData)
        assertEquals(0, cell.level)
        assertEquals(1, Insights.trackedIn(grid))
    }

    @Test
    fun `un mois vide ne produit aucun chiffre invente`() {
        val stats = HistoryStats(listOf(day("2026-11-30", 4_000)), LocalDate.parse("2026-12-22"))
        val summary = Insights.monthSummary(stats, YearMonth.parse("2026-12"))

        assertEquals(0, summary.trackedDays)
        assertEquals(0L, summary.totalSteps)
        assertEquals(0L, summary.averageSteps)
        assertNull(summary.bestDay)
        assertEquals(0, summary.goalDays)
    }

    @Test
    fun `le resume mensuel agrege les journees du mois`() {
        val stats = HistoryStats(
            listOf(
                day("2026-11-30", 9_000),
                day("2026-12-01", 4_000),
                day("2026-12-02", 11_000),
                day("2026-12-03", 6_000),
            ),
            LocalDate.parse("2026-12-22"),
        )
        val summary = Insights.monthSummary(stats, YearMonth.parse("2026-12"))

        assertEquals(3, summary.trackedDays)
        assertEquals(21_000L, summary.totalSteps)
        assertEquals(7_000L, summary.averageSteps)
        assertEquals(LocalDate.parse("2026-12-02"), summary.bestDay?.date)
        assertEquals(1, summary.goalDays)
    }

    @Test
    fun `la journee typique est une mediane robuste`() {
        assertNull(Insights.medianSteps(emptyList()))
        assertEquals(4_000L, Insights.medianSteps(listOf(day("2026-12-20", 4_000))))
        assertEquals(5_000L, Insights.medianSteps(
            listOf(day("2026-12-19", 9_000), day("2026-12-20", 1_000), day("2026-12-21", 5_000)),
        ))
        assertEquals(5_000L, Insights.medianSteps(
            listOf(day("2026-12-19", 8_000), day("2026-12-20", 2_000)),
        ))
    }

    @Test
    fun `le profil de semaine couvre les sept jours dans l ordre`() {
        val today = LocalDate.parse("2026-12-22") // mardi
        val profile = Insights.weekdayProfile(emptyList(), today)

        assertEquals(
            listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"),
            profile.map { it.dayOfWeek.name },
        )
        assertTrue(profile.none { it.hasData })
        assertTrue(profile.single { it.isToday }.dayOfWeek == java.time.DayOfWeek.TUESDAY)
    }

    @Test
    fun `le profil de semaine moyenne uniquement les jours mesures`() {
        val today = LocalDate.parse("2026-12-22")
        val profile = Insights.weekdayProfile(
            listOf(
                day("2026-12-21", 10_000), // lundi
                day("2026-12-14", 6_000), // lundi précédent
                day("2026-12-22", 3_000), // mardi (aujourd'hui)
            ),
            today,
        )
        val monday = profile.first { it.dayOfWeek == java.time.DayOfWeek.MONDAY }
        val tuesday = profile.first { it.dayOfWeek == java.time.DayOfWeek.TUESDAY }
        val sunday = profile.first { it.dayOfWeek == java.time.DayOfWeek.SUNDAY }

        assertEquals(8_000L, monday.averageSteps)
        assertEquals(2, monday.measuredDays)
        assertEquals(3_000L, tuesday.averageSteps)
        assertTrue(tuesday.isToday)
        assertEquals(0L, sunday.averageSteps)
        assertEquals(0, sunday.measuredDays)
    }

    @Test
    fun `les pas restants ne deviennent jamais negatifs`() {
        assertEquals(6_000L, Insights.remainingToGoal(4_000, 10_000))
        assertEquals(0L, Insights.remainingToGoal(10_000, 10_000))
        assertEquals(0L, Insights.remainingToGoal(12_500, 10_000))
        assertEquals(0L, Insights.remainingToGoal(500, 0))
    }

    @Test
    fun `le pourcentage d objectif n est pas plafonne`() {
        assertEquals(0, Insights.goalPercent(0, 10_000))
        assertEquals(50, Insights.goalPercent(5_000, 10_000))
        assertEquals(100, Insights.goalPercent(10_000, 10_000))
        assertEquals(130, Insights.goalPercent(13_000, 10_000))
        assertEquals(0, Insights.goalPercent(5_000, 0))
    }

    @Test
    fun `le top des journees ignore les jours vides et trie`() {
        val days = listOf(
            day("2026-12-18", 0),
            day("2026-12-19", 9_000),
            day("2026-12-20", 12_000),
            day("2026-12-21", 9_000),
        )
        val top = Insights.topDays(days, 3)
        assertEquals(listOf(12_000L, 9_000L, 9_000L), top.map { it.steps })
        assertEquals(LocalDate.parse("2026-12-19"), top[1].date)
        assertEquals(LocalDate.parse("2026-12-21"), top[2].date)
        assertTrue(Insights.topDays(days, 0).isEmpty())
        assertTrue(Insights.topDays(emptyList(), 5).isEmpty())
    }

    @Test
    fun `la regularite compte uniquement les jours de la fenetre`() {
        val today = LocalDate.parse("2026-12-22")
        val days = listOf(
            day("2026-12-22", 5_000),
            day("2026-12-21", 5_000),
            day("2026-12-20", 0),
            day("2026-12-15", 0),
            day("2026-12-10", 5_000), // hors fenêtre de 7 jours
        )
        assertEquals(2, Insights.activeDays(days, today, 7))
        assertEquals(28, Insights.regularityPercent(days, today, 7))
        assertEquals(0, Insights.activeDays(days, today, 0))
        assertEquals(0, Insights.regularityPercent(days, today, 0))
    }

    @Test
    fun `l ecart au mois precedent est nul sans mois precedent`() {
        val stats = HistoryStats(listOf(day("2026-12-01", 5_000)), LocalDate.parse("2026-12-22"))
        assertNull(Insights.monthOverMonth(stats, YearMonth.parse("2026-12")))
    }

    @Test
    fun `l ecart au mois precedent se calcule sur les totaux`() {
        val stats = HistoryStats(
            listOf(
                day("2026-11-10", 10_000),
                day("2026-11-11", 10_000),
                day("2026-12-10", 30_000),
            ),
            LocalDate.parse("2026-12-22"),
        )
        assertEquals(50, Insights.monthOverMonth(stats, YearMonth.parse("2026-12")))
    }

    @Test
    fun `l anciennete du suivi couvre la premiere et la derniere mesure`() {
        assertNull(Insights.daysSinceFirst(emptyList()))
        assertEquals(1L, Insights.daysSinceFirst(listOf(day("2026-12-22", 100))))
        assertEquals(
            8L,
            Insights.daysSinceFirst(listOf(day("2026-12-15", 100), day("2026-12-22", 200))),
        )
    }

    @Test
    fun `le resume partage ne contient que des valeurs reelles`() {
        val text = Insights.dailySummaryText(
            date = LocalDate.parse("2026-12-22"),
            steps = 4_200,
            goal = 10_000,
            distanceKm = 3.02,
            streak = 3,
        )
        assertTrue(text.contains("Mardi 22 décembre 2026"))
        assertTrue(text.contains("4\u00A0200"))
        assertTrue(text.contains("encore 5\u00A0800"))
        assertTrue(text.contains("3,02 km"))
        assertTrue(text.contains("Série en cours : 3 jours"))
        assertTrue(text.contains("sans compte ni GPS"))
    }

    @Test
    fun `le resume partage signale l objectif atteint`() {
        val text = Insights.dailySummaryText(
            date = LocalDate.parse("2026-12-22"),
            steps = 12_000,
            goal = 10_000,
            distanceKm = 8.6,
            streak = 1,
        )
        assertTrue(text.contains("objectif atteint"))
        assertTrue(text.contains("120 %"))
        assertTrue(text.contains("Aucune série en cours"))
    }
}

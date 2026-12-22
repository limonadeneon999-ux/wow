package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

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

    private fun day(
        date: String,
        steps: Long,
        goal: Int = 10_000,
    ) = DaySteps(LocalDate.parse(date), steps, goal, activeMillis = steps * 400)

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
        val days =
            listOf(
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
        val stats =
            HistoryStats(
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
        assertEquals(
            5_000L,
            Insights.medianSteps(
                listOf(day("2026-12-19", 9_000), day("2026-12-20", 1_000), day("2026-12-21", 5_000)),
            ),
        )
        assertEquals(
            5_000L,
            Insights.medianSteps(
                listOf(day("2026-12-19", 8_000), day("2026-12-20", 2_000)),
            ),
        )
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
        val profile =
            Insights.weekdayProfile(
                listOf(
                    // lundi
                    day("2026-12-21", 10_000),
                    // lundi précédent
                    day("2026-12-14", 6_000),
                    // mardi (aujourd'hui)
                    day("2026-12-22", 3_000),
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
        val days =
            listOf(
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
        val days =
            listOf(
                day("2026-12-22", 5_000),
                day("2026-12-21", 5_000),
                day("2026-12-20", 0),
                day("2026-12-15", 0),
                // hors fenêtre de 7 jours
                day("2026-12-10", 5_000),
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
        val stats =
            HistoryStats(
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
        val text =
            Insights.dailySummaryText(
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
        val text =
            Insights.dailySummaryText(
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

    @Test
    fun `la synthese des sept jours ne compte que la fenetre`() {
        val today = LocalDate.parse("2026-12-22")
        assertNull(Insights.weekSummary(emptyList(), today))
        val text =
            Insights.weekSummary(
                listOf(
                    day("2026-12-22", 4_000),
                    day("2026-12-21", 6_000),
                    // hors fenêtre
                    day("2026-12-10", 20_000),
                ),
                today,
            )
        assertNotNull(text)
        assertTrue(text!!.contains("2 jours mesurés"))
        assertTrue(text.contains("10\u00A0000 pas au total"))
        assertTrue(text.contains("5\u00A0000 par jour"))
        assertTrue(text.contains("Meilleure journée"))
        assertFalse(text.contains("20\u00A0000"))
    }

    @Test
    fun `la meilleure semaine glissante donne ses bornes`() {
        val days =
            listOf(
                day("2026-12-01", 1_000),
                day("2026-12-02", 1_000),
                day("2026-12-03", 1_000),
                day("2026-12-04", 5_000),
                day("2026-12-05", 5_000),
                day("2026-12-06", 5_000),
                day("2026-12-07", 5_000),
                day("2026-12-08", 5_000),
            )
        assertNull(Insights.bestWeekRange(emptyList()))
        val range = Insights.bestWeekRange(days)!!
        assertEquals(LocalDate.parse("2026-12-02"), range.start)
        assertEquals(LocalDate.parse("2026-12-08"), range.endInclusive)
        // Aucune journée mesurée : pas de semaine inventée.
        assertNull(Insights.bestWeekRange(listOf(day("2026-12-01", 0))))
    }

    @Test
    fun `les tranches d objectif classent chaque journee mesuree`() {
        val days =
            listOf(
                // 20 % → tranche 1
                day("2026-12-01", 2_000),
                // 35 % → tranche 2
                day("2026-12-02", 3_500),
                // 80 % → tranche 3
                day("2026-12-03", 8_000),
                // 120 % → tranche 4
                day("2026-12-04", 12_000),
                // ignoré
                day("2026-12-05", 0),
            )
        assertEquals(listOf(1, 1, 1, 1), Insights.goalBands(days, 10_000))
        assertEquals(listOf(0, 0, 0, 0), Insights.goalBands(days, 0))
    }

    @Test
    fun `la projection du mois exige sept journees mesurees`() {
        val today = LocalDate.parse("2026-12-10")
        val sixDays = (1..6).map { day("2026-12-0$it", 4_000) }
        val stats6 = HistoryStats(sixDays, today)
        assertNull(Insights.monthProjection(stats6, YearMonth.parse("2026-12"), today))

        val sevenDays = sixDays + day("2026-12-07", 4_000)
        val stats7 = HistoryStats(sevenDays, today)
        val projection = Insights.monthProjection(stats7, YearMonth.parse("2026-12"), today)
        assertEquals(4_000L * 10, projection)
    }

    @Test
    fun `le jour le plus actif et la variabilite sortent des mesures`() {
        val today = LocalDate.parse("2026-12-22") // mardi
        assertNull(Insights.mostActiveWeekday(emptyList(), today))
        assertNull(Insights.stepVariability(emptyList()))
        assertNull(Insights.stepVariability(listOf(day("2026-12-21", 5_000))))

        val days =
            listOf(
                // lundi
                day("2026-12-21", 10_000),
                // mardi
                day("2026-12-22", 2_000),
            )
        assertEquals(
            java.time.DayOfWeek.MONDAY,
            Insights.mostActiveWeekday(days, today)?.dayOfWeek,
        )
        // Écart-type d'échantillon de 10 000 et 2 000 : 5 657 arrondi.
        assertEquals(5_657L, Insights.stepVariability(days))
    }

    @Test
    fun `la semaine commence le lundi et s arrete aujourd hui`() {
        val today = LocalDate.parse("2026-12-24") // jeudi
        val days =
            listOf(
                // lundi
                day("2026-12-21", 1_000),
                day("2026-12-23", 2_000),
                day("2026-12-24", 500),
                // dimanche précédent
                day("2026-12-20", 9_000),
                // futur
                day("2026-12-25", 9_000),
            )
        assertEquals(3_500L, Insights.weeklyProgress(days, today))
        assertEquals(0L, Insights.weeklyProgress(emptyList(), today))
        assertEquals(7, Insights.weeklyPercent(3_500, 50_000))
        assertEquals(120, Insights.weeklyPercent(60_000, 50_000))
        assertEquals(0, Insights.weeklyPercent(1_000, 0))
    }

    @Test
    fun `les records du mois ne comptent que les progressions reelles`() {
        val days =
            listOf(
                day("2026-11-30", 9_000),
                // pas un record (9000 déjà fait)
                day("2026-12-01", 5_000),
                // record
                day("2026-12-02", 12_000),
                // égalité : pas un nouveau record
                day("2026-12-03", 12_000),
                // record
                day("2026-12-04", 15_000),
                // ignoré
                day("2026-12-05", 0),
            )
        assertEquals(2, Insights.newRecordsIn(days, YearMonth.parse("2026-12")))
        assertEquals(1, Insights.newRecordsIn(days, YearMonth.parse("2026-11")))
        assertEquals(0, Insights.newRecordsIn(emptyList(), YearMonth.parse("2026-12")))
    }

    // --- Écarts par jour, tendances et repères de période ---

    @Test
    fun `les ecarts par jour de semaine sont relatifs a la moyenne mesuree`() {
        val today = LocalDate.parse("2026-12-20") // dimanche
        val days =
            (0..13).map { offset ->
                val date = today.minusDays(offset.toLong())
                day(date.toString(), if (date.dayOfWeek == DayOfWeek.SATURDAY) 20_000 else 10_000)
            }
        val deltas = Insights.weekdayDeltas(days, today)
        val saturday = deltas.first { it.dayOfWeek == DayOfWeek.SATURDAY }
        assertTrue("samedi doit ressortir au-dessus", saturday.percent > 40)
        assertTrue(deltas.filter { it.dayOfWeek != DayOfWeek.SATURDAY }.all { it.percent <= 0 })
        assertEquals(7, deltas.size)
        assertTrue(Insights.weekdayDeltas(emptyList(), today).isEmpty())
    }

    @Test
    fun `moyenne mobile et mediane sur sept jours reelles`() {
        val today = LocalDate.parse("2026-12-20")
        val days =
            listOf(
                day("2026-12-14", 10_000),
                // journée non mesurée : ignorée
                day("2026-12-15", 0),
                day("2026-12-16", 20_000),
                day("2026-12-20", 30_000),
            )
        assertEquals(20_000L, Insights.movingAverage7(days, today))
        assertEquals(20_000L, Insights.rollingMedian7(days, today))
        assertNull(Insights.movingAverage7(days, LocalDate.parse("2026-11-01")))
        assertNull(Insights.rollingMedian7(emptyList(), today))
    }

    @Test
    fun `la tendance sept jours compare deux fenetres`() {
        val today = LocalDate.parse("2026-12-20")
        val days =
            (0..13).map { offset ->
                val date = today.minusDays(offset.toLong())
                day(date.toString(), if (offset < 7) 12_000 else 8_000)
            }
        assertEquals(50, Insights.trend7(days, today))
        assertNull(Insights.trend7(days.take(3), today))
    }

    @Test
    fun `meilleur mois et meilleur trimestre`() {
        val days =
            listOf(
                day("2026-01-10", 5_000),
                day("2026-02-10", 5_000),
                // T1 : 15 000
                day("2026-03-10", 5_000),
                day("2026-10-10", 9_000),
                day("2026-11-10", 9_000),
                // T4 : 30 000, meilleur mois
                day("2026-12-10", 12_000),
                // nouveau T1, ne doit pas fusionner avec 2026
                day("2027-01-05", 1_000),
            )
        val stats = HistoryStats(days, LocalDate.parse("2027-01-06"))
        assertEquals(YearMonth.parse("2026-12"), Insights.bestMonthMonth(stats))
        val quarter = Insights.bestQuarter(days)!!
        assertEquals(YearMonth.parse("2026-10"), quarter.firstMonth)
        assertEquals(30_000L, quarter.totalSteps)
        assertNull(Insights.bestQuarter(emptyList()))
    }

    @Test
    fun `comparaison avec l annee precedente`() {
        val days =
            listOf(
                day("2025-12-10", 10_000),
                day("2026-12-10", 12_000),
            )
        val stats = HistoryStats(days, LocalDate.parse("2026-12-22"))
        assertEquals(20, Insights.yearOverYear(stats, YearMonth.parse("2026-12")))
        assertNull(Insights.yearOverYear(stats, YearMonth.parse("2024-12")))
    }

    @Test
    fun `jour le moins actif et frequence d atteinte`() {
        val today = LocalDate.parse("2026-12-20")
        val days =
            listOf(
                // lundi
                day("2026-12-14", 12_000),
                // mardi, le plus faible
                day("2026-12-15", 3_000),
                // mercredi
                day("2026-12-16", 11_000),
            )
        assertEquals(DayOfWeek.TUESDAY, Insights.leastActiveWeekday(days, today)?.dayOfWeek)
        assertNull(Insights.leastActiveWeekday(emptyList(), today))
        assertEquals(66, Insights.goalHitRate(days, today, 10_000))
        assertEquals(0, Insights.goalHitRate(days, today, 0))
        assertEquals(0, Insights.goalHitRate(emptyList(), today, 10_000))
    }

    @Test
    fun `les jours sous l objectif se comptent depuis aujourd hui ou hier`() {
        val today = LocalDate.parse("2026-12-22")
        val days =
            listOf(
                day("2026-12-19", 9_000),
                day("2026-12-20", 4_000),
                day("2026-12-21", 2_000),
            )
        // Aujourd'hui (22) non mesuré : la série part d'hier (21).
        assertEquals(3, Insights.daysBelowGoalStreak(days, today, 10_000))
        // Une journée au-dessus de l'objectif coupe la série.
        val mixed = listOf(day("2026-12-20", 12_000), day("2026-12-21", 2_000))
        assertEquals(1, Insights.daysBelowGoalStreak(mixed, today, 10_000))
        // Aucune donnée : zéro, jamais une valeur inventée.
        assertEquals(0, Insights.daysBelowGoalStreak(emptyList(), today, 10_000))
    }

    @Test
    fun `la meilleure serie d objectifs ignore les trous de calendrier`() {
        val days =
            listOf(
                day("2026-12-10", 11_000),
                day("2026-12-11", 12_000),
                day("2026-12-12", 10_000),
                day("2026-12-14", 15_000),
                day("2026-12-15", 15_000),
                day("2026-12-18", 10_000),
            )
        assertEquals(3, Insights.bestGoalStreak(days, 10_000))
        assertEquals(0, Insights.bestGoalStreak(days, 0))
    }

    @Test
    fun `les records par mois suivent l ordre chronologique`() {
        val days =
            listOf(
                day("2025-12-31", 5_000),
                day("2026-01-10", 7_000),
                day("2026-02-05", 9_000),
                day("2026-02-20", 9_000),
            )
        val byMonth = Insights.recordsByMonth(days)
        assertEquals(1, byMonth[YearMonth.of(2026, 1)])
        assertEquals(1, byMonth[YearMonth.of(2026, 2)])
        assertNull(byMonth[YearMonth.of(2025, 12)])
    }
}

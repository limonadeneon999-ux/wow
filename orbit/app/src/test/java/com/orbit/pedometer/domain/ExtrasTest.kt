package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.GeoPoint
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {

    private val day = LocalDate.of(2026, 12, 22)
    private fun steps(date: LocalDate, value: Long, goal: Int = 8_000) =
        DaySteps(date = date, steps = value, goal = goal, activeMillis = 0L)

    // 165 — zoom semaine
    @Test
    fun `le zoom hebdomadaire va du lundi au dimanche`() {
        assertEquals(LocalDate.of(2026, 12, 21), WeekWindow.start(day))
        assertEquals(LocalDate.of(2026, 12, 27), WeekWindow.end(day))
        assertEquals(7, WeekWindow.days(day).size)
        assertTrue(WeekWindow.contains(day, LocalDate.of(2026, 12, 27)))
        assertFalse(WeekWindow.contains(day, LocalDate.of(2026, 12, 28)))
    }

    // 166 — comparaison de deux journées
    @Test
    fun `comparer deux journees ne porte pas de jugement`() {
        val comparison = DayComparison(steps(day, 10_000), steps(day.minusDays(1), 8_000))
        assertTrue(comparison.bothMeasured)
        assertEquals(2_000L, comparison.stepsDelta)
        assertEquals(25, comparison.percentChange)
        val sentence = comparison.sentence()
        assertTrue(sentence.contains(Fr.number(2_000L)))
        assertFalse(sentence.contains("mieux"))
        assertFalse(sentence.contains("pire"))
    }

    @Test
    fun `comparer une journee sans donnee est refuse proprement`() {
        val comparison = DayComparison(steps(day, 5_000), null)
        assertFalse(comparison.bothMeasured)
        assertNull(comparison.stepsDelta)
        assertNull(comparison.percentChange)
        assertEquals("Deux journées mesurées sont nécessaires pour comparer.", comparison.sentence())
    }

    @Test
    fun `la comparaison a zero pas evite la division par zero`() {
        val comparison = DayComparison(steps(day, 500), steps(day.minusDays(1), 0))
        assertNull(comparison.percentChange)
        assertNotNull(comparison.stepsDelta)
    }

    // 167 — palier 10 000
    @Test
    fun `le palier de dix mille pas se declenche une seule fois`() {
        assertTrue(MilestoneBadge.crossed(9_999, 10_000))
        assertFalse(MilestoneBadge.crossed(10_000, 10_500))
        assertFalse(MilestoneBadge.crossed(12_000, 9_000))
        assertTrue(MilestoneBadge.title(10_200).contains(Fr.number(10_000L)))
        assertTrue(MilestoneBadge.title(9_000).contains(Fr.number(1_000L)))
    }

    // 168 — réussites par mois
    @Test
    fun `les reussites se repartissent par mois reel`() {
        val unlocks = mapOf(
            "first_day" to LocalDate.of(2026, 11, 3).toEpochDay(),
            "streak_7" to LocalDate.of(2026, 11, 20).toEpochDay(),
            "goal_hit" to LocalDate.of(2026, 12, 1).toEpochDay(),
        )
        val distribution = AchievementsByMonth.distribution(unlocks)
        assertEquals(2, distribution.size)
        val november = distribution.first { it.month == YearMonth.of(2026, 11) }
        assertEquals(2, november.count)
        assertEquals(2, AchievementsByMonth.best(distribution)?.count)
    }

    // 172 — TalkBack sur les graphiques
    @Test
    fun `les graphiques ont une description parle`() {
        val points = listOf(
            com.orbit.pedometer.domain.DayPoint(day.minusDays(1), 4_000, 8_000, true),
            com.orbit.pedometer.domain.DayPoint(day, 9_000, 8_000, true),
        )
        val week = ChartA11y.week(points, goal = 8_000)
        assertTrue(week.contains(Fr.number(9_000L)))
        assertTrue(week.contains("objectif"))
        assertTrue(ChartA11y.area(points).contains("hausse"))
        assertTrue(ChartA11y.donut(listOf("Aujourd'hui" to 3f, "Hier" to 1f), "30 jours").contains("75 pour cent"))
        assertTrue(ChartA11y.heatmap(10, 4).contains("10"))
        assertTrue(ChartA11y.calendar(YearMonth.of(2026, 12), 12, 5).lowercase().contains("décembre"))
        assertFalse(ChartA11y.week(emptyList(), 8_000).contains("pas"))
    }

    // 254, 255, 256 — auto-marche
    @Test
    fun `la detection de marche demande une cadence soutenue`() {
        assertFalse(AutoWalk.shouldStart(120.0, 10_000L))
        assertTrue(AutoWalk.shouldStart(120.0, 60_000L))
        assertFalse(AutoWalk.shouldStart(40.0, 120_000L))
        assertFalse(AutoWalk.shouldPause(10_000L))
        assertTrue(AutoWalk.shouldPause(45_000L))
        assertTrue(AutoWalk.shouldResume(85.0, 60_000L))
        assertFalse(AutoWalk.shouldResume(85.0, 200_000L))
    }

    // 263 — cadence
    @Test
    fun `la cadence vaut les pas par minute reels`() {
        assertEquals(120, WalkCadence.spm(3_600, 1_800_000L))
        assertEquals(0, WalkCadence.spm(3_600, 5_000L))
        assertTrue(WalkCadence.label(3_600, 1_800_000L).contains("120"))
        assertTrue(WalkCadence.label(10, 1_000L).contains("indisponible"))
    }

    // 264 — alerte longue
    @Test
    fun `l alerte de marche longue est optionnelle et unique`() {
        assertTrue(LongWalkAlert.shouldAlert(130 * 60_000L, alreadyAlerted = false, enabled = true))
        assertFalse(LongWalkAlert.shouldAlert(130 * 60_000L, alreadyAlerted = true, enabled = true))
        assertFalse(LongWalkAlert.shouldAlert(130 * 60_000L, alreadyAlerted = false, enabled = false))
        assertFalse(LongWalkAlert.shouldAlert(20 * 60_000L, alreadyAlerted = false, enabled = true))
        assertTrue(LongWalkAlert.message(130).contains("130"))
    }

    // 265 — GPS économie
    @Test
    fun `le mode economie espace les releves GPS`() {
        assertEquals(1_000L, GpsSampling.intervalMillis(false))
        assertEquals(6_000L, GpsSampling.intervalMillis(true))
        assertEquals(1f, GpsSampling.minDistanceMeters(false))
        assertEquals(6f, GpsSampling.minDistanceMeters(true))
        assertTrue(GpsSampling.useEconomyMode(61 * 60_000L, batteryPercent = 80))
        assertTrue(GpsSampling.useEconomyMode(0L, batteryPercent = 10))
        assertFalse(GpsSampling.useEconomyMode(10 * 60_000L, batteryPercent = 80))
    }

    // 266 — réconciliation des capteurs
    @Test
    fun `le controle croise signale un ecart important sans additionner`() {
        assertNull(SensorReconciliation.divergencePercent(0, 100))
        assertNull(SensorReconciliation.note(1_000, 980))
        assertEquals(50, SensorReconciliation.divergencePercent(1_000, 1_500))
        assertNotNull(SensorReconciliation.note(1_000, 1_500))
    }

    // 273 — refus de permission en boucle
    @Test
    fun `un refus unique explique, deux refus ouvrent les reglages`() {
        assertEquals(PermissionEscalation.Action.ASK, PermissionEscalation.action(0))
        assertEquals(PermissionEscalation.Action.EXPLAIN, PermissionEscalation.action(1))
        assertEquals(PermissionEscalation.Action.OPEN_SETTINGS, PermissionEscalation.action(2))
        assertTrue(PermissionEscalation.message(PermissionEscalation.Action.OPEN_SETTINGS).contains("réglages"))
    }

    // 238 — bannière de version
    @Test
    fun `la banniere de version ne revient pas quand elle est fermee`() {
        assertTrue(VersionGate.isNewer("1.9.11", "1.9.9"))
        assertFalse(VersionGate.isNewer("1.9.11", "1.9.11"))
        assertFalse(VersionGate.isNewer("1.9.11", null))
        assertFalse(VersionGate.isNewer(null, "1.9.9"))
        assertTrue(VersionGate.banner("1.9.11").contains("1.9.11"))
    }

    // 236 — mode démonstration
    @Test
    fun `le mode demonstration est interdit en production`() {
        assertFalse(DemoMode.allowed(debugBuild = false))
        assertTrue(DemoMode.allowed(debugBuild = true))
        assertTrue(DemoMode.label().contains("fictives"))
        assertTrue(DemoMode.isFictional())
    }

    // 259 — mini-carte
    @Test
    fun `la mini-carte normalise le trace dans la boite`() {
        val route = listOf(GeoPoint(45.50, -73.60), GeoPoint(45.52, -73.58))
        val path = WalkMiniMap.path(route)
        assertEquals(2, path.size)
        assertTrue(path.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(WalkMiniMap.path(listOf(GeoPoint(45.5, -73.6))).isEmpty())
    }
}

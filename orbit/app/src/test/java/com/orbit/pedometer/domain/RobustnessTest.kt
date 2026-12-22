package com.orbit.pedometer.domain

import com.orbit.pedometer.data.prefs.ThemeMode
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Cas limites réels : dates, fuseau, foulée, préférences et volumétrie. */
class RobustnessTest {
    private fun day(
        date: String,
        steps: Long,
    ) = DaySteps(LocalDate.parse(date), steps, 10_000, 0L)

    @Test
    fun `le 29 fevrier est traite selon l annee`() {
        assertTrue(YearMonth.of(2024, 2).lengthOfMonth() == 29)
        assertEquals(28, YearMonth.of(2026, 2).lengthOfMonth())
        val leap = LocalDate.parse("2024-02-29")
        assertEquals(YearMonth.of(2024, 2), YearMonth.from(leap))
        assertEquals(LocalDate.parse("2024-03-01"), leap.plusDays(1))
        assertEquals(1, Insights.newRecordsIn(listOf(day("2024-02-29", 5_000)), YearMonth.of(2024, 2)))
    }

    @Test
    fun `le changement d heure ne cree ni ne perd de journee`() {
        val zone = ZoneId.of("America/Toronto")
        val springForward = LocalDate.parse("2026-03-08")
        val fallBack = LocalDate.parse("2026-11-01")
        val springHours =
            (
                springForward.plusDays(1).atStartOfDay(zone).toInstant().epochSecond -
                    springForward.atStartOfDay(zone).toInstant().epochSecond
            ) / 3600
        val fallHours =
            (
                fallBack.plusDays(1).atStartOfDay(zone).toInstant().epochSecond -
                    fallBack.atStartOfDay(zone).toInstant().epochSecond
            ) / 3600
        assertEquals(23L, springHours)
        assertEquals(25L, fallHours)
        assertEquals(LocalDate.parse("2026-03-09"), springForward.plusDays(1))
        assertEquals(LocalDate.parse("2026-11-02"), fallBack.plusDays(1))
    }

    @Test
    fun `une semaine a cheval sur deux mois additionne les deux mois`() {
        val today = LocalDate.parse("2026-03-02") // lundi
        val days =
            listOf(
                day("2026-02-26", 4_000),
                day("2026-02-27", 6_000),
                day("2026-03-02", 5_000),
            )
        assertEquals(5_000L, Insights.weeklyProgress(days, today))
        assertEquals(10_000L, Insights.weeklyProgress(days, LocalDate.parse("2026-02-27")))
    }

    @Test
    fun `la foulee reste dans ses bornes`() {
        assertEquals(Distance.MIN_STRIDE_METERS, Distance.sanitizeStride(0.1), 0.0001)
        assertEquals(Distance.MAX_STRIDE_METERS, Distance.sanitizeStride(5.0), 0.0001)
        assertEquals(Distance.DEFAULT_STRIDE_METERS, Distance.sanitizeStride(Double.NaN), 0.0001)
        assertEquals(0.40, Distance.sanitizeStride(0.40), 0.0001)
        assertEquals(1.20, Distance.sanitizeStride(1.20), 0.0001)
        assertEquals(0.0, Distance.kilometers(0, 0.75), 0.0001)
        assertEquals(1.5, Distance.kilometers(2_000, 0.75), 0.0001)
        assertEquals(2_000L, Distance.stepsForKilometers(1.5, 0.75))
    }

    @Test
    fun `des preferences corrompues retombent sur des valeurs sures`() {
        assertEquals(UserSettings.MIN_GOAL, UserSettings.sanitizeGoal(Int.MIN_VALUE))
        assertEquals(UserSettings.MAX_GOAL, UserSettings.sanitizeGoal(Int.MAX_VALUE))
        assertEquals(UserSettings.MIN_WEEKLY_GOAL, UserSettings.sanitizeWeeklyGoal(-1))
        assertEquals(UserSettings.DEFAULT_DAILY_GOAL, UserSettings().dailyGoal)
        assertEquals(ThemeMode.DARK, UserSettings().theme)
        assertEquals(false, UserSettings().highContrast)
        assertEquals(false, UserSettings().dynamicColor)
        assertEquals(false, UserSettings().trackingPaused)
    }

    @Test
    fun `l anneau supporte zero et un million de pas`() {
        assertEquals(0, Insights.goalPercent(0, 8_000))
        assertEquals(12_500, Insights.goalPercent(1_000_000, 8_000))
        assertEquals(0L, Insights.remainingToGoal(1_000_000, 8_000))
        assertEquals(8_000L, Insights.remainingToGoal(0, 8_000))
        assertEquals(0, Insights.goalPercent(5_000, 0))
        assertEquals(4, Insights.level(1_000_000, 8_000))
    }

    @Test
    fun `dix mille journees restent rapides`() {
        val start = LocalDate.parse("1997-01-01")
        val days =
            (0 until 10_000).map { offset ->
                DaySteps(start.plusDays(offset.toLong()), (offset * 37 % 20_000).toLong(), 10_000, 0L)
            }
        val today = start.plusDays(9_999)
        val started = System.nanoTime()
        val stats = HistoryStats(days, today)
        Insights.topDays(days, 5)
        Insights.weekdayProfile(days, today)
        Insights.newRecordsIn(days, YearMonth.from(today))
        Insights.monthSummary(stats, YearMonth.from(today))
        Insights.constancy(days, today)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        println("agrégats sur 10 000 journées : $elapsedMs ms")
        assertTrue("agrégats trop lents : $elapsedMs ms", elapsedMs < 400)
        assertEquals(10_000, stats.days.size)
        assertNull(Insights.movingAverage7(emptyList(), today))
    }
}

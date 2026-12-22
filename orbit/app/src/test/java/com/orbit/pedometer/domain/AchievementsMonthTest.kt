package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AchievementsMonthTest {
    @Test
    fun `les reussites sont regroupees par mois calendaire`() {
        val january = LocalDate.of(2026, 1, 10).toEpochDay()
        val march = LocalDate.of(2026, 3, 2).toEpochDay()
        val months = Achievements.byMonth(listOf(january, january + 5, march))

        assertEquals(mapOf(YearMonth.of(2026, 1) to 2, YearMonth.of(2026, 3) to 1), months)
        assertEquals(listOf(YearMonth.of(2026, 1), YearMonth.of(2026, 3)), months.keys.toList())
    }

    @Test
    fun `aucune reussite donne une carte vide et pas une erreur`() {
        assertTrue(Achievements.byMonth(emptyList()).isEmpty())
    }

    @Test
    fun `le dernier jour du mois ne deborde pas sur le suivant`() {
        val months =
            Achievements.byMonth(
                listOf(
                    LocalDate.of(2026, 2, 28).toEpochDay(),
                    LocalDate.of(2026, 3, 1).toEpochDay(),
                ),
            )
        assertEquals(1, months[YearMonth.of(2026, 2)])
        assertEquals(1, months[YearMonth.of(2026, 3)])
    }
}

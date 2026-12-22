package com.orbit.pedometer.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateSearchTest {

    private val today = LocalDate.of(2026, 12, 22)

    @Test
    fun `les formats iso et canadiens sont acceptes`() {
        val expected = LocalDate.of(2026, 12, 20)
        assertEquals(expected, DateSearch.parse("2026-12-20", today))
        assertEquals(expected, DateSearch.parse("20/12/2026", today))
        assertEquals(expected, DateSearch.parse("20-12-2026", today))
        assertEquals(expected, DateSearch.parse("20.12.2026", today))
        assertEquals(expected, DateSearch.parse("20261220", today))
        assertEquals(expected, DateSearch.parse("  20/12/2026  ", today))
    }

    @Test
    fun `une date future est refusee`() {
        assertNull(DateSearch.parse("2026-12-23", today))
        assertNull(DateSearch.parse("01/01/2030", today))
    }

    @Test
    fun `une date impossible est refusee`() {
        assertNull(DateSearch.parse("31/02/2026", today))
        assertNull(DateSearch.parse("2026-13-01", today))
        assertNull(DateSearch.parse("2026-00-10", today))
    }

    @Test
    fun `une saisie vide ou illisible renvoie null`() {
        assertNull(DateSearch.parse("", today))
        assertNull(DateSearch.parse("   ", today))
        assertNull(DateSearch.parse("hier", today))
        assertNull(DateSearch.parse("20/12", today))
        assertNull(DateSearch.parse("2026-1", today))
    }

    @Test
    fun `les dates anterieures a 1970 sont refusees`() {
        assertNull(DateSearch.parse("1969-12-31", today))
        assertEquals(LocalDate.of(1970, 1, 1), DateSearch.parse("01/01/1970", today))
    }

    @Test
    fun `aujourd hui est accepte`() {
        assertEquals(today, DateSearch.parse("2026-12-22", today))
        assertEquals(today, DateSearch.parse("22/12/2026", today))
    }
}

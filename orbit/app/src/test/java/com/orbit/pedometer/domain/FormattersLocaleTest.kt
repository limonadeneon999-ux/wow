package com.orbit.pedometer.domain

import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Le formatage doit rester canadien-français même si le téléphone est réglé en
 * anglais, en allemand ou en arabe : aucun texte ne dépend de la locale
 * système, sinon les nombres et les mois changent sous les yeux de
 * l'utilisateur.
 */
class FormattersLocaleTest {

    private val original: Locale = Locale.getDefault()

    @Before
    fun setUp() = Locale.setDefault(Locale.US)

    @After
    fun tearDown() = Locale.setDefault(original)

    @Test
    fun `les nombres gardent l espace insecable et la virgule`() {
        assertEquals("1\u00A0234", Fr.number(1_234))
        assertEquals("9\u00A0876\u00A0543", Fr.number(9_876_543L))
        assertEquals("7,60 km", Fr.kilometers(7.6))
        assertEquals("0,76", Fr.decimal(0.76, 2))
        assertEquals("12,4 k", Fr.compactNumber(12_400))
    }

    @Test
    fun `les dates restent en francais`() {
        val date = LocalDate.of(2026, 3, 15)
        assertEquals("Dimanche 15 mars 2026", Fr.longDate(date))
        assertEquals("Mars 2026", Fr.monthYear(java.time.YearMonth.from(date)))
        assertEquals("Dimanche", Fr.weekday(date))
        assertEquals("D", Fr.weekdayInitial(date))
    }

    @Test
    fun `les pourcentages signes utilisent le signe moins typographique`() {
        assertEquals("+12\u00A0%", Fr.signedPercent(12))
        assertEquals("\u22128\u00A0%", Fr.signedPercent(-8))
        assertEquals("0\u00A0%", Fr.signedPercent(0))
        assertEquals("—", Fr.signedPercent(null))
    }
}

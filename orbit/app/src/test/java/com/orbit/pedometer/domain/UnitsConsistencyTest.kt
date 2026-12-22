package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Les pas sont toujours entiers, les distances toujours en km sur les écrans et
 * en mètres quand c'est plus lisible. Aucun séparateur décimal anglais.
 */
class UnitsConsistencyTest {

    private val NBSP = "\u00A0"

    @Test
    fun `les pas s affichent sans decimale`() {
        assertEquals("1${NBSP}234", Fr.number(1_234L))
        assertEquals("0", Fr.number(0L))
        assertEquals("12${NBSP}345", Fr.number(12_345L))
        listOf(0L, 7L, 999L, 1_000L, 10_000L, 45_000L).forEach { steps ->
            assertFalse("décimale sur $steps", Fr.number(steps).contains(","))
            assertFalse("point décimal sur $steps", Fr.number(steps).contains("."))
        }
    }

    @Test
    fun `la distance courte bascule des metres aux kilometres`() {
        assertEquals("0 m", Fr.shortDistance(0.0))
        assertEquals("450 m", Fr.shortDistance(450.4))
        assertEquals("999 m", Fr.shortDistance(999.0))
        assertEquals("1,20 km", Fr.shortDistance(1_200.0))
        assertEquals("12,50 km", Fr.shortDistance(12_500.0))
        assertTrue(Fr.shortDistance(-3.0).endsWith("m"))
    }

    @Test
    fun `la duree d activite reste en minutes entieres`() {
        assertEquals("0 min", Fr.minutes(0))
        assertEquals("1 min", Fr.minutes(1))
        assertEquals("1 h 05", Fr.minutes(65))
        assertEquals("2 h", Fr.minutes(120))
    }

    @Test
    fun `l objectif et les pas utilisent le meme format de nombre`() {
        assertEquals("8${NBSP}000", Fr.number(8_000L))
        assertFalse(Fr.number(8_000).contains("8000"))
    }
}

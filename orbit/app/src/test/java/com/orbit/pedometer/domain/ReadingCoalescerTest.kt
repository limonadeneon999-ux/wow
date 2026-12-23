package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le regroupement décide quand une lecture de capteur est écrite. Trop
 * rarement : l'écran se fige. Trop souvent : une transaction par seconde et une
 * batterie qui fond. Ces tests fixent les deux bornes.
 */
class ReadingCoalescerTest {
    private val coalescer = ReadingCoalescer(maxIntervalMillis = 5_000, maxBatchSteps = 50)

    @Test
    fun `la premiere lecture est ecrite tout de suite`() {
        assertTrue(coalescer.onReading(0, 1_000))
    }

    @Test
    fun `un petit delta rapproche est differe`() {
        coalescer.onReading(0, 1_000)

        assertFalse(coalescer.onReading(3, 1_200))
        assertFalse(coalescer.onReading(4, 2_400))
    }

    @Test
    fun `un lot de cinquante pas force l ecriture`() {
        coalescer.onReading(0, 1_000)

        assertTrue(coalescer.onReading(50, 1_100))
    }

    @Test
    fun `cinq secondes suffisent meme sans gros lot`() {
        coalescer.onReading(0, 1_000)

        assertTrue(coalescer.onReading(2, 6_000))
    }

    @Test
    fun `l echeance est calculee depuis la derniere ecriture`() {
        coalescer.onReading(0, 1_000)
        coalescer.onReading(2, 3_000)

        assertFalse(coalescer.isDue(5_999))
        assertEquals(2_000L, coalescer.millisUntilDue(4_000))
        assertTrue(coalescer.isDue(6_000))
        assertEquals(0L, coalescer.millisUntilDue(9_000))
    }

    @Test
    fun `une remise a zero repart comme au demarrage`() {
        coalescer.onReading(0, 1_000)
        coalescer.onReading(10, 1_100)

        coalescer.reset()

        assertFalse(coalescer.isDue(60_000))
        assertTrue(coalescer.onReading(1, 60_000))
    }

    @Test
    fun `un delta negatif ne reduit jamais le lot en attente`() {
        coalescer.onReading(0, 1_000)
        coalescer.onReading(40, 1_100)

        assertTrue("40 pas en attente + delta négatif ignoré : le lot reste sous 50", !coalescer.onReading(-40, 1_200))
        assertTrue(coalescer.onReading(10, 1_300))
    }

    @Test
    fun `cent lectures en cent secondes donnent vingt ecritures au plus`() {
        var flushes = 0
        for (second in 0 until 100) {
            if (coalescer.onReading(2, 1_000 + second * 1_000L)) flushes++
        }

        assertTrue("écritures = $flushes", flushes <= 21)
        assertTrue("au moins une écriture par tranche de cinq secondes", flushes >= 19)
    }
}

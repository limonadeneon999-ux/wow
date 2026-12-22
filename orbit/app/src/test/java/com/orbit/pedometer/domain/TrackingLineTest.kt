package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ligne d'état du suivi : elle informe (fraîcheur de la mesure, pause) sans
 * jamais inventer de pas ni culpabiliser.
 */
class TrackingLineTest {

    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private val hour = 3_600_000L

    @Test
    fun `sans mesure recente et sans pause rien n est affiche`() {
        assertNull(Fr.trackingLine(paused = false, pausedAtMillis = 0L, lastReadingAtMillis = null, nowMillis = now))
        assertNull(Fr.trackingLine(paused = false, pausedAtMillis = 0L, lastReadingAtMillis = now - minute / 2, nowMillis = now))
    }

    @Test
    fun `la fraicheur s exprime en minutes puis en heures`() {
        assertEquals("Dernière mesure : il y a 2 min", Fr.trackingLine(false, 0L, now - 2 * minute, now))
        assertEquals("Dernière mesure : il y a 3 h", Fr.trackingLine(false, 0L, now - 3 * hour, now))
        assertEquals("Dernière mesure : il y a 2 j", Fr.trackingLine(false, 0L, now - 49 * hour, now))
    }

    @Test
    fun `une pause prolongee est annoncee avec sa duree`() {
        assertEquals("Suivi en pause", Fr.trackingLine(true, 0L, null, now))
        assertEquals(
            "Suivi en pause depuis moins d'une heure",
            Fr.trackingLine(true, now - 10 * minute, null, now),
        )
        assertEquals("Suivi en pause depuis 5 h", Fr.trackingLine(true, now - 5 * hour, null, now))
        assertEquals("Suivi en pause depuis 3 j", Fr.trackingLine(true, now - 72 * hour, null, now))
    }

    @Test
    fun `une horloge qui recule ne produit pas de duree negative`() {
        val line = Fr.trackingLine(true, now + hour, null, now)!!
        assertTrue(line == "Suivi en pause")
    }

    @Test
    fun `la fraicheur ne remplace jamais le compteur de pas`() {
        val line = Fr.trackingLine(false, 0L, now - 5 * minute, now)!!
        assertTrue(line.startsWith("Dernière mesure"))
        assertTrue(!line.contains("pas"))
    }
}

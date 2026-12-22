package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseWindowTest {

    private val now = 1_800_000_000_000L

    @Test
    fun `une pause dure une heure par defaut`() {
        assertEquals(now + 60 * 60_000L, PauseWindow.until(now))
    }

    @Test
    fun `la duree demandee est respectee`() {
        assertEquals(now + 15 * 60_000L, PauseWindow.until(now, minutes = 15))
    }

    @Test
    fun `une duree aberrante est bornee`() {
        assertEquals(now + 720 * 60_000L, PauseWindow.until(now, minutes = 100_000))
        assertEquals(now + 60_000L, PauseWindow.until(now, minutes = -5))
    }

    @Test
    fun `pas de reprise avant l echeance`() {
        assertFalse(PauseWindow.shouldResume(true, PauseWindow.until(now), now + 59 * 60_000L))
    }

    @Test
    fun `reprise a l echeance exacte et apres`() {
        val until = PauseWindow.until(now)
        assertTrue(PauseWindow.shouldResume(true, until, until))
        assertTrue(PauseWindow.shouldResume(true, until, until + 1L))
    }

    @Test
    fun `aucune reprise si le suivi n est pas en pause`() {
        assertFalse(PauseWindow.shouldResume(false, PauseWindow.until(now), now + 2 * 60 * 60_000L))
        assertFalse(PauseWindow.shouldResume(true, 0L, now))
    }
}

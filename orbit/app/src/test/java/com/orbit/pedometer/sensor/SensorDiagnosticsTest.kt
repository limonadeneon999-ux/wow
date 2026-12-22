package com.orbit.pedometer.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arbitrage des capteurs, refus de permission répété et journal de diagnostic. */
class SensorDiagnosticsTest {

    @Test
    fun `le compteur gagne quand les deux capteurs existent`() {
        val decision = SensorArbitration.decide(hasCounter = true, hasDetector = true)

        assertEquals(SensorArbitration.Source.COUNTER, decision.source)
        assertTrue(decision.trusted)
    }

    @Test
    fun `sans compteur le detecteur prend le relais`() {
        val decision = SensorArbitration.decide(hasCounter = false, hasDetector = true)

        assertEquals(SensorArbitration.Source.DETECTOR, decision.source)
        assertTrue(decision.trusted)
    }

    @Test
    fun `sans aucun capteur rien n est promis`() {
        val decision = SensorArbitration.decide(hasCounter = false, hasDetector = false)

        assertEquals(SensorArbitration.Source.NONE, decision.source)
        assertFalse(decision.trusted)
        assertTrue(decision.note.contains("Aucun capteur"))
    }



}

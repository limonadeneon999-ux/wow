package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CadenceDetectorTest {

    @Test
    fun `aucune cadence sans deux pas horodates`() {
        val detector = CadenceDetector()
        assertEquals(0.0, detector.cadence(1_000L), 0.01)
        detector.onSteps(100, 1_000L)
        assertEquals(0.0, detector.cadence(1_000L), 0.01)
    }

    @Test
    fun `la cadence suit les pas reels du compteur`() {
        val detector = CadenceDetector()
        var total = 0L
        // 60 pas en 30 s = 120 pas/min.
        for (index in 0 until 60) {
            total += 1
            detector.onSteps(total, 1_000L + index * 500L)
        }
        assertEquals(120.0, detector.cadence(30_500L), 2.0)
    }

    @Test
    fun `la fenetre glissante oublie les pas anciens`() {
        val detector = CadenceDetector(windowMillis = 20_000L)
        detector.onSteps(10, 0L)
        detector.onSteps(20, 5_000L)
        assertEquals(0.0, detector.cadence(60_000L), 0.01)
    }

    @Test
    fun `une remise a zero du capteur ne cree pas de cadence`() {
        val detector = CadenceDetector()
        detector.onSteps(5_000, 1_000L)
        assertEquals(0.0, detector.onSteps(10, 2_000L), 0.01)
    }

    @Test
    fun `la duree de mouvement part du premier pas reel`() {
        val detector = CadenceDetector()
        detector.onSteps(1, 1_000L) // référence du capteur, pas encore un pas
        detector.onSteps(2, 3_000L)
        assertEquals(2_000L, detector.movingForMillis(5_000L))
        detector.reset()
        assertEquals(0L, detector.movingForMillis(6_000L))
    }

    @Test
    fun `la detection automatique exige une cadence soutenue`() {
        val detector = CadenceDetector()
        var total = 0L
        var now = 0L
        var started = false
        while (now < 90_000L) {
            total += 2
            now += 1_000L
            val spm = detector.onSteps(total, now)
            if (AutoWalk.shouldStart(spm, detector.movingForMillis(now))) started = true
        }
        assertTrue(started)
    }
}

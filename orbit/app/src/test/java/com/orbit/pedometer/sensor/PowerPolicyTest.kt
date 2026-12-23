package com.orbit.pedometer.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Les règles de sobriété : elles décident seulement *quand* rafraîchir, jamais
 * combien de pas compter. Les tester ici garantit qu'un réglage « pour la
 * batterie » ne peut pas devenir un réglage qui perd des mises à jour.
 */
class PowerPolicyTest {
    @Test
    fun `aucun pas nouveau ne justifie une mise a jour`() {
        assertFalse(NotificationCadence.shouldUpdate(false, 10 * 60_000L, 900L, screenOn = true))
        assertFalse(NotificationCadence.shouldUpdate(false, 10 * 60_000L, 900L, screenOn = false))
    }

    @Test
    fun `ecran allume quinze secondes suffisent`() {
        assertFalse(NotificationCadence.shouldUpdate(true, 14_999L, 3L, screenOn = true))
        assertTrue(NotificationCadence.shouldUpdate(true, 15_000L, 3L, screenOn = true))
    }

    @Test
    fun `ecran eteint la notification attend une minute`() {
        assertFalse(NotificationCadence.shouldUpdate(true, 59_999L, 50L, screenOn = false))
        assertTrue(NotificationCadence.shouldUpdate(true, 60_000L, 50L, screenOn = false))
    }

    @Test
    fun `un gros bond de pas passe outre le delai, meme ecran eteint`() {
        assertTrue(NotificationCadence.shouldUpdate(true, 1_000L, 500L, screenOn = false))
        assertFalse(NotificationCadence.shouldUpdate(true, 1_000L, 499L, screenOn = false))
        assertTrue(NotificationCadence.shouldUpdate(true, 1_000L, 100L, screenOn = true))
    }

    @Test
    fun `le delai de reprise double puis plafonne`() {
        assertEquals(0L, SensorRetry.delayFor(0))
        assertEquals(30_000L, SensorRetry.delayFor(1))
        assertEquals(60_000L, SensorRetry.delayFor(2))
        assertEquals(120_000L, SensorRetry.delayFor(3))
        assertEquals(240_000L, SensorRetry.delayFor(4))
        assertEquals(300_000L, SensorRetry.delayFor(5))
        assertEquals(300_000L, SensorRetry.delayFor(99))
    }

    @Test
    fun `le regroupement ne s applique jamais quand l ecran est allume`() {
        assertEquals(0, SensorBatching.latencyFor(screenOn = true))
        assertEquals(SensorBatching.LATENCY_US, SensorBatching.latencyFor(screenOn = false))
    }

    @Test
    fun `le regroupement materiel reste dans une plage raisonnable`() {
        assertTrue("latence nulle : aucun gain", SensorBatching.LATENCY_US > 0)
        assertTrue("au-delà de trente secondes, l'affichage traîne", SensorBatching.LATENCY_US <= 30_000_000)
    }
}

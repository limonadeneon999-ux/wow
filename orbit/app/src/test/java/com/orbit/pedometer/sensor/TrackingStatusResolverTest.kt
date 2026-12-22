package com.orbit.pedometer.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

/** Décisions d'état du suivi, y compris permissions refusées et capteur absent. */
class TrackingStatusResolverTest {

    @Test
    fun `capteur absent prime sur tout`() {
        assertEquals(
            TrackingStatus.SENSOR_UNAVAILABLE,
            TrackingStatusResolver.resolve(hasSensor = false, hasPermission = true, paused = false),
        )
        assertEquals(
            TrackingStatus.SENSOR_UNAVAILABLE,
            TrackingStatusResolver.resolve(hasSensor = false, hasPermission = false, paused = true),
        )
    }

    @Test
    fun `permission refusee empeche le suivi`() {
        assertEquals(
            TrackingStatus.PERMISSION_REQUIRED,
            TrackingStatusResolver.resolve(hasSensor = true, hasPermission = false, paused = false),
        )
    }

    @Test
    fun `suivi suspendu par l utilisateur`() {
        assertEquals(
            TrackingStatus.PAUSED,
            TrackingStatusResolver.resolve(hasSensor = true, hasPermission = true, paused = true),
        )
    }

    @Test
    fun `suivi actif`() {
        assertEquals(
            TrackingStatus.ACTIVE,
            TrackingStatusResolver.resolve(hasSensor = true, hasPermission = true, paused = false),
        )
    }
}

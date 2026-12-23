package com.orbit.pedometer.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRefreshPolicyTest {
    @Test
    fun `ecran eteint aucune diffusion non forcee`() {
        assertFalse(WidgetRefreshPolicy.shouldBroadcast(force = false, screenOn = false, elapsedSinceLastMillis = 10 * 60_000L))
    }

    @Test
    fun `ecran allume une diffusion par minute`() {
        assertFalse(WidgetRefreshPolicy.shouldBroadcast(force = false, screenOn = true, elapsedSinceLastMillis = 59_999L))
        assertTrue(WidgetRefreshPolicy.shouldBroadcast(force = false, screenOn = true, elapsedSinceLastMillis = 60_000L))
    }

    @Test
    fun `une demande forcee passe toujours, meme ecran eteint`() {
        assertTrue(WidgetRefreshPolicy.shouldBroadcast(force = true, screenOn = false, elapsedSinceLastMillis = 0L))
    }
}

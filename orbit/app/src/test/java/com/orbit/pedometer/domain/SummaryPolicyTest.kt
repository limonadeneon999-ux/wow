package com.orbit.pedometer.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le bilan du soir ne doit jamais se répéter ni culpabiliser qui n'a pas marché. */
class SummaryPolicyTest {

    private val today = "2026-12-22"

    @Test
    fun `bilan poste apres 20 h si la personne a marche`() {
        assertTrue(policy(hour = 20, steps = 4_200))
        assertTrue(policy(hour = 23, steps = 4_200))
    }

    @Test
    fun `aucun bilan avant 20 h`() {
        assertFalse(policy(hour = 19, steps = 4_200))
        assertFalse(policy(hour = 8, steps = 12_000))
    }

    @Test
    fun `aucun bilan sans pas`() {
        assertFalse(policy(hour = 21, steps = 0))
    }

    @Test
    fun `aucun bilan si les notifications sont desactivees`() {
        assertFalse(policy(hour = 21, steps = 5_000, enabled = false))
    }

    @Test
    fun `un seul bilan par journee`() {
        assertFalse(policy(hour = 21, steps = 5_000, lastNotifiedDay = today))
        assertTrue(policy(hour = 21, steps = 5_000, lastNotifiedDay = "2026-12-21"))
    }

    private fun policy(
        hour: Int,
        steps: Long,
        enabled: Boolean = true,
        lastNotifiedDay: String? = null,
    ) = SummaryPolicy.shouldNotify(
        hour = hour,
        steps = steps,
        notificationsEnabled = enabled,
        lastNotifiedDay = lastNotifiedDay,
        today = today,
    )
}

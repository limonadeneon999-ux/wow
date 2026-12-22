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

    @Test
    fun `l heure du bilan est configurable`() {
        assertTrue(policy(hour = 18, steps = 3_000, summaryHour = 18))
        assertFalse(policy(hour = 17, steps = 3_000, summaryHour = 18))
        assertTrue(policy(hour = 9, steps = 3_000, summaryHour = 9))
    }

    @Test
    fun `une heure hors bornes est ramenee dans la journee`() {
        assertTrue(policy(hour = 0, steps = 3_000, summaryHour = -4))
        assertFalse(policy(hour = 22, steps = 3_000, summaryHour = 99))
    }

    @Test
    fun `aucun bilan si l objectif est deja atteint`() {
        assertFalse(policy(hour = 21, steps = 8_000, goal = 8_000))
        assertFalse(policy(hour = 21, steps = 12_000, goal = 8_000))
        assertTrue(policy(hour = 21, steps = 7_999, goal = 8_000))
    }

    @Test
    fun `sans objectif defini le bilan reste possible`() {
        assertTrue(policy(hour = 21, steps = 500, goal = 0))
    }

    @Test
    fun `le message reste neutre bien au-dela de l objectif`() {
        val message = Fr.dayMessage(steps = 16_000, goal = 10_000, hasSensorData = true)

        assertTrue(message.contains("sans pression"))
        assertFalse(message.contains("Bravo"))
    }

    private fun policy(
        hour: Int,
        steps: Long,
        enabled: Boolean = true,
        lastNotifiedDay: String? = null,
        summaryHour: Int = SummaryPolicy.SUMMARY_HOUR,
        goal: Int = 0,
    ) = SummaryPolicy.shouldNotify(
        hour = hour,
        steps = steps,
        notificationsEnabled = enabled,
        lastNotifiedDay = lastNotifiedDay,
        today = today,
        summaryHour = summaryHour,
        goal = goal,
    )
}

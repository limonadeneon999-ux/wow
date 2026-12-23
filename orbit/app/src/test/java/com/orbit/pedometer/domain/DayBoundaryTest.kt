package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * Une seule alarme par jour remplace la vérification toutes les quinze minutes.
 * Si ce calcul se trompe, la journée ne bascule pas : il mérite ses tests.
 */
class DayBoundaryTest {
    private val montreal = ZoneId.of("America/Toronto")

    private fun millis(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun `le declencheur est minuit local plus la marge`() {
        // 23 h 30 à Montréal le 22 décembre 2026 (UTC-5).
        val now = millis("2026-12-23T04:30:00Z")
        val expected = millis("2026-12-23T05:00:05Z")

        assertEquals(expected, DayBoundary.nextTriggerMillis(now, montreal))
    }

    @Test
    fun `juste apres minuit le declencheur vise le lendemain`() {
        val now = millis("2026-12-23T05:00:30Z")

        assertEquals(millis("2026-12-24T05:00:05Z"), DayBoundary.nextTriggerMillis(now, montreal))
    }

    @Test
    fun `le passage a l heure avance reste sous 24 heures`() {
        // Nuit du 13 au 14 mars 2027 : 23 heures seulement.
        val now = millis("2027-03-14T04:00:00Z")

        val delay = DayBoundary.millisUntilNext(now, montreal)

        assertTrue("délai = $delay", delay in 1..23 * 3_600_000L)
    }

    @Test
    fun `le delai ne descend jamais sous une seconde`() {
        val now = millis("2026-12-23T04:59:59Z")

        assertEquals(6_000L, DayBoundary.millisUntilNext(now, montreal))
        assertTrue(DayBoundary.millisUntilNext(millis("2026-12-23T05:00:04Z"), montreal) >= 1_000L)
    }

    @Test
    fun `vingt-quatre heures de veille ne coutent que deux verifications`() {
        val start = millis("2026-12-23T06:00:00Z") // 01 h locales
        var cursor = start
        val checks = mutableListOf<Long>()
        val limit = start + 24 * 3_600_000L

        while (true) {
            val next = DayBoundary.nextCheckMillis(cursor, montreal, summaryHour = 20)
            if (next > limit) break
            checks.add(next)
            cursor = next
        }

        // 20 h locales (01 h UTC le 24) puis minuit local (05 h 00 min 05 s UTC).
        assertEquals(listOf(millis("2026-12-24T01:00:00Z"), millis("2026-12-24T05:00:05Z")), checks)
    }

    @Test
    fun `apres le bilan du soir la verification suivante est minuit`() {
        val now = millis("2026-12-23T02:00:00Z") // 21 h locales le 22

        assertEquals(millis("2026-12-23T05:00:05Z"), DayBoundary.nextCheckMillis(now, montreal, 20))
    }

    @Test
    fun `le bilan du soir tombe avant minuit quand il est encore devant`() {
        val now = millis("2026-12-23T12:00:00Z") // 07 h locales

        assertEquals(millis("2026-12-24T01:00:00Z"), DayBoundary.nextCheckMillis(now, montreal, 20))
    }

    @Test
    fun `une heure de bilan invalide est ramenee dans la journee`() {
        val now = millis("2026-12-23T12:00:00Z")

        val next = DayBoundary.nextCheckMillis(now, montreal, summaryHour = 99)

        assertTrue("prochain contrôle = $next", next > now)
    }
}

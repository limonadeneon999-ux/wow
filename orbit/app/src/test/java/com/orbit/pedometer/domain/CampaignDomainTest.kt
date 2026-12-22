package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Étiquettes, rétention, comparaison, week-zoom, entretien et rappels. */
class CampaignDomainTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun day(
        date: LocalDate,
        steps: Long,
        goal: Int = 10_000,
    ) = DaySteps(date = date, steps = steps, goal = goal, activeMillis = 600_000L)

    @Test
    fun `les etiquettes de journee font un aller-retour stable`() {
        val labels =
            mapOf(
                today to DayLabel.WORK,
                today.minusDays(1) to DayLabel.REST,
                today.minusDays(2) to DayLabel.SICK,
            )
        val encoded = DayLabelCodec.encode(labels)

        assertEquals("2026-12-20=SICK;2026-12-21=REST;2026-12-22=WORK", encoded)
        assertEquals(labels, DayLabelCodec.decode(encoded))
    }

    @Test
    fun `une etiquette inconnue ou une date invalide est ignoree`() {
        val decoded = DayLabelCodec.decode("2026-12-22=WORK;pas-une-date=REST;2026-12-21=INCONNU")

        assertEquals(mapOf(today to DayLabel.WORK), decoded)
        assertTrue(DayLabelCodec.decode(null).isEmpty())
        assertNull(DayLabel.parse("INCONNU"))
        assertEquals(DayLabel.TRAVEL, DayLabel.parse("TRAVEL"))
    }

    @Test
    fun `la retention ne purge rien quand elle est desactivee`() {
        assertNull(Retention.cutoff(today, 0))
        assertNull(Retention.cutoff(today, -5))
        assertEquals(LocalDate.of(2024, 12, 22), Retention.cutoff(today, 2))
    }

    @Test
    fun `les annees de retention sont bornees`() {
        assertEquals(0, Retention.sanitizeYears(-3))
        assertEquals(10, Retention.sanitizeYears(99))
        assertEquals(3, Retention.sanitizeYears(3))
    }

    @Test
    fun `la limite de taille ne compte que le surplus`() {
        assertEquals(0, Retention.excessDays(100, 0))
        assertEquals(0, Retention.excessDays(100, 365))
        assertEquals(35, Retention.excessDays(400, 365))
    }

    @Test
    fun `l entretien propose le reindex quand l integrite echoue`() {
        val plan = MaintenancePolicy.plan(daysStored = 10, integrityOk = false, retentionYears = 0)

        assertEquals(listOf(MaintenancePolicy.Action.REINDEX), plan.actions)
    }

    @Test
    fun `l entretien ne propose rien sur une petite base saine`() {
        val plan = MaintenancePolicy.plan(daysStored = 30, integrityOk = true, retentionYears = 0)

        assertTrue(plan.actions.isEmpty())
    }

    @Test
    fun `l entretien propose purge et compactage sur un gros historique`() {
        val plan = MaintenancePolicy.plan(daysStored = 800, integrityOk = true, retentionYears = 0)

        assertEquals(
            listOf(MaintenancePolicy.Action.PURGE, MaintenancePolicy.Action.VACUUM),
            plan.actions,
        )
    }

    @Test
    fun `le rappel d absence respecte la fenetre et la preference`() {
        assertFalse(DataGapReminder.shouldRemind(today.minusDays(4), today, enabled = false))
        assertFalse(DataGapReminder.shouldRemind(today.minusDays(1), today, enabled = true))
        assertTrue(DataGapReminder.shouldRemind(today.minusDays(4), today, enabled = true))
        assertFalse(DataGapReminder.shouldRemind(today.minusDays(30), today, enabled = true))
        assertFalse("sans aucune donnée, un rappel n'aurait aucun sens", DataGapReminder.shouldRemind(null, today, enabled = true))
    }

    @Test
    fun `le message d absence dit les faits sans reproche`() {
        assertEquals("ORBIT n'a pas encore de pas enregistrés.", DataGapReminder.message(0))
        assertEquals(
            "Aucun pas enregistré depuis 4 jours. Ouvrez ORBIT pour vérifier le suivi.",
            DataGapReminder.message(4),
        )
    }

    @Test
    fun `une horloge qui recule est detectee`() {
        assertTrue(ClockCoherence.isEventBackwards(10_000L, 5_000L))
        assertFalse(ClockCoherence.isEventBackwards(10_000L, 9_500L))
        assertFalse(ClockCoherence.isEventBackwards(0L, 0L))
    }

    @Test
    fun `une lecture de capteur impossible est refusee`() {
        assertTrue(ClockCoherence.isImpossibleReading(-1f, 45_000L))
        assertTrue(ClockCoherence.isImpossibleReading(Float.NaN, 45_000L))
        assertTrue(ClockCoherence.isImpossibleReading(500_000f, 45_000L))
        assertFalse(ClockCoherence.isImpossibleReading(12_000f, 45_000L))
    }
}

package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Étiquettes de journée : aller-retour d'encodage et tolérance aux déchets. */
class DayLabelCodecTest {
    private val day = LocalDate.of(2026, 12, 22)

    @Test
    fun `aller-retour complet`() {
        val labels =
            mapOf(
                day to DayLabel.WORK,
                day.plusDays(1) to DayLabel.VACATION,
                day.minusDays(3) to DayLabel.SICK,
            )
        val encoded = DayLabelCodec.encode(labels)
        assertEquals("2026-12-19=SICK;2026-12-22=WORK;2026-12-23=VACATION", encoded)
        assertEquals(labels, DayLabelCodec.decode(encoded))
    }

    @Test
    fun `aucune etiquette donne une chaine vide`() {
        assertEquals("", DayLabelCodec.encode(emptyMap()))
        assertTrue(DayLabelCodec.decode(null).isEmpty())
        assertTrue(DayLabelCodec.decode("   ").isEmpty())
    }

    @Test
    fun `les entrees invalides sont ignorees sans planter`() {
        val decoded =
            DayLabelCodec.decode(
                "2026-13-40=WORK;pas-une-date=WORK;2026-12-22=INCONNU;2026-12-23=REST;bruit",
            )
        assertEquals(mapOf(day.plusDays(1) to DayLabel.REST), decoded)
    }

    @Test
    fun `une etiquette remplacee ne laisse pas de trace`() {
        val labels = mapOf(day to DayLabel.WORK).toMutableMap()
        labels[day] = DayLabel.REST
        assertEquals(mapOf(day to DayLabel.REST), DayLabelCodec.decode(DayLabelCodec.encode(labels)))
    }
}

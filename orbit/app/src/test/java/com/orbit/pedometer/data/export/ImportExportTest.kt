package com.orbit.pedometer.data.export

import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.model.DaySteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Aller-retour CSV et JSON : ce qui sort doit pouvoir rentrer à l'identique. */
class ImportExportTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val settings = UserSettings(dailyGoal = 10_000)

    private fun days() =
        listOf(
            DaySteps(today, 12_345L, 10_000, 2_400_000L, approximate = false),
            DaySteps(today.minusDays(1), 8_000L, 10_000, 1_800_000L, approximate = true),
        )

    @Test
    fun `le CSV exporte se relit sans perte`() {
        val csv = CsvExporter.build(days(), settings)

        val result = CsvImporter.parse(csv)

        assertTrue(result.rejected.isEmpty())
        assertEquals(2, result.days.size)
        assertEquals(12_345L, result.days.first { it.date == today }.steps)
        assertEquals(1_800_000L, result.days.first { it.date == today.minusDays(1) }.activeMillis)
        assertTrue(result.days.first { it.date == today.minusDays(1) }.approximate)
        assertFalse(result.days.first { it.date == today }.approximate)
        assertEquals(10_000, result.days.first().goal)
    }

    @Test
    fun `une ligne CSV illisible est signalee et non inventee`() {
        val content =
            """
            date;pas;objectif;objectif_atteint;distance_km;minutes_actives;estimation
            2026-12-22;1234;10000;non;0,86;20;non
            pas-une-date;999;10000;non;0,86;20;non
            2026-12-20;abc;10000;non;0,86;20;non
            """.trimIndent()

        val result = CsvImporter.parse(content)

        assertEquals(1, result.days.size)
        assertEquals(2, result.rejected.size)
    }

    @Test
    fun `le JSON exporte se relit sans perte`() {
        val json = JsonCodec.encode(days())

        val decoded = JsonCodec.decode(json)

        assertEquals(0, decoded.rejected)
        assertEquals(days().sortedBy { it.date }, decoded.days.sortedBy { it.date })
        assertTrue(json.contains("\"format\":\"orbit.pas\""))
    }

    @Test
    fun `un JSON d un autre format est refuse`() {
        assertEquals(1, JsonCodec.decode("""{"format":"autre","journees":[]}""").rejected)
        assertEquals(1, JsonCodec.decode("pas du json").rejected)
        assertTrue(JsonCodec.decode("""{"format":"orbit.pas"}""").days.isEmpty())
    }

    @Test
    fun `les periodes filtrent les journees et nomment le fichier`() {
        val old = DaySteps(today.minusDays(40), 1_000L, 10_000, 0L)

        assertEquals(2, ExportPeriod.filter(days() + old, ExportPeriod.Week, today).size)
        assertEquals(2, ExportPeriod.filter(days() + old, ExportPeriod.Month, today).size)
        assertEquals(
            1,
            ExportPeriod.filter(
                days() + old,
                ExportPeriod.Custom(today.minusDays(45), today.minusDays(30)),
                today,
            ).size,
        )
        assertEquals(
            "orbit-pas-semaine-2026-12-22.csv",
            ExportPeriod.fileName(ExportPeriod.Week, today, "csv"),
        )
        assertEquals(
            "orbit-pas-2026-11-01_2026-11-30.json",
            ExportPeriod.fileName(
                ExportPeriod.Custom(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
                today,
                "json",
            ),
        )
    }

    @Test
    fun `un aller-retour CSV puis JSON donne les memes journees`() {
        val csv = CsvExporter.build(days(), settings)
        val fromCsv = CsvImporter.parse(csv).days
        val throughJson = JsonCodec.decode(JsonCodec.encode(fromCsv)).days

        assertEquals(fromCsv.sortedBy { it.date }, throughJson.sortedBy { it.date })
    }
}

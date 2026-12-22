package com.orbit.pedometer.data.export

import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.WalkRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CsvExporterTest {
    @Test
    fun `le nom horodate reste sur et lisible`() {
        val name = CsvExporter.suggestedName(LocalDateTime.of(2026, 12, 22, 9, 5))
        assertEquals("orbit-pas-2026-12-22_09-05.csv", name)
        listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|').forEach { forbidden ->
            assertFalse("caractère interdit $forbidden", name.contains(forbidden))
        }
    }

    @Test
    fun `un export vide ne contient que l en tete`() {
        val csv = CsvExporter.build(emptyList(), UserSettings())
        assertEquals('\uFEFF'.toString() + CsvExporter.HEADER, csv)
        assertEquals(1, csv.lines().count { it.isNotBlank() })
    }

    @Test
    fun `un export partiel marque les journees estimees`() {
        val days =
            listOf(
                DaySteps(
                    date = java.time.LocalDate.parse("2026-12-21"),
                    steps = 9_000,
                    goal = 8_000,
                    activeMillis = 0,
                    approximate = false,
                ),
                DaySteps(date = java.time.LocalDate.parse("2026-12-22"), steps = 3_500, goal = 8_000, activeMillis = 0, approximate = true),
            )
        val csv = CsvExporter.build(days, UserSettings(strideMeters = 0.75))
        val rows = csv.trim().lines()
        assertEquals(3, rows.size)
        assertEquals("2026-12-21;9000;8000;oui;6,75;0;non", rows[1])
        assertEquals("2026-12-22;3500;8000;non;2,63;0;oui", rows[2])
        assertTrue(csv.startsWith("\uFEFF"))
    }

    @Test
    fun `le nom simple reste compatible avec l ancien format`() {
        assertEquals("orbit-pas-2026-12-22.csv", CsvExporter.suggestedName("2026-12-22"))
    }

    @Test
    fun `le fichier des marches decrit les colonnes reelles`() {
        val record =
            WalkRecord(
                id = 1L,
                startedAtMillis = 1_700_000_000_000,
                endedAtMillis = 1_700_000_600_000,
                steps = 900,
                distanceMeters = 700.0,
                durationMillis = 600_000,
                averageSpeedMps = 1.4,
                route = emptyList(),
                maxSpeedMps = 2.1,
                usedGps = true,
            )

        val csv = CsvExporter.buildWalks(listOf(record))
        val lines = csv.trim().lines()

        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("debut;fin;pas;distance_km"))
        assertTrue(lines[1].contains(";900;0,70;10;"))
        assertTrue(lines[1].endsWith("oui"))
    }

    @Test
    fun `un export de marches vide ne contient que l en tete`() {
        val csv = CsvExporter.buildWalks(emptyList())
        assertEquals(1, csv.trim().lines().size)
        assertTrue(csv.contains("vitesse_max_kmh"))
    }
}

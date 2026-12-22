package com.orbit.pedometer.data.export

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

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
    fun `le nom simple reste compatible avec l ancien format`() {
        assertEquals("orbit-pas-2026-12-22.csv", CsvExporter.suggestedName("2026-12-22"))
    }
}

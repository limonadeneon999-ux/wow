package com.carstudio.app

import com.carstudio.app.data.HourlyForecast
import com.carstudio.app.data.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetLogicTest {

    @Test
    fun presetsHaveUniqueIdsAndNames() {
        val ids = Presets.all.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(ids.contains("cuivre"))
        assertTrue(ids.contains("ivoire"))
        assertTrue(ids.contains("neon"))
    }

    @Test
    fun ivoryIsAlwaysLight() {
        val ivoire = Presets.all.first { it.id == "ivoire" }
        assertEquals("day", ivoire.spec.scheme)
        assertTrue("le fond ivoire doit être clair", (ivoire.spec.background and 0xFFFFFF) > 0x888888)
    }

    @Test
    fun everyPresetHasContrastingText() {
        Presets.all.forEach { preset ->
            val bg = preset.spec.background and 0xFFFFFF
            val ink = preset.spec.onSurface and 0xFFFFFF
            assertNotEquals("${preset.id} : texte identique au fond", bg, ink)
        }
    }

    @Test
    fun hourlyLabelIsParsed() {
        assertEquals("17 h", HourlyForecast("2026-11-26T17:00", 9f, 61).label)
        assertEquals("08 h", HourlyForecast("2026-11-27T08:00", 4f, 3).label)
        assertEquals("--", HourlyForecast("n/a", 0f, 0).label)
    }
}

package com.orbit.pedometer.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeResolutionTest {
    @Test
    fun `la palette suit le theme et le contraste eleve`() {
        assertEquals(DarkOrbitPalette, resolvePalette(darkTheme = true, highContrast = false))
        assertEquals(LightOrbitPalette, resolvePalette(darkTheme = false, highContrast = false))
        assertEquals(HighContrastDarkOrbitPalette, resolvePalette(darkTheme = true, highContrast = true))
        assertEquals(HighContrastLightOrbitPalette, resolvePalette(darkTheme = false, highContrast = true))
    }

    @Test
    fun `les accents dynamiques ne touchent ni fonds ni textes`() {
        val base = resolvePalette(darkTheme = true, highContrast = false)
        val merged =
            base.withDynamicAccents(
                cyan = Color(0xFF00E5FF),
                violet = Color(0xFFD0BCFF),
                turquoise = Color(0xFF00C853),
            )
        assertEquals(Color(0xFF00E5FF), merged.cyan)
        assertEquals(Color(0xFFD0BCFF), merged.violet)
        assertEquals(Color(0xFF00C853), merged.turquoise)
        assertEquals(base.background, merged.background)
        assertEquals(base.surface, merged.surface)
        assertEquals(base.textPrimary, merged.textPrimary)
        assertNotEquals(base.cyan, merged.cyan)
    }

    @Test
    fun `la reduction d animations ne peut qu ajouter`() {
        assertTrue(resolveReduceMotion(systemReduce = true, appReduce = false))
        assertTrue(resolveReduceMotion(systemReduce = false, appReduce = true))
        assertTrue(resolveReduceMotion(systemReduce = true, appReduce = true))
        assertFalse(resolveReduceMotion(systemReduce = false, appReduce = false))
    }
}

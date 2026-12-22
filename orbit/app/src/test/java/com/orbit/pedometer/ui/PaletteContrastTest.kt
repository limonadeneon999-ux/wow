package com.orbit.pedometer.ui

import androidx.compose.ui.graphics.Color
import com.orbit.pedometer.ui.theme.DarkOrbitPalette
import com.orbit.pedometer.ui.theme.HighContrastDarkOrbitPalette
import com.orbit.pedometer.ui.theme.HighContrastLightOrbitPalette
import com.orbit.pedometer.ui.theme.LightOrbitPalette
import com.orbit.pedometer.ui.theme.OrbitPalette
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contraste WCAG 2.1 calculé sur les vraies couleurs des deux thèmes.
 * Seuils : 4,5:1 pour le texte courant, 3:1 pour le texte large et les éléments
 * d'interface. Les seuils sont vérifiés sur les trois fonds réellement utilisés.
 */
class PaletteContrastTest {
    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun ratio(
        a: Color,
        b: Color,
    ): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun backgrounds(p: OrbitPalette) =
        listOf(
            "fond" to p.background,
            "surface" to p.surface,
            "surfaceHigh" to p.surfaceHigh,
        )

    private fun assertMinimum(
        palette: OrbitPalette,
        name: String,
        color: Color,
        minimum: Double,
    ) {
        backgrounds(palette).forEach { (label, background) ->
            val value = ratio(color, background)
            assertTrue(
                "$name sur $label : %.2f < %.1f".format(value, minimum),
                value >= minimum,
            )
        }
    }

    @Test
    fun `texte principal et secondaire conformes AA sur les deux themes`() {
        listOf("sombre" to DarkOrbitPalette, "clair" to LightOrbitPalette).forEach { (theme, p) ->
            assertMinimum(p, "$theme texte principal", p.textPrimary, 7.0)
            assertMinimum(p, "$theme texte secondaire", p.textSecondary, 4.5)
        }
    }

    @Test
    fun `texte attenue conforme AA partout`() {
        listOf("sombre" to DarkOrbitPalette, "clair" to LightOrbitPalette).forEach { (theme, p) ->
            assertMinimum(p, "$theme texte atténué", p.textMuted, 4.5)
        }
    }

    @Test
    fun `couleurs d accent lisibles sur les trois fonds`() {
        listOf("sombre" to DarkOrbitPalette, "clair" to LightOrbitPalette).forEach { (theme, p) ->
            assertMinimum(p, "$theme cyan", p.cyan, 4.5)
            assertMinimum(p, "$theme violet", p.violet, 4.5)
            assertMinimum(p, "$theme turquoise", p.turquoise, 4.5)
            assertMinimum(p, "$theme alerte", p.warning, 4.5)
        }
    }

    @Test
    fun `le texte sur accent reste lisible`() {
        listOf("sombre" to DarkOrbitPalette, "clair" to LightOrbitPalette).forEach { (theme, p) ->
            assertTrue(
                "$theme onAccent sur cyan : %.2f".format(ratio(p.onAccent, p.cyan)),
                ratio(p.onAccent, p.cyan) >= 4.5,
            )
        }
    }

    @Test
    fun `les variantes haute lisibilite atteignent AAA sur le texte`() {
        listOf(
            "sombre" to HighContrastDarkOrbitPalette,
            "clair" to HighContrastLightOrbitPalette,
        ).forEach { (theme, p) ->
            assertMinimum(p, "$theme texte principal", p.textPrimary, 7.0)
            assertMinimum(p, "$theme texte secondaire", p.textSecondary, 7.0)
            assertMinimum(p, "$theme texte atténué", p.textMuted, 7.0)
        }
    }

    @Test
    fun `les accents de la variante haute lisibilite restent lisibles`() {
        listOf(
            "sombre" to HighContrastDarkOrbitPalette,
            "clair" to HighContrastLightOrbitPalette,
        ).forEach { (theme, p) ->
            assertMinimum(p, "$theme cyan", p.cyan, 4.5)
            assertMinimum(p, "$theme violet", p.violet, 4.5)
            assertMinimum(p, "$theme turquoise", p.turquoise, 4.5)
            assertMinimum(p, "$theme alerte", p.warning, 4.5)
        }
    }
}

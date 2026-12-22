package com.orbit.pedometer.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Conformité de la source cartographique : HTTPS, attribution, aucun secret,
 * aucun préchargement.
 */
class OsmMapStyleTest {

    @Test
    fun `le style affiche l'attribution obligatoire`() {
        assertTrue(OsmMapStyle.build(dark = true).contains(OsmMapStyle.ATTRIBUTION))
        assertTrue(OsmMapStyle.build(dark = false).contains(OsmMapStyle.ATTRIBUTION))
    }

    @Test
    fun `les tuiles passent uniquement par HTTPS`() {
        val style = OsmMapStyle.build(dark = true)
        assertTrue(style.contains("https://tile.openstreetmap.org"))
        assertFalse(style.contains("http://"))
    }

    @Test
    fun `aucune cle d'API n'est presente dans le style`() {
        val style = OsmMapStyle.build(dark = true).lowercase()
        assertFalse(style.contains("apikey"))
        assertFalse(style.contains("api_key"))
        assertFalse(style.contains("access_token"))
    }

    @Test
    fun `le style est conforme a la politique de tuiles`() {
        assertTrue(OsmMapStyle.isCompliant(OsmMapStyle.build(dark = true)))
    }

    @Test
    fun `l'URL de tuile est correctement substituee`() {
        assertEquals(
            "https://tile.openstreetmap.org/17/38251/47076.png",
            OsmMapStyle.tileUrl(17, 38251, 47076),
        )
    }

    @Test
    fun `le mode sombre et le mode clair produisent des styles differents`() {
        assertNotEquals(OsmMapStyle.build(dark = true), OsmMapStyle.build(dark = false))
    }

    @Test
    fun `le style ne declare pas de zoom superieur au maximum du fournisseur`() {
        val style = OsmMapStyle.build(dark = true)
        assertTrue(style.contains("\"maxzoom\": 19"))
        assertTrue(OsmMapStyle.MAX_ZOOM <= 19)
    }

    @Test
    fun `le user agent identifie l'application`() {
        assertTrue(OsmMapStyle.USER_AGENT.contains("ORBIT"))
        assertFalse(OsmMapStyle.USER_AGENT.isBlank())
    }
}

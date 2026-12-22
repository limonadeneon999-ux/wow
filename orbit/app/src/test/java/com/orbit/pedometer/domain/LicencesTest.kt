package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L'attribution ODbL est une obligation légale, pas une décoration : ces tests
 * empêchent sa suppression accidentelle.
 */
class LicencesTest {

    @Test
    fun `chaque composant declare ses termes`() {
        assertTrue(Licences.all.size >= 4)
        Licences.all.forEach { licence ->
            assertTrue("nom manquant", licence.name.isNotBlank())
            assertTrue("termes manquants pour ${licence.name}", licence.terms.isNotBlank())
        }
    }

    @Test
    fun `l attribution openstreetmap respecte la licence odbl`() {
        val osm = Licences.all.first { it.name.contains("OpenStreetMap") }
        assertTrue(osm.terms.contains("ODbL"))
        assertEquals(Licences.OSM_ATTRIBUTION, osm.note)
        assertTrue(osm.note!!.contains("OpenStreetMap"))
        assertTrue(osm.note.contains("©"))
    }

    @Test
    fun `aucun outil de suivi publicitaire n est declare`() {
        assertTrue(Licences.trackingFree)
        assertFalse(Licences.all.any { it.name.contains("Firebase") || it.name.contains("AdMob") })
    }
}

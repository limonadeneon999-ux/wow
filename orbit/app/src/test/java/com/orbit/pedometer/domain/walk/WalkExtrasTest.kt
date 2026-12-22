package com.orbit.pedometer.domain.walk

import java.time.Instant
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cadence, calibrage de foulée, GPX, mini-carte, partage et politiques de marche. */
class WalkExtrasTest {

    private val zone = ZoneId.of("America/Toronto")
    private val start = Instant.parse("2026-12-22T14:00:00Z").toEpochMilli()

    private fun walk(
        steps: Long = 3_600,
        meters: Double = 3_000.0,
        durationMillis: Long = 1_800_000L,
        gps: Boolean = true,
        route: List<GeoPoint> = listOf(GeoPoint(45.50, -73.60), GeoPoint(45.51, -73.61)),
        title: String? = null,
    ) = WalkRecord(
        id = 1L,
        startedAtMillis = start,
        endedAtMillis = start + durationMillis,
        steps = steps,
        distanceMeters = meters,
        durationMillis = durationMillis,
        averageSpeedMps = meters / (durationMillis / 1000.0),
        route = route,
        movingMillis = durationMillis,
        maxSpeedMps = 1.8,
        usedGps = gps,
        title = title,
    )











    @Test
    fun `le GPX est un XML valide avec les points reels`() {
        val gpx = Gpx.build(listOf(walk()), zone)

        val document = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(gpx.byteInputStream())

        val points = document.getElementsByTagName("trkpt")
        assertEquals(2, points.length)
        assertEquals("45.500000", points.item(0).attributes.getNamedItem("lat").nodeValue)
        assertEquals("<?xml", gpx.substring(0, 5))
        assertTrue(gpx.contains("<time>"))
    }

    @Test
    fun `le GPX ignore les marches sans trace et garde le nom choisi`() {
        val named = walk(title = "Balade & retour")
        val gpx = Gpx.build(listOf(walk(route = emptyList()), named), zone)

        assertEquals("une marche sans tracé ne produit aucun <trk>", 1, gpx.split("<trk>").size - 1)
        assertTrue("le nom doit être échappé", gpx.contains("Balade &amp; retour"))
    }

    @Test
    fun `le nom GPX par defaut decrit la date locale`() {
        val name = Gpx.name(walk(), zone)

        assertTrue(name.startsWith("Marche du 22/12"))
        assertTrue(Gpx.suggestedName(listOf(walk()), zone).endsWith(".gpx"))
        assertEquals("orbit-tracés.gpx", Gpx.suggestedName(emptyList(), zone))
    }

    @Test
    fun `le resume partage dit les faits et rien de plus`() {
        val day = ShareSummary.forDay(
            date = java.time.LocalDate.of(2026, 12, 22),
            steps = 8_420,
            goal = 10_000,
            distanceKm = 5.89,
            activeMinutes = 62,
        )
        assertTrue(day.contains("${com.orbit.pedometer.domain.Fr.number(8_420L)} pas"))
        assertTrue(day.contains("objectif de ${com.orbit.pedometer.domain.Fr.number(10_000L)}"))
        assertTrue(day.contains("aucune position partagée"))

        val walkText = ShareSummary.forWalk(walk())
        assertTrue(walkText.contains("${com.orbit.pedometer.domain.Fr.number(3_600L)} pas"))
        assertTrue(walkText.contains("km/h"))
    }
}

package com.orbit.pedometer.domain.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class WalkMathTest {
    @Test
    fun `distance haversine connue`() {
        val montreal = GeoPoint(45.5019, -73.5674)
        val quebec = GeoPoint(46.8139, -71.2080)
        assertEquals(233_000.0, WalkMath.distanceMeters(montreal, quebec), 6_000.0)
    }

    @Test
    fun `un millieme de degre de latitude vaut environ 111 metres`() {
        val a = GeoPoint(45.5000, -73.6000)
        val b = GeoPoint(45.5010, -73.6000)
        assertEquals(111.2, WalkMath.distanceMeters(a, b), 1.0)
    }

    @Test
    fun `distance nulle pour un point identique`() {
        val point = GeoPoint(45.5, -73.6)
        assertEquals(0.0, WalkMath.distanceMeters(point, point), 0.0001)
    }

    @Test
    fun `duree formatee`() {
        assertEquals("0:00", WalkMath.formatDuration(0))
        assertEquals("0:09", WalkMath.formatDuration(9_400))
        assertEquals("12:34", WalkMath.formatDuration(754_000))
        assertEquals("1:02:03", WalkMath.formatDuration(3_723_000))
        assertEquals("0:00", WalkMath.formatDuration(-5_000))
    }

    @Test
    fun `trace encode et decode sans perte visible`() {
        val route =
            listOf(
                GeoPoint(45.501234, -73.567890),
                GeoPoint(45.502345, -73.568901),
                GeoPoint(45.503456, -73.569012),
            )
        val encoded = WalkMath.encodeRoute(route)
        assertTrue(encoded.contains("45.501234,-73.567890"))

        val decoded = WalkMath.decodeRoute(encoded)
        assertEquals(3, decoded.size)
        assertEquals(route[1].latitude, decoded[1].latitude, 0.000001)
        assertEquals(route[2].longitude, decoded[2].longitude, 0.000001)
    }

    @Test
    fun `decode ignore les segments invalides`() {
        val decoded = WalkMath.decodeRoute("45.5,-73.6;broken;91.0,-73.0;46.0,-72.0")
        assertEquals(2, decoded.size)
        assertEquals(45.5, decoded[0].latitude, 0.0001)
        assertEquals(46.0, decoded[1].latitude, 0.0001)
    }

    @Test
    fun `trace vide`() {
        assertEquals("", WalkMath.encodeRoute(emptyList()))
        assertTrue(WalkMath.decodeRoute("").isEmpty())
        assertTrue(WalkMath.decodeRoute("   ").isEmpty())
    }

    @Test
    fun `projection conserve les proportions et l echelle`() {
        val route =
            listOf(
                GeoPoint(45.5000, -73.6000),
                GeoPoint(45.5020, -73.6000),
                GeoPoint(45.5020, -73.5980),
                GeoPoint(45.5000, -73.5980),
            )
        val projection = RouteProjection(route)
        assertTrue(projection.usable)

        val width = 600f
        val height = 400f
        val padding = 20f
        val projected = route.map { projection.project(it, width, height, padding) }

        projected.forEach { point ->
            assertTrue(point.x >= padding - 0.5f)
            assertTrue(point.x <= width - padding + 0.5f)
            assertTrue(point.y >= padding - 0.5f)
            assertTrue(point.y <= height - padding + 0.5f)
        }

        val screenA =
            hypot(
                (projected[1].x - projected[0].x).toDouble(),
                (projected[1].y - projected[0].y).toDouble(),
            )
        val screenB =
            hypot(
                (projected[2].x - projected[1].x).toDouble(),
                (projected[2].y - projected[1].y).toDouble(),
            )
        val realA = WalkMath.distanceMeters(route[0], route[1])
        val realB = WalkMath.distanceMeters(route[1], route[2])
        assertTrue(abs(screenA / screenB - realA / realB) < 0.05)
    }

    @Test
    fun `echelle en metres par pixel coherente`() {
        val route =
            listOf(
                GeoPoint(45.5000, -73.6000),
                GeoPoint(45.5020, -73.6000),
            )
        val projection = RouteProjection(route)
        val width = 400f
        val height = 400f
        val padding = 20f
        val mpp = projection.metersPerPixel(width, height, padding)
        val start = projection.project(route[0], width, height, padding)
        val end = projection.project(route[1], width, height, padding)
        val pixels = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble())
        val meters = WalkMath.distanceMeters(route[0], route[1])
        assertEquals(meters, pixels * mpp, meters * 0.05)
    }

    @Test
    fun `projection inutilisable avec un seul point`() {
        val projection = RouteProjection(listOf(GeoPoint(45.5, -73.6)))
        assertFalse(projection.usable)
    }
}

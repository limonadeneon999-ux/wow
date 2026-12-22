package com.orbit.pedometer.domain.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qualité du signal GPS : aucun mètre ne doit être inventé. */
class WalkGpsQualityTest {
    private fun tracker(): WalkSessionTracker = WalkSessionTracker(strideMeters = 0.75).apply { start(0L, 0L) }

    private fun point(
        lat: Double,
        lng: Double,
        seconds: Long,
        accuracy: Float = 5f,
    ): GeoPoint = GeoPoint(latitude = lat, longitude = lng, accuracyMeters = accuracy, timeMillis = seconds * 1000)

    @Test
    fun `un saut GPS aberrant n'ajoute aucune distance`() {
        val tracker = tracker()
        tracker.pushLocation(point(45.5000, -73.6000, 0))
        tracker.pushLocation(point(45.5001, -73.6000, 10))
        val before = tracker.snapshot(10_000).distanceMeters
        tracker.pushLocation(point(45.9000, -73.6000, 12))
        val after = tracker.snapshot(12_000)
        assertEquals(before, after.distanceMeters, 0.01)
        assertEquals(1, after.resyncs)
    }

    @Test
    fun `apres une resynchronisation le comptage reprend`() {
        val tracker = tracker()
        tracker.pushLocation(point(45.5000, -73.6000, 0))
        tracker.pushLocation(point(45.9000, -73.6000, 5))
        val anchored = tracker.snapshot(5_000).distanceMeters
        tracker.pushLocation(point(45.9001, -73.6000, 20))
        val after = tracker.snapshot(20_000).distanceMeters
        assertTrue(after > anchored)
        assertEquals(11.0, after - anchored, 2.0)
    }

    @Test
    fun `un point trop proche est ignore pour eviter le double comptage`() {
        val tracker = tracker()
        tracker.pushLocation(point(45.5000, -73.6000, 0))
        tracker.pushLocation(point(45.500001, -73.6000, 5))
        tracker.pushLocation(point(45.500002, -73.6000, 10))
        assertEquals(0.0, tracker.snapshot(10_000).distanceMeters, 0.001)
    }

    @Test
    fun `une precision insuffisante est rejetee`() {
        val tracker = tracker()
        tracker.pushLocation(point(45.5000, -73.6000, 0, accuracy = 80f))
        val snapshot = tracker.snapshot(1_000)
        assertEquals(0.0, snapshot.distanceMeters, 0.0)
        assertTrue(snapshot.route.isEmpty())
    }

    @Test
    fun `la vitesse retombe a zero apres une perte de signal`() {
        val tracker = tracker()
        tracker.pushLocation(point(45.5000, -73.6000, 0))
        tracker.pushLocation(point(45.5001, -73.6000, 10))
        assertTrue(tracker.snapshot(10_000).currentSpeedMps > 0.0)
        assertEquals(0.0, tracker.snapshot(40_000).currentSpeedMps, 0.001)
    }

    @Test
    fun `la vitesse maximale ne depasse jamais la limite`() {
        val tracker = tracker()
        tracker.pushLocation(point(45.5000, -73.6000, 0))
        tracker.pushLocation(point(45.50018, -73.6000, 1))
        val snapshot = tracker.snapshot(1_000)
        assertTrue(snapshot.maxSpeedMps <= WalkSessionTracker.MAX_SPEED_MPS)
        assertTrue(snapshot.currentSpeedMps <= WalkSessionTracker.MAX_SPEED_MPS)
    }

    @Test
    fun `le temps en mouvement exclut les pauses`() {
        val tracker = tracker()
        var steps = 0L
        repeat(10) { index ->
            steps += 2
            tracker.pushSteps(steps, index * 1_000L)
        }
        val beforePause = tracker.snapshot(10_000).movingMillis
        tracker.pause(10_000)
        val duringPause = tracker.snapshot(60_000).movingMillis
        assertEquals(beforePause, duringPause)
        tracker.resume(60_000)
        steps += 2
        tracker.pushSteps(steps, 61_000)
        assertTrue(tracker.snapshot(61_000).movingMillis > duringPause)
    }

    @Test
    fun `le temps en mouvement ne depasse jamais le temps ecoule`() {
        val tracker = tracker()
        tracker.pushSteps(1, 0)
        tracker.pushSteps(2, 500)
        val snapshot = tracker.snapshot(1_000)
        assertTrue(snapshot.movingMillis <= snapshot.elapsedMillis)
    }
}

class WalkSplitsTest {
    @Test
    fun `les fractions kilometriques utilisent les horodatages reels`() {
        val points =
            (0..10).map { index ->
                GeoPoint(
                    latitude = 45.5 + index * 0.001,
                    longitude = -73.6,
                    timeMillis = index * 60_000L,
                )
            }
        val splits = WalkMath.splits(points)
        assertTrue(splits.size >= 1)
        assertEquals(1, splits.first().index)
        assertTrue(splits.first().distanceMeters >= 1_000.0)
        assertTrue(splits.first().durationMillis > 0L)
    }

    @Test
    fun `sans horodatage aucune fraction n'est inventee`() {
        val points =
            listOf(
                GeoPoint(45.5, -73.6),
                GeoPoint(45.501, -73.6),
            )
        assertTrue(WalkMath.splits(points).isEmpty())
    }

    @Test
    fun `un trace trop court ne produit pas de fraction`() {
        val points =
            listOf(
                GeoPoint(45.5, -73.6, timeMillis = 0),
                GeoPoint(45.5001, -73.6, timeMillis = 10_000),
            )
        assertTrue(WalkMath.splits(points).isEmpty())
    }

    @Test
    fun `l'allure est nulle quand la vitesse est nulle`() {
        assertNull(WalkMath.paceSecondsPerKm(0.0))
        assertNotNull(WalkMath.paceSecondsPerKm(1.4))
        assertEquals("5:57 /km", WalkMath.formatPace(2.8))
    }

    @Test
    fun `le trace conserve les horodatages et relit l'ancien format`() {
        val points =
            listOf(
                GeoPoint(45.5, -73.6, timeMillis = 1_700_000_000_000),
                GeoPoint(45.5001, -73.6001, timeMillis = 1_700_000_060_000),
            )
        val decoded = WalkMath.decodeRoute(WalkMath.encodeRoute(points))
        assertEquals(2, decoded.size)
        assertEquals(1_700_000_000_000, decoded[0].timeMillis)
        assertEquals(45.5001, decoded[1].latitude, 1e-6)

        val legacy = WalkMath.decodeRoute("45.500000,-73.600000;45.500100,-73.600100")
        assertEquals(2, legacy.size)
        assertEquals(0L, legacy[0].timeMillis)
    }
}

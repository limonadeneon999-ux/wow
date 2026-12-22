package com.orbit.pedometer.domain.walk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le moteur de marche est testé sans Android : pas cumulés, GPS filtré,
 * pause, vitesse instantanée et moyenne.
 */
class WalkSessionTrackerTest {
    private val tracker = WalkSessionTracker(strideMeters = 0.75)
    private val start = 1_000_000L

    private fun point(
        lat: Double,
        lng: Double,
        time: Long,
        accuracy: Float = 5f,
    ) = GeoPoint(latitude = lat, longitude = lng, accuracyMeters = accuracy, timeMillis = time)

    @Test
    fun `le demarrage ne compte aucun pas et remet le chrono a zero`() {
        tracker.start(start, currentTotalSteps = 4_000)
        val snapshot = tracker.snapshot(start)

        assertTrue(snapshot.active)
        assertEquals(0L, snapshot.steps)
        assertEquals(0L, snapshot.elapsedMillis)
        assertEquals(0.0, snapshot.distanceMeters, 0.0001)
    }

    @Test
    fun `les pas cumules du podometre deviennent des pas de session`() {
        tracker.start(start, 4_000)
        tracker.pushSteps(4_050, start + 30_000)
        tracker.pushSteps(4_120, start + 60_000)

        assertEquals(120L, tracker.snapshot(start + 60_000).steps)
    }

    @Test
    fun `une reinitialisation du capteur ne cree pas de pas negatifs`() {
        tracker.start(start, 4_000)
        tracker.pushSteps(4_100, start + 10_000)
        tracker.pushSteps(20, start + 20_000)
        tracker.pushSteps(70, start + 30_000)

        assertEquals(150L, tracker.snapshot(start + 30_000).steps)
    }

    @Test
    fun `un saut aberrant est plafonne`() {
        tracker.start(start, 0)
        tracker.pushSteps(50_000, start + 1_000)

        assertEquals(WalkSessionTracker.MAX_PLAUSIBLE_STEP_JUMP, tracker.snapshot(start + 1_000).steps)
    }

    @Test
    fun `la pause exclut le temps et les pas`() {
        tracker.start(start, 0)
        tracker.pushSteps(100, start + 20_000)
        tracker.pause(start + 20_000)
        tracker.pushSteps(300, start + 40_000)
        tracker.resume(start + 60_000)

        val snapshot = tracker.snapshot(start + 60_000)
        // 60 s écoulées − 40 s de pause = 20 s actives.
        assertEquals(20_000L, snapshot.elapsedMillis)
        assertEquals(100L, snapshot.steps)
        assertFalse(snapshot.paused)
    }

    @Test
    fun `l etat en pause fige la duree`() {
        tracker.start(start, 0)
        tracker.pause(start + 10_000)
        val snapshot = tracker.snapshot(start + 50_000)

        assertTrue(snapshot.paused)
        assertEquals(10_000L, snapshot.elapsedMillis)
        assertEquals(0.0, snapshot.currentSpeedMps, 0.0001)
    }

    @Test
    fun `le GPS construit la distance et le trace`() {
        tracker.start(start, 0)
        tracker.pushLocation(point(45.5000, -73.6000, start))
        tracker.pushLocation(point(45.5002, -73.6000, start + 10_000))
        tracker.pushLocation(point(45.5004, -73.6000, start + 20_000))

        val snapshot = tracker.snapshot(start + 20_000)
        assertTrue(snapshot.usingGps)
        assertEquals(3, snapshot.route.size)
        assertEquals(44.4, snapshot.distanceMeters, 1.0)
        assertEquals(2.22, snapshot.currentSpeedMps, 0.25)
        assertEquals(44.4 / 20.0, snapshot.averageSpeedMps, 0.6)
    }

    @Test
    fun `les micro-deplacements GPS sont ignores`() {
        tracker.start(start, 0)
        tracker.pushLocation(point(45.5000, -73.6000, start))
        tracker.pushLocation(point(45.500005, -73.6000, start + 5_000))

        val snapshot = tracker.snapshot(start + 5_000)
        assertEquals(1, snapshot.route.size)
        assertEquals(0.0, snapshot.distanceMeters, 0.0001)
    }

    @Test
    fun `les points GPS imprecis sont rejetes`() {
        tracker.start(start, 0)
        tracker.pushLocation(point(45.5000, -73.6000, start, accuracy = 80f))
        tracker.pushLocation(point(45.5010, -73.6000, start + 5_000, accuracy = 80f))

        val snapshot = tracker.snapshot(start + 5_000)
        assertFalse(snapshot.usingGps)
        assertTrue(snapshot.route.isEmpty())
    }

    @Test
    fun `la distance retombe sur les pas sans GPS`() {
        tracker.start(start, 0)
        tracker.pushSteps(1_000, start + 600_000)

        val snapshot = tracker.snapshot(start + 600_000)
        assertEquals(750.0, snapshot.distanceMeters, 0.001)
        assertFalse(snapshot.usingGps)
    }

    @Test
    fun `la vitesse instantanee retombe a zero sans signal GPS`() {
        tracker.start(start, 0)
        tracker.pushLocation(point(45.5000, -73.6000, start))
        tracker.pushLocation(point(45.5002, -73.6000, start + 10_000))
        assertTrue(tracker.snapshot(start + 10_000).currentSpeedMps > 0.0)

        val later = tracker.snapshot(start + 60_000)
        assertEquals(0.0, later.currentSpeedMps, 0.0001)
    }

    @Test
    fun `la vitesse est estimee depuis les pas quand le GPS est absent`() {
        tracker.start(start, 0)
        tracker.pushSteps(0, start)
        tracker.pushSteps(8, start + 4_000)

        assertEquals(1.5, tracker.snapshot(start + 4_000).currentSpeedMps, 0.05)
    }

    @Test
    fun `la fin de session renvoie un instantane inactif`() {
        tracker.start(start, 0)
        tracker.pushSteps(200, start + 120_000)
        val snapshot = tracker.finish(start + 120_000)

        assertFalse(snapshot.active)
        assertEquals(200L, snapshot.steps)
        assertEquals(120_000L, snapshot.elapsedMillis)
        assertFalse(tracker.isActive())
    }

    @Test
    fun `un trajet en boucle reste mesurable`() {
        tracker.start(start, 0)
        val base = 45.5
        for (index in 0..20) {
            val lat = base + 0.0002 * (if (index <= 10) index else 20 - index)
            tracker.pushLocation(point(lat, -73.6, start + index * 5_000L))
        }
        val snapshot = tracker.snapshot(start + 100_000)
        assertTrue(snapshot.distanceMeters > 40.0)
        assertTrue(snapshot.averageSpeedMps > 0.0)
    }

    @Test
    fun `les pas faits pendant la pause ne sont pas ajoutes apres la reprise`() {
        tracker.start(start, currentTotalSteps = 0)
        tracker.pushSteps(100, start + 20_000)
        tracker.pause(start + 20_000)
        // 200 pas pendant la pause : ils ne font pas partie de la marche.
        tracker.pushSteps(300, start + 40_000)
        tracker.resume(start + 60_000)
        tracker.pushSteps(320, start + 70_000)

        assertEquals(120L, tracker.snapshot(start + 70_000).steps)
    }

    @Test
    fun `le temps en mouvement ne compte pas deux fois le meme intervalle`() {
        tracker.start(start, currentTotalSteps = 0)
        var steps = 0L
        // 100 s de marche : chaque seconde un point GPS (1,4 m) et deux pas.
        for (second in 1..100) {
            val now = start + second * 1_000L
            tracker.pushLocation(
                point(45.5 + second * 0.0000126, -73.6, now - 400L, accuracy = 5f),
            )
            steps += 2
            tracker.pushSteps(steps, now)
        }
        // 200 s à l'arrêt : aucun pas, GPS immobile sous le seuil de distance.
        for (second in 101..300) {
            val now = start + second * 1_000L
            tracker.pushSteps(steps, now)
            tracker.pushLocation(point(45.5 + 100 * 0.0000126, -73.6, now, accuracy = 5f))
        }

        val snapshot = tracker.snapshot(start + 300_000)
        assertEquals(300_000L, snapshot.elapsedMillis)
        assertTrue(
            "Temps en mouvement ${snapshot.movingMillis} ms pour 100 s de marche",
            snapshot.movingMillis in 95_000L..105_000L,
        )
    }

    @Test
    fun `la distance GPS reste nulle quand le signal saute`() {
        tracker.start(start, currentTotalSteps = 0)
        tracker.pushLocation(point(45.5, -73.6, start + 1_000))
        // 500 m en 1 s : impossible à pied, la distance ne doit pas exploser.
        tracker.pushLocation(point(45.5045, -73.6, start + 2_000))
        val snapshot = tracker.snapshot(start + 2_000)
        assertEquals(0.0, snapshot.distanceMeters, 0.0001)
        assertEquals(1, snapshot.resyncs)
    }
}

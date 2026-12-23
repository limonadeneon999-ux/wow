package com.orbit.pedometer.walk

import com.orbit.pedometer.domain.walk.GeoPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Le gestionnaire est un singleton partagé par le service et l'interface :
 * chaque test repart d'un état vierge et le laisse vierge.
 */
class WalkSessionManagerTest {
    private val t0 = 1_700_000_000_000L

    @Before
    fun setUp() {
        WalkSessionManager.reset()
    }

    @After
    fun tearDown() {
        WalkSessionManager.reset()
    }

    @Test
    fun `l etat initial ne contient aucune marche`() {
        val etat = WalkSessionManager.state.value
        assertFalse(etat.active)
        assertEquals(0L, etat.steps)
        assertFalse(WalkSessionManager.isRunning)
    }

    @Test
    fun `begin ouvre une session et repart de zero pas`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)

        val etat = WalkSessionManager.state.value
        assertTrue(WalkSessionManager.isRunning)
        assertTrue(etat.active)
        assertEquals(t0, etat.startedAtMillis)
        assertEquals(0L, etat.steps)
    }

    @Test
    fun `pushSteps ne compte que le delta du capteur cumule`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.pushSteps(totalSteps = 1_050L, nowMillis = t0 + 60_000L)

        val etat = WalkSessionManager.state.value
        assertEquals(50L, etat.steps)
        // GPS absent : la distance est estimée à partir de la foulée.
        assertEquals(37.5, etat.distanceMeters, 0.01)
    }

    @Test
    fun `pushSteps ignore une remise a zero du capteur`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.pushSteps(totalSteps = 900L, nowMillis = t0 + 1_000L)

        assertEquals(0L, WalkSessionManager.state.value.steps)
    }

    @Test
    fun `pushSteps sans session ne cree pas d etat`() {
        WalkSessionManager.pushSteps(totalSteps = 5_000L, nowMillis = t0)

        val etat = WalkSessionManager.state.value
        assertEquals(0L, etat.steps)
        assertFalse(etat.active)
    }

    @Test
    fun `pushLocation alimente le trace et la distance GPS`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.pushLocation(GeoPoint(45.5017, -73.5673, 5f, t0))
        WalkSessionManager.pushLocation(GeoPoint(45.5019, -73.5673, 5f, t0 + 20_000L))

        val etat = WalkSessionManager.state.value
        assertTrue(etat.usingGps)
        assertEquals(2, etat.route.size)
        assertTrue("distance GPS attendue > 10 m", etat.distanceMeters > 10.0)
    }

    @Test
    fun `pause puis resume reprennent la session sans perdre les pas`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.pushSteps(totalSteps = 1_040L, nowMillis = t0 + 30_000L)

        WalkSessionManager.pause(nowMillis = t0 + 40_000L)
        val enPause = WalkSessionManager.state.value
        assertTrue(enPause.paused)
        assertEquals(40L, enPause.steps)

        // Les pas faits pendant la pause ne rejoignent pas la marche.
        WalkSessionManager.pushSteps(totalSteps = 1_060L, nowMillis = t0 + 50_000L)
        assertEquals(40L, WalkSessionManager.state.value.steps)

        WalkSessionManager.resume(nowMillis = t0 + 60_000L)
        val reprise = WalkSessionManager.state.value
        assertFalse(reprise.paused)
        assertEquals(40L, reprise.steps)
    }

    @Test
    fun `refresh recalcule la duree ecoulee`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.refresh(nowMillis = t0 + 12_000L)

        assertEquals(12_000L, WalkSessionManager.state.value.elapsedMillis)
    }

    @Test
    fun `finish sans session renvoie null`() {
        assertNull(WalkSessionManager.finish(nowMillis = t0))
    }

    @Test
    fun `finish ecarte une session trop courte pour etre enregistree`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)

        // 5 s pile : aucun pas, aucune distance, la borne n'est pas franchie.
        assertNull(WalkSessionManager.finish(nowMillis = t0 + 5_000L))
        assertFalse(WalkSessionManager.isRunning)
        assertEquals(0L, WalkSessionManager.state.value.steps)
    }

    @Test
    fun `finish enregistre une session qui a dure plus de cinq secondes`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)

        val enregistree = WalkSessionManager.finish(nowMillis = t0 + 6_000L)

        assertNotNull(enregistree)
        assertFalse(enregistree!!.active)
        assertEquals(6_000L, enregistree.elapsedMillis)
        assertFalse(WalkSessionManager.isRunning)
        assertEquals(0L, WalkSessionManager.state.value.elapsedMillis)
    }

    @Test
    fun `finish enregistre une session avec des pas`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.pushSteps(totalSteps = 1_120L, nowMillis = t0 + 20_000L)

        val enregistree = WalkSessionManager.finish(nowMillis = t0 + 90_000L)

        assertNotNull(enregistree)
        assertEquals(120L, enregistree!!.steps)
        assertEquals(90.0, enregistree.distanceMeters, 0.01)
        assertFalse(WalkSessionManager.isRunning)
    }

    @Test
    fun `reset efface une session en cours`() {
        WalkSessionManager.begin(strideMeters = 0.75, currentTotalSteps = 1_000L, nowMillis = t0)
        WalkSessionManager.pushSteps(totalSteps = 1_010L, nowMillis = t0 + 1_000L)

        WalkSessionManager.reset()

        assertFalse(WalkSessionManager.isRunning)
        assertEquals(0L, WalkSessionManager.state.value.steps)
        assertFalse(WalkSessionManager.state.value.active)
    }
}

package com.orbit.pedometer.walk

import android.Manifest
import android.app.Application
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.OrbitApplication
import com.orbit.pedometer.sensor.SensorReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Une marche combine deux sources réelles : les pas du capteur et le GPS
 * (facultatif). Ces tests démarrent le vrai service, lui livrent de vraies
 * positions et de vrais pas, puis vérifient ce qui est réellement enregistré.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkSessionServiceTest {
    private lateinit var app: OrbitApplication
    private lateinit var manager: LocationManager
    private lateinit var controller: org.robolectric.android.controller.ServiceController<WalkSessionService>

    private val service get() = controller.get()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Application>() as OrbitApplication
        manager = app.getSystemService(LocationManager::class.java)
        WalkSessionManager.reset()
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        io { app.container.walkRepository.clearAll() }
        shadowOf(app).clearStartedServices()
    }

    @After
    fun tearDown() {
        if (::controller.isInitialized) runCatching { controller.destroy() }
        WalkSessionManager.reset()
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun <T : Any> await(
        what: String,
        timeoutMs: Long = 5_000,
        block: () -> T?,
    ): T {
        val limit = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limit) {
            idle()
            block()?.let { return it }
            Thread.sleep(5)
        }
        throw AssertionError("délai dépassé en attendant : $what")
    }

    private fun startWalk(gps: Boolean = true): WalkSessionService {
        controller = Robolectric.buildService(WalkSessionService::class.java).create()
        idle()
        await("marche active") { WalkSessionManager.state.value.takeIf { it.active } }
        if (gps) await("GPS demandé") { if (gpsRequests().isNotEmpty()) true else null }
        return service
    }

    private fun command(action: String) {
        service.onStartCommand(Intent(app, WalkSessionService::class.java).setAction(action), 0, 1)
        idle()
    }

    private fun gpsRequests() = shadowOf(manager).getLegacyLocationRequests(LocationManager.GPS_PROVIDER)

    private fun savedWalks() = io { app.container.walkRepository.snapshot() }

    private fun location(
        latitude: Double,
        longitude: Double,
    ): Location =
        Location(LocationManager.GPS_PROVIDER).apply {
            this.latitude = latitude
            this.longitude = longitude
            accuracy = 5f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }

    /** Vrais pas du capteur, écrits par le dépôt réel : la marche les observe. */
    private fun walkSteps(steps: Long) {
        val bootMarker = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        io {
            app.container.stepsRepository.ingest(
                SensorReading(value = 5_000f, eventEpochMillis = System.currentTimeMillis(), bootMarker = bootMarker),
            )
            app.container.stepsRepository.ingest(
                SensorReading(
                    value = 5_000f + steps,
                    eventEpochMillis = System.currentTimeMillis(),
                    bootMarker = bootMarker,
                ),
            )
        }
    }

    @Test
    fun `le demarrage ouvre une marche et demande le GPS`() {
        startWalk()

        assertEquals(WalkNotifications.NOTIFICATION_ID, shadowOf(service).lastForegroundNotificationId)
        assertTrue("le GPS doit être demandé pendant la marche", gpsRequests().isNotEmpty())
        assertFalse(WalkSessionManager.state.value.paused)
    }

    @Test
    fun `un point GPS livre par le systeme est ajoute a la trace`() {
        startWalk()

        // Robolectric ne livre qu'une position par fournisseur : le cumul de
        // plusieurs points est couvert par les tests du domaine.
        shadowOf(manager).simulateLocation(location(45.5019, -73.5674))

        val snapshot =
            await("point GPS enregistré") {
                WalkSessionManager.state.value.takeIf { it.route.isNotEmpty() }
            }
        assertEquals(45.5019, snapshot.route.last().latitude, 1e-4)
        assertEquals(-73.5674, snapshot.route.last().longitude, 1e-4)
        assertTrue("le GPS est utilisé", snapshot.usingGps)
    }

    @Test
    fun `la pause coupe le GPS et la reprise le rallume`() {
        startWalk()

        command(WalkSessionService.ACTION_PAUSE)
        assertTrue(WalkSessionManager.state.value.paused)
        // Laisse un éventuel enregistrement en cours se terminer : la pause
        // doit gagner, sinon le GPS resterait allumé sans raison.
        Thread.sleep(200)
        assertTrue("aucune demande GPS pendant la pause", gpsRequests().isEmpty())

        val frozen = WalkSessionManager.state.value.route.size
        shadowOf(manager).simulateLocation(location(45.5037, -73.5674))
        Thread.sleep(200)
        assertEquals(
            "un point reçu pendant la pause est ignoré",
            frozen,
            WalkSessionManager.state.value.route.size,
        )

        command(WalkSessionService.ACTION_RESUME)
        assertFalse(WalkSessionManager.state.value.paused)
        assertTrue("le GPS revient à la reprise", gpsRequests().isNotEmpty())
    }

    @Test
    fun `l arret enregistre la marche avec ses pas et ferme le service`() {
        startWalk()
        walkSteps(120)
        await("pas rattachés à la marche") {
            WalkSessionManager.state.value.takeIf { it.steps >= 120 }
        }

        command(WalkSessionService.ACTION_STOP)

        val walks = await("marche enregistrée") { savedWalks().takeIf { it.size == 1 } }
        assertEquals(1, walks.size)
        assertTrue("les pas réels sont enregistrés", walks.first().steps >= 120)
        assertFalse(WalkSessionManager.isRunning)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `une destruction en pleine marche sauvegarde la session`() {
        startWalk()
        walkSteps(80)
        await("pas rattachés à la marche") {
            WalkSessionManager.state.value.takeIf { it.steps >= 80 }
        }

        controller.destroy()

        val walks = await("marche récupérée après interruption") { savedWalks().takeIf { it.size == 1 } }
        assertEquals(1, walks.size)
        assertTrue(walks.first().steps >= 80)
    }

    @Test
    fun `une marche deja en pause ne rallume jamais le GPS`() {
        val now = System.currentTimeMillis()
        WalkSessionManager.begin(0.7, 0L, now)
        WalkSessionManager.pause(now)

        startWalk(gps = false)
        Thread.sleep(300)

        assertTrue(WalkSessionManager.state.value.paused)
        assertTrue("le GPS doit rester coupé tant que la marche est en pause", gpsRequests().isEmpty())
    }

    @Test
    fun `sans permission la marche fonctionne sans GPS`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        startWalk(gps = false)

        assertTrue(WalkSessionManager.state.value.active)
        assertTrue("aucune demande GPS sans permission", gpsRequests().isEmpty())
    }
}

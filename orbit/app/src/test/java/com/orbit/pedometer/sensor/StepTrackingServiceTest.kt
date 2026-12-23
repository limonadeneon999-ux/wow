package com.orbit.pedometer.sensor

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.OrbitApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * Le service de suivi est le seul endroit qui écrit des pas en production.
 * Ces tests l'exécutent réellement, avec un vrai `SensorManager` simulé par
 * Robolectric, une vraie base Room et un vrai DataStore : aucun faux
 * dépôt, aucune doublure de code applicatif.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StepTrackingServiceTest {
    private lateinit var app: OrbitApplication
    private lateinit var manager: SensorManager
    private lateinit var controller: org.robolectric.android.controller.ServiceController<StepTrackingService>

    private val service get() = controller.get()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Application>() as OrbitApplication
        manager = app.getSystemService(SensorManager::class.java)
        shadowOf(app).grantPermissions(
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        io {
            app.container.database.clearAllTables()
            app.container.settingsRepository.setDailyGoal(10_000)
            app.container.settingsRepository.setNotificationsEnabled(true)
            app.container.settingsRepository.setTrackingPaused(false)
            app.container.settingsRepository.setLastGoalNotifiedDay("")
        }
    }

    @After
    fun tearDown() {
        if (::controller.isInitialized) {
            runCatching { controller.destroy() }
        }
    }

    private fun addSensors(counter: Boolean = true) {
        if (counter) shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER))
        shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_DETECTOR))
    }

    private fun counterEvent(value: Float): SensorEvent {
        val event = ShadowSensorManagerAccess.event(1)
        event.sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        event.values[0] = value
        return event
    }

    private fun detectorEvent(): SensorEvent {
        val event = ShadowSensorManagerAccess.event(1)
        event.sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        event.values[0] = 1f
        return event
    }

    private fun startService(tracking: Boolean = true): StepTrackingService {
        controller = Robolectric.buildService(StepTrackingService::class.java).create()
        idle()
        await("notification de suivi") { shadowOf(service).lastForegroundNotification }
        if (tracking) {
            // Le capteur n'est enregistré qu'une fois les préférences lues :
            // c'est le signal fiable que le service a fini de s'initialiser.
            await("capteur enregistré") { if (shadowOf(manager).hasListener(service)) true else null }
        }
        return service
    }

    private fun trackingText(): String? =
        shadowOf(notificationManager()).getNotification(TrackingNotifications.TRACKING_ID)
            ?.extras
            ?.getCharSequence(android.app.Notification.EXTRA_TEXT)
            ?.toString()

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    /**
     * Fait avancer l'horloge du fil principal : les écritures de pas sont
     * regroupées, donc un pas compté n'apparaît qu'au prochain lot.
     */
    private fun advance(millis: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis))

    /** Attend qu'une condition devienne vraie en laissant tourner le fil principal. */
    private fun <T : Any> await(
        what: String,
        timeoutMs: Long = 5_000,
        block: () -> T?,
    ): T {
        val limit = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limit) {
            advance(500)
            block()?.let { return it }
            Thread.sleep(5)
        }
        throw AssertionError("délai dépassé en attendant : $what")
    }

    /** Robolectric exécute les tests sur le fil principal : Room refuse ce fil. */
    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun todaySteps(): Long = io { app.container.stepsRepository.todaySteps() }

    private fun baselineReady(): Boolean = io { app.container.database.trackerStateDao().get()?.lastSensorValue != null }

    private fun notificationManager() = app.getSystemService(NotificationManager::class.java)

    private fun activeIds(): Set<Int> = shadowOf(notificationManager()).activeNotifications.map { it.id }.toSet()

    @Test
    fun `le service démarre en premier plan avec la notification de suivi`() {
        addSensors()
        startService()

        assertEquals(TrackingNotifications.TRACKING_ID, shadowOf(service).lastForegroundNotificationId)
        assertTrue(shadowOf(service).isLastForegroundNotificationAttached())
        assertTrue(shadowOf(manager).hasListener(service))
    }

    @Test
    fun `une premiere lecture sert de reference puis les valeurs croissantes ajoutent des pas`() {
        addSensors()
        val service = startService()

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }
        assertEquals(0L, todaySteps())

        service.onSensorChanged(counterEvent(1_012f))
        await("12 pas comptés") { todaySteps().takeIf { it == 12L } }
        assertEquals(12L, todaySteps())
    }

    @Test
    fun `les lectures rapprochees sont ecrites en un seul lot sans perdre de pas`() {
        addSensors()
        val service = startService()

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }

        service.onSensorChanged(counterEvent(1_010f))
        service.onSensorChanged(counterEvent(1_020f))
        service.onSensorChanged(counterEvent(1_030f))
        idle()

        // Le lot attend : trois événements en quelques millisecondes ne doivent
        // pas ouvrir trois transactions Room.
        assertEquals(0L, todaySteps())

        advance(5_100)
        await("30 pas comptés en un seul lot") { todaySteps().takeIf { it == 30L } }
    }

    @Test
    fun `lextinction puis le rallumage de l ecran ne coupe pas le comptage`() {
        addSensors()
        val service = startService()

        service.onSensorChanged(counterEvent(2_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }

        // Écran éteint : le capteur repasse en mode regroupé. Écran rallumé :
        // retour à zéro latence. Aucun des deux passages ne doit perdre le fil.
        val screenAware =
            shadowOf(app).registeredReceivers.any { wrapper ->
                wrapper.intentFilter.hasAction(android.content.Intent.ACTION_SCREEN_OFF) &&
                    wrapper.intentFilter.hasAction(android.content.Intent.ACTION_SCREEN_ON)
            }
        assertTrue("le service doit écouter l'écran pour ajuster le regroupement", screenAware)

        app.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF))
        idle()
        assertTrue(shadowOf(manager).hasListener(service))
        app.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_SCREEN_ON))
        idle()
        assertTrue(shadowOf(manager).hasListener(service))

        service.onSensorChanged(counterEvent(2_025f))
        await("25 pas comptés après le cycle écran") { todaySteps().takeIf { it == 25L } }
        assertEquals(25L, todaySteps())
    }

    @Test
    fun `une pause temporaire programme sa reprise sans attendre minuit`() {
        addSensors()
        val service = startService()
        await("capteur enregistré") { if (shadowOf(manager).hasListener(service)) true else null }

        val snooze =
            android.content.Intent(app, StepTrackingService::class.java)
                .setAction(StepTrackingService.ACTION_SNOOZE_PAUSE)
        service.onStartCommand(snooze, 0, 2)

        val until =
            await("pause temporaire enregistrée") {
                io { app.container.settingsRepository.current().pausedUntilMillis }.takeIf { it > 0L }
            }
        val pauseMinutes = (until - System.currentTimeMillis()) / 60_000L
        assertTrue("pause de $pauseMinutes minutes", pauseMinutes in 58L..60L)

        val midnightMinutes =
            com.orbit.pedometer.domain.DayBoundary.millisUntilNextCheck(
                System.currentTimeMillis(),
                java.time.ZoneId.systemDefault(),
                21,
            ) / 60_000L
        val nextCheck =
            shadowOf(android.os.Looper.getMainLooper()).nextScheduledTaskTime.toMillis() -
                android.os.SystemClock.uptimeMillis()
        if (midnightMinutes > 65) {
            assertTrue(
                "la reprise est prévue dans ${nextCheck / 60_000} min, pas à minuit",
                nextCheck <= 61 * 60_000L,
            )
        }
    }

    @Test
    fun `mettre en pause depuis les reglages arrete vraiment le capteur`() {
        addSensors()
        val service = startService()
        await("capteur enregistré") { if (shadowOf(manager).hasListener(service)) true else null }

        io { app.container.settingsRepository.setTrackingPaused(true) }
        await("capteur retiré après la pause") {
            if (shadowOf(manager).hasListener(service)) null else true
        }

        io { app.container.settingsRepository.setTrackingPaused(false) }
        await("capteur réenregistré après la reprise") {
            if (shadowOf(manager).hasListener(service)) true else null
        }
    }

    @Test
    fun `le lot en attente est ecrit quand le service s arrete`() {
        addSensors()
        val service = startService()

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }

        service.onSensorChanged(counterEvent(1_040f))
        idle()
        assertEquals("le lot attend encore", 0L, todaySteps())

        service.onDestroy()

        await("40 pas écrits malgré l'arrêt") { todaySteps().takeIf { it == 40L } }
    }

    @Test
    fun `un gros bond de pas est ecrit sans attendre la fin du lot`() {
        addSensors()
        val service = startService()

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }

        service.onSensorChanged(counterEvent(1_200f))
        await("200 pas écrits immédiatement") { todaySteps().takeIf { it == 200L } }
    }

    @Test
    fun `la meme valeur repetee ne compte jamais deux fois`() {
        addSensors()
        val service = startService()

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }
        service.onSensorChanged(counterEvent(1_012f))
        await("12 pas comptés") { todaySteps().takeIf { it == 12L } }

        repeat(3) {
            service.onSensorChanged(counterEvent(1_012f))
            idle()
        }
        Thread.sleep(200)
        idle()
        assertEquals(12L, todaySteps())
    }

    @Test
    fun `aucune lecture nest enregistree quand le suivi est en pause`() {
        addSensors()
        io { app.container.settingsRepository.setTrackingPaused(true) }
        val service = startService(tracking = false)
        await("notification de pause") {
            trackingText()?.takeIf { it.contains("suspendu", ignoreCase = true) }
        }

        service.onSensorChanged(counterEvent(1_000f))
        service.onSensorChanged(counterEvent(1_050f))
        Thread.sleep(300)
        idle()

        assertEquals(0L, todaySteps())
        assertFalse(shadowOf(manager).hasListener(service))
    }

    @Test
    fun `le detecteur de pas ne ajoute jamais de pas`() {
        addSensors()
        val service = startService()

        repeat(5) { service.onSensorChanged(detectorEvent()) }
        Thread.sleep(200)
        idle()

        assertEquals(0L, todaySteps())
    }

    @Test
    fun `l objectif atteint poste une notification une seule fois par jour`() {
        addSensors()
        // 500 est le plus petit objectif accepté par les préférences.
        io { app.container.settingsRepository.setDailyGoal(500) }
        val service = startService()
        assertTrue(
            "la permission de notification doit être accordée dans ce test",
            ActivityRecognitionPermission.canPostNotifications(service),
        )

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }
        service.onSensorChanged(counterEvent(1_600f))
        await("600 pas comptés") { todaySteps().takeIf { it == 600L } }

        await("notification d'objectif") { activeIds().takeIf { TrackingNotifications.GOAL_ID in it } }
        val day = io { app.container.clock.today().toString() }
        assertEquals(day, io { app.container.settingsRepository.current().lastGoalNotifiedDay })

        notificationManager().cancel(TrackingNotifications.GOAL_ID)
        service.onSensorChanged(counterEvent(1_700f))
        await("pas supplémentaires comptés") { todaySteps().takeIf { it == 700L } }
        Thread.sleep(200)
        idle()
        assertFalse(
            "l'objectif ne doit pas être annoncé deux fois le même jour",
            TrackingNotifications.GOAL_ID in activeIds(),
        )
    }

    @Test
    fun `la commande arret retire le premier plan et arrete le service`() {
        addSensors()
        val service = startService()

        service.onStartCommand(
            Intent(app, StepTrackingService::class.java).setAction(StepTrackingService.ACTION_STOP),
            0,
            1,
        )

        assertTrue(shadowOf(service).isStoppedBySelf)
        assertFalse(shadowOf(manager).hasListener(service))
    }

    @Test
    fun `la commande de pause bascule la preference et coupe le capteur`() {
        addSensors()
        val service = startService()
        assertTrue(shadowOf(manager).hasListener(service))

        service.onStartCommand(
            Intent(app, StepTrackingService::class.java).setAction(StepTrackingService.ACTION_TOGGLE_PAUSE),
            0,
            1,
        )

        await("capteur coupé après la pause") {
            if (!shadowOf(manager).hasListener(service)) true else null
        }
        assertTrue(io { app.container.settingsRepository.current().trackingPaused })
        assertFalse(shadowOf(manager).hasListener(service))
    }

    @Test
    fun `un redemarrage relit l objectif choisi entre temps`() {
        addSensors()
        val service = startService()

        io { app.container.settingsRepository.setDailyGoal(500) }
        service.onStartCommand(null, 0, 2)
        await("objectif relu dans la notification") {
            trackingText()?.takeIf { it.contains("objectif 500") }
        }

        service.onSensorChanged(counterEvent(1_000f))
        await("état du capteur enregistré") { if (baselineReady()) true else null }
        service.onSensorChanged(counterEvent(1_600f))

        await("notification d'objectif au nouveau seuil") {
            activeIds().takeIf { TrackingNotifications.GOAL_ID in it }
        }
    }

    @Test
    fun `le demarrage est refuse sans permission ou sans capteur`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        addSensors()
        StepTrackingService.start(app)
        assertNull("aucun service ne doit démarrer sans permission", shadowOf(app).nextStartedService)

        shadowOf(app).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        shadowOf(manager).removeSensor(manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER))
        StepTrackingService.start(app)
        assertNull("aucun service ne doit démarrer sans capteur", shadowOf(app).nextStartedService)
    }

    @Test
    fun `l arret statique nest envoye que si le suivi tourne`() {
        addSensors()
        StepTrackingService.stop(app)
        assertNull("rien à arrêter avant le démarrage", shadowOf(app).nextStartedService)

        startService()
        StepTrackingService.stop(app)
        val intent = shadowOf(app).nextStartedService
        assertNotNull(intent)
        assertEquals(StepTrackingService.ACTION_STOP, intent?.action)
    }
}

/** Robolectric expose `createSensorEvent` sur son ombre, pas sur la classe Android. */
private object ShadowSensorManagerAccess {
    fun event(values: Int): SensorEvent = org.robolectric.shadows.ShadowSensorManager.createSensorEvent(values)
}

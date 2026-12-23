package com.orbit.pedometer.sensor

import android.Manifest
import android.app.Application
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.OrbitApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * Après un redémarrage, Android diffuse `BOOT_COMPLETED` : le suivi doit
 * reprendre sans intervention, sauf si l'utilisateur l'a suspendu, si la
 * permission manque ou si l'appareil n'a pas de capteur.
 *
 * Le test envoie la vraie diffusion : c'est le récepteur déclaré dans le
 * manifeste qui répond, pas un appel direct à la classe.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BootReceiverTest {
    private lateinit var app: OrbitApplication
    private lateinit var manager: SensorManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Application>() as OrbitApplication
        manager = app.getSystemService(SensorManager::class.java)
        shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER))
        shadowOf(app).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        io { app.container.settingsRepository.setTrackingPaused(false) }
        shadowOf(app).clearStartedServices()
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun startedServiceClass(): String? {
        val limit = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < limit) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            shadowOf(app).nextStartedService?.let { return it.component?.className }
            Thread.sleep(5)
        }
        return null
    }

    /** Vérifie qu'aucun service n'est lancé pendant une fenêtre d'observation. */
    private fun assertNoServiceStarted() {
        val limit = System.currentTimeMillis() + 600
        while (System.currentTimeMillis() < limit) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertNull("aucun service ne doit démarrer", shadowOf(app).peekNextStartedService())
            Thread.sleep(10)
        }
    }

    @Test
    fun `le redemarrage relance le suivi`() {
        app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(StepTrackingService::class.java.name, startedServiceClass())
    }

    @Test
    fun `une mise a jour de lapplication relance aussi le suivi`() {
        app.sendBroadcast(Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertEquals(StepTrackingService::class.java.name, startedServiceClass())
    }

    @Test
    fun `un suivi suspendu nest pas relance`() {
        io { app.container.settingsRepository.setTrackingPaused(true) }
        app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNoServiceStarted()
    }

    @Test
    fun `sans permission le suivi nest pas relance`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNoServiceStarted()
    }

    @Test
    fun `sans capteur de pas le suivi nest pas relance`() {
        shadowOf(manager).removeSensor(manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER))
        app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNoServiceStarted()
    }

    @Test
    fun `une diffusion sans rapport est ignoree`() {
        app.sendBroadcast(Intent(Intent.ACTION_BATTERY_LOW))
        assertNoServiceStarted()
    }
}

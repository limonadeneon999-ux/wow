package com.orbit.pedometer.sensor

import android.Manifest
import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.location.LocationPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * Les deux seules briques qui parlent directement à Android sans test jusque-là :
 * la présence réelle des capteurs et l'état réel des permissions. Le reste
 * (`TrackingStatusResolver`, ordre des demandes) est déjà couvert.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidSensorsAndPermissionsTest {
    private lateinit var app: Application
    private lateinit var manager: SensorManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        manager = app.getSystemService(SensorManager::class.java)
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }

    @Test
    fun `sans capteur l application l annonce au lieu de compter`() {
        assertFalse(SensorSupport.hasStepCounter(app))
        assertFalse(SensorSupport.hasStepDetector(app))
        assertNull(SensorSupport.stepCounterSensor(app))
        assertNull(SensorSupport.stepDetectorSensor(app))
        assertEquals(SensorLabel.NONE, SensorLabel.detect(false, false))
    }

    @Test
    fun `un detecteur seul ne passe pas pour un compteur`() {
        shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_DETECTOR))
        assertFalse(SensorSupport.hasStepCounter(app))
        assertTrue(SensorSupport.hasStepDetector(app))
        assertNull(SensorSupport.stepCounterSensor(app))
        assertNotNull(SensorSupport.stepDetectorSensor(app))
        assertEquals(SensorLabel.DETECTOR_ONLY, SensorLabel.detect(false, true))
    }

    @Test
    fun `le compteur present est expose et prioritaire`() {
        shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER))
        shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_DETECTOR))
        assertTrue(SensorSupport.hasStepCounter(app))
        assertEquals(Sensor.TYPE_STEP_COUNTER, SensorSupport.stepCounterSensor(app)?.type)
        assertEquals(SensorLabel.COUNTER, SensorLabel.detect(true, true))
    }

    @Test
    fun `la localisation refusee reste refusee`() {
        assertFalse(LocationPermission.isGranted(app))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(LocationPermission.isGranted(app))
    }

    @Test
    fun `la reconnaissance d activite refusee est detectee`() {
        assertFalse(ActivityRecognitionPermission.isGranted(app))
        shadowOf(app).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        assertTrue(ActivityRecognitionPermission.isGranted(app))
    }

    @Test
    fun `les notifications refusees sont detectees`() {
        assertFalse(ActivityRecognitionPermission.canPostNotifications(app))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(ActivityRecognitionPermission.canPostNotifications(app))
    }
}

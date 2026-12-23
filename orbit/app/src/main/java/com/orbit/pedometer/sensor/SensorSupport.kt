package com.orbit.pedometer.sensor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class TrackingStatus { ACTIVE, PAUSED, PERMISSION_REQUIRED, SENSOR_UNAVAILABLE }

/** Décision pure, testable sans Android. */
object TrackingStatusResolver {
    fun resolve(
        hasSensor: Boolean,
        hasPermission: Boolean,
        paused: Boolean,
    ): TrackingStatus =
        when {
            !hasSensor -> TrackingStatus.SENSOR_UNAVAILABLE
            !hasPermission -> TrackingStatus.PERMISSION_REQUIRED
            paused -> TrackingStatus.PAUSED
            else -> TrackingStatus.ACTIVE
        }
}

/** Ce que l'appareil expose, dit sans jargon technique. */
enum class SensorLabel(val text: String) {
    COUNTER("Compteur de pas matériel"),
    DETECTOR_ONLY("Détecteur de pas uniquement"),
    NONE("Aucun capteur de pas"),

    ;

    companion object {
        fun detect(
            counter: Boolean,
            detector: Boolean,
        ): SensorLabel =
            when {
                counter -> COUNTER
                detector -> DETECTOR_ONLY
                else -> NONE
            }
    }
}

object SensorSupport {
    fun hasStepCounter(context: Context): Boolean {
        val manager = context.getSystemService(SensorManager::class.java) ?: return false
        return manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    fun hasStepDetector(context: Context): Boolean {
        val manager = context.getSystemService(SensorManager::class.java) ?: return false
        return manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null
    }

    /** Décision unique : le compteur prime, le détecteur prend le relais. */
    fun arbitration(context: Context): SensorArbitration.Decision = SensorArbitration.decide(hasStepCounter(context), hasStepDetector(context))

    fun stepCounterSensor(context: Context): Sensor? = context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    fun stepDetectorSensor(context: Context): Sensor? = context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
}

object ActivityRecognitionPermission {
    val isRuntimePermission: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun isGranted(context: Context): Boolean {
        if (!isRuntimePermission) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Permission à demander pour démarrer le suivi. Android 10 rend la
     * reconnaissance d'activité obligatoire ; Android 13 ajoute la permission
     * de notification, sans laquelle la notification du service reste invisible.
     */
    fun firstRequest(sdkInt: Int = Build.VERSION.SDK_INT): String? = if (sdkInt >= Build.VERSION_CODES.Q) Manifest.permission.ACTIVITY_RECOGNITION else null

    fun followUp(
        sdkInt: Int = Build.VERSION.SDK_INT,
        activityGranted: Boolean,
    ): String? = if (sdkInt >= Build.VERSION_CODES.TIRAMISU && activityGranted) Manifest.permission.POST_NOTIFICATIONS else null

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }
}

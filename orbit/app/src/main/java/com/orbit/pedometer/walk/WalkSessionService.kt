package com.orbit.pedometer.walk

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.orbit.pedometer.OrbitApplication
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.core.OrbitLog
import com.orbit.pedometer.domain.AutoWalk
import com.orbit.pedometer.domain.GpsSampling
import com.orbit.pedometer.domain.LongWalkAlert
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.location.LocationPermission
import com.orbit.pedometer.sensor.ActivityRecognitionPermission
import com.orbit.pedometer.sensor.TrackingNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Service de premier plan d'une marche : GPS (si autorisé) + pas réels.
 * Le service s'arrête de lui-même dès que la marche est terminée.
 */
class WalkSessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var container: AppContainer
    private var ticker: Job? = null
    private var locationListener: LocationListener? = null
    private var locationManager: LocationManager? = null
    private var lastNotificationAt = 0L
    private var economyMode = false
    private var longAlertSent = false
    private var lastSteps = 0L

    override fun onCreate() {
        super.onCreate()
        container = (application as OrbitApplication).container
        TrackingNotifications.ensureChannels(this)
        WalkNotifications.ensureChannel(this)
        startInForeground(WalkSessionManager.state.value)
        scope.launch { beginSession() }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                WalkSessionManager.pause(System.currentTimeMillis())
                // Aucun point n'est accepté pendant la pause : couper le GPS
                // évite de consommer la batterie pour rien.
                stopLocationUpdates()
                WalkNotifications.update(this, WalkSessionManager.state.value)
            }
            ACTION_RESUME -> {
                WalkSessionManager.resume(System.currentTimeMillis())
                startLocationUpdates()
                WalkNotifications.update(this, WalkSessionManager.state.value)
            }
            ACTION_STOP -> finishSession()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (WalkSessionManager.isRunning) {
            val snapshot = WalkSessionManager.finish(System.currentTimeMillis())
            persist(snapshot)
        }
        stopLocationUpdates()
        ticker?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun beginSession() {
        if (WalkSessionManager.isRunning) {
            startTicker()
            startLocationUpdates()
            startStepCollection()
            return
        }
        val settings = container.settingsRepository.current()
        val todaySteps = container.stepsRepository.todaySteps()
        WalkSessionManager.begin(settings.strideMeters, todaySteps, System.currentTimeMillis())
        container.walkDraftStore.begin()
        startStepCollection()
        startLocationUpdates()
        startTicker()
        WalkNotifications.update(this, WalkSessionManager.state.value)
    }

    private fun startStepCollection() {
        scope.launch {
            container.stepsRepository.history.collect { history ->
                val today = container.clock.today()
                val steps = history.firstOrNull { it.date == today }?.steps ?: return@collect
                WalkSessionManager.pushSteps(steps, System.currentTimeMillis())
            }
        }
    }

    private fun startLocationUpdates() {
        // Une pause peut arriver pendant l'enregistrement : ne jamais rallumer le GPS.
        if (WalkSessionManager.state.value.paused) return
        if (!LocationPermission.isGranted(this)) return
        if (locationListener != null) return
        val manager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = manager
        val listener =
            object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val point =
                        GeoPoint(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 99f,
                            timeMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        )
                    WalkSessionManager.pushLocation(point)
                    container.walkDraftStore.append(point)
                }

                override fun onProviderEnabled(provider: String) = Unit

                override fun onProviderDisabled(provider: String) = Unit

                @Deprecated("Obsolète depuis API 29")
                override fun onStatusChanged(
                    provider: String?,
                    status: Int,
                    extras: Bundle?,
                ) = Unit
            }
        // L'écouteur est mémorisé avant les demandes : une pause concurrente
        // doit toujours pouvoir le retirer.
        locationListener = listener
        try {
            val interval = GpsSampling.intervalMillis(economyMode)
            val minDistance = GpsSampling.minDistanceMeters(economyMode)
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    interval,
                    minDistance,
                    listener,
                    Looper.getMainLooper(),
                )
            }
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    interval * 2,
                    minDistance * 3,
                    listener,
                    Looper.getMainLooper(),
                )
            }
        } catch (error: SecurityException) {
            OrbitLog.w(TAG, "Localisation refusée pendant la marche", error)
        } catch (error: IllegalArgumentException) {
            OrbitLog.w(TAG, "Fournisseur de localisation indisponible", error)
        }
        // Une pause survenue pendant l'enregistrement doit l'emporter.
        if (WalkSessionManager.state.value.paused) stopLocationUpdates()
    }

    private fun stopLocationUpdates() {
        val listener = locationListener ?: return
        try {
            locationManager?.removeUpdates(listener)
        } catch (error: Exception) {
            OrbitLog.w(TAG, "Arrêt des mises à jour GPS impossible", error)
        }
        locationListener = null
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker =
            scope.launch {
                while (isActive) {
                    delay(1_000L)
                    val now = System.currentTimeMillis()
                    WalkSessionManager.refresh(now)
                    var snapshot = WalkSessionManager.state.value
                    val settings = runCatching { container.settingsRepository.current() }.getOrNull()

                    if (snapshot.active && settings != null && settings.autoWalkEnabled) {
                        val silence = if (snapshot.lastStepAtMillis > 0L) now - snapshot.lastStepAtMillis else 0L
                        if (!snapshot.paused && AutoWalk.shouldPause(silence) && snapshot.lastStepAtMillis > 0L) {
                            WalkSessionManager.pause(now)
                            snapshot = WalkSessionManager.state.value
                        }
                        if (snapshot.paused && snapshot.steps > lastSteps) {
                            WalkSessionManager.resume(now)
                            snapshot = WalkSessionManager.state.value
                        }
                        if (LongWalkAlert.shouldAlert(
                                durationMillis = snapshot.elapsedMillis,
                                alreadyAlerted = longAlertSent,
                                enabled = settings.longWalkAlertEnabled,
                            )
                        ) {
                            longAlertSent = true
                            WalkNotifications.longWalk(this@WalkSessionService, snapshot.elapsedMillis / 60_000L)
                        }
                        val economy = GpsSampling.useEconomyMode(snapshot.elapsedMillis, batteryPercent())
                        if (economy != economyMode) {
                            economyMode = economy
                            stopLocationUpdates()
                            startLocationUpdates()
                        }
                    }
                    lastSteps = snapshot.steps
                    container.walkDraftStore.updateStats(snapshot, now)
                    // Une notification par seconde serait inutilement bavarde.
                    if (now - lastNotificationAt >= NOTIFICATION_INTERVAL_MS) {
                        lastNotificationAt = now
                        WalkNotifications.update(this@WalkSessionService, snapshot)
                    }
                }
            }
    }

    private fun batteryPercent(): Int? {
        val manager = getSystemService(android.os.BatteryManager::class.java) ?: return null
        val level = manager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return level.takeIf { it in 0..100 }
    }

    private fun finishSession() {
        val endedAt = System.currentTimeMillis()
        val snapshot = WalkSessionManager.finish(endedAt)
        persist(snapshot)
        stopLocationUpdates()
        ticker?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun persist(snapshot: WalkSnapshot?) {
        if (snapshot == null) {
            container.walkDraftStore.clear()
            return
        }
        val endedAt = System.currentTimeMillis()
        container.applicationScope.launch {
            runCatching { container.walkRepository.save(snapshot, endedAt) }
                .onSuccess { container.walkDraftStore.clear() }
                .onFailure { OrbitLog.e(TAG, "Enregistrement de la marche impossible", it) }
        }
    }

    private fun startInForeground(snapshot: WalkSnapshot) {
        val type =
            if (LocationPermission.isGranted(this)) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            }
        try {
            ServiceCompat.startForeground(
                this,
                WalkNotifications.NOTIFICATION_ID,
                WalkNotifications.build(this, snapshot),
                type,
            )
        } catch (error: Exception) {
            OrbitLog.e(TAG, "Impossible de démarrer la marche au premier plan", error)
            stopSelf()
        }
    }

    companion object {
        private const val TAG = "WalkSessionService"
        private const val NOTIFICATION_INTERVAL_MS = 5_000L

        const val ACTION_START = "com.orbit.pedometer.action.WALK_START"
        const val ACTION_PAUSE = "com.orbit.pedometer.action.WALK_PAUSE"
        const val ACTION_RESUME = "com.orbit.pedometer.action.WALK_RESUME"
        const val ACTION_STOP = "com.orbit.pedometer.action.WALK_STOP"

        fun start(context: Context) {
            if (!ActivityRecognitionPermission.isGranted(context)) return
            val intent = Intent(context, WalkSessionService::class.java).setAction(ACTION_START)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (error: Exception) {
                OrbitLog.e(TAG, "Démarrage de la marche refusé par le système", error)
            }
        }

        fun pause(context: Context) = send(context, ACTION_PAUSE)

        fun resume(context: Context) = send(context, ACTION_RESUME)

        fun stop(context: Context) = send(context, ACTION_STOP)

        private fun send(
            context: Context,
            action: String,
        ) {
            if (!WalkSessionManager.isRunning) return
            try {
                context.startService(Intent(context, WalkSessionService::class.java).setAction(action))
            } catch (error: Exception) {
                OrbitLog.e(TAG, "Action de marche impossible", error)
            }
        }
    }
}

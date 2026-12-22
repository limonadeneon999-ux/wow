package com.orbit.pedometer.sensor

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.orbit.pedometer.OrbitApplication
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.core.OrbitLog
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.PauseWindow
import com.orbit.pedometer.domain.SummaryPolicy
import com.orbit.pedometer.walk.WalkSessionManager
import com.orbit.pedometer.walk.WalkSessionService
import com.orbit.pedometer.widget.OrbitWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * Service de premier plan qui écoute `TYPE_STEP_COUNTER`.
 *
 * Le capteur matériel ne consomme presque rien : aucun réveil périodique,
 * aucune lecture d'accéléromètre. Android peut tuer le processus : la valeur du
 * capteur étant cumulative, les pas manqués sont récupérés à la lecture suivante.
 */
class StepTrackingService : LifecycleService(), SensorEventListener {
    private val container: AppContainer get() = (application as OrbitApplication).container
    private val handler = Handler(Looper.getMainLooper())

    private var sensor: Sensor? = null
    private var registered = false
    private var paused = false
    private var goal = UserSettings.DEFAULT_DAILY_GOAL
    private var currentSteps = 0L

    @Volatile
    private var lastRawValue: Float? = null
    private var lastNotifiedSteps = -1L
    private var lastNotificationAt = 0L
    private var lastGoalNotifiedDay: String? = null
    private var notificationsEnabled = true
    private var autoWalkEnabled = false
    private var detector: Sensor? = null
    private var detectorCount = 0L
    private var counterBaseline: Float? = null
    private var detectorBaseline = 0L
    private var lastSensorNote: String? = null
    private var lastNoteAt = 0L
    private val cadence = com.orbit.pedometer.domain.CadenceDetector()

    private val dayCheck =
        object : Runnable {
            override fun run() {
                lifecycleScope.launch { refreshDayBoundary() }
            }
        }

    override fun onCreate() {
        super.onCreate()
        running = true
        TrackingNotifications.ensureChannels(this)
        sensor = SensorSupport.stepCounterSensor(this)
        detector = SensorSupport.stepDetectorSensor(this)
        startInForeground()
        lifecycleScope.launch {
            val settings = container.settingsRepository.current()
            goal = settings.dailyGoal
            paused = settings.trackingPaused
            notificationsEnabled = settings.notificationsEnabled
            autoWalkEnabled = settings.autoWalkEnabled
            lastGoalNotifiedDay = settings.lastGoalNotifiedDay
            container.stepsRepository.closeDayIfNeeded()
            currentSteps = container.stepsRepository.todaySteps()
            applyTrackingState()
            updateNotification(force = true)
            scheduleDayCheck()
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingAndSelf()
                return Service.START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> lifecycleScope.launch { togglePause() }
            ACTION_SNOOZE_PAUSE ->
                lifecycleScope.launch {
                    val until = PauseWindow.until(System.currentTimeMillis())
                    container.settingsRepository.setTrackingPaused(true, System.currentTimeMillis())
                    container.settingsRepository.setPausedUntil(until)
                    paused = true
                    lastRawValue = null
                    applyTrackingState()
                    updateNotification(force = true)
                }
            else ->
                lifecycleScope.launch {
                    container.stepsRepository.closeDayIfNeeded()
                    val settings = container.settingsRepository.current()
                    goal = settings.dailyGoal
                    paused = settings.trackingPaused
                    notificationsEnabled = settings.notificationsEnabled
                    currentSteps = container.stepsRepository.todaySteps()
                    applyTrackingState()
                    updateNotification(force = true)
                    scheduleDayCheck()
                }
        }
        return Service.START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (paused) return
        if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            detectorCount += 1
            SensorJournal.record(this, "detector count=$detectorCount")
            maybePublishSensorNote()
            return
        }
        val value = event.values.firstOrNull() ?: return
        if (!value.isFinite()) return
        // Le capteur peut répéter la même valeur (regroupement, écran éteint) :
        // inutile d'ouvrir une transaction pour un delta nul.
        if (value == lastRawValue) return
        lastRawValue = value
        val bootMarker = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val eventEpoch = bootMarker + event.timestamp / 1_000_000L
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val result =
                    container.stepsRepository.ingest(
                        SensorReading(value = value, eventEpochMillis = eventEpoch, bootMarker = bootMarker),
                    )
                currentSteps = result.todaySteps
                if (result.update.delta > 0) {
                    maybeNotifyGoal(result.todaySteps)
                    val now = System.currentTimeMillis()
                    val spm = cadence.onSteps(result.todaySteps, now)
                    SensorJournal.record(
                        this@StepTrackingService,
                        "counter value=$value today=${result.todaySteps} delta=${result.update.delta} cadence=${spm.toInt()}",
                    )
                    maybeStartAutoWalk(spm, now)
                }
                maybePublishSensorNote()
                withContext(Dispatchers.Main) { updateNotification(force = false) }
            } catch (error: Exception) {
                OrbitLog.e(TAG, "Échec de l'enregistrement d'une lecture de pas", error)
            }
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    override fun onDestroy() {
        running = false
        unregisterSensor()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun applyTrackingState() {
        val allowed =
            sensor != null &&
                ActivityRecognitionPermission.isGranted(this) &&
                !paused
        if (allowed) registerSensor() else unregisterSensor()
    }

    private fun registerSensor() {
        if (registered) return
        val target = sensor ?: return
        val manager = getSystemService(SensorManager::class.java) ?: return
        registered = manager.registerListener(this, target, SensorManager.SENSOR_DELAY_NORMAL)
        // Le détecteur ne sert qu'à contrôler le compteur : jamais à additionner.
        detector?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    private fun unregisterSensor() {
        if (!registered) return
        getSystemService(SensorManager::class.java)?.unregisterListener(this)
        registered = false
        counterBaseline = null
        detectorBaseline = detectorCount
    }

    /** Compare compteur et détecteur ; publie une note seulement en cas d'écart réel. */
    private fun maybePublishSensorNote() {
        val counter = lastRawValue
        if (counter == null) return
        val baseline = counterBaseline
        if (baseline == null || counter < baseline) {
            counterBaseline = counter
            detectorBaseline = detectorCount
            return
        }
        val counterDelta = (counter - baseline).toLong()
        val detectorDelta = detectorCount - detectorBaseline
        val note = com.orbit.pedometer.domain.SensorReconciliation.note(counterDelta, detectorDelta)
        val now = System.currentTimeMillis()
        if (note != lastSensorNote && now - lastNoteAt > 10 * 60_000L) {
            lastSensorNote = note
            lastNoteAt = now
            container.sensorNotes.value = note
            SensorJournal.record(this, "note=$note counterDelta=$counterDelta detectorDelta=$detectorDelta")
        }
    }

    /** Démarrage automatique d'une marche sur cadence soutenue, jamais sans mouvement. */
    private fun maybeStartAutoWalk(
        spm: Double,
        nowMillis: Long,
    ) {
        if (!autoWalkEnabled) return
        if (WalkSessionManager.isRunning) return
        if (sensor == null || !ActivityRecognitionPermission.isGranted(this)) return
        if (!com.orbit.pedometer.domain.AutoWalk.shouldStart(spm, cadence.movingForMillis(nowMillis))) return
        cadence.reset()
        SensorJournal.record(this, "auto-walk start cadence=${spm.toInt()}")
        WalkSessionService.start(this)
    }

    /** Reprise automatique après une pause temporaire, sans alarme dédiée. */
    private suspend fun resumeIfSnoozeElapsed() {
        val settings = container.settingsRepository.current()
        if (!PauseWindow.shouldResume(settings.trackingPaused, settings.pausedUntilMillis, System.currentTimeMillis())) {
            return
        }
        container.settingsRepository.setTrackingPaused(false)
        paused = false
        lastRawValue = null
        applyTrackingState()
        updateNotification(force = true)
    }

    private suspend fun togglePause() {
        val settings = container.settingsRepository.current()
        val newPaused = !settings.trackingPaused
        container.settingsRepository.setTrackingPaused(newPaused)
        paused = newPaused
        lastRawValue = null
        applyTrackingState()
        updateNotification(force = true)
    }

    private suspend fun refreshDayBoundary() {
        resumeIfSnoozeElapsed()
        container.stepsRepository.closeDayIfNeeded()
        currentSteps = container.stepsRepository.todaySteps()
        updateNotification(force = true)
        maybeNotifyDailySummary()
        // Le widget doit basculer sur la nouvelle journée sans attendre un pas.
        com.orbit.pedometer.widget.OrbitWidgetProvider.requestUpdate(this, force = true)
        scheduleDayCheck()
    }

    /**
     * Bilan du soir : posté une seule fois par jour après 20 h, uniquement si
     * l'utilisateur a activé les notifications et a marché.
     */
    private suspend fun maybeNotifyDailySummary() {
        val now = java.time.ZonedDateTime.now(ZoneId.systemDefault())
        val today = now.toLocalDate().toString()
        val settings = container.settingsRepository.current()
        val shouldNotify =
            SummaryPolicy.shouldNotify(
                hour = now.hour,
                steps = currentSteps,
                notificationsEnabled = notificationsEnabled,
                lastNotifiedDay = settings.lastSummaryNotifiedDay,
                today = today,
                summaryHour = settings.summaryHour,
                goal = goal,
            )
        if (!shouldNotify) {
            maybeRemindDataGap(now, settings, today)
            return
        }
        container.settingsRepository.setLastSummaryNotifiedDay(today)
        TrackingNotifications.dailySummary(this, currentSteps, goal)
    }

    /**
     * Aucun pas depuis plusieurs jours : un seul rappel, discret, jamais si
     * l'utilisateur a coupé les notifications ni s'il a déjà marché aujourd'hui.
     */
    private suspend fun maybeRemindDataGap(
        now: java.time.ZonedDateTime,
        settings: com.orbit.pedometer.data.prefs.UserSettings,
        today: String,
    ) {
        if (!notificationsEnabled || currentSteps > 0L) return
        if (now.hour < settings.summaryHour.coerceIn(0, 23)) return
        if (settings.lastSummaryNotifiedDay == today) return
        val localToday = now.toLocalDate()
        val lastDay =
            runCatching {
                container.stepsRepository.historyPage(1, 0).firstOrNull()?.date
            }.getOrNull()
        val reminder = com.orbit.pedometer.domain.DataGapReminder
        if (!reminder.shouldRemind(lastDay, localToday, notificationsEnabled)) return
        val gap = reminder.daysWithoutData(lastDay, localToday)
        container.settingsRepository.setLastSummaryNotifiedDay(today)
        TrackingNotifications.dataGap(this, reminder.message(gap))
    }

    private fun scheduleDayCheck() {
        handler.removeCallbacks(dayCheck)
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val nextMidnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val delay = (nextMidnight - now).coerceIn(60_000L, 15 * 60_000L)
        handler.postDelayed(dayCheck, delay)
    }

    private suspend fun maybeNotifyGoal(steps: Long) {
        if (!notificationsEnabled || goal <= 0 || steps < goal) return
        val today = container.clock.today().toString()
        if (lastGoalNotifiedDay == today) return
        lastGoalNotifiedDay = today
        container.settingsRepository.setLastGoalNotifiedDay(today)
        TrackingNotifications.goalReached(this, steps, goal)
    }

    private fun updateNotification(force: Boolean) {
        val now = System.currentTimeMillis()
        val stepsChanged = currentSteps != lastNotifiedSteps
        val enoughTime = now - lastNotificationAt >= NOTIFICATION_INTERVAL_MS
        val enoughSteps = kotlin.math.abs(currentSteps - lastNotifiedSteps) >= 5
        if (!force && !(stepsChanged && (enoughTime || enoughSteps))) return
        lastNotifiedSteps = currentSteps
        lastNotificationAt = now
        OrbitWidgetProvider.requestUpdate(this)
        TrackingNotifications.notifyTracking(
            this,
            TrackingNotifications.tracking(this, currentSteps, goal, paused, sensor != null),
        )
    }

    private fun startInForeground() {
        val notification = TrackingNotifications.tracking(this, currentSteps, goal, paused, sensor != null)
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            } else {
                0
            }
        try {
            ServiceCompat.startForeground(this, TrackingNotifications.TRACKING_ID, notification, type)
        } catch (error: Exception) {
            OrbitLog.e(TAG, "Impossible de démarrer le service de premier plan", error)
            stopSelf()
        }
    }

    private fun stopTrackingAndSelf() {
        unregisterSensor()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "OrbitTracking"
        private const val NOTIFICATION_INTERVAL_MS = 15_000L

        const val ACTION_START = "com.orbit.pedometer.action.START"
        const val ACTION_STOP = "com.orbit.pedometer.action.STOP"
        const val ACTION_TOGGLE_PAUSE = "com.orbit.pedometer.action.TOGGLE_PAUSE"
        const val ACTION_SNOOZE_PAUSE = "com.orbit.pedometer.action.SNOOZE_PAUSE"

        @Volatile
        private var running = false

        fun start(context: Context) {
            if (!ActivityRecognitionPermission.isGranted(context)) return
            if (!SensorSupport.hasStepCounter(context)) return
            val intent = Intent(context, StepTrackingService::class.java).setAction(ACTION_START)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (error: Exception) {
                OrbitLog.e(TAG, "Démarrage du suivi refusé par le système", error)
            }
        }

        fun stop(context: Context) {
            if (!running) return
            val intent = Intent(context, StepTrackingService::class.java).setAction(ACTION_STOP)
            try {
                context.startService(intent)
            } catch (error: Exception) {
                OrbitLog.e(TAG, "Arrêt du suivi impossible", error)
            }
        }

        fun refresh(context: Context) {
            if (!running) return
            start(context)
        }
    }
}

package com.orbit.pedometer.sensor

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import com.orbit.pedometer.BuildConfig
import com.orbit.pedometer.OrbitApplication
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.core.OrbitLog
import com.orbit.pedometer.core.ScreenState
import com.orbit.pedometer.core.ServiceSafety
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.DayBoundary
import com.orbit.pedometer.domain.PauseWindow
import com.orbit.pedometer.domain.SummaryPolicy
import com.orbit.pedometer.walk.WalkSessionManager
import com.orbit.pedometer.walk.WalkSessionService
import com.orbit.pedometer.widget.OrbitWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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

    private val coalescer = com.orbit.pedometer.domain.ReadingCoalescer()

    @Volatile
    private var pendingValue: Float? = null

    @Volatile
    private var pendingTimestamp: Long = 0L

    private val flushTick =
        object : Runnable {
            override fun run() = flushPending(force = false)
        }

    private var registrationFailures = 0

    /**
     * L'écran change d'état : on réenregistre le capteur avec ou sans
     * regroupement matériel. Le compteur étant cumulatif, ce passage ne perd
     * aucun pas.
     */
    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                if (!registered) return
                unregisterSensor()
                applyTrackingState()
            }
        }

    private val retryRegistration =
        object : Runnable {
            override fun run() = applyTrackingState()
        }

    private var lastKnownDay: String = ""
    private var summaryHour = 20
    private var pausedUntilMillis = 0L

    private val dayCheck =
        object : Runnable {
            override fun run() = onDayCheck()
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
            summaryHour = settings.summaryHour
            pausedUntilMillis = settings.pausedUntilMillis
            lastKnownDay = container.clock.today().toString()
            container.stepsRepository.closeDayIfNeeded()
            currentSteps = container.stepsRepository.todaySteps()
            applyTrackingState()
            updateNotification(force = true)
            scheduleDayCheck()
        }
        followSettings()
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * Suit les préférences en direct : la tuile « Réglages rapides » et l'écran
     * des paramètres écrivent dans DataStore sans passer par le service. Sans
     * cette écoute, la pause n'aurait aucun effet sur le capteur.
     */
    private fun followSettings() {
        lifecycleScope.launch {
            container.settingsRepository.settings.collect { preferences ->
                val pausedChanged = preferences.trackingPaused != paused
                val changed =
                    pausedChanged ||
                        preferences.notificationsEnabled != notificationsEnabled ||
                        preferences.dailyGoal != goal
                if (!changed) return@collect
                paused = preferences.trackingPaused
                pausedUntilMillis = preferences.pausedUntilMillis
                notificationsEnabled = preferences.notificationsEnabled
                goal = preferences.dailyGoal
                if (pausedChanged) lastRawValue = null
                applyTrackingState()
                updateNotification(force = true)
                if (pausedChanged) scheduleDayCheck()
            }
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
            ACTION_TOGGLE_PAUSE -> launchGuarded("bascule de la pause") { togglePause() }
            ACTION_DAY_CHECK -> launchGuarded("vérification du jour") { refreshDayBoundary() }
            ACTION_SNOOZE_PAUSE ->
                launchGuarded("report de la pause") {
                    val until = PauseWindow.until(System.currentTimeMillis())
                    container.settingsRepository.setTrackingPaused(true, System.currentTimeMillis())
                    container.settingsRepository.setPausedUntil(until)
                    paused = true
                    pausedUntilMillis = until
                    lastRawValue = null
                    applyTrackingState()
                    updateNotification(force = true)
                    // La reprise doit tomber à l'heure dite, pas au prochain minuit.
                    scheduleDayCheck()
                }
            else ->
                launchGuarded("démarrage du suivi") {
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
            // Une ligne toutes les vingt détections : le journal reste lisible et
            // n'écrit pas dix mille fois par jour, même en debug.
            if (detectorCount % 20L == 0L) {
                SensorJournal.record(this, "detector count=$detectorCount")
            }
            maybePublishSensorNote()
            return
        }
        val value = event.values.firstOrNull() ?: return
        if (!value.isFinite()) return
        // Le capteur peut répéter la même valeur (regroupement, écran éteint) :
        // inutile d'ouvrir une transaction pour un delta nul.
        if (value == lastRawValue) return
        val previous = lastRawValue
        lastRawValue = value
        pendingValue = value
        pendingTimestamp = event.timestamp
        val delta = if (previous != null && value >= previous) (value - previous).toLong() else 0L
        // Horloge monotone : `postDelayed` compte en uptime, pas en heure murale.
        val now = SystemClock.elapsedRealtime()
        if (coalescer.onReading(delta, now)) {
            flushPending(force = true)
        } else {
            handler.removeCallbacks(flushTick)
            handler.postDelayed(flushTick, coalescer.millisUntilDue(now))
        }
    }

    /**
     * Écrit la dernière valeur lue. Le compteur est cumulatif : regrouper les
     * lectures ne perd aucun pas, et évite une transaction Room par seconde.
     */
    private fun flushPending(force: Boolean) {
        val value = pendingValue ?: return
        val monotonic = SystemClock.elapsedRealtime()
        if (!force && !coalescer.isDue(monotonic)) {
            handler.removeCallbacks(flushTick)
            handler.postDelayed(flushTick, coalescer.millisUntilDue(monotonic))
            return
        }
        pendingValue = null
        handler.removeCallbacks(flushTick)
        coalescer.markFlushed(monotonic)
        val bootMarker = System.currentTimeMillis() - monotonic
        val eventEpoch = bootMarker + pendingTimestamp / 1_000_000L
        lifecycleScope.launch(Dispatchers.IO) { ingestReading(value, eventEpoch, bootMarker) }
    }

    /**
     * Écrit une lecture et met à jour les effets visibles. Les écritures de
     * données restent valables même si le service s'arrête entre-temps ; les
     * effets (notification, marche automatique) sont sautés dans ce cas.
     */
    private suspend fun ingestReading(
        value: Float,
        eventEpoch: Long,
        bootMarker: Long,
    ) {
        try {
            val result =
                container.stepsRepository.ingest(
                    SensorReading(value = value, eventEpochMillis = eventEpoch, bootMarker = bootMarker),
                )
            currentSteps = result.todaySteps
            if (result.update.delta > 0) {
                val now = System.currentTimeMillis()
                val spm = cadence.onSteps(result.todaySteps, now)
                SensorJournal.record(
                    this,
                    "counter value=$value today=${result.todaySteps} delta=${result.update.delta} cadence=${spm.toInt()}",
                )
                if (running) {
                    maybeNotifyGoal(result.todaySteps)
                    maybeStartAutoWalk(spm, now)
                }
            }
            if (!running) return
            maybePublishSensorNote()
            withContext(Dispatchers.Main) { updateNotification(force = false) }
        } catch (error: Exception) {
            OrbitLog.e(TAG, "Échec de l'enregistrement d'une lecture de pas", error)
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    override fun onDestroy() {
        running = false
        runCatching { unregisterReceiver(screenReceiver) }
        unregisterSensor()
        handler.removeCallbacksAndMessages(null)
        // Dernier lot écrit de façon synchrone : `lifecycleScope` est annulé avec
        // le service, et rien ne garantit qu'une coroutine détachée survive.
        val pending = pendingValue
        pendingValue = null
        if (pending != null) {
            val monotonic = SystemClock.elapsedRealtime()
            val bootMarker = System.currentTimeMillis() - monotonic
            runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(3_000L) {
                        ingestReading(pending, bootMarker + pendingTimestamp / 1_000_000L, bootMarker)
                    }
                }
            }.onFailure { OrbitLog.e(TAG, "Dernier lot non écrit", it) }
        }
        super.onDestroy()
    }

    private fun applyTrackingState() {
        val allowed =
            sensor != null &&
                ActivityRecognitionPermission.isGranted(this) &&
                !paused
        if (allowed) {
            registerSensor()
        } else {
            // Une mise en pause doit conserver les pas déjà lus.
            flushPending(force = true)
            unregisterSensor()
        }
    }

    private fun registerSensor() {
        if (registered) return
        val target = sensor ?: return
        val manager = getSystemService(SensorManager::class.java) ?: return
        registered =
            manager.registerListener(
                this,
                target,
                SensorManager.SENSOR_DELAY_NORMAL,
                SensorBatching.latencyFor(ScreenState.isInteractive(this)),
            )
        if (registered) {
            registrationFailures = 0
            handler.removeCallbacks(retryRegistration)
        } else {
            // Capteur occupé ou limite d'écouteurs atteinte : réessayer plutôt que
            // de rester vivant sans jamais recevoir de pas.
            registrationFailures += 1
            val delay = SensorRetry.delayFor(registrationFailures)
            handler.removeCallbacks(retryRegistration)
            handler.postDelayed(retryRegistration, delay)
            OrbitLog.w(TAG, "Enregistrement du capteur refusé, nouvelle tentative dans $delay ms")
        }
        // Le détecteur ne sert qu'à contrôler le compteur, et cette comparaison
        // n'est publiée qu'en debug : inutile de payer un second flux de capteur
        // en production.
        if (BuildConfig.DEBUG) {
            detector?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    private fun unregisterSensor() {
        handler.removeCallbacks(retryRegistration)
        registrationFailures = 0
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
        pausedUntilMillis = 0L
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
        flushPending(force = true)
        resumeIfSnoozeElapsed()
        lastKnownDay = container.clock.today().toString()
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

    /**
     * Le service ne se réveille plus toutes les quinze minutes : il vise le
     * prochain instant utile (minuit ou l'heure du bilan), et la vérification
     * ne lit ni la base ni le widget tant que rien n'a changé.
     */
    private fun scheduleDayCheck() {
        handler.removeCallbacks(dayCheck)
        val now = System.currentTimeMillis()
        var delay = DayBoundary.millisUntilNextCheck(now, ZoneId.systemDefault(), summaryHour)
        if (paused && pausedUntilMillis > now) {
            delay = minOf(delay, pausedUntilMillis - now)
        }
        handler.postDelayed(dayCheck, delay.coerceAtLeast(1_000L))
    }

    private fun onDayCheck() {
        val now = System.currentTimeMillis()
        val today = container.clock.today().toString()
        val resumeDue = paused && pausedUntilMillis > 0L && now >= pausedUntilMillis
        if (today != lastKnownDay || resumeDue) {
            launchGuarded("changement de jour") { refreshDayBoundary() }
        } else {
            launchGuarded("bilan du soir") {
                maybeNotifyDailySummary()
                scheduleDayCheck()
            }
        }
    }

    private suspend fun maybeNotifyGoal(steps: Long) {
        if (!notificationsEnabled || goal <= 0 || steps < goal) return
        val today = container.clock.today().toString()
        if (lastGoalNotifiedDay == today) return
        lastGoalNotifiedDay = today
        container.settingsRepository.setLastGoalNotifiedDay(today)
        TrackingNotifications.goalReached(this, steps, goal)
    }

    /** Aucune erreur de données ne doit arrêter le suivi ni faire planter l'app. */
    private fun launchGuarded(
        what: String,
        block: suspend () -> Unit,
    ) {
        lifecycleScope.launch { ServiceSafety.run(TAG, what, block) }
    }

    private fun updateNotification(force: Boolean) {
        val now = System.currentTimeMillis()
        val stepsChanged = currentSteps != lastNotifiedSteps
        // Écran éteint, la barre d'état n'est pas visible : une mise à jour par
        // minute suffit, au lieu d'une toutes les quinze secondes en marche.
        val due =
            NotificationCadence.shouldUpdate(
                stepsChanged = stepsChanged,
                sinceLastMillis = now - lastNotificationAt,
                stepsSinceLast = kotlin.math.abs(currentSteps - lastNotifiedSteps),
                screenOn = ScreenState.isInteractive(this),
            )
        if (!force && !due) return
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

        const val ACTION_START = "com.orbit.pedometer.action.START"
        const val ACTION_STOP = "com.orbit.pedometer.action.STOP"
        const val ACTION_TOGGLE_PAUSE = "com.orbit.pedometer.action.TOGGLE_PAUSE"
        const val ACTION_SNOOZE_PAUSE = "com.orbit.pedometer.action.SNOOZE_PAUSE"
        const val ACTION_DAY_CHECK = "com.orbit.pedometer.action.DAY_CHECK"

        @Volatile
        private var running = false

        fun start(
            context: Context,
            action: String = ACTION_START,
        ) {
            if (!ActivityRecognitionPermission.isGranted(context)) return
            if (!SensorSupport.hasStepCounter(context)) return
            val intent = Intent(context, StepTrackingService::class.java).setAction(action)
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

package com.orbit.pedometer.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.orbit.pedometer.BuildConfig
import com.orbit.pedometer.core.ApkFingerprint
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.core.OrbitLog
import com.orbit.pedometer.data.db.DatabaseHealth
import com.orbit.pedometer.data.export.CsvImporter
import com.orbit.pedometer.data.export.EncryptedBackup
import com.orbit.pedometer.data.export.ExportPeriod
import com.orbit.pedometer.data.export.JsonCodec
import com.orbit.pedometer.data.prefs.MapMode
import com.orbit.pedometer.data.prefs.ThemeMode
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievement
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.AchievementsByMonth
import com.orbit.pedometer.domain.ChartA11y
import com.orbit.pedometer.domain.DayComparison
import com.orbit.pedometer.domain.DayLabel
import com.orbit.pedometer.domain.DayPoint
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.MilestoneBadge
import com.orbit.pedometer.domain.PermissionEscalation
import com.orbit.pedometer.domain.StorageInfo
import com.orbit.pedometer.domain.VersionGate
import com.orbit.pedometer.domain.WalkStats
import com.orbit.pedometer.domain.WeekWindow
import com.orbit.pedometer.domain.walk.Gpx
import com.orbit.pedometer.domain.walk.ShareSummary
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.sensor.ActivityRecognitionPermission
import com.orbit.pedometer.sensor.SensorArbitration
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.SensorSupport
import com.orbit.pedometer.sensor.StepTrackingService
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.sensor.TrackingStatusResolver
import com.orbit.pedometer.walk.OrphanDrafts
import com.orbit.pedometer.walk.WalkSessionManager
import com.orbit.pedometer.walk.WalkSessionService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

data class OrbitUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val todaySteps: Long = 0L,
    val goal: Int = UserSettings.DEFAULT_DAILY_GOAL,
    val settings: UserSettings = UserSettings(),
    val stats: HistoryStats = HistoryStats.empty(LocalDate.now()),
    val achievements: List<Achievement> = emptyList(),
    val unlockDates: Map<String, Long> = emptyMap(),
    val trackingStatus: TrackingStatus = TrackingStatus.ACTIVE,
    /** Capteur matériel réellement disponible sur cet appareil. */
    val sensorLabel: SensorLabel = SensorLabel.NONE,
    val walkStats: WalkStats = WalkStats.empty(),
    val storage: StorageInfo = StorageInfo.EMPTY,
    /** Heure locale (0–23) : sert à la salutation et se rafraîchit chaque minute. */
    val hour: Int = 12,
    /** Instant courant, rafraîchi chaque minute (libellés « il y a… »). */
    val nowMillis: Long = 0L,
    /** Faux quand l'utilisateur a coupé les notifications dans Android. */
    val systemNotificationsEnabled: Boolean = true,
    /** Bannière hors ligne affichée après une mise à jour, fermable. */
    val updateBanner: String? = null,
    /** Escalade du refus de permission (demander, expliquer, ouvrir les réglages). */
    val permissionAction: PermissionEscalation.Action = PermissionEscalation.Action.ASK,
    /** Réussites débloquées, regroupées par mois réel. */
    val achievementsByMonth: List<AchievementsByMonth.MonthCount> = emptyList(),
    /** Note de vérification croisée des capteurs, nulle si tout concorde. */
    val sensorNote: String? = null,
    /** Journées de la semaine affichée dans l'historique (zoom semaine). */
    val weekDays: List<DayPoint> = emptyList(),
    /** Comparaison de deux journées choisies, nulle tant que deux dates manquent. */
    val comparison: DayComparison? = null,
    /** Étiquette posée sur aujourd'hui, si elle existe. */
    val todayLabel: DayLabel? = null,
    /** Dates retenues pour la comparaison (0, 1 ou 2). */
    val compareDates: List<LocalDate> = emptyList(),
    /** Étiquettes locales posées par l'utilisateur, par journée. */
    val dayLabels: Map<LocalDate, DayLabel> = emptyMap(),
) {
    val progress: Float
        get() = if (goal <= 0) 0f else (todaySteps.toFloat() / goal.toFloat()).coerceIn(0f, 1f)

    val goalReached: Boolean get() = goal > 0 && todaySteps >= goal
    val hasRecordToday: Boolean get() = stats.todayRecord != null
    val distanceKm: Double get() = Distance.kilometers(todaySteps, settings.strideMeters)
    val activeMinutes: Int get() = stats.todayRecord?.activeMinutes ?: 0
    val approximateToday: Boolean get() = stats.todayRecord?.approximate ?: false

    /** Horodatage de la dernière mesure connue pour aujourd'hui. */
    val lastReadingAt: Long? get() = stats.todayRecord?.updatedAtMillis?.takeIf { it > 0L }
    val dailyMilestones: List<Long> get() = Achievements.reachedMilestones(todaySteps)
    val nextMilestone: Long? get() = Achievements.nextMilestone(todaySteps)

    /** Premier lancement : la bienvenue n'a pas encore été vue. */
    val showWelcome: Boolean get() = !loading && !settings.onboardingSeen

    /** Palier symbolique des 10 000 pas, sans culpabilisation. */
    val milestoneReached: Boolean get() = todaySteps >= MilestoneBadge.TEN_THOUSAND

    val milestoneTitle: String get() = MilestoneBadge.title(todaySteps)

    /** Description TalkBack du graphique de la semaine. */
    val weekChartDescription: String get() = ChartA11y.week(stats.series(7), goal)
}

sealed interface OrbitEvent {
    data class GoalReached(val steps: Long) : OrbitEvent

    data class AchievementUnlocked(val achievement: Achievement) : OrbitEvent

    data class ExportFinished(val success: Boolean, val days: Int) : OrbitEvent

    data object DataDeleted : OrbitEvent

    data object PreferencesReset : OrbitEvent

    data object WalkRecovered : OrbitEvent

    data class ImportFinished(val success: Boolean, val days: Int, val rejected: Int) : OrbitEvent

    data class MaintenanceFinished(val report: String) : OrbitEvent
}

private data class PermissionSnapshot(
    val hasSensor: Boolean = true,
    val hasPermission: Boolean = true,
)

class OrbitViewModel(
    private val container: AppContainer,
    private val appContext: Context,
    private val clockTickMillis: Long = 60_000L,
) : ViewModel() {
    private val permissions = MutableStateFlow(permissionSnapshot())

    val walkState: StateFlow<WalkSnapshot> = WalkSessionManager.state

    val walkHistory: StateFlow<List<WalkRecord>> =
        container.walkRepository
            .observeRecent()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = MutableSharedFlow<OrbitEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<OrbitEvent> = _events

    /** Marche qui vient de se terminer : affichée en résumé. */
    private val _summary = MutableStateFlow<WalkRecord?>(null)
    val summary: StateFlow<WalkRecord?> = _summary

    /** Marche ouverte en détail (null = aucun détail). */
    private val _detail = MutableStateFlow<WalkRecord?>(null)
    val detail: StateFlow<WalkRecord?> = _detail

    private var waitingForSummary = false
    private var lastTopWalkId: Long? = null

    /** Une impulsion par minute : rafraîchit l'heure et la bascule de journée. */
    private val minuteTicks =
        flow {
            while (true) {
                emit(Unit)
                delay(clockTickMillis)
            }
        }

    /** Deux journées choisies pour la comparaison (nulle tant que deux dates manquent). */
    private val compareSelection = MutableStateFlow<Pair<LocalDate?, LocalDate?>>(null to null)

    val uiState: StateFlow<OrbitUiState> =
        combine(
            container.stepsRepository.history,
            container.settingsRepository.settings,
            permissions,
            container.achievementsRepository.unlockDates,
            container.walkRepository.observeRecent(500),
        ) { history, settings, perms, unlocks, walks ->
            val today = container.clock.today()
            val stats = HistoryStats(history, today)
            OrbitUiState(
                loading = false,
                today = today,
                todaySteps = stats.todaySteps,
                goal = settings.dailyGoal,
                settings = settings,
                stats = stats,
                achievements = Achievements.evaluate(stats),
                unlockDates = unlocks,
                sensorLabel =
                    when (SensorSupport.arbitration(appContext).source) {
                        SensorArbitration.Source.COUNTER -> SensorLabel.COUNTER
                        SensorArbitration.Source.DETECTOR -> SensorLabel.DETECTOR_ONLY
                        SensorArbitration.Source.NONE -> SensorLabel.NONE
                    },
                trackingStatus =
                    TrackingStatusResolver.resolve(
                        hasSensor = perms.hasSensor,
                        hasPermission = perms.hasPermission,
                        paused = settings.trackingPaused,
                    ),
                walkStats = WalkStats(walks),
                systemNotificationsEnabled = systemNotificationsEnabled,
                updateBanner =
                    VersionGate.isNewer(
                        current = BuildConfig.VERSION_NAME,
                        lastSeen = settings.lastSeenVersion,
                    ).takeIf { it }?.let { VersionGate.banner(BuildConfig.VERSION_NAME) },
                permissionAction = PermissionEscalation.action(settings.permissionDenials),
                achievementsByMonth = AchievementsByMonth.distribution(unlocks),
                weekDays =
                    WeekWindow.days(today).map { date ->
                        DayPoint(
                            date = date,
                            steps = stats.stepsOn(date) ?: 0L,
                            goal = settings.dailyGoal,
                            hasData = stats.day(date) != null,
                        )
                    },
                storage =
                    StorageInfo(
                        days = history.size,
                        databaseBytes = appContext.getDatabasePath("orbit.db").length(),
                        draftBytes =
                            appContext.filesDir.listFiles()
                                ?.filter { it.name.startsWith("walk-draft") }
                                ?.sumOf { it.length() }
                                ?: 0L,
                    ),
            )
        }.combine(container.settingsRepository.dayLabels) { state, labels ->
            state.copy(todayLabel = labels[state.today], dayLabels = labels)
        }.combine(compareSelection) { state, selection ->
            val (first, second) = selection
            state.copy(
                compareDates = listOfNotNull(first, second),
                comparison =
                    if (first != null && second != null) {
                        DayComparison(state.stats.day(first), state.stats.day(second))
                    } else {
                        null
                    },
            )
        }.combine(container.sensorNotes) { state, note ->
            state.copy(sensorNote = note)
        }.combine(minuteTicks) { state, _ ->
            state.refreshedAt(container.clock).copy(nowMillis = container.clock.nowMillis())
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = OrbitUiState(),
            )

    /** Empreinte SHA-256 de l'APK installé, calculée une fois hors du fil principal. */
    private var systemNotificationsEnabled: Boolean =
        androidx.core.app.NotificationManagerCompat.from(appContext).areNotificationsEnabled()

    private val _apkFingerprint = MutableStateFlow("")
    val apkFingerprint: StateFlow<String> = _apkFingerprint

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val health = DatabaseHealth.check(container.database)
            if (health != DatabaseHealth.Result.OK) {
                OrbitLog.w("ORBIT", "Intégrité de la base : $health")
            }
            val purged = OrphanDrafts.purge(appContext.filesDir, container.clock.nowMillis())
            if (purged > 0) OrbitLog.d("ORBIT", "$purged brouillon(s) orphelin(s) supprimé(s)")
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val sourceDir = runCatching { appContext.applicationInfo.sourceDir }.getOrNull()
            val digest = sourceDir?.let { path -> ApkFingerprint.sha256(java.io.File(path)) }
            _apkFingerprint.value = ApkFingerprint.short(digest).orEmpty()
        }
        recoverDraft()
        applyRetention()

        viewModelScope.launch {
            container.walkRepository.observeRecent(1).collect { records ->
                val top = records.firstOrNull()
                if (top != null && waitingForSummary && top.id != lastTopWalkId) {
                    waitingForSummary = false
                    _summary.value = top
                }
                lastTopWalkId = top?.id
            }
        }

        viewModelScope.launch {
            container.stepsRepository.history.collect { history ->
                val stats = HistoryStats(history, container.clock.today())
                val fresh = container.achievementsRepository.sync(stats)
                fresh.firstOrNull()?.let { id ->
                    Achievements.evaluate(stats).firstOrNull { it.id == id }?.let {
                        _events.tryEmit(OrbitEvent.AchievementUnlocked(it))
                    }
                }
            }
        }

        viewModelScope.launch {
            var previousDay: LocalDate? = null
            var previousSteps = 0L
            container.stepsRepository.history.collect { history ->
                val today = container.clock.today()
                val steps = history.firstOrNull { it.date == today }?.steps ?: 0L
                val goal = uiState.value.goal
                if (previousDay == today && previousSteps > 0 && previousSteps < goal && steps >= goal) {
                    _events.tryEmit(OrbitEvent.GoalReached(steps))
                }
                previousDay = today
                previousSteps = steps
            }
        }
    }

    fun onResume() {
        refreshPermissions()
        viewModelScope.launch { container.stepsRepository.closeDayIfNeeded() }
    }

    fun refreshPermissions() {
        val snapshot = permissionSnapshot()
        permissions.value = snapshot
        val status =
            TrackingStatusResolver.resolve(
                hasSensor = snapshot.hasSensor,
                hasPermission = snapshot.hasPermission,
                paused = uiState.value.settings.trackingPaused,
            )
        when (status) {
            TrackingStatus.ACTIVE -> StepTrackingService.start(appContext)
            TrackingStatus.PAUSED -> StepTrackingService.stop(appContext)
            else -> StepTrackingService.stop(appContext)
        }
    }

    fun setGoal(goal: Int) {
        viewModelScope.launch {
            container.settingsRepository.setDailyGoal(goal)
            container.stepsRepository.updateTodayGoal(UserSettings.sanitizeGoal(goal))
        }
    }

    fun setWeeklyGoal(goal: Int) {
        viewModelScope.launch { container.settingsRepository.setWeeklyGoal(goal) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setReduceMotion(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDynamicColor(enabled) }
    }

    /** Réinitialise les réussites : elles pourront être redébloquées par les données réelles. */
    fun resetAchievements() {
        viewModelScope.launch {
            runCatching { container.achievementsRepository.clear() }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            runCatching { container.settingsRepository.setOnboardingSeen(true) }
        }
    }

    fun setRetentionYears(years: Int) {
        viewModelScope.launch {
            container.settingsRepository.setRetentionYears(years)
            val clean = UserSettings.sanitizeRetention(years)
            if (clean > 0) {
                container.stepsRepository.purgeBefore(container.clock.today().minusYears(clean.toLong()))
            }
        }
    }

    /** Plafond de conservation : appliqué tout de suite, sans attendre un redémarrage. */
    fun setMaxStoredDays(days: Int) {
        viewModelScope.launch {
            container.settingsRepository.setMaxStoredDays(days)
            container.stepsRepository.enforceSizeLimit(UserSettings.sanitizeMaxDays(days))
        }
    }

    fun setHighContrast(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setHighContrast(enabled) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { container.settingsRepository.setTheme(mode) }
    }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setNotificationsEnabled(enabled) }
    }

    fun setSummaryHour(hour: Int) {
        viewModelScope.launch { container.settingsRepository.setSummaryHour(hour) }
    }

    fun setStride(meters: Double) {
        container.strideWriter.submit(meters)
    }

    fun setPaused(paused: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setTrackingPaused(paused)
            if (paused) StepTrackingService.stop(appContext) else StepTrackingService.start(appContext)
        }
    }

    fun exportCsv(
        resolver: ContentResolver,
        uri: Uri,
    ) {
        viewModelScope.launch {
            val result = container.csvExporter.export(resolver, uri, container.settingsRepository.current())
            _events.tryEmit(
                OrbitEvent.ExportFinished(
                    success = result.isSuccess,
                    days = result.getOrDefault(0),
                ),
            )
        }
    }

    fun exportWalksCsv(
        resolver: ContentResolver,
        uri: Uri,
    ) {
        viewModelScope.launch {
            val result = container.csvExporter.exportWalks(resolver, uri)
            _events.tryEmit(
                OrbitEvent.ExportFinished(
                    success = result.isSuccess,
                    days = result.getOrDefault(0),
                ),
            )
        }
    }

    /** Export JSON : même contenu que le CSV, dans un format relisible. */
    fun exportJson(
        resolver: ContentResolver,
        uri: Uri,
        period: ExportPeriod = ExportPeriod.Month,
    ) {
        viewModelScope.launch {
            val today = container.clock.today()
            val days = ExportPeriod.filter(container.stepsRepository.snapshot(), period, today)
            val result =
                runCatching {
                    resolver.openOutputStream(uri)?.use {
                        it.write(JsonCodec.encode(days).toByteArray(Charsets.UTF_8))
                    } ?: error("Destination indisponible")
                }
            _events.tryEmit(OrbitEvent.ExportFinished(result.isSuccess, days.size))
        }
    }

    /** Export GPX des tracés réellement enregistrés (aucun tracé inventé). */
    fun exportGpx(
        resolver: ContentResolver,
        uri: Uri,
    ) {
        viewModelScope.launch {
            val walks = container.walkRepository.snapshot()
            val result =
                runCatching {
                    resolver.openOutputStream(uri)?.use {
                        it.write(Gpx.build(walks).toByteArray(Charsets.UTF_8))
                    } ?: error("Destination indisponible")
                }
            _events.tryEmit(OrbitEvent.ExportFinished(result.isSuccess, walks.count { it.route.size > 1 }))
        }
    }

    fun gpxFileName(): String = "orbit-tracés-${container.clock.today()}.gpx"

    fun jsonFileName(period: ExportPeriod = ExportPeriod.Month): String = ExportPeriod.fileName(period, container.clock.today(), "json")

    /**
     * Import d'une sauvegarde CSV ou JSON. Le format est détecté au contenu, les
     * lignes illisibles sont comptées et signalées : rien n'est inventé.
     */
    fun importFile(
        resolver: ContentResolver,
        uri: Uri,
    ) {
        viewModelScope.launch {
            val content =
                runCatching {
                    resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            if (content.isNullOrBlank()) {
                _events.tryEmit(OrbitEvent.ImportFinished(false, 0, 0))
                return@launch
            }
            val trimmed = content.trimStart('\uFEFF', ' ', '\n')
            val days: List<com.orbit.pedometer.domain.model.DaySteps>
            val rejected: Int
            if (trimmed.startsWith("{")) {
                val decoded = runCatching { JsonCodec.decode(content) }.getOrNull()
                days = decoded?.days ?: emptyList()
                rejected = decoded?.rejected ?: 1
            } else {
                val decoded = runCatching { CsvImporter.parse(content) }.getOrNull()
                days = decoded?.days ?: emptyList()
                rejected = decoded?.rejected?.size ?: 1
            }
            val imported = runCatching { container.stepsRepository.importDays(days) }.getOrDefault(0)
            _events.tryEmit(OrbitEvent.ImportFinished(days.isNotEmpty(), imported, rejected))
        }
    }

    /** Journal de capteur (debug uniquement) : export texte via SAF. */
    fun exportSensorJournal(
        resolver: ContentResolver,
        uri: Uri,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result =
                runCatching {
                    resolver.openOutputStream(uri)?.let { out ->
                        com.orbit.pedometer.sensor.SensorJournal.export(appContext, out)
                    } ?: 0
                }
            result.onSuccess { lines ->
                _events.tryEmit(OrbitEvent.MaintenanceFinished("Journal exporté : $lines ligne(s)."))
            }.onFailure {
                _events.tryEmit(OrbitEvent.MaintenanceFinished("Journal indisponible."))
            }
        }
    }

    /** Entretien manuel : intégrité, purge de rétention puis compactage. */
    fun runMaintenance() {
        viewModelScope.launch {
            val health = DatabaseHealth.check(container.database)
            val settings = container.settingsRepository.current()
            val plan =
                com.orbit.pedometer.domain.MaintenancePolicy.plan(
                    daysStored = container.stepsRepository.storedDayCount(),
                    integrityOk = health == DatabaseHealth.Result.OK,
                    retentionYears = settings.retentionYears,
                )
            val purged =
                if (com.orbit.pedometer.domain.MaintenancePolicy.Action.PURGE in plan.actions) {
                    runCatching {
                        com.orbit.pedometer.domain.Retention.cutoff(container.clock.today(), settings.retentionYears)
                            ?.let { container.stepsRepository.purgeBefore(it) } ?: 0
                    }.getOrDefault(0)
                } else {
                    0
                }
            val compacted =
                if (com.orbit.pedometer.domain.MaintenancePolicy.Action.VACUUM in plan.actions) {
                    runCatching {
                        container.database.openHelper.writableDatabase.query("VACUUM").close()
                        container.database.openHelper.writableDatabase.query("REINDEX").close()
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
            _events.tryEmit(
                OrbitEvent.MaintenanceFinished(
                    "Intégrité : ${health.name.lowercase()} · journées purgées : $purged · " +
                        if (compacted) "base compactée." else "compactage indisponible.",
                ),
            )
        }
    }

    /** Ferme la bannière de nouveautés jusqu'à la prochaine version. */
    fun dismissUpdateBanner() {
        viewModelScope.launch {
            container.settingsRepository.setLastSeenVersion(BuildConfig.VERSION_NAME)
        }
    }

    /** Un refus de permission de plus : l'interface adapte son explication. */
    fun notePermissionDenial() {
        viewModelScope.launch {
            val current = container.settingsRepository.current().permissionDenials
            container.settingsRepository.setPermissionDenials(current + 1)
        }
    }

    /** Permission accordée : le compteur repart de zéro refus. */
    fun clearPermissionDenials() {
        viewModelScope.launch { container.settingsRepository.setPermissionDenials(0) }
    }

    fun setAutoWalkEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAutoWalkEnabled(enabled) }
    }

    fun setLongWalkAlertEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setLongWalkAlertEnabled(enabled) }
    }

    fun setLanguageTag(tag: String) {
        viewModelScope.launch { container.settingsRepository.setLanguageTag(tag) }
    }

    /** Sauvegarde chiffrée AES-256-GCM : le mot de passe n'est jamais conservé. */
    fun exportEncrypted(
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ) {
        viewModelScope.launch {
            val today = container.clock.today()
            val snapshot = container.stepsRepository.snapshot()
            val days =
                ExportPeriod.filter(
                    snapshot,
                    ExportPeriod.Custom(
                        from = snapshot.minOfOrNull { it.date } ?: today,
                        to = today,
                    ),
                    today,
                )
            val result =
                runCatching {
                    val plain = JsonCodec.encode(days).toByteArray(Charsets.UTF_8)
                    val blob = EncryptedBackup.encrypt(plain, password)
                    resolver.openOutputStream(uri)?.use { it.write(blob) }
                        ?: error("Destination indisponible")
                }
            _events.tryEmit(OrbitEvent.ExportFinished(result.isSuccess, days.size))
        }
    }

    /** Relit une sauvegarde chiffrée et importe ses journées réelles. */
    fun importEncrypted(
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ) {
        viewModelScope.launch {
            val result =
                runCatching {
                    val blob =
                        resolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Fichier illisible")
                    val plain = EncryptedBackup.decrypt(blob, password).toString(Charsets.UTF_8)
                    val decoded = JsonCodec.decode(plain)
                    val imported = container.stepsRepository.importDays(decoded.days)
                    imported to decoded.rejected
                }
            result.fold(
                onSuccess = { (imported, rejected) ->
                    _events.tryEmit(OrbitEvent.ImportFinished(imported > 0, imported, rejected))
                },
                onFailure = { _events.tryEmit(OrbitEvent.ImportFinished(false, 0, 1)) },
            )
        }
    }

    /** Sélectionne une journée pour la comparaison ; deux dates au maximum. */
    fun toggleCompareDate(date: LocalDate) {
        val (first, second) = compareSelection.value
        compareSelection.value =
            when (date) {
                first -> second to null
                second -> first to null
                else -> if (first == null) date to second else first to date
            }
    }

    fun clearComparison() {
        compareSelection.value = null to null
    }

    fun setDayLabel(
        date: java.time.LocalDate,
        label: DayLabel?,
    ) {
        viewModelScope.launch { container.settingsRepository.setDayLabel(date, label) }
    }

    fun renameWalk(
        id: Long,
        title: String?,
    ) {
        viewModelScope.launch {
            runCatching { container.walkRepository.rename(id, title) }
                .onFailure { OrbitLog.w("ORBIT", "Renommage de marche impossible", it) }
        }
    }

    fun deleteWalk(id: Long) {
        viewModelScope.launch {
            runCatching { container.walkRepository.delete(id) }
                .onFailure { OrbitLog.w("ORBIT", "Suppression de marche impossible", it) }
        }
    }

    fun shareText(text: String): String = text

    fun dayShareText(): String {
        val state = uiState.value
        return ShareSummary.forDay(
            date = state.today,
            steps = state.todaySteps,
            goal = state.goal,
            distanceKm = Distance.kilometers(state.todaySteps, state.settings.strideMeters),
            activeMinutes = state.stats.todayRecord?.activeMinutes ?: 0,
        )
    }

    fun walksCsvFileName(): String = container.csvExporter.suggestedWalksName(container.clock.today().toString())

    /**
     * Applique la politique de rétention choisie, une fois par démarrage :
     * purge par ancienneté puis plafond de taille si l'utilisateur en a fixé un.
     */
    private fun applyRetention() {
        viewModelScope.launch {
            val settings =
                runCatching { container.settingsRepository.settings.first() }.getOrNull()
                    ?: return@launch
            runCatching {
                com.orbit.pedometer.domain.Retention.cutoff(container.clock.today(), settings.retentionYears)
                    ?.let { container.stepsRepository.purgeBefore(it) }
                container.stepsRepository.enforceSizeLimit(settings.maxStoredDays)
            }
        }
    }

    private fun recoverDraft() {
        if (WalkSessionManager.isRunning) return
        viewModelScope.launch {
            // Lecture disque : jamais sur le fil principal.
            val draft =
                withContext(Dispatchers.IO) {
                    runCatching { container.walkDraftStore.cleanupOrphans() }
                    runCatching { container.walkDraftStore.load() }.getOrNull()
                } ?: return@launch
            val snapshot =
                WalkSnapshot(
                    active = false,
                    startedAtMillis = draft.startedAtMillis,
                    elapsedMillis = draft.elapsedMillis,
                    movingMillis = draft.movingMillis,
                    steps = draft.steps,
                    distanceMeters = draft.distanceMeters,
                    averageSpeedMps = draft.averageSpeedMps,
                    maxSpeedMps = draft.maxSpeedMps,
                    route = draft.route,
                    usingGps = draft.route.size >= 2,
                )
            runCatching { container.walkRepository.saveRecovered(snapshot, draft.updatedAtMillis) }
                .onSuccess {
                    withContext(Dispatchers.IO) { container.walkDraftStore.clear() }
                    _events.tryEmit(OrbitEvent.WalkRecovered)
                }
        }
    }

    fun dismissSummary() {
        _summary.value = null
    }

    fun openWalk(id: Long) {
        viewModelScope.launch {
            _detail.value = runCatching { container.walkRepository.find(id) }.getOrNull()
        }
    }

    fun closeWalk() {
        _detail.value = null
    }

    fun setMapMode(mode: MapMode) {
        viewModelScope.launch { container.settingsRepository.setMapMode(mode) }
    }

    fun startWalk() = WalkSessionService.start(appContext)

    fun pauseWalk() = WalkSessionService.pause(appContext)

    fun resumeWalk() = WalkSessionService.resume(appContext)

    fun stopWalk() {
        waitingForSummary = true
        WalkSessionService.stop(appContext)
        // Une marche trop courte n'est pas enregistrée : on ne reste pas en
        // attente d'un résumé qui n'arrivera jamais.
        viewModelScope.launch {
            delay(SUMMARY_TIMEOUT_MS)
            waitingForSummary = false
        }
    }

    /** Remet les préférences à zéro (objectif, thème, foulée) sans effacer les pas. */
    fun resetPreferences() {
        viewModelScope.launch {
            runCatching { container.settingsRepository.resetToDefaults() }
            _events.tryEmit(OrbitEvent.PreferencesReset)
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            container.stepsRepository.clearAll()
            container.walkRepository.clearAll()
            _events.tryEmit(OrbitEvent.DataDeleted)
        }
    }

    fun csvFileName(): String = container.csvExporter.suggestedFileName(container.clock.today().toString())

    private fun permissionSnapshot(): PermissionSnapshot =
        PermissionSnapshot(
            hasSensor = SensorSupport.hasStepCounter(appContext),
            hasPermission = ActivityRecognitionPermission.isGranted(appContext),
        )

    companion object {
        private const val SUMMARY_TIMEOUT_MS = 8_000L

        fun factory(
            container: AppContainer,
            context: Context,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { OrbitViewModel(container, context.applicationContext) }
            }
    }
}

/**
 * Recalcule l'heure et la journée courante sans relire la base. Retourne
 * l'instance d'origine quand rien n'a changé, pour ne pas recomposer l'écran.
 */
internal fun OrbitUiState.refreshedAt(clock: com.orbit.pedometer.core.Clock): OrbitUiState {
    val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(clock.nowMillis()), clock.zone())
    val freshToday = now.toLocalDate()
    if (freshToday == today && now.hour == hour) return this
    val freshStats = if (freshToday == today) stats else HistoryStats(stats.days, freshToday)
    return copy(
        today = freshToday,
        hour = now.hour,
        stats = freshStats,
        todaySteps = freshStats.todaySteps,
    )
}

package com.orbit.pedometer

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.data.export.EncryptedBackup
import com.orbit.pedometer.domain.Changelog
import com.orbit.pedometer.domain.Privacy
import com.orbit.pedometer.location.LocationPermission
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.OrbitEvent
import com.orbit.pedometer.ui.OrbitViewModel
import com.orbit.pedometer.ui.components.OrbitBackground
import com.orbit.pedometer.ui.map.OrbitWalkMap
import com.orbit.pedometer.ui.map.rememberOnlineState
import com.orbit.pedometer.ui.navigation.CHANGELOG_ROUTE
import com.orbit.pedometer.ui.navigation.FOCUS_ROUTE
import com.orbit.pedometer.ui.navigation.OrbitBottomBar
import com.orbit.pedometer.ui.navigation.OrbitDestination
import com.orbit.pedometer.ui.navigation.PRIVACY_ROUTE
import com.orbit.pedometer.ui.navigation.SETTINGS_ROUTE
import com.orbit.pedometer.ui.navigation.WALK_DETAIL_ROUTE
import com.orbit.pedometer.ui.navigation.WALK_ROUTE
import com.orbit.pedometer.ui.screens.AchievementsScreen
import com.orbit.pedometer.ui.screens.ChangelogScreen
import com.orbit.pedometer.ui.screens.FocusScreen
import com.orbit.pedometer.ui.screens.HistoryScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.screens.InfoScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.screens.StatsScreen
import com.orbit.pedometer.ui.screens.WalkDetailScreen
import com.orbit.pedometer.ui.screens.WalkScreen
import com.orbit.pedometer.ui.screens.WelcomeScreen
import com.orbit.pedometer.ui.shortcuts.OrbitShortcuts
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import com.orbit.pedometer.ui.theme.OrbitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as OrbitApplication).container

    private val viewModel: OrbitViewModel by viewModels {
        OrbitViewModel.factory(container, applicationContext)
    }

    /** Dernier intent reçu (lancement ou raccourci) en attente de traitement. */
    private val incomingIntent = MutableStateFlow<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntent.value = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingIntent.value = intent
        OrbitShortcuts.publish(this)
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingIntent by incomingIntent.collectAsStateWithLifecycle()
            val darkTheme =
                when (state.settings.theme) {
                    com.orbit.pedometer.data.prefs.ThemeMode.DARK -> true
                    com.orbit.pedometer.data.prefs.ThemeMode.LIGHT -> false
                    com.orbit.pedometer.data.prefs.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                }
            OrbitTheme(
                darkTheme = darkTheme,
                highContrast = state.settings.highContrast,
                dynamicColor = state.settings.dynamicColor,
                forceReduceMotion = state.settings.reduceMotion,
            ) {
                OrbitApp(
                    viewModel = viewModel,
                    state = state,
                    pendingIntent = pendingIntent,
                    onIntentConsumed = { incomingIntent.value = null },
                )
            }
        }
    }
}

@Composable
private fun OrbitApp(
    viewModel: OrbitViewModel,
    state: com.orbit.pedometer.ui.OrbitUiState,
    pendingIntent: Intent?,
    onIntentConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var celebrationTick by remember { mutableIntStateOf(0) }

    val walkState by viewModel.walkState.collectAsStateWithLifecycle()
    val walkHistory by viewModel.walkHistory.collectAsStateWithLifecycle()
    val walkSummary by viewModel.summary.collectAsStateWithLifecycle()
    val walkDetail by viewModel.detail.collectAsStateWithLifecycle()
    val apkFingerprint by viewModel.apkFingerprint.collectAsStateWithLifecycle()
    val online by rememberOnlineState(context)
    val scope = rememberCoroutineScope()
    var pendingWalkStart by remember { mutableStateOf(false) }

    LaunchedEffect(pendingIntent, state.loading) {
        val intent = pendingIntent ?: return@LaunchedEffect
        if (state.loading) return@LaunchedEffect
        OrbitShortcuts.tabFrom(intent)?.let { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.startDestinationId) { inclusive = false }
                launchSingleTop = true
            }
        }
        if (OrbitShortcuts.togglesPause(intent)) {
            viewModel.setPaused(!state.settings.trackingPaused)
        }
        OrbitShortcuts.reportUsage(context, intent)
        onIntentConsumed()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val achievementPrefix = stringResource(R.string.achievement_snackbar)
    val exportSuccess = stringResource(R.string.export_success)
    val exportFailure = stringResource(R.string.export_failure)
    val importSuccess = stringResource(R.string.import_success)
    val importFailure = stringResource(R.string.import_failure)
    val dataDeleted = stringResource(R.string.data_deleted)
    val walkRecovered = stringResource(R.string.walk_recovered)
    val prefsReset = stringResource(R.string.reset_prefs_done)

    val notificationLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { viewModel.refreshPermissions() }

    val trackingLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) viewModel.clearPermissionDenials() else viewModel.notePermissionDenial()
            viewModel.refreshPermissions()
            if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

    val walkGpsMessage = stringResource(R.string.walk_gps_denied)
    val walkSensorMessage = stringResource(R.string.walk_sensor_unavailable)

    val locationLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (!granted) {
                scope.launch { snackbarHostState.showSnackbar(walkGpsMessage) }
            }
            if (pendingWalkStart) {
                pendingWalkStart = false
                viewModel.startWalk()
            }
        }

    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri -> uri?.let { viewModel.exportCsv(context.contentResolver, it) } }

    val exportWalksLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri -> uri?.let { viewModel.exportWalksCsv(context.contentResolver, it) } }

    val exportJsonLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri -> uri?.let { viewModel.exportJson(context.contentResolver, it) } }

    val exportGpxLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/gpx+xml"),
        ) { uri -> uri?.let { viewModel.exportGpx(context.contentResolver, it) } }

    val importLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> uri?.let { viewModel.importFile(context.contentResolver, it) } }

    var backupUri by remember { mutableStateOf<Uri?>(null) }
    var backupMode by remember { mutableStateOf(BackupMode.NONE) }

    val exportEncryptedLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri ->
            uri?.let {
                backupUri = it
                backupMode = BackupMode.EXPORT
            }
        }

    val importEncryptedLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            uri?.let {
                backupUri = it
                backupMode = BackupMode.IMPORT
            }
        }

    val journalLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain"),
        ) { uri -> uri?.let { viewModel.exportSensorJournal(context.contentResolver, it) } }

    val requestTracking: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            trackingLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refreshPermissions()
        }
    }

    val startWalk: () -> Unit = {
        when (state.trackingStatus) {
            TrackingStatus.ACTIVE -> {
                if (LocationPermission.isGranted(context)) {
                    viewModel.startWalk()
                } else {
                    pendingWalkStart = true
                    locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            }
            TrackingStatus.PAUSED -> {
                viewModel.setPaused(false)
                viewModel.startWalk()
            }
            TrackingStatus.PERMISSION_REQUIRED -> requestTracking()
            TrackingStatus.SENSOR_UNAVAILABLE ->
                scope.launch { snackbarHostState.showSnackbar(walkSensorMessage) }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume()
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is OrbitEvent.GoalReached -> celebrationTick++
                is OrbitEvent.AchievementUnlocked ->
                    snackbarHostState.showSnackbar(achievementPrefix.format(event.achievement.title))
                is OrbitEvent.ExportFinished ->
                    snackbarHostState.showSnackbar(
                        if (event.success) exportSuccess.format(event.days) else exportFailure,
                    )
                OrbitEvent.DataDeleted -> snackbarHostState.showSnackbar(dataDeleted)
                OrbitEvent.PreferencesReset -> snackbarHostState.showSnackbar(prefsReset)
                OrbitEvent.WalkRecovered -> snackbarHostState.showSnackbar(walkRecovered)
                is OrbitEvent.ImportFinished ->
                    snackbarHostState.showSnackbar(
                        if (event.success) {
                            importSuccess.format(event.days) +
                                if (event.rejected > 0) " · ${event.rejected} ligne(s) ignorée(s)" else ""
                        } else {
                            importFailure
                        },
                    )
                is OrbitEvent.MaintenanceFinished -> snackbarHostState.showSnackbar(event.report)
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (currentRoute != SETTINGS_ROUTE &&
                currentRoute != WALK_ROUTE &&
                currentRoute != WALK_DETAIL_ROUTE
            ) {
                OrbitBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { destination ->
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        },
    ) { innerPadding ->
        OrbitBackground(Modifier.fillMaxSize()) {
            if (state.showWelcome) {
                WelcomeScreen(onStart = viewModel::completeOnboarding)
                return@OrbitBackground
            }
            NavHost(
                navController = navController,
                startDestination = OrbitDestination.HOME.route,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                enterTransition = {
                    fadeIn(tween(300)) + slideInVertically(tween(340)) { it / 22 }
                },
                exitTransition = { fadeOut(tween(200)) + scaleOut(tween(340), targetScale = 0.98f) },
                popEnterTransition = { fadeIn(tween(280)) + scaleIn(tween(340), initialScale = 0.98f) },
                popExitTransition = {
                    fadeOut(tween(200)) + slideOutVertically(tween(300)) { it / 22 }
                },
            ) {
                composable(OrbitDestination.HOME.route) {
                    HomeScreen(
                        state = state,
                        onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
                        onRequestPermission = requestTracking,
                        onOpenSystemSettings = {
                            val intent =
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                )
                            context.startActivity(intent)
                        },
                        onResumeTracking = { viewModel.setPaused(false) },
                        onOpenStats = { navController.navigate(OrbitDestination.STATS.route) },
                        onOpenWalk = { navController.navigate(WALK_ROUTE) },
                        onDismissUpdateBanner = { viewModel.dismissUpdateBanner() },
                        onShareDay = {
                            val send =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, viewModel.shareText(viewModel.dayShareText()))
                                }
                            context.startActivity(
                                Intent.createChooser(send, context.getString(R.string.share_chooser)),
                            )
                        },
                        onOpenFocus = { navController.navigate(FOCUS_ROUTE) },
                        walkActive = walkState.active,
                        celebrationTick = celebrationTick,
                    )
                }
                composable(OrbitDestination.STATS.route) {
                    StatsScreen(state = state)
                }
                composable(OrbitDestination.HISTORY.route) {
                    HistoryScreen(
                        state = state,
                        onSetDayLabel = viewModel::setDayLabel,
                        onToggleCompare = viewModel::toggleCompareDate,
                        onClearComparison = viewModel::clearComparison,
                    )
                }
                composable(OrbitDestination.ACHIEVEMENTS.route) {
                    AchievementsScreen(state = state)
                }
                composable(WALK_ROUTE) {
                    val dark = LocalOrbitPalette.current.isDark
                    val liveRoute = walkState.route
                    WalkScreen(
                        snapshot = walkState,
                        recentWalks = walkHistory,
                        trackingReady = state.trackingStatus == TrackingStatus.ACTIVE,
                        locationGranted = LocationPermission.isGranted(context),
                        mapMode = state.settings.mapMode,
                        onSetMapMode = viewModel::setMapMode,
                        onBack = { navController.popBackStack() },
                        onStart = startWalk,
                        onPause = viewModel::pauseWalk,
                        onResume = viewModel::resumeWalk,
                        onStop = viewModel::stopWalk,
                        onRequestLocation = {
                            pendingWalkStart = false
                            locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        },
                        onOpenWalk = { id ->
                            viewModel.openWalk(id)
                            navController.navigate(WALK_DETAIL_ROUTE)
                        },
                        summary = walkSummary,
                        onDismissSummary = viewModel::dismissSummary,
                        online = online,
                        mapContent = { modifier, follow, onGesture ->
                            OrbitWalkMap(
                                route = liveRoute,
                                current = liveRoute.lastOrNull(),
                                follow = follow,
                                dark = dark,
                                modifier = modifier,
                                onUserGesture = onGesture,
                            )
                        },
                    )
                }
                composable(WALK_DETAIL_ROUTE) {
                    val dark = LocalOrbitPalette.current.isDark
                    val record = walkDetail
                    WalkDetailScreen(
                        record = record,
                        online = online,
                        onBack = {
                            viewModel.closeWalk()
                            navController.popBackStack()
                        },
                        mapContent = { modifier, follow, onGesture ->
                            OrbitWalkMap(
                                route = record?.route.orEmpty(),
                                current = record?.route?.lastOrNull(),
                                follow = follow,
                                dark = dark,
                                modifier = modifier,
                                interactive = false,
                                onUserGesture = onGesture,
                            )
                        },
                    )
                }
                composable(SETTINGS_ROUTE) {
                    SettingsScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onSetGoal = viewModel::setGoal,
                        onSetWeeklyGoal = viewModel::setWeeklyGoal,
                        onSetHighContrast = viewModel::setHighContrast,
                        onSetDynamicColor = viewModel::setDynamicColor,
                        onSetReduceMotion = viewModel::setReduceMotion,
                        onSetTheme = viewModel::setTheme,
                        onSetNotifications = viewModel::setNotifications,
                        onSetSummaryHour = viewModel::setSummaryHour,
                        onSetStride = viewModel::setStride,
                        onSetPaused = viewModel::setPaused,
                        onExport = { exportLauncher.launch(viewModel.csvFileName()) },
                        onExportWalks = { exportWalksLauncher.launch(viewModel.walksCsvFileName()) },
                        onExportJson = { exportJsonLauncher.launch(viewModel.jsonFileName()) },
                        onExportGpx = { exportGpxLauncher.launch(viewModel.gpxFileName()) },
                        onImport = {
                            importLauncher.launch(
                                arrayOf("text/csv", "text/comma-separated-values", "application/json", "text/plain"),
                            )
                        },
                        onSetAutoWalk = viewModel::setAutoWalkEnabled,
                        onSetLongWalkAlert = viewModel::setLongWalkAlertEnabled,
                        onExportEncrypted = {
                            exportEncryptedLauncher.launch(
                                EncryptedBackup.fileName(java.time.LocalDate.now()),
                            )
                        },
                        onImportEncrypted = { importEncryptedLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                        onExportJournal = { journalLauncher.launch("orbit-journal-capteur.txt") },
                        onRunMaintenance = viewModel::runMaintenance,
                        onDeleteAll = viewModel::deleteAllData,
                        onResetPreferences = viewModel::resetPreferences,
                        onSetMapMode = viewModel::setMapMode,
                        onSetRetention = viewModel::setRetentionYears,
                        onSetMaxStoredDays = viewModel::setMaxStoredDays,
                        onResetAchievements = viewModel::resetAchievements,
                        onOpenPrivacy = { navController.navigate(PRIVACY_ROUTE) },
                        onOpenChangelog = { navController.navigate(CHANGELOG_ROUTE) },
                        apkFingerprint = apkFingerprint,
                    )
                }
                composable(PRIVACY_ROUTE) {
                    InfoScreen(
                        title = stringResource(R.string.privacy_title),
                        sections = Privacy.sections,
                        onBack = { navController.popBackStack() },
                        footer = stringResource(R.string.privacy_footer),
                    )
                }
                composable(FOCUS_ROUTE) {
                    FocusScreen(state = state, onExit = { navController.popBackStack() })
                }
                composable(CHANGELOG_ROUTE) {
                    ChangelogScreen(
                        entries = Changelog.entries,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }

    if (backupMode != BackupMode.NONE) {
        BackupPasswordDialog(
            exporting = backupMode == BackupMode.EXPORT,
            onConfirm = { password ->
                backupUri?.let { uri ->
                    if (backupMode == BackupMode.EXPORT) {
                        viewModel.exportEncrypted(context.contentResolver, uri, password)
                    } else {
                        viewModel.importEncrypted(context.contentResolver, uri, password)
                    }
                }
                backupMode = BackupMode.NONE
                backupUri = null
            },
            onDismiss = {
                backupMode = BackupMode.NONE
                backupUri = null
            },
        )
    }
}

private enum class BackupMode { NONE, EXPORT, IMPORT }

@Composable
private fun BackupPasswordDialog(
    exporting: Boolean,
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.backup_password_hint)) },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = { onConfirm(password.toCharArray()) },
                enabled = password.length >= 8 || !exporting,
            ) { Text(stringResource(R.string.backup_password_confirm)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.backup_password_cancel))
            }
        },
    )
}

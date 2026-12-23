package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.sensor.SensorReading
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.walk.WalkDraftStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * Le ViewModel est le cerveau de l'application : il assemble l'état, décide du
 * statut du suivi, annonce l'objectif atteint et récupère une marche
 * interrompue. Ces tests tournent sur une base Room et un DataStore réels.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OrbitViewModelTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var container: AppContainer

    private val boot = 1_700_000_000_000L
    private val stores = mutableListOf<androidx.lifecycle.ViewModelStore>()
    private val models = mutableListOf<OrbitViewModel>()

    private val factory =
        object : androidx.lifecycle.ViewModelProvider.Factory {
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return OrbitViewModel(container, context) as T
            }
        }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        container = AppContainer(context)
        WalkDraftStore(context).clear()
    }

    @After
    fun tearDown() {
        awaitViewModels()
        stores.forEach { it.clear() }
        stores.clear()
        Dispatchers.resetMain()
    }

    private fun viewModel(): OrbitViewModel {
        val store = androidx.lifecycle.ViewModelStore()
        stores += store
        return androidx.lifecycle.ViewModelProvider(store, factory)[OrbitViewModel::class.java].also { models += it }
    }

    /**
     * `ViewModelStore.clear()` annule `viewModelScope` sans attendre les
     * enfants partis sur `Dispatchers.IO` : leur reprise touche encore Main et
     * `resetMain()` échoue par intermittence. On attend donc la fin réelle des
     * coroutines du ViewModel avant de retirer le dispatcher.
     */
    private fun awaitViewModels() {
        runBlocking {
            models.forEach { model ->
                withTimeoutOrNull(5_000) { model.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
            }
        }
        models.clear()
    }

    private suspend fun ingest(
        steps: Float,
        offsetMs: Long,
    ) {
        container.stepsRepository.ingest(SensorReading(steps, boot + offsetMs, boot))
    }

    @Test
    fun `les pas ingeres remontent dans l etat de l application`() =
        runBlocking {
            val vm = viewModel()
            val job = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }

            ingest(0f, 1_000)
            ingest(1_500f, 61_000)

            val state = withTimeout(30_000) { vm.uiState.first { it.todaySteps >= 1_500L } }
            assertEquals(1_500L, state.todaySteps)
            assertEquals(UserSettings.DEFAULT_DAILY_GOAL, state.goal)
            assertEquals(1_500f / 8_000f, state.progress, 0.001f)
            job.cancel()
        }

    @Test
    fun `l objectif atteint est annonce une seule fois`() =
        runBlocking {
            container.settingsRepository.setDailyGoal(5_000)
            val vm = viewModel()
            val stateJob = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }
            val events = mutableListOf<OrbitEvent>()
            val eventJob =
                launch(UnconfinedTestDispatcher()) {
                    vm.events.collect { events += it }
                }

            ingest(0f, 1_000)
            ingest(1_200f, 31_000)
            withTimeout(30_000) { vm.uiState.first { it.todaySteps == 1_200L } }

            ingest(5_400f, 61_000)
            withTimeout(30_000) { vm.uiState.first { it.todaySteps == 5_400L } }

            ingest(6_000f, 91_000)
            withTimeout(30_000) { vm.uiState.first { it.todaySteps == 6_000L } }

            val reached = events.filterIsInstance<OrbitEvent.GoalReached>()
            assertEquals(1, reached.size)
            assertEquals(5_400L, reached.first().steps)
            stateJob.cancel()
            eventJob.cancel()
        }

    @Test
    fun `changer l objectif met a jour la progression`() =
        runBlocking {
            val vm = viewModel()
            val job = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }

            ingest(0f, 1_000)
            ingest(3_000f, 31_000)
            withTimeout(30_000) { vm.uiState.first { it.todaySteps == 3_000L } }

            vm.setGoal(4_000)

            val state = withTimeout(30_000) { vm.uiState.first { it.goal == 4_000 } }
            assertEquals(0.75f, state.progress, 0.001f)
            job.cancel()
        }

    @Test
    fun `un objectif invalide est borne`() =
        runBlocking {
            val vm = viewModel()
            val job = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }

            vm.setGoal(10)

            val state = withTimeout(30_000) { vm.uiState.first { it.goal == UserSettings.MIN_GOAL } }
            assertEquals(UserSettings.MIN_GOAL, state.goal)
            job.cancel()
        }

    @Test
    fun `une marche interrompue est recuperee au demarrage`() =
        runBlocking {
            val store = WalkDraftStore(context)
            store.begin()
            store.append(GeoPoint(45.5, -73.6, 5f, boot))
            store.append(GeoPoint(45.501, -73.6, 5f, boot + 60_000))
            store.updateStats(
                WalkSnapshot(
                    active = true,
                    startedAtMillis = boot,
                    elapsedMillis = 120_000,
                    movingMillis = 110_000,
                    steps = 180,
                    distanceMeters = 135.0,
                    averageSpeedMps = 1.1,
                    usingGps = true,
                ),
                boot + 120_000,
            )
            store.close()

            val vm = viewModel()
            val recovered = CompletableDeferred<Unit>()
            val eventJob =
                launch(UnconfinedTestDispatcher()) {
                    vm.events.collect { if (it == OrbitEvent.WalkRecovered) recovered.complete(Unit) }
                }
            val historyJob = launch(UnconfinedTestDispatcher()) { vm.walkHistory.collect {} }

            val walks = withTimeout(30_000) { vm.walkHistory.first { it.isNotEmpty() } }
            assertEquals(1, walks.size)
            assertEquals(180L, walks.first().steps)
            assertEquals(2, walks.first().route.size)

            // L'écriture en base précède l'effacement du brouillon et l'événement :
            // on attend ces deux effets au lieu de supposer qu'ils sont déjà faits.
            withTimeout(30_000) { recovered.await() }
            val reader = WalkDraftStore(context)
            withTimeout(30_000) { while (reader.load() != null) delay(25) }
            reader.close()
            eventJob.cancel()
            historyJob.cancel()
        }

    @Test
    fun `le statut signale une permission manquante`() =
        runBlocking {
            val sensorManager = context.getSystemService(android.hardware.SensorManager::class.java)
            shadowOf(sensorManager).addSensor(
                ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER),
            )
            shadowOf(context as Application).denyPermissions(
                android.Manifest.permission.ACTIVITY_RECOGNITION,
            )
            val vm = viewModel()
            val job = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }

            vm.refreshPermissions()

            val state =
                withTimeout(30_000) {
                    vm.uiState.first { it.trackingStatus == TrackingStatus.PERMISSION_REQUIRED }
                }
            assertEquals(TrackingStatus.PERMISSION_REQUIRED, state.trackingStatus)
            job.cancel()
        }

    @Test
    fun `le statut signale un capteur absent`() =
        runBlocking {
            val vm = viewModel()
            val job = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }

            shadowOf(context as Application).grantPermissions(
                android.Manifest.permission.ACTIVITY_RECOGNITION,
            )
            vm.refreshPermissions()

            val state =
                withTimeout(30_000) {
                    vm.uiState.first { it.trackingStatus == TrackingStatus.SENSOR_UNAVAILABLE }
                }
            assertEquals(TrackingStatus.SENSOR_UNAVAILABLE, state.trackingStatus)
            job.cancel()
        }

    @Test
    fun `le stockage affiche le nombre reel de journees`() =
        runBlocking {
            val vm = viewModel()
            val job = launch(UnconfinedTestDispatcher()) { vm.uiState.collect {} }

            ingest(1_000f, 60_000)

            val state = withTimeout(30_000) { vm.uiState.first { !it.loading && it.storage.days >= 1 } }
            assertEquals(state.stats.days.size, state.storage.days)
            assertTrue("taille mesurée jamais négative", state.storage.totalBytes >= 0L)
            job.cancel()
        }

    @Test
    fun `la bienvenue s affiche au premier lancement puis disparait`() =
        runBlocking {
            container.settingsRepository.setOnboardingSeen(false)
            val viewModel = viewModel()
            val first =
                withTimeout(5_000) {
                    viewModel.uiState.first { !it.loading }
                }
            assertTrue(first.showWelcome)

            viewModel.completeOnboarding()
            val after =
                withTimeout(5_000) {
                    viewModel.uiState.first { !it.showWelcome }
                }
            assertFalse(after.showWelcome)
        }

    @Test
    fun `la maintenance ne purge rien quand la conservation est illimitee`() =
        runBlocking {
            val today = container.clock.today()
            container.settingsRepository.setRetentionYears(0)
            container.stepsRepository.importDays(
                listOf(
                    com.orbit.pedometer.domain.model.DaySteps(today.minusYears(3), 1_200, 8_000, 600_000),
                ),
            )
            val vm = viewModel()
            val rapports = mutableListOf<String>()
            val job =
                launch(UnconfinedTestDispatcher()) {
                    vm.events.collect { if (it is OrbitEvent.MaintenanceFinished) rapports += it.report }
                }

            vm.runMaintenance()
            withTimeout(30_000) { while (rapports.isEmpty()) delay(20) }

            assertEquals(1, container.stepsRepository.snapshot().count { it.date == today.minusYears(3) })
            assertTrue(rapports.first().contains("journées purgées : 0"))
            job.cancel()
        }

    @Test
    fun `la purge de retention est appliquee au demarrage`() =
        runBlocking {
            val today = container.clock.today()
            container.settingsRepository.setRetentionYears(1)
            container.stepsRepository.importDays(
                listOf(
                    com.orbit.pedometer.domain.model.DaySteps(today.minusYears(3), 1_200, 8_000, 600_000),
                    com.orbit.pedometer.domain.model.DaySteps(today, 900, 8_000, 300_000),
                ),
            )

            viewModel()

            withTimeout(30_000) {
                while (container.stepsRepository.snapshot().any { it.date == today.minusYears(3) }) delay(20)
            }
            assertEquals(1, container.stepsRepository.storedDayCount())
        }

    @Test
    fun `la maintenance purge les journees ajoutees apres le demarrage`() =
        runBlocking {
            val today = container.clock.today()
            val ancienne = today.minusYears(3)
            container.settingsRepository.setRetentionYears(1)
            container.stepsRepository.importDays(
                listOf(
                    com.orbit.pedometer.domain.model.DaySteps(ancienne, 1_200, 8_000, 600_000),
                    com.orbit.pedometer.domain.model.DaySteps(today, 900, 8_000, 300_000),
                ),
            )
            val vm = viewModel()
            // La purge de démarrage doit être terminée avant d'ajouter la
            // journée à purger : sinon les deux purges se disputent la même
            // ligne et le rapport peut annoncer 0 journée.
            withTimeout(30_000) {
                while (container.stepsRepository.snapshot().any { it.date == ancienne }) delay(20)
            }
            container.stepsRepository.importDays(
                listOf(com.orbit.pedometer.domain.model.DaySteps(ancienne, 1_200, 8_000, 600_000)),
            )
            val rapports = mutableListOf<String>()
            val job =
                launch(UnconfinedTestDispatcher()) {
                    vm.events.collect { if (it is OrbitEvent.MaintenanceFinished) rapports += it.report }
                }

            vm.runMaintenance()
            withTimeout(30_000) { while (rapports.isEmpty()) delay(20) }

            val restantes = container.stepsRepository.snapshot()
            assertTrue("journée ancienne encore présente", restantes.none { it.date == today.minusYears(3) })
            assertEquals(1, restantes.count { it.date == today })
            assertTrue("rapport : ${rapports.first()}", rapports.first().contains("journées purgées : 1"))
            job.cancel()
        }
}

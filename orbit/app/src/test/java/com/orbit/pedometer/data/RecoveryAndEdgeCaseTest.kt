package com.orbit.pedometer.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.export.CsvExporter
import com.orbit.pedometer.data.export.CsvImporter
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.SensorArbitration
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.SensorReading
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.sensor.TrackingStatusResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Récupération et cas limites : redémarrage, journée manquante, permission
 * révoquée, appareil sans capteur, import idempotent, objectif modifié.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RecoveryAndEdgeCaseTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: OrbitDatabase
    private lateinit var storeScope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var repository: StepsRepository

    private val zone = ZoneId.of("America/Toronto")
    private var day = LocalDate.of(2026, 12, 22)
    private var nowMillis = day.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
    private val bootMarker = 1_700_000_000_000L

    private val clock =
        object : Clock {
            override fun nowMillis(): Long = nowMillis

            override fun zone(): ZoneId = zone
        }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room.inMemoryDatabaseBuilder(context, OrbitDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = storeScope,
                produceFile = { File(tempFolder.newFolder(), "orbit.preferences_pb") },
            )
        settings = SettingsRepository(dataStore)
        repository = StepsRepository(db, settings, clock)
    }

    @After
    fun tearDown() {
        db.close()
        storeScope.cancel()
    }

    private fun reading(
        value: Float,
        atMillis: Long = nowMillis,
    ) = SensorReading(value = value, eventEpochMillis = atMillis, bootMarker = bootMarker)

    @Test
    fun `apres la mort du processus le comptage reprend sans perte ni double`() =
        runBlocking {
            repository.ingest(reading(10_000f))
            nowMillis += 30_000
            repository.ingest(reading(10_250f))

            // Nouveau dépôt, même base : c'est ce qui se passe après un kill.
            val restarted = StepsRepository(db, settings, clock)
            nowMillis += 30_000
            val result = restarted.ingest(reading(10_400f))

            assertEquals(150L, result.update.delta)
            assertEquals(400L, result.todaySteps)
            assertEquals(400L, repository.todaySteps())
        }

    @Test
    fun `un redemarrage compte les pas faits depuis le demarrage, sans gonfler`() =
        runBlocking {
            repository.ingest(reading(50_000f))
            nowMillis += 60_000
            repository.ingest(reading(50_300f))

            val afterReboot = StepsRepository(db, settings, clock)
            nowMillis += 60_000
            val result = afterReboot.ingest(reading(120f, atMillis = nowMillis))

            // Le capteur repart de zéro : 120 est le nombre réel de pas depuis le démarrage.
            assertEquals("seuls les pas depuis le démarrage sont ajoutés", 120L, result.update.delta)
            assertEquals(420L, result.todaySteps)
        }

    @Test
    fun `changer l objectif ne remet pas les pas du jour a zero`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            nowMillis += 30_000
            repository.ingest(reading(1_500f))

            repository.updateTodayGoal(15_000)
            nowMillis += 30_000
            val result = repository.ingest(reading(1_700f))

            assertEquals(700L, result.todaySteps)
            val today = repository.history.first().first { it.date == day }
            assertEquals(15_000, today.goal)
            assertFalse(today.goalReached)
        }

    @Test
    fun `effacer puis restaurer retrouve exactement les journees importees`() =
        runBlocking {
            val days =
                (0L..3L).map { offset ->
                    DaySteps(day.minusDays(offset), 5_000L + offset, 10_000, 600_000L)
                }
            repository.importDays(days)
            val before = repository.snapshot()

            repository.clearAll()
            assertEquals(0, repository.storedDayCount())

            repository.importDays(before)
            val after = repository.snapshot()

            assertEquals(before.map { it.date to it.steps }, after.map { it.date to it.steps })
        }

    @Test
    fun `un import repete ne cree pas de doublon`() =
        runBlocking {
            val days = listOf(DaySteps(day, 4_000L, 10_000, 0L))

            repository.importDays(days)
            repository.importDays(days)

            assertEquals(1, repository.storedDayCount())
        }

    @Test
    fun `la limite de taille ne garde que les journees les plus recentes`() =
        runBlocking {
            repository.importDays((0L..9L).map { DaySteps(day.minusDays(it), 1_000L + it, 10_000, 0L) })

            val deleted = repository.enforceSizeLimit(4)

            assertEquals(6, deleted)
            assertEquals(4, repository.storedDayCount())
            val kept = repository.snapshot().map { it.date }.sorted()
            assertEquals((0L..3L).map { day.minusDays(it) }.sorted(), kept)
        }

    @Test
    fun `la limite desactivee ne supprime rien`() =
        runBlocking {
            repository.importDays((0L..2L).map { DaySteps(day.minusDays(it), 1_000L, 10_000, 0L) })

            assertEquals(0, repository.enforceSizeLimit(0))
            assertEquals(3, repository.storedDayCount())
        }

    @Test
    fun `une journee manquante au milieu casse la serie sans la fausser`() {
        val days =
            listOf(
                DaySteps(day, 3_000L, 10_000, 0L),
                DaySteps(day.minusDays(2), 3_000L, 10_000, 0L),
                DaySteps(day.minusDays(3), 3_000L, 10_000, 0L),
            )

        val stats = HistoryStats(days, day)

        assertEquals(1, stats.currentStreak())
        assertEquals(3_000L, stats.todaySteps)
    }

    @Test
    fun `permission revoquee ou capteur absent ne fabriquent aucune donnee`() =
        runBlocking {
            repository.ingest(reading(2_000f))
            nowMillis += 30_000
            repository.ingest(reading(2_400f))

            val withoutPermission =
                TrackingStatusResolver.resolve(
                    hasSensor = true,
                    hasPermission = false,
                    paused = false,
                )
            val withoutSensor =
                TrackingStatusResolver.resolve(
                    hasSensor = false,
                    hasPermission = true,
                    paused = false,
                )

            assertEquals(TrackingStatus.PERMISSION_REQUIRED, withoutPermission)
            assertEquals(TrackingStatus.SENSOR_UNAVAILABLE, withoutSensor)
            assertEquals(SensorLabel.NONE, SensorLabel.detect(counter = false, detector = false))
            assertEquals(SensorLabel.DETECTOR_ONLY, SensorLabel.detect(counter = false, detector = true))

            // Les pas déjà mesurés restent visibles, rien n'est effacé ni inventé.
            assertEquals(400L, repository.todaySteps())
        }

    @Test
    fun `les deux capteurs presents ne sont jamais additionnes`() {
        val decision = SensorArbitration.decide(hasCounter = true, hasDetector = true)

        assertEquals(SensorArbitration.Source.COUNTER, decision.source)
        assertTrue(decision.note.isNotBlank())
    }

    @Test
    fun `un export produit apres une purge ne contient que le reste`() =
        runBlocking {
            repository.importDays((0L..4L).map { DaySteps(day.minusDays(it), 2_000L, 10_000, 0L) })
            repository.purgeBefore(day.minusDays(2))

            val csv = CsvExporter.build(repository.snapshot(), UserSettings())
            val reread = CsvImporter.parse(csv)

            assertEquals(3, reread.days.size)
            assertTrue(reread.rejected.isEmpty())
        }
}

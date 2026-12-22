package com.orbit.pedometer.data

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.DayRecordEntity
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.export.CsvExporter
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.data.prefs.ThemeMode
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.sensor.SensorReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
 * Tests de persistance réelle (Room + DataStore sur JVM via Robolectric).
 * Ils vérifient la récupération après mort du processus et le changement de journée.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StepsRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: OrbitDatabase
    private lateinit var storeScope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var repository: StepsRepository

    private val zone = ZoneId.of("America/Toronto")
    private val day = LocalDate.of(2026, 12, 22)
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
    fun `premiere lecture initialise le capteur sans inventer de pas`() =
        runBlocking {
            val result = repository.ingest(reading(5_000f))

            assertEquals(0L, result.todaySteps)
            assertEquals(0L, result.update.delta)
            val record = repository.history.first().first { it.date == day }
            assertEquals(0L, record.steps)
            assertEquals(UserSettings.DEFAULT_DAILY_GOAL, record.goal)
        }

    @Test
    fun `les lectures successives sont persistees`() =
        runBlocking {
            repository.ingest(reading(5_000f))
            nowMillis += 30_000
            val result = repository.ingest(reading(5_120f))

            assertEquals(120L, result.todaySteps)
            val record = repository.history.first().first { it.date == day }
            assertEquals(120L, record.steps)
            assertEquals(5_120f, repository.currentTrackerState()!!.lastSensorValue!!, 0.0001f)
        }

    @Test
    fun `valeur identique ne double pas le comptage`() =
        runBlocking {
            repository.ingest(reading(5_000f))
            repository.ingest(reading(5_120f))
            nowMillis += 30_000
            val result = repository.ingest(reading(5_120f))

            assertEquals(0L, result.update.delta)
            assertEquals(120L, result.todaySteps)
        }

    @Test
    fun `recuperation apres une interruption du processus`() =
        runBlocking {
            repository.ingest(reading(5_000f))
            nowMillis += 30_000
            repository.ingest(reading(5_120f))

            // Nouveau repository = nouveau processus, même base de données.
            val restarted = StepsRepository(db, settings, clock)
            nowMillis += 3 * 3_600_000
            val result = restarted.ingest(reading(6_320f))

            assertEquals(1_200L, result.update.delta)
            assertEquals(1_320L, result.todaySteps)
            assertEquals(1_320L, repository.history.first().first { it.date == day }.steps)
        }

    @Test
    fun `changement de journee conserve l historique`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            nowMillis += 60_000
            repository.ingest(reading(1_400f))

            nowMillis = day.plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
            val result = repository.ingest(reading(1_500f))

            assertEquals(100L, result.todaySteps)
            val history = repository.history.first()
            assertEquals(2, history.size)
            assertEquals(400L, history.first { it.date == day }.steps)
            assertEquals(100L, history.first { it.date == day.plusDays(1) }.steps)
        }

    @Test
    fun `cloture de journee sans nouvelle lecture`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            nowMillis += 60_000
            repository.ingest(reading(1_250f))

            nowMillis = day.plusDays(1).atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
            val closed = repository.closeDayIfNeeded()

            assertEquals(1, closed.size)
            assertEquals(250L, closed.first().steps)
            assertEquals(0L, repository.todaySteps())
            assertEquals(250L, repository.history.first().first { it.date == day }.steps)
        }

    @Test
    fun `objectif mis a jour pour la journee en cours`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            settings.setDailyGoal(12_000)
            repository.updateTodayGoal(12_000)

            val record = repository.history.first().first { it.date == day }
            assertEquals(12_000, record.goal)
            assertEquals(12_000, settings.current().dailyGoal)
        }

    @Test
    fun `objectif invalide borne`() =
        runBlocking {
            settings.setDailyGoal(10)
            assertEquals(UserSettings.MIN_GOAL, settings.current().dailyGoal)
            settings.setDailyGoal(999_999)
            assertEquals(UserSettings.MAX_GOAL, settings.current().dailyGoal)
        }

    @Test
    fun `theme et foulee persistes`() =
        runBlocking {
            assertEquals(ThemeMode.DARK, settings.current().theme)
            settings.setTheme(ThemeMode.LIGHT)
            settings.setStrideMeters(0.9)
            assertEquals(ThemeMode.LIGHT, settings.current().theme)
            assertEquals(0.9, settings.current().strideMeters, 0.0001)
        }

    @Test
    fun `export csv contient les journees reelles`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            nowMillis += 60_000
            repository.ingest(reading(3_000f))

            val file = tempFolder.newFile("orbit-export.csv")
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            val exporter = CsvExporter(repository)
            val result = exporter.export(resolver, Uri.fromFile(file), settings.current())

            assertTrue(result.isSuccess)
            assertEquals(1, result.getOrNull())
            val content = file.readText(Charsets.UTF_8)
            assertTrue(content.startsWith("\uFEFFdate;pas;objectif;objectif_atteint;distance_km;minutes_actives;estimation"))
            assertTrue(content.contains("$day;2000;8000;non;1,50;1;non"))
            assertEquals("orbit-pas-2026-12-22.csv", exporter.suggestedFileName(day.toString()))
        }

    @Test
    fun `suppression des donnees reinitialise le suivi`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            nowMillis += 60_000
            repository.ingest(reading(2_000f))
            repository.clearAll()

            assertTrue(repository.history.first().isEmpty())
            assertNull(repository.currentTrackerState())

            // Après suppression, la prochaine lecture ne réinjecte pas les pas du capteur.
            val result = repository.ingest(reading(2_100f))
            assertEquals(0L, result.todaySteps)
        }

    @Test
    fun `la purge de retention ne garde que la fenetre demandee`() =
        runBlocking {
            db.dayRecordDao().upsertAll(
                listOf(
                    DayRecordEntity("2024-12-20", 4_000, 8_000, 0, false, 0L),
                    DayRecordEntity("2025-12-20", 5_000, 8_000, 0, false, 0L),
                    DayRecordEntity("2026-12-20", 6_000, 8_000, 0, false, 0L),
                ),
            )

            val deleted = repository.purgeBefore(LocalDate.of(2026, 1, 1))

            assertEquals(2, deleted)
            assertEquals(listOf("2026-12-20"), repository.snapshot().map { it.date.toString() })
        }

    @Test
    fun `la purge sans donnee ancienne ne supprime rien`() =
        runBlocking {
            repository.ingest(reading(5_000f))
            nowMillis += 30_000
            repository.ingest(reading(5_100f))

            assertEquals(0, repository.purgeBefore(LocalDate.of(2020, 1, 1)))
            assertEquals(1, repository.snapshot().size)
        }
}

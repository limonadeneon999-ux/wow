package com.orbit.pedometer.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.sensor.SensorReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Horloge mobile : fuseau horaire qui change en voyage, et très longue absence
 * (six mois). Ces deux cas produisent des sauts de date que le moteur doit
 * absorber sans inventer ni perdre de pas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StepsClockShiftTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: OrbitDatabase
    private lateinit var storeScope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var repository: StepsRepository

    /** Instant fixe : changer de fuseau ne change pas l'instant, seulement l'heure locale. */
    private var instant: Instant =
        LocalDateTime.of(2026, 12, 22, 23, 0)
            .atZone(ZoneId.of("America/Toronto")).toInstant()
    private var zone: ZoneId = ZoneId.of("America/Toronto")

    private val clock =
        object : Clock {
            override fun nowMillis(): Long = instant.toEpochMilli()

            override fun zone(): ZoneId = zone
        }

    private val bootMarker = 1_700_000_000_000L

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
        atMillis: Long = clock.nowMillis(),
    ) = SensorReading(value = value, eventEpochMillis = atMillis, bootMarker = bootMarker)

    @Test
    fun `un voyage vers un fuseau en avance cloture la journee sans perdre de pas`() =
        runBlocking {
            repository.ingest(reading(1_000f))
            repository.ingest(reading(1_100f))
            assertEquals(100L, repository.todaySteps())

            // 23 h à Toronto = 13 h le lendemain à Tokyo : la date locale change.
            zone = ZoneId.of("Asia/Tokyo")
            val result = repository.ingest(reading(1_200f))

            val history = repository.history.first().associateBy { it.date }
            assertEquals(100L, history[LocalDate.of(2026, 12, 22)]?.steps)
            assertEquals(100L, history[LocalDate.of(2026, 12, 23)]?.steps)
            assertEquals(LocalDate.of(2026, 12, 23), result.update.state.day)
            assertEquals(2, history.size)
        }

    @Test
    fun `un retour vers un fuseau en retard ne cree pas de journee en double`() =
        runBlocking {
            zone = ZoneId.of("Asia/Tokyo")
            instant = LocalDateTime.of(2026, 12, 23, 9, 0).atZone(zone).toInstant()
            repository.ingest(reading(2_000f))
            repository.ingest(reading(2_050f))

            // Retour à Vancouver : la date locale recule d'une journée.
            zone = ZoneId.of("America/Vancouver")
            repository.ingest(reading(2_120f))

            val history = repository.history.first()
            assertEquals(1, history.count { it.date == LocalDate.of(2026, 12, 23) })
            assertTrue("aucun pas négatif", history.all { it.steps >= 0L })
            assertEquals("aucun pas perdu", 120L, history.sumOf { it.steps })
        }

    @Test
    fun `six mois d absence conservent l historique et marquent la reprise`() =
        runBlocking {
            repository.ingest(reading(5_000f))
            repository.ingest(reading(5_400f))
            assertEquals(400L, repository.todaySteps())

            instant = instant.plus(180, ChronoUnit.DAYS)
            val result = repository.ingest(reading(6_000f))

            val history = repository.history.first().associateBy { it.date }
            assertEquals(400L, history[LocalDate.of(2026, 12, 22)]?.steps)
            val resumedDate = LocalDate.ofInstant(instant, zone)
            val resumed = history[resumedDate]
            assertNotNull("la reprise crée la journée courante", resumed)
            assertEquals(600L, resumed?.steps)
            assertTrue("la reprise est signalée comme estimée", result.update.approximate)
        }

    @Test
    fun `une lecture apres six mois sans changement ne fabrique aucun pas`() =
        runBlocking {
            repository.ingest(reading(9_000f))
            instant = instant.plus(180, ChronoUnit.DAYS)

            val result = repository.ingest(reading(9_000f))

            assertEquals(0L, result.update.delta)
            assertEquals(0L, repository.todaySteps())
        }
}

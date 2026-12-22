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
 * Robustesse d'exécution : permission révoquée en cours d'usage et mort du
 * processus. Les bases sont de vrais fichiers pour que le redémarrage soit réel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RuntimeResilienceTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storeScope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var databaseFile: File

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
        databaseFile = File(tempFolder.newFolder(), "orbit.db")
        storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = storeScope,
                produceFile = { File(tempFolder.newFolder(), "orbit.preferences_pb") },
            )
        settings = SettingsRepository(dataStore)
    }

    @After
    fun tearDown() {
        storeScope.cancel()
    }

    private fun openDatabase(): OrbitDatabase =
        Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            OrbitDatabase::class.java,
            databaseFile.absolutePath,
        ).allowMainThreadQueries().build()

    private fun reading(value: Float) = SensorReading(value = value, eventEpochMillis = nowMillis, bootMarker = bootMarker)

    @Test
    fun `une permission revoquee en cours d usage arrete le suivi sans perdre les pas`() =
        runBlocking {
            val db = openDatabase()
            val repository = StepsRepository(db, settings, clock)
            repository.ingest(reading(5_000f))
            nowMillis += 30_000
            repository.ingest(reading(5_300f))
            assertEquals(300L, repository.todaySteps())

            // L'utilisateur retire la permission dans les réglages Android.
            assertEquals(
                TrackingStatus.PERMISSION_REQUIRED,
                TrackingStatusResolver.resolve(hasSensor = true, hasPermission = false, paused = false),
            )
            // Les pas déjà mesurés restent en base, rien n'est effacé.
            assertEquals(300L, repository.todaySteps())
            db.close()
        }

    @Test
    fun `une mort du processus conserve la journee et ne recompte pas apres redemarrage`() =
        runBlocking {
            val first = openDatabase()
            val firstRepository = StepsRepository(first, settings, clock)
            firstRepository.ingest(reading(8_000f))
            nowMillis += 60_000
            firstRepository.ingest(reading(8_450f))
            assertEquals(450L, firstRepository.todaySteps())
            first.close()

            // Android tue le processus : nouveau repository sur le même fichier.
            nowMillis += 5 * 60_000L
            val second = openDatabase()
            val secondRepository = StepsRepository(second, settings, clock)
            assertEquals(450L, secondRepository.todaySteps())

            // Redémarrage du téléphone : le capteur repart de zéro. La valeur est
            // comptée mais marquée estimée (comportement documenté), jamais perdue.
            nowMillis += 10 * 60_000L
            secondRepository.ingest(reading(120f))
            assertEquals(570L, secondRepository.todaySteps())
            nowMillis += 30_000
            secondRepository.ingest(reading(180f))
            assertEquals(630L, secondRepository.todaySteps())

            val history = secondRepository.history.first()
            assertEquals(1, history.count { it.date == day })
            assertEquals(630L, history.first { it.date == day }.steps)
            second.close()
        }

    @Test
    fun `les journees precedentes survivent a un redemarrage`() =
        runBlocking {
            val first = openDatabase()
            val firstRepository = StepsRepository(first, settings, clock)
            firstRepository.ingest(reading(1_000f))
            nowMillis += 30_000
            firstRepository.ingest(reading(1_700f))
            first.close()

            // Lendemain, après une nuit où le téléphone a pu redémarrer.
            nowMillis = day.plusDays(1).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
            val second = openDatabase()
            val secondRepository = StepsRepository(second, settings, clock)
            secondRepository.closeDayIfNeeded()
            // Capteur continu : 300 pas avant la première lecture du matin,
            // puis 300 de plus. Rien n'est perdu et rien n'est recompté la veille.
            secondRepository.ingest(reading(2_000f))
            nowMillis += 30_000
            secondRepository.ingest(reading(2_300f))

            val history = secondRepository.history.first()
            assertEquals(700L, history.first { it.date == day }.steps)
            assertEquals(600L, history.first { it.date == day.plusDays(1) }.steps)
            second.close()
        }
}

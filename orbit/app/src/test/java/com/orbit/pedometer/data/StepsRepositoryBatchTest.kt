package com.orbit.pedometer.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.SensorReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
 * Pagination, écriture groupée et résumé de stockage, sur une vraie base Room.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StepsRepositoryBatchTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: OrbitDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var repository: StepsRepository

    private val zone = ZoneId.of("America/Toronto")
    private val today = LocalDate.of(2026, 5, 20)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room.inMemoryDatabaseBuilder(context, OrbitDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempFolder.newFolder(), "orbit.preferences_pb") },
            )
        val clock =
            object : Clock {
                override fun nowMillis(): Long = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli() + nowOffset

                override fun zone(): ZoneId = zone
            }
        repository = StepsRepository(db, SettingsRepository(dataStore), clock)
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
    }

    private var nowOffset = 0L

    private fun nowPlus(delta: Long) {
        nowOffset += delta
    }

    private fun day(
        offset: Int,
        steps: Long,
        goal: Int = 8_000,
    ) = DaySteps(
        date = today.minusDays(offset.toLong()),
        steps = steps,
        goal = goal,
        activeMillis = steps * 400,
        approximate = false,
    )

    @Test
    fun `l import groupe ecrit tout en une passe et remplace les doublons`() =
        runBlocking {
            val written =
                repository.importDays(
                    listOf(day(0, 1_000), day(1, 2_000), day(1, 2_500), day(2, 3_000)),
                )

            assertEquals(3, written)
            assertEquals(3, repository.storedDayCount())
            assertEquals(2_500L, repository.snapshot().first { it.date == today.minusDays(1) }.steps)
        }

    @Test
    fun `un import vide ne touche a rien`() =
        runBlocking {
            repository.importDays(listOf(day(0, 500)))
            assertEquals(0, repository.importDays(emptyList()))
            assertEquals(1, repository.storedDayCount())
        }

    @Test
    fun `un import refuse les valeurs negatives`() =
        runBlocking {
            repository.importDays(listOf(day(0, -50, goal = -10)))
            val record = repository.snapshot().single()
            assertEquals(0L, record.steps)
            assertTrue(record.goal > 0)
        }

    @Test
    fun `la pagination renvoie les journees du plus recent au plus ancien`() =
        runBlocking {
            repository.importDays((0..9).map { day(it, 1_000L + it) })

            val firstPage = repository.historyPage(limit = 4, offset = 0)
            assertEquals(listOf(today, today.minusDays(1), today.minusDays(2), today.minusDays(3)), firstPage.map { it.date })

            val secondPage = repository.historyPage(limit = 4, offset = 4)
            assertEquals(today.minusDays(4), secondPage.first().date)
            assertEquals(4, secondPage.size)
        }

    @Test
    fun `une page hors limites est vide et une limite nulle ne lit rien`() =
        runBlocking {
            repository.importDays(listOf(day(0, 100)))
            assertTrue(repository.historyPage(limit = 5, offset = 50).isEmpty())
            assertTrue(repository.historyPage(limit = 0, offset = 0).isEmpty())
            assertTrue(repository.historyPage(limit = 5, offset = -3).isNotEmpty())
        }

    @Test
    fun `le resume de stockage compte les journees et la taille de la base`() =
        runBlocking {
            assertEquals(0, repository.storedDayCount())
            repository.importDays((0..4).map { day(it, 900L) })
            assertEquals(5, repository.storedDayCount())
            val bytes = repository.databaseBytes()
            assertTrue("taille inconnue", bytes != null && bytes >= 0L)
        }

    @Test
    fun `changer l objectif du jour ne reecrit pas les journees passees`() =
        runBlocking {
            repository.importDays(listOf(day(1, 4_000, goal = 8_000), day(2, 9_000, goal = 8_000)))
            repository.ingest(SensorReading(value = 100f, eventEpochMillis = 1_000L, bootMarker = 7L))
            nowPlus(60_000L)
            repository.ingest(SensorReading(value = 250f, eventEpochMillis = 61_000L, bootMarker = 7L))

            repository.updateTodayGoal(12_000)

            val days = repository.snapshot().associateBy { it.date }
            assertEquals(12_000, days[today]!!.goal)
            assertEquals(150L, days[today]!!.steps)
            assertEquals(8_000, days[today.minusDays(1)]!!.goal)
            assertEquals(8_000, days[today.minusDays(2)]!!.goal)
        }

    @Test
    fun `une restauration apres effacement remet exactement les memes journees`() =
        runBlocking {
            val original = listOf(day(0, 1_234), day(1, 5_678), day(2, 9_012))
            repository.importDays(original)
            repository.clearAll()
            assertEquals(0, repository.storedDayCount())

            repository.importDays(original)

            val restored = repository.snapshot().associate { it.date to it.steps }
            original.forEach { assertEquals(it.steps, restored[it.date]) }
        }

    @Test
    fun `la suppression totale ne laisse aucun residu`() =
        runBlocking {
            repository.importDays(listOf(day(0, 1_000), day(1, 2_000)))
            repository.ingest(SensorReading(value = 42f, eventEpochMillis = 1_000L, bootMarker = 7L))
            db.achievementUnlockDao().insertAll(
                listOf(
                    com.orbit.pedometer.data.db.AchievementUnlockEntity(
                        "first_day",
                        today.toEpochDay(),
                    ),
                ),
            )

            repository.clearAll()

            assertEquals(0, repository.storedDayCount())
            assertTrue(repository.snapshot().isEmpty())
            assertNull(repository.currentTrackerState())
            assertEquals(0, db.achievementUnlockDao().getAll().size)
        }
}

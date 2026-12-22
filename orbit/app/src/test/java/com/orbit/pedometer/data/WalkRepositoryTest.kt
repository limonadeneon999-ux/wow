package com.orbit.pedometer.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WalkRepositoryTest {
    private lateinit var database: OrbitDatabase
    private lateinit var repository: WalkRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room.inMemoryDatabaseBuilder(context, OrbitDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        repository = WalkRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun snapshot(
        startedAt: Long = 1_000L,
        steps: Long = 800L,
        distance: Double = 600.0,
        route: List<GeoPoint> =
            listOf(
                GeoPoint(45.5000, -73.6000),
                GeoPoint(45.5002, -73.6000),
            ),
    ) = WalkSnapshot(
        active = false,
        startedAtMillis = startedAt,
        elapsedMillis = 600_000L,
        steps = steps,
        distanceMeters = distance,
        averageSpeedMps = 1.0,
        route = route,
        usingGps = route.isNotEmpty(),
    )

    @Test
    fun `une marche est enregistree avec son trace`() =
        runBlocking {
            val id = repository.save(snapshot(), endedAtMillis = 601_000L)
            assertTrue(id > 0L)

            val saved = repository.observeRecent().first()
            assertEquals(1, saved.size)
            assertEquals(800L, saved[0].steps)
            assertEquals(2, saved[0].route.size)
            assertEquals(1.0, saved[0].averageSpeedMps, 0.0001)
            assertEquals(0.6, saved[0].distanceKm, 0.0001)
            assertEquals(10.0, saved[0].durationMillis / 60_000.0, 0.0001)
        }

    @Test
    fun `les marches sont triees de la plus recente a la plus ancienne`() =
        runBlocking {
            repository.save(snapshot(startedAt = 1_000L, steps = 100L), endedAtMillis = 2_000L)
            repository.save(snapshot(startedAt = 5_000L, steps = 300L), endedAtMillis = 6_000L)

            val saved = repository.observeRecent().first()
            assertEquals(2, saved.size)
            assertEquals(300L, saved[0].steps)
            assertEquals(100L, saved[1].steps)
        }

    @Test
    fun `une marche sans GPS reste enregistree`() =
        runBlocking {
            repository.save(snapshot(route = emptyList()), endedAtMillis = 601_000L)
            val saved = repository.observeRecent().first()
            assertEquals(1, saved.size)
            assertTrue(saved[0].route.isEmpty())
        }

    @Test
    fun `la limite de l historique est respectee`() =
        runBlocking {
            repeat(12) { index ->
                repository.save(snapshot(startedAt = index.toLong()), endedAtMillis = index.toLong() + 1)
            }
            assertEquals(8, repository.observeRecent().first().size)
            assertEquals(12, repository.observeRecent(limit = 20).first().size)
        }

    @Test
    fun `une marche recuperee deux fois ne cree pas de doublon`() =
        runBlocking {
            val recovered = snapshot(startedAt = 1_000L, steps = 180L)

            repository.saveRecovered(recovered, endedAtMillis = 121_000L)
            repository.saveRecovered(recovered, endedAtMillis = 121_000L)

            val walks = repository.observeRecent().first()
            assertEquals(1, walks.size)
            assertEquals(180L, walks.first().steps)
        }

    @Test
    fun `la suppression efface toutes les marches`() =
        runBlocking {
            repository.save(snapshot(), endedAtMillis = 601_000L)
            repository.clearAll()
            assertTrue(repository.observeRecent().first().isEmpty())
        }
}

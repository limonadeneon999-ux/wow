package com.orbit.pedometer.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class AchievementsRepositoryTest {
    private val today = LocalDate.of(2026, 12, 22)
    private lateinit var database: OrbitDatabase
    private lateinit var repository: AchievementsRepository

    private val clock =
        object : Clock {
            override fun nowMillis(): Long = 0L

            override fun zone(): ZoneId = ZoneId.of("America/Toronto")

            override fun today(): LocalDate = today
        }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room.inMemoryDatabaseBuilder(context, OrbitDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        repository = AchievementsRepository(database.achievementUnlockDao(), clock)
    }

    @After
    fun tearDown() = database.close()

    private fun stats(steps: Long): HistoryStats =
        HistoryStats(
            listOf(DaySteps(today, steps, 8_000, 40 * 60_000L)),
            today,
        )

    @Test
    fun `une reussite debloquee est enregistree une seule fois`() =
        runBlocking {
            val first = repository.sync(stats(9_000))
            assertTrue(first.isNotEmpty())
            val second = repository.sync(stats(9_500))
            assertEquals(emptyList<String>(), second)
            assertTrue(repository.unlockDates.first().isNotEmpty())
        }

    @Test
    fun `la reinitialisation vide les deblocages sans toucher aux journees`() =
        runBlocking {
            repository.sync(stats(9_000))
            repository.clear()

            assertEquals(emptyMap<String, Long>(), repository.unlockDates.first())

            val again = repository.sync(stats(9_000))
            assertTrue("les réussites sont recalculables", again.isNotEmpty())
        }

    @Test
    fun `sans donnee mesuree aucune reussite n est debloquee`() =
        runBlocking {
            val empty = HistoryStats(emptyList(), today)
            assertEquals(emptyList<String>(), repository.sync(empty))
            assertEquals(emptyMap<String, Long>(), repository.unlockDates.first())
        }
}

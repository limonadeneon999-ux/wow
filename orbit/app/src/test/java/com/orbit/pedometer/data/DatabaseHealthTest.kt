package com.orbit.pedometer.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.db.DatabaseHealth
import com.orbit.pedometer.data.db.OrbitDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DatabaseHealthTest {
    private lateinit var db: OrbitDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room.inMemoryDatabaseBuilder(context, OrbitDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `une base saine est declaree ok`() =
        runBlocking {
            db.dayRecordDao().getAll()
            assertEquals(DatabaseHealth.Result.OK, DatabaseHealth.check(db))
        }

    @Test
    fun `le controle ne modifie aucune donnee`() =
        runBlocking {
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO day_records (date, steps, goal, activeMillis, approximate, updatedAt) " +
                    "VALUES ('2026-12-22', 500, 8000, 0, 0, 1)",
            )
            DatabaseHealth.check(db)
            assertEquals(1, db.dayRecordDao().getAll().size)
        }
}

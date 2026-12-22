package com.orbit.pedometer.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.db.DayRecordEntity
import com.orbit.pedometer.data.db.OrbitDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Vérifie le schéma réellement créé par Room : intégrité, index de la date,
 * plan de requête et écriture groupée. Ces contrôles portent sur la base
 * elle-même, pas sur du code simulé.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SchemaIntegrityTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dbName = "orbit-integrity.db"

    @Before
    fun clean() = context.deleteDatabase(dbName).let { }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    private fun open(): OrbitDatabase = Room.databaseBuilder(context, OrbitDatabase::class.java, dbName).build()

    @Test
    fun `la base passe le controle d integrite`() {
        val db = open()
        db.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
            cursor.moveToFirst()
            assertEquals("ok", cursor.getString(0))
        }
        db.close()
    }

    @Test
    fun `la date est indexee et la recherche ne balaie pas la table`() {
        val database = open()
        val sqlite = database.openHelper.readableDatabase
        sqlite.query("PRAGMA index_list('day_records')").use { cursor ->
            val names = mutableListOf<String>()
            val uniqueIndexes = mutableListOf<String>()
            while (cursor.moveToNext()) {
                names += cursor.getString(1)
                if (cursor.getInt(2) == 1) uniqueIndexes += cursor.getString(1)
            }
            assertTrue("aucun index sur day_records : $names", names.isNotEmpty())
            assertTrue("l'index de la date doit être unique : $uniqueIndexes", uniqueIndexes.isNotEmpty())
        }
        sqlite.query("EXPLAIN QUERY PLAN SELECT * FROM day_records WHERE date = '2026-12-20'").use { cursor ->
            val plan =
                buildString {
                    while (cursor.moveToNext()) append(cursor.getString(3)).append(' ')
                }
            assertTrue("plan sans index : $plan", plan.contains("INDEX", ignoreCase = true))
        }
        database.close()
    }

    @Test
    fun `reouvrir la base valide la signature du schema`() {
        val first = open()
        runBlockingInsert(first)
        first.close()
        val second = open()
        var read: DayRecordEntity? = null
        kotlinx.coroutines.runBlocking {
            read = second.dayRecordDao().get("2026-12-20")
        }
        assertEquals(9_000L, read?.steps)
        second.close()
    }

    @Test
    fun `ecriture groupee de cinq mille journees`() {
        val database = open()
        val records =
            (0 until 5_000).map { index ->
                val date = java.time.LocalDate.parse("2000-01-01").plusDays(index.toLong()).toString()
                DayRecordEntity(date, index.toLong(), 8_000, 0L, false, 0L)
            }
        val started = System.nanoTime()
        kotlinx.coroutines.runBlocking { database.dayRecordDao().upsertAll(records) }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        println("insertion groupée de 5 000 journées : $elapsedMs ms")
        val count = kotlinx.coroutines.runBlocking { database.dayRecordDao().getAll().size }
        assertEquals(5_000, count)
        database.close()
    }

    private fun runBlockingInsert(database: OrbitDatabase) {
        kotlinx.coroutines.runBlocking {
            database.dayRecordDao().upsert(DayRecordEntity("2026-12-20", 9_000, 8_000, 0L, false, 0L))
        }
    }
}

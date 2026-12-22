package com.orbit.pedometer.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.test.core.app.ApplicationProvider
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
 * Migrations Room réellement exécutées sur une base de version antérieure.
 *
 * Room valide le schéma obtenu après migration ; une divergence (colonne,
 * valeur par défaut, nullabilité) ne se verrait donc qu'ici ou, pire, au
 * premier démarrage après mise à jour chez l'utilisateur.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun clean() {
        context.deleteDatabase(DB)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DB)
    }

    @Test
    fun `migration 2 vers 3 conserve les marches existantes`() {
        createVersion2()

        val db = openWith(OrbitDatabase.MIGRATION_2_3, OrbitDatabase.MIGRATION_3_4)

        db.openHelper.readableDatabase.query("SELECT id, steps, distanceMeters, movingMillis, maxSpeedMps FROM walk_sessions")
            .use { cursor ->
                assertEquals(1, cursor.count)
                cursor.moveToFirst()
                assertEquals(1L, cursor.getLong(0))
                assertEquals(1_200L, cursor.getLong(1))
                assertEquals(900.5, cursor.getDouble(2), 0.001)
                assertEquals(0L, cursor.getLong(3))
                assertEquals(0.0, cursor.getDouble(4), 0.0)
            }
        db.openHelper.readableDatabase.query("SELECT steps FROM day_records WHERE date = '2026-12-20'").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals(8_000L, cursor.getLong(0))
        }
        db.close()
    }

    @Test
    fun `migration 2 vers 3 garde l'etat du compteur`() {
        createVersion2()

        val db = openWith(OrbitDatabase.MIGRATION_2_3, OrbitDatabase.MIGRATION_3_4)

        db.openHelper.readableDatabase.query("SELECT todaySteps, lastSensorValue FROM tracker_state").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals(4_321L, cursor.getLong(0))
            assertEquals(98_765.0, cursor.getDouble(1), 0.001)
        }
        db.close()
    }

    @Test
    fun `migration 3 vers 4 ajoute le titre sans perdre le trace`() {
        createVersion3()

        val db = openWith(OrbitDatabase.MIGRATION_3_4)

        db.openHelper.readableDatabase
            .query("SELECT id, steps, title FROM walk_sessions")
            .use { cursor ->
                assertEquals(1, cursor.count)
                cursor.moveToFirst()
                assertEquals(1L, cursor.getLong(0))
                assertEquals(1_200L, cursor.getLong(1))
                assertTrue(cursor.isNull(2))
            }
        db.close()
    }

    @Test
    fun `chaine 1 vers 4 conserve l historique de pas`() {
        createVersion1()

        val db =
            openWith(
                OrbitDatabase.MIGRATION_1_2,
                OrbitDatabase.MIGRATION_2_3,
                OrbitDatabase.MIGRATION_3_4,
            )

        db.openHelper.readableDatabase.query("SELECT steps FROM day_records").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals(7_777L, cursor.getLong(0))
        }
        db.openHelper.readableDatabase.query("PRAGMA table_info('walk_sessions')").use { cursor ->
            val columns = mutableListOf<String>()
            while (cursor.moveToNext()) columns += cursor.getString(1)
            assertTrue(columns.contains("movingMillis"))
            assertTrue(columns.contains("maxSpeedMps"))
            assertTrue(columns.contains("title"))
        }
        db.close()
    }

    /** Base de version 1 : aucune table de marches. */
    private fun createVersion1() {
        val file = context.getDatabasePath(DB)
        file.parentFile?.mkdirs()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        VERSION_1_SCHEMA.forEach(raw::execSQL)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS room_master_table " +
                "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
        )
        raw.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                "VALUES (42, '$VERSION_1_IDENTITY')",
        )
        raw.version = 1
        raw.execSQL(
            "INSERT INTO day_records (date, steps, goal, activeMillis, approximate, updatedAt) " +
                "VALUES ('2026-12-19', 7777, 10000, 1800000, 0, 1700000000000)",
        )
        raw.close()
    }

    /** Base de version 3 : marches sans titre. */
    private fun createVersion3() {
        createVersion2()
        val file = context.getDatabasePath(DB)
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL("ALTER TABLE `walk_sessions` ADD COLUMN `movingMillis` INTEGER NOT NULL DEFAULT 0")
        raw.execSQL("ALTER TABLE `walk_sessions` ADD COLUMN `maxSpeedMps` REAL NOT NULL DEFAULT 0")
        raw.version = 3
        raw.close()
    }

    private fun openWith(vararg migrations: Migration): OrbitDatabase =
        Room.databaseBuilder(context, OrbitDatabase::class.java, DB)
            .addMigrations(*migrations)
            .allowMainThreadQueries()
            .build()
            .also { it.openHelper.writableDatabase }

    /** Base de version 2 construite à partir du schéma exporté (2.json). */
    private fun createVersion2() {
        val file = context.getDatabasePath(DB)
        file.parentFile?.mkdirs()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        VERSION_2_SCHEMA.forEach(raw::execSQL)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS room_master_table " +
                "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
        )
        raw.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                "VALUES (42, '$VERSION_2_IDENTITY')",
        )
        raw.version = 2
        raw.execSQL(
            "INSERT INTO day_records (date, steps, goal, activeMillis, approximate, updatedAt) " +
                "VALUES ('2026-12-20', 8000, 10000, 3600000, 0, 1700000000000)",
        )
        raw.execSQL(
            "INSERT INTO tracker_state " +
                "(id, day, todaySteps, activeMillis, lastSensorValue, lastEventMillis, " +
                "bootMarker, approximateToday) VALUES (1, '2026-12-20', 4321, 1800000, " +
                "98765.0, 1700000000000, 1699999000000, 0)",
        )
        raw.execSQL(
            "INSERT INTO walk_sessions " +
                "(id, startedAt, endedAt, steps, distanceMeters, durationMillis, " +
                "averageSpeedMps, route, usedGps) VALUES " +
                "(1, 1700000000000, 1700000600000, 1200, 900.5, 600000, 1.5, " +
                "'45.500000,-73.600000', 1)",
        )
        raw.close()
    }

    private companion object {
        const val DB = "orbit-migration-test.db"

        /** Identité du schéma 1 (`app/schemas/.../1.json`). */
        const val VERSION_1_IDENTITY = "4bb6b5ddd456adcfc94724f79c88da1f"

        val VERSION_1_SCHEMA =
            listOf(
                "CREATE TABLE IF NOT EXISTS `day_records` (`date` TEXT NOT NULL, `steps` INTEGER " +
                    "NOT NULL, `goal` INTEGER NOT NULL, `activeMillis` INTEGER NOT NULL, " +
                    "`approximate` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                "CREATE TABLE IF NOT EXISTS `tracker_state` (`id` INTEGER NOT NULL, `day` TEXT " +
                    "NOT NULL, `todaySteps` INTEGER NOT NULL, `activeMillis` INTEGER NOT NULL, " +
                    "`lastSensorValue` REAL, `lastEventMillis` INTEGER NOT NULL, `bootMarker` " +
                    "INTEGER, `approximateToday` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE IF NOT EXISTS `achievement_unlocks` (`id` TEXT NOT NULL, " +
                    "`unlockedAtEpochDay` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )

        /** Identité du schéma 2 (`app/schemas/.../2.json`). */
        const val VERSION_2_IDENTITY = "5d2199427596fa25547df10910428848"

        val VERSION_2_SCHEMA =
            listOf(
                "CREATE TABLE IF NOT EXISTS `day_records` (`date` TEXT NOT NULL, `steps` INTEGER " +
                    "NOT NULL, `goal` INTEGER NOT NULL, `activeMillis` INTEGER NOT NULL, " +
                    "`approximate` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`date`))",
                "CREATE TABLE IF NOT EXISTS `tracker_state` (`id` INTEGER NOT NULL, `day` TEXT " +
                    "NOT NULL, `todaySteps` INTEGER NOT NULL, `activeMillis` INTEGER NOT NULL, " +
                    "`lastSensorValue` REAL, `lastEventMillis` INTEGER NOT NULL, `bootMarker` " +
                    "INTEGER, `approximateToday` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE IF NOT EXISTS `achievement_unlocks` (`id` TEXT NOT NULL, " +
                    "`unlockedAtEpochDay` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE IF NOT EXISTS `walk_sessions` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER NOT " +
                    "NULL, `steps` INTEGER NOT NULL, `distanceMeters` REAL NOT NULL, " +
                    "`durationMillis` INTEGER NOT NULL, `averageSpeedMps` REAL NOT NULL, " +
                    "`route` TEXT NOT NULL, `usedGps` INTEGER NOT NULL)",
            )
    }
}

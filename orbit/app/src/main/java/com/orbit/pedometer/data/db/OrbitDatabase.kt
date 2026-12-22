package com.orbit.pedometer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DayRecordEntity::class,
        TrackerStateEntity::class,
        AchievementUnlockEntity::class,
        WalkSessionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class OrbitDatabase : RoomDatabase() {
    abstract fun dayRecordDao(): DayRecordDao
    abstract fun trackerStateDao(): TrackerStateDao
    abstract fun achievementUnlockDao(): AchievementUnlockDao
    abstract fun walkSessionDao(): WalkSessionDao

    companion object {
        /** Ajoute la table des marches sans perdre l'historique de pas. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `walk_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`endedAt` INTEGER NOT NULL, " +
                        "`steps` INTEGER NOT NULL, " +
                        "`distanceMeters` REAL NOT NULL, " +
                        "`durationMillis` INTEGER NOT NULL, " +
                        "`averageSpeedMps` REAL NOT NULL, " +
                        "`route` TEXT NOT NULL, " +
                        "`usedGps` INTEGER NOT NULL)",
                )
            }
        }

        fun build(context: Context): OrbitDatabase =
            Room.databaseBuilder(context, OrbitDatabase::class.java, "orbit.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}

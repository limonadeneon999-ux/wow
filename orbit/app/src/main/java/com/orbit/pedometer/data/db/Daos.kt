package com.orbit.pedometer.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DayRecordDao {
    @Query("SELECT * FROM day_records ORDER BY date ASC")
    fun observeAll(): Flow<List<DayRecordEntity>>

    @Query("SELECT * FROM day_records WHERE date = :date")
    fun observe(date: String): Flow<DayRecordEntity?>

    @Query("SELECT * FROM day_records WHERE date = :date")
    suspend fun get(date: String): DayRecordEntity?

    @Query("SELECT * FROM day_records ORDER BY date ASC")
    suspend fun getAll(): List<DayRecordEntity>

    /** Page d'historique, du plus récent au plus ancien (affichage paginé). */
    @Query("SELECT * FROM day_records ORDER BY date DESC LIMIT :limit OFFSET :offset")
    suspend fun page(
        limit: Int,
        offset: Int,
    ): List<DayRecordEntity>

    @Query("SELECT COUNT(*) FROM day_records")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DayRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<DayRecordEntity>)

    @Query("DELETE FROM day_records")
    suspend fun deleteAll()

    /** Purge de rétention : supprime les journées antérieures à [date]. */
    @Query("DELETE FROM day_records WHERE date NOT IN (SELECT date FROM day_records ORDER BY date DESC LIMIT :maxDays)")
    suspend fun deleteBeyond(maxDays: Int): Int

    @Query("DELETE FROM day_records WHERE date < :date")
    suspend fun deleteBefore(date: String): Int
}

@Dao
interface TrackerStateDao {
    @Query("SELECT * FROM tracker_state WHERE id = 1")
    suspend fun get(): TrackerStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(state: TrackerStateEntity)

    @Query("DELETE FROM tracker_state")
    suspend fun delete()
}

@Dao
interface WalkSessionDao {
    @Query("SELECT * FROM walk_sessions ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<WalkSessionEntity>>

    @Query("SELECT * FROM walk_sessions ORDER BY startedAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<WalkSessionEntity>

    @Query("SELECT * FROM walk_sessions WHERE id = :id")
    suspend fun getById(id: Long): WalkSessionEntity?

    @Insert
    suspend fun insert(session: WalkSessionEntity): Long

    @Query("DELETE FROM walk_sessions WHERE startedAt = :startedAt")
    suspend fun deleteByStartedAt(startedAt: Long)

    @Query("UPDATE walk_sessions SET title = :title WHERE id = :id")
    suspend fun rename(
        id: Long,
        title: String?,
    )

    @Query("DELETE FROM walk_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM walk_sessions")
    suspend fun deleteAll()
}

@Dao
interface AchievementUnlockDao {
    @Query("SELECT * FROM achievement_unlocks")
    fun observeAll(): Flow<List<AchievementUnlockEntity>>

    @Query("SELECT * FROM achievement_unlocks")
    suspend fun getAll(): List<AchievementUnlockEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(unlocks: List<AchievementUnlockEntity>)

    @Query("DELETE FROM achievement_unlocks")
    suspend fun deleteAll()
}

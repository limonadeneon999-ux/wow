package com.orbit.pedometer.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.orbit.pedometer.domain.model.DaySteps
import java.time.LocalDate

@Entity(tableName = "day_records")
data class DayRecordEntity(
    @PrimaryKey val date: String,
    val steps: Long,
    val goal: Int,
    val activeMillis: Long,
    val approximate: Boolean,
    val updatedAt: Long,
)

/**
 * État unique (id = 1) du moteur de comptage. Il survit à la mort du processus :
 * c'est ce qui permet de récupérer les pas accumulés pendant une interruption.
 */
@Entity(tableName = "tracker_state")
data class TrackerStateEntity(
    @PrimaryKey val id: Int = 1,
    val day: String,
    val todaySteps: Long,
    val activeMillis: Long,
    val lastSensorValue: Float?,
    val lastEventMillis: Long,
    val bootMarker: Long?,
    val approximateToday: Boolean,
)

@Entity(tableName = "walk_sessions")
data class WalkSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    val steps: Long,
    val distanceMeters: Double,
    val durationMillis: Long,
    val averageSpeedMps: Double,
    val route: String,
    val usedGps: Boolean,
    val movingMillis: Long = 0L,
    val maxSpeedMps: Double = 0.0,
    val title: String? = null,
)

@Entity(tableName = "achievement_unlocks")
data class AchievementUnlockEntity(
    @PrimaryKey val id: String,
    val unlockedAtEpochDay: Long,
)

fun DayRecordEntity.toDomain(): DaySteps =
    DaySteps(
        date = LocalDate.parse(date),
        steps = steps,
        goal = goal,
        activeMillis = activeMillis,
        approximate = approximate,
        updatedAtMillis = updatedAt,
    )

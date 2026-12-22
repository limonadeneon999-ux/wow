package com.orbit.pedometer.data

import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.db.WalkSessionEntity
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Historique local des marches. Aucun envoi réseau, aucun compte. */
class WalkRepository(private val database: OrbitDatabase) {

    fun observeRecent(limit: Int = 8): Flow<List<WalkRecord>> =
        database.walkSessionDao().observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    suspend fun save(snapshot: WalkSnapshot, endedAtMillis: Long): Long =
        database.walkSessionDao().insert(
            WalkSessionEntity(
                startedAt = snapshot.startedAtMillis,
                endedAt = endedAtMillis,
                steps = snapshot.steps,
                distanceMeters = snapshot.distanceMeters,
                durationMillis = snapshot.elapsedMillis,
                averageSpeedMps = snapshot.averageSpeedMps,
                route = WalkMath.encodeRoute(snapshot.route),
                usedGps = snapshot.usingGps,
            ),
        )

    suspend fun clearAll() = database.walkSessionDao().deleteAll()
}

private fun WalkSessionEntity.toDomain(): WalkRecord = WalkRecord(
    id = id,
    startedAtMillis = startedAt,
    endedAtMillis = endedAt,
    steps = steps,
    distanceMeters = distanceMeters,
    durationMillis = durationMillis,
    averageSpeedMps = averageSpeedMps,
    route = WalkMath.decodeRoute(route),
)

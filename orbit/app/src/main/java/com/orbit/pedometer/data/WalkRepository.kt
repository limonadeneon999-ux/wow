package com.orbit.pedometer.data

import androidx.room.withTransaction
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.db.WalkSessionEntity
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Historique local des marches. Aucun envoi réseau, aucun compte. */
class WalkRepository(private val database: OrbitDatabase) {
    fun observeRecent(limit: Int = 8): Flow<List<WalkRecord>> = database.walkSessionDao().observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    suspend fun save(
        snapshot: WalkSnapshot,
        endedAtMillis: Long,
    ): Long =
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
                movingMillis = snapshot.movingMillis,
                maxSpeedMps = snapshot.maxSpeedMps,
            ),
        )

    /**
     * Enregistre une marche récupérée depuis un brouillon. Idempotent : si le
     * processus meurt entre l'enregistrement et l'effacement du brouillon, la
     * même marche récupérée au démarrage suivant remplace l'ancienne au lieu
     * de créer un doublon.
     */
    suspend fun saveRecovered(
        snapshot: WalkSnapshot,
        endedAtMillis: Long,
    ): Long =
        database.withTransaction {
            database.walkSessionDao().deleteByStartedAt(snapshot.startedAtMillis)
            save(snapshot, endedAtMillis)
        }

    /** Toutes les marches enregistrées, pour l'export CSV. */
    suspend fun snapshot(): List<WalkRecord> = observeRecent(Int.MAX_VALUE).first()

    suspend fun find(id: Long): WalkRecord? = database.walkSessionDao().getById(id)?.toDomain()

    /** Renomme une marche. Un titre vide revient au nom déduit de la date. */
    suspend fun rename(
        id: Long,
        title: String?,
    ) {
        val clean = title?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
        database.walkSessionDao().rename(id, clean)
    }

    /** Supprime définitivement une marche et son tracé. */
    suspend fun delete(id: Long) = database.walkSessionDao().deleteById(id)

    suspend fun clearAll() = database.walkSessionDao().deleteAll()
}

private fun WalkSessionEntity.toDomain(): WalkRecord =
    WalkRecord(
        id = id,
        startedAtMillis = startedAt,
        endedAtMillis = endedAt,
        steps = steps,
        distanceMeters = distanceMeters,
        durationMillis = durationMillis,
        averageSpeedMps = averageSpeedMps,
        route = WalkMath.decodeRoute(route),
        movingMillis = movingMillis,
        maxSpeedMps = maxSpeedMps,
        usedGps = usedGps,
        title = title,
    )

package com.orbit.pedometer.data

import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.AchievementUnlockDao
import com.orbit.pedometer.data.db.AchievementUnlockEntity
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Conserve la date de première obtention de chaque réussite.
 * Les réussites elles-mêmes sont recalculées depuis l'historique réel.
 */
class AchievementsRepository(
    private val dao: AchievementUnlockDao,
    private val clock: Clock,
) {
    val unlockDates: Flow<Map<String, Long>> =
        dao.observeAll().map { list -> list.associate { it.id to it.unlockedAtEpochDay } }

    /** Efface l'historique des déblocages ; les réussites restent recalculables. */
    suspend fun clear() = dao.deleteAll()

    /**
     * Enregistre les réussites nouvellement obtenues. Retourne les identifiants
     * nouvellement débloqués (pour une animation unique côté interface).
     */
    suspend fun sync(stats: HistoryStats): List<String> {
        val computed = Achievements.evaluate(stats).filter { it.unlocked }
        if (computed.isEmpty()) return emptyList()
        val known = dao.getAll().map { it.id }.toSet()
        val fresh = computed.filter { it.id !in known }
        if (fresh.isEmpty()) return emptyList()
        dao.insertAll(fresh.map { AchievementUnlockEntity(it.id, clock.today().toEpochDay()) })
        return fresh.map { it.id }
    }
}

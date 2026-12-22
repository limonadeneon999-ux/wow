package com.orbit.pedometer.data

import androidx.room.withTransaction
import com.orbit.pedometer.core.Clock
import com.orbit.pedometer.data.db.DayRecordEntity
import com.orbit.pedometer.data.db.OrbitDatabase
import com.orbit.pedometer.data.db.TrackerStateEntity
import com.orbit.pedometer.data.db.toDomain
import com.orbit.pedometer.data.prefs.SettingsRepository
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.ClosedDay
import com.orbit.pedometer.sensor.SensorReading
import com.orbit.pedometer.sensor.StepCounterEngine
import com.orbit.pedometer.sensor.StepUpdate
import com.orbit.pedometer.sensor.TrackerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

data class IngestResult(
    val update: StepUpdate,
    val todaySteps: Long,
)

/**
 * Source de vérité des pas : moteur de comptage + persistance.
 * Toutes les écritures passent par un [Mutex] : deux lectures rapprochées du
 * capteur ne peuvent pas produire un double comptage.
 */
class StepsRepository(
    private val db: OrbitDatabase,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val engine: StepCounterEngine = StepCounterEngine(),
) {
    private val mutex = Mutex()

    val history: Flow<List<DaySteps>> =
        db.dayRecordDao().observeAll()
            .map { records -> records.map(DayRecordEntity::toDomain) }

    fun observeDay(date: LocalDate): Flow<DaySteps?> = db.dayRecordDao().observe(date.toString()).map { it?.toDomain() }

    suspend fun ingest(reading: SensorReading): IngestResult =
        mutex.withLock {
            val settings = settingsRepository.current()
            val today = clock.today()
            val stored = db.trackerStateDao().get()?.toTrackerState()
            val state = stored ?: TrackerState(day = today)

            val update = engine.onReading(state, reading, today)

            // L'objectif propre à la journée est conservé : une lecture de capteur ne
            // doit jamais réécrire l'objectif choisi par l'utilisateur.
            val existingGoal = db.dayRecordDao().get(update.state.day.toString())?.goal
            db.withTransaction {
                val closed = update.closedDays.map { it.toEntity(settings.dailyGoal) }
                if (closed.isNotEmpty()) db.dayRecordDao().upsertAll(closed)
                db.dayRecordDao().upsert(
                    DayRecordEntity(
                        date = update.state.day.toString(),
                        steps = update.state.todaySteps,
                        goal = existingGoal ?: settings.dailyGoal,
                        activeMillis = update.state.activeMillis,
                        approximate = update.state.approximateToday,
                        updatedAt = clock.nowMillis(),
                    ),
                )
                db.trackerStateDao().save(update.state.toEntity())
            }
            IngestResult(update, update.state.todaySteps)
        }

    /** À appeler au démarrage et à minuit : clôture une journée dépassée. */
    suspend fun closeDayIfNeeded(): List<ClosedDay> =
        mutex.withLock {
            val today = clock.today()
            val stored = db.trackerStateDao().get() ?: return@withLock emptyList()
            val state = stored.toTrackerState()
            if (!today.isAfter(state.day)) return@withLock emptyList()
            val settings = settingsRepository.current()
            val (closed, newState) = engine.onDayChange(state, today)
            db.withTransaction {
                db.dayRecordDao().upsertAll(closed.map { it.toEntity(settings.dailyGoal) })
                db.trackerStateDao().save(newState.toEntity())
            }
            closed
        }

    /** Met à jour l'objectif de la journée en cours (l'historique garde son objectif). */
    suspend fun updateTodayGoal(goal: Int) =
        mutex.withLock {
            val today = clock.today().toString()
            val existing = db.dayRecordDao().get(today) ?: return@withLock
            db.dayRecordDao().upsert(existing.copy(goal = UserSettings.sanitizeGoal(goal)))
        }

    suspend fun todaySteps(): Long = db.dayRecordDao().get(clock.today().toString())?.steps ?: 0L

    suspend fun snapshot(): List<DaySteps> = db.dayRecordDao().getAll().map { it.toDomain() }

    /** Page d'historique triée du plus récent au plus ancien. */
    suspend fun historyPage(
        limit: Int,
        offset: Int,
    ): List<DaySteps> {
        if (limit <= 0) return emptyList()
        return db.dayRecordDao().page(limit, offset.coerceAtLeast(0)).map { it.toDomain() }
    }

    /**
     * Écriture groupée (import, restauration) : une seule transaction, donc un
     * seul passage disque pour N journées. Les doublons de date sont remplacés.
     */
    suspend fun importDays(days: List<DaySteps>): Int =
        mutex.withLock {
            if (days.isEmpty()) return@withLock 0
            val records =
                days
                    .groupBy { it.date }
                    .map { (_, sameDate) -> sameDate.maxByOrNull { it.steps }!! }
                    .map { day ->
                        DayRecordEntity(
                            date = day.date.toString(),
                            steps = day.steps.coerceAtLeast(0L),
                            goal = UserSettings.sanitizeGoal(day.goal),
                            activeMillis = day.activeMillis.coerceAtLeast(0L),
                            approximate = day.approximate,
                            updatedAt = clock.nowMillis(),
                        )
                    }
            db.withTransaction { db.dayRecordDao().upsertAll(records) }
            records.size
        }

    suspend fun storedDayCount(): Int = db.dayRecordDao().count()

    /** Octets réellement occupés par la base, ou `null` si le chemin est inconnu. */
    fun databaseBytes(): Long? {
        val path = runCatching { db.openHelper.writableDatabase.path }.getOrNull() ?: return null
        return runCatching { java.io.File(path).length() }.getOrNull()
    }

    suspend fun currentTrackerState(): TrackerState? = db.trackerStateDao().get()?.toTrackerState()

    /** Supprime les journées plus anciennes que [date] et renvoie le nombre effacé. */
    suspend fun purgeBefore(date: LocalDate): Int =
        mutex.withLock {
            db.dayRecordDao().deleteBefore(date.toString())
        }

    /**
     * Limite de taille choisie par l'utilisateur : les journées les plus
     * anciennes au-delà de [maxDays] sont supprimées. 0 = historique illimité.
     */
    suspend fun enforceSizeLimit(maxDays: Int): Int =
        mutex.withLock {
            if (maxDays <= 0) return@withLock 0
            db.dayRecordDao().deleteBeyond(maxDays)
        }

    suspend fun clearAll() =
        mutex.withLock {
            db.withTransaction {
                db.dayRecordDao().deleteAll()
                db.trackerStateDao().delete()
                db.achievementUnlockDao().deleteAll()
            }
        }

    private fun TrackerStateEntity.toTrackerState(): TrackerState =
        TrackerState(
            day = LocalDate.parse(day),
            todaySteps = todaySteps,
            activeMillis = activeMillis,
            lastSensorValue = lastSensorValue,
            lastEventEpochMillis = lastEventMillis,
            bootMarker = bootMarker,
            approximateToday = approximateToday,
        )

    private fun TrackerState.toEntity(): TrackerStateEntity =
        TrackerStateEntity(
            day = day.toString(),
            todaySteps = todaySteps,
            activeMillis = activeMillis,
            lastSensorValue = lastSensorValue,
            lastEventMillis = lastEventEpochMillis,
            bootMarker = bootMarker,
            approximateToday = approximateToday,
        )

    private fun ClosedDay.toEntity(goal: Int): DayRecordEntity =
        DayRecordEntity(
            date = date.toString(),
            steps = steps,
            goal = goal,
            activeMillis = activeMillis,
            approximate = approximate,
            updatedAt = clock.nowMillis(),
        )
}

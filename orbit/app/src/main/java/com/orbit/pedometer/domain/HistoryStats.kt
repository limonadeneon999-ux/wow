package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Point d'une série affichée dans un graphique. [hasData] = false → aucune mesure. */
data class DayPoint(
    val date: LocalDate,
    val steps: Long,
    val goal: Int,
    val hasData: Boolean,
)

/**
 * Agrégats calculés uniquement à partir des journées réellement enregistrées.
 * Aucune valeur n'est inventée : une journée absente de [days] n'a pas de données.
 */
class HistoryStats(
    val days: List<DaySteps>,
    val today: LocalDate,
) {
    private val byDate: Map<LocalDate, DaySteps> = days.associateBy { it.date }

    /**
     * Sommes cumulées triées par date : chaque total de plage coûte O(log n)
     * au lieu de parcourir tout l'historique. Indispensable dès plusieurs
     * années de données, où `bestWeek` appelait `totalBetween` n fois.
     */
    private val sortedDays: List<DaySteps> = days.sortedBy { it.date }
    private val prefixSums: LongArray =
        LongArray(sortedDays.size + 1).also { sums ->
            sortedDays.forEachIndexed { index, record -> sums[index + 1] = sums[index] + record.steps }
        }

    val todayRecord: DaySteps? get() = byDate[today]
    val todaySteps: Long get() = byDate[today]?.steps ?: 0L
    val yesterdayRecord: DaySteps? get() = byDate[today.minusDays(1)]
    val yesterdaySteps: Long? get() = yesterdayRecord?.steps

    fun day(date: LocalDate): DaySteps? = byDate[date]

    fun stepsOn(date: LocalDate): Long? = byDate[date]?.steps

    fun series(
        count: Int,
        endInclusive: LocalDate = today,
    ): List<DayPoint> {
        if (count <= 0) return emptyList()
        return (count - 1 downTo 0).map { offset ->
            val date = endInclusive.minusDays(offset.toLong())
            val record = byDate[date]
            DayPoint(date, record?.steps ?: 0L, record?.goal ?: 0, record != null)
        }
    }

    fun seriesBetween(
        from: LocalDate,
        to: LocalDate,
    ): List<DayPoint> {
        if (to.isBefore(from)) return emptyList()
        val out = ArrayList<DayPoint>()
        var cursor = from
        while (!cursor.isAfter(to)) {
            val record = byDate[cursor]
            out += DayPoint(cursor, record?.steps ?: 0L, record?.goal ?: 0, record != null)
            cursor = cursor.plusDays(1)
        }
        return out
    }

    fun totalBetween(
        from: LocalDate,
        to: LocalDate,
    ): Long {
        if (to.isBefore(from)) return 0L
        return prefixSums[indexAfter(to)] - prefixSums[indexBefore(from)]
    }

    /** Nombre de journées strictement antérieures à [date]. */
    private fun indexBefore(date: LocalDate): Int {
        var low = 0
        var high = sortedDays.size
        while (low < high) {
            val mid = (low + high) / 2
            if (sortedDays[mid].date < date) low = mid + 1 else high = mid
        }
        return low
    }

    /** Nombre de journées antérieures ou égales à [date]. */
    private fun indexAfter(date: LocalDate): Int {
        var low = 0
        var high = sortedDays.size
        while (low < high) {
            val mid = (low + high) / 2
            if (sortedDays[mid].date <= date) low = mid + 1 else high = mid
        }
        return low
    }

    /** Total des 7 derniers jours (aujourd'hui inclus). */
    val weekTotal: Long get() = totalBetween(today.minusDays(6), today)

    /** Total des 7 jours précédents, pour comparer deux semaines complètes. */
    val previousWeekTotal: Long get() = totalBetween(today.minusDays(13), today.minusDays(7))

    /**
     * Écart en pourcentage avec la semaine précédente. Null si la semaine
     * précédente est vide : on n'affiche pas de progression inventée.
     */
    val weekDeltaPercent: Int?
        get() {
            val previous = previousWeekTotal
            if (previous <= 0L) return null
            return ((weekTotal - previous) * 100.0 / previous).toInt()
        }

    /** Jours de la semaine précédente où une mesure existe. */
    val previousWeekDays: Int
        get() = days.count { !it.date.isBefore(today.minusDays(13)) && !it.date.isAfter(today.minusDays(7)) }

    /** Journées complètes (tout sauf aujourd'hui) : base de la moyenne. */
    val completeDays: List<DaySteps> get() = days.filter { it.date.isBefore(today) }

    /**
     * Moyenne quotidienne calculée sur les journées complètes mesurées.
     * S'il n'existe aucune journée complète, on retombe sur la journée en cours.
     */
    val averageSteps: Double
        get() {
            val base = completeDays.ifEmpty { listOfNotNull(todayRecord) }
            if (base.isEmpty()) return 0.0
            return base.sumOf { it.steps }.toDouble() / base.size
        }

    val bestDay: DaySteps?
        get() = days.maxWithOrNull(compareBy<DaySteps> { it.steps }.thenBy { it.date })

    val totalSteps: Long get() = prefixSums.last()

    val daysTracked: Int get() = days.size

    val goalReachedDays: Int get() = days.count { it.goalReached }

    /** Série de jours consécutifs avec au moins un pas, terminée aujourd'hui ou hier. */
    fun currentStreak(): Int {
        var cursor = if (byDate[today]?.let { it.steps > 0 } == true) today else today.minusDays(1)
        var streak = 0
        while (true) {
            val record = byDate[cursor] ?: break
            if (record.steps <= 0) break
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun bestStreak(): Int {
        val active = days.filter { it.steps > 0 }.map { it.date }.sorted()
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (date in active) {
            run = if (previous != null && previous.plusDays(1) == date) run + 1 else 1
            if (run > best) best = run
            previous = date
        }
        return best
    }

    /** Meilleure somme glissante de 7 jours consécutifs. */
    fun bestWeek(): Long {
        if (sortedDays.isEmpty()) return 0L
        var best = 0L
        for (record in sortedDays) {
            val sum = totalBetween(record.date.minusDays(6), record.date)
            if (sum > best) best = sum
        }
        return best
    }

    /** Journées consécutives avec objectif atteint, terminée aujourd'hui ou hier. */
    fun currentGoalStreak(): Int {
        var cursor = if (byDate[today]?.goalReached == true) today else today.minusDays(1)
        var streak = 0
        while (true) {
            val record = byDate[cursor] ?: break
            if (!record.goalReached) break
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /**
     * Jours écoulés depuis la dernière journée où l'objectif a été atteint.
     * `null` si l'objectif n'a jamais été atteint : l'application reste neutre
     * et n'affiche alors aucun compteur.
     */
    fun daysSinceLastGoalReached(): Int? {
        val last = sortedDays.lastOrNull { it.goalReached } ?: return null
        return ChronoUnit.DAYS.between(last.date, today).toInt().coerceAtLeast(0)
    }

    /** Journées consécutives sans objectif atteint, en terminant aujourd'hui. */
    fun consecutiveDaysWithoutGoal(): Int {
        var cursor = today
        var count = 0
        while (true) {
            val record = byDate[cursor]
            if (record == null || record.goalReached) break
            count++
            cursor = cursor.minusDays(1)
            if (count > sortedDays.size + 1) break
        }
        return count
    }

    companion object {
        fun empty(today: LocalDate) = HistoryStats(emptyList(), today)
    }
}

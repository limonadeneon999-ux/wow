package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * Analyses dérivées uniquement de journées réellement mesurées. Aucune valeur
 * n'est extrapolée : une journée absente reste absente.
 */
object Insights {

    /** Salutation adaptée à l'heure locale (0–23). */
    fun greeting(hour: Int): String = when (hour.coerceIn(0, 23)) {
        in 5..11 -> "Bonjour"
        in 12..17 -> "Bon après-midi"
        in 18..22 -> "Bonsoir"
        else -> "Bonne nuit"
    }

    /** Écart en pourcentage. Null quand la référence est vide : rien à comparer. */
    fun trendPercent(current: Long, previous: Long): Int? =
        if (previous <= 0L) null else ((current - previous) * 100.0 / previous).toInt()

    /** Une case de la grille de constance. [level] va de 0 (rien) à 4. */
    data class ConstancyDay(
        val date: LocalDate,
        val steps: Long,
        val level: Int,
        val hasData: Boolean,
    )

    fun level(steps: Long, goal: Int): Int {
        if (steps <= 0L) return 0
        if (goal <= 0) return 1
        val ratio = steps.toDouble() / goal
        return when {
            ratio < 0.25 -> 1
            ratio < 0.5 -> 2
            ratio < 0.8 -> 3
            else -> 4
        }
    }

    /**
     * Grille de constance : [weeks] colonnes de 7 jours (lundi → dimanche),
     * la dernière colonne contenant [today]. Les jours à venir sont omis.
     */
    fun constancy(
        days: List<DaySteps>,
        today: LocalDate,
        weeks: Int = 12,
    ): List<List<ConstancyDay>> {
        if (weeks <= 0) return emptyList()
        val byDate = days.associateBy { it.date }
        val endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val start = endOfWeek
            .minusWeeks(weeks.toLong() - 1)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0 until weeks).map { column ->
            val columnStart = start.plusWeeks(column.toLong())
            (0 until 7).mapNotNull { row ->
                val date = columnStart.plusDays(row.toLong())
                if (date.isAfter(today)) {
                    null
                } else {
                    val record = byDate[date]
                    ConstancyDay(
                        date = date,
                        steps = record?.steps ?: 0L,
                        level = if (record == null) 0 else level(record.steps, record.goal),
                        hasData = record != null,
                    )
                }
            }
        }
    }

    /** Nombre de jours mesurés dans la grille (dénominateur de l'assiduité). */
    fun trackedIn(grid: List<List<ConstancyDay>>): Int =
        grid.sumOf { column -> column.count { it.hasData } }

    /** Jours de la grille où l'objectif est atteint. */
    fun goalsIn(grid: List<List<ConstancyDay>>): Int =
        grid.sumOf { column -> column.count { it.hasData && it.level == 4 } }

    /** Journée typique : médiane des journées mesurées. Null si rien n'est mesuré. */
    fun medianSteps(days: List<DaySteps>): Long? {
        if (days.isEmpty()) return null
        val values = days.map { it.steps }.sorted()
        val middle = values.size / 2
        return if (values.size % 2 == 1) {
            values[middle]
        } else {
            (values[middle - 1] + values[middle]) / 2
        }
    }

    /** Moyenne d'une journée de la semaine, calculée seulement sur les jours mesurés. */
    data class WeekdayStat(
        val dayOfWeek: DayOfWeek,
        val averageSteps: Long,
        val measuredDays: Int,
        val isToday: Boolean,
    ) {
        val hasData: Boolean get() = measuredDays > 0
    }

    /** Profil de la semaine, du lundi au dimanche. Aucune moyenne inventée. */
    fun weekdayProfile(days: List<DaySteps>, today: LocalDate): List<WeekdayStat> =
        DayOfWeek.entries.map { dayOfWeek ->
            val matching = days.filter { it.date.dayOfWeek == dayOfWeek }
            WeekdayStat(
                dayOfWeek = dayOfWeek,
                averageSteps = if (matching.isEmpty()) 0L else matching.sumOf { it.steps } / matching.size,
                measuredDays = matching.size,
                isToday = dayOfWeek == today.dayOfWeek,
            )
        }

    /** Pas restants avant l'objectif (0 si atteint ou dépassé). */
    fun remainingToGoal(steps: Long, goal: Int): Long =
        if (goal <= 0) 0L else (goal.toLong() - steps).coerceAtLeast(0L)

    /** Pourcentage de l'objectif, non plafonné : 130 % reste 130 %. */
    fun goalPercent(steps: Long, goal: Int): Int =
        if (goal <= 0) 0 else ((steps * 100.0) / goal).toInt()

    /** Résumé d'un mois, calculé sur les journées mesurées de ce mois. */
    data class MonthSummary(
        val trackedDays: Int,
        val totalSteps: Long,
        val averageSteps: Long,
        val bestDay: DaySteps?,
        val goalDays: Int,
    )

    fun monthSummary(stats: HistoryStats, month: YearMonth): MonthSummary {
        val inMonth = stats.days.filter { YearMonth.from(it.date) == month }
        return MonthSummary(
            trackedDays = inMonth.size,
            totalSteps = inMonth.sumOf { it.steps },
            averageSteps = if (inMonth.isEmpty()) 0L else inMonth.sumOf { it.steps } / inMonth.size,
            bestDay = inMonth.maxWithOrNull(compareBy<DaySteps> { it.steps }.thenBy { it.date }),
            goalDays = inMonth.count { it.goalReached },
        )
    }
}

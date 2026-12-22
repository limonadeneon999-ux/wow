package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToLong

/**
 * Analyses dérivées uniquement de journées réellement mesurées. Aucune valeur
 * n'est extrapolée : une journée absente reste absente.
 */
object Insights {
    /** Salutation adaptée à l'heure locale (0–23). */
    fun greeting(hour: Int): String =
        when (hour.coerceIn(0, 23)) {
            in 5..11 -> "Bonjour"
            in 12..17 -> "Bon après-midi"
            in 18..22 -> "Bonsoir"
            else -> "Bonne nuit"
        }

    /** Écart en pourcentage. Null quand la référence est vide : rien à comparer. */
    fun trendPercent(
        current: Long,
        previous: Long,
    ): Int? = if (previous <= 0L) null else ((current - previous) * 100.0 / previous).toInt()

    /** Une case de la grille de constance. [level] va de 0 (rien) à 4. */
    data class ConstancyDay(
        val date: LocalDate,
        val steps: Long,
        val level: Int,
        val hasData: Boolean,
    )

    fun level(
        steps: Long,
        goal: Int,
    ): Int {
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
        val start =
            endOfWeek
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
    fun trackedIn(grid: List<List<ConstancyDay>>): Int = grid.sumOf { column -> column.count { it.hasData } }

    /** Jours de la grille où l'objectif est atteint. */
    fun goalsIn(grid: List<List<ConstancyDay>>): Int = grid.sumOf { column -> column.count { it.hasData && it.level == 4 } }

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
    fun weekdayProfile(
        days: List<DaySteps>,
        today: LocalDate,
    ): List<WeekdayStat> =
        DayOfWeek.entries.map { dayOfWeek ->
            val matching = days.filter { it.date.dayOfWeek == dayOfWeek }
            WeekdayStat(
                dayOfWeek = dayOfWeek,
                averageSteps = if (matching.isEmpty()) 0L else matching.sumOf { it.steps } / matching.size,
                measuredDays = matching.size,
                isToday = dayOfWeek == today.dayOfWeek,
            )
        }

    /** Écart d'un jour de la semaine par rapport à la moyenne générale, en %. */
    data class WeekdayDelta(val dayOfWeek: DayOfWeek, val percent: Int)

    /**
     * Écarts par jour de la semaine sur les [weeks] dernières semaines. Seuls les
     * jours réellement mesurés comptent ; un jour sans mesure est omis.
     */
    fun weekdayDeltas(
        days: List<DaySteps>,
        today: LocalDate,
        weeks: Int = 8,
    ): List<WeekdayDelta> {
        val from = today.minusWeeks(weeks.toLong()).plusDays(1)
        val window = days.filter { it.date in from..today && it.steps > 0L }
        if (window.isEmpty()) return emptyList()
        val overall = window.sumOf { it.steps }.toDouble() / window.size
        if (overall <= 0.0) return emptyList()
        return DayOfWeek.entries.mapNotNull { dayOfWeek ->
            val matching = window.filter { it.date.dayOfWeek == dayOfWeek }
            if (matching.isEmpty()) return@mapNotNull null
            val average = matching.sumOf { it.steps }.toDouble() / matching.size
            WeekdayDelta(dayOfWeek, ((average - overall) / overall * 100).toInt())
        }
    }

    /** Moyenne mobile sur sept jours se terminant à [date], jours mesurés seulement. */
    fun movingAverage7(
        days: List<DaySteps>,
        date: LocalDate,
    ): Long? {
        val window = days.filter { it.date in date.minusDays(6)..date && it.steps > 0L }
        if (window.isEmpty()) return null
        return window.sumOf { it.steps } / window.size
    }

    /** Tendance entre les sept jours précédents et les sept derniers, en %. */
    fun trend7(
        days: List<DaySteps>,
        today: LocalDate,
    ): Int? {
        val current = movingAverage7(days, today) ?: return null
        val previous = movingAverage7(days, today.minusDays(7)) ?: return null
        return trendPercent(current, previous)
    }

    /** Médiane mobile sur sept jours se terminant à [date]. */
    fun rollingMedian7(
        days: List<DaySteps>,
        date: LocalDate,
    ): Long? {
        val window = days.filter { it.date in date.minusDays(6)..date && it.steps > 0L }
        if (window.isEmpty()) return null
        val sorted = window.map { it.steps }.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            (sorted[middle - 1] + sorted[middle]) / 2
        }
    }

    /** Meilleur mois mesuré, en total de pas. */
    fun bestMonthMonth(stats: HistoryStats): YearMonth? =
        stats.days
            .filter { it.steps > 0L }
            .groupBy { YearMonth.from(it.date) }
            .maxByOrNull { (_, values) -> values.sumOf { it.steps } }
            ?.key

    /** Trimestre le plus actif, avec son premier mois. */
    data class QuarterTotal(val firstMonth: YearMonth, val totalSteps: Long)

    fun bestQuarter(days: List<DaySteps>): QuarterTotal? =
        days.filter { it.steps > 0L }
            .groupBy { (it.date.year to (it.date.monthValue - 1) / 3) }
            .map { (key, values) ->
                QuarterTotal(
                    firstMonth = YearMonth.of(key.first, key.second * 3 + 1),
                    totalSteps = values.sumOf { it.steps },
                )
            }
            .maxByOrNull { it.totalSteps }

    /** Comparaison avec le même mois de l'année précédente, en %. */
    fun yearOverYear(
        stats: HistoryStats,
        month: YearMonth,
    ): Int? {
        val current = monthSummary(stats, month).totalSteps
        val previous = monthSummary(stats, month.minusYears(1)).totalSteps
        return trendPercent(current, previous)
    }

    /** Jour de la semaine le moins actif, calculé sur les jours mesurés. */
    fun leastActiveWeekday(
        days: List<DaySteps>,
        today: LocalDate,
    ): WeekdayStat? =
        weekdayProfile(days, today)
            .filter { it.hasData }
            .minByOrNull { it.averageSteps }

    /** Part des jours mesurés qui atteignent l'objectif, sur [lastDays] jours. */
    fun goalHitRate(
        days: List<DaySteps>,
        today: LocalDate,
        goal: Int,
        lastDays: Int = 30,
    ): Int {
        if (goal <= 0) return 0
        val from = today.minusDays(lastDays.toLong() - 1)
        val window = days.filter { it.date in from..today && it.steps > 0L }
        if (window.isEmpty()) return 0
        return ((window.count { it.steps >= goal } * 100.0) / window.size).toInt()
    }

    /**
     * Jours mesurés consécutifs, en terminant par aujourd'hui ou hier, sous
     * l'objectif. Ton neutre : c'est une observation, pas un reproche.
     */
    fun daysBelowGoalStreak(
        days: List<DaySteps>,
        today: LocalDate,
        goal: Int,
    ): Int {
        if (goal <= 0) return 0
        val measured = days.filter { it.steps > 0L }.associateBy { it.date }
        var cursor = today
        if (measured[cursor] == null) cursor = today.minusDays(1)
        var streak = 0
        while (true) {
            val day = measured[cursor] ?: break
            if (day.steps >= goal) break
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /** Plus longue série de journées consécutives où l'objectif a été atteint. */
    fun bestGoalStreak(
        days: List<DaySteps>,
        goal: Int,
    ): Int {
        if (goal <= 0) return 0
        val sorted = days.filter { it.steps > 0L }.sortedBy { it.date }
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in sorted) {
            val reached = day.steps >= goal
            val contiguous = previous != null && previous!!.plusDays(1) == day.date
            run =
                when {
                    !reached -> 0
                    contiguous -> run + 1
                    else -> 1
                }
            if (run > best) best = run
            previous = day.date
        }
        return best
    }

    /** Nombre de records personnels battus par mois, calculé chronologiquement. */
    fun recordsByMonth(days: List<DaySteps>): Map<YearMonth, Int> {
        var best = 0L
        val counts = LinkedHashMap<YearMonth, Int>()
        for (day in days.filter { it.steps > 0L }.sortedBy { it.date }) {
            if (day.steps > best) {
                if (best > 0L) {
                    val key = YearMonth.from(day.date)
                    counts[key] = (counts[key] ?: 0) + 1
                }
                best = day.steps
            }
        }
        return counts
    }

    /** Pas restants avant l'objectif (0 si atteint ou dépassé). */
    fun remainingToGoal(
        steps: Long,
        goal: Int,
    ): Long = if (goal <= 0) 0L else (goal.toLong() - steps).coerceAtLeast(0L)

    /** Pourcentage de l'objectif, non plafonné : 130 % reste 130 %. */
    fun goalPercent(
        steps: Long,
        goal: Int,
    ): Int = if (goal <= 0) 0 else ((steps * 100.0) / goal).toInt()

    /**
     * Journées du mois qui étaient un record absolu au moment où elles ont été
     * mesurées (comparaison aux seules journées antérieures).
     */
    fun newRecordsIn(
        days: List<DaySteps>,
        month: YearMonth,
    ): Int {
        val ordered = days.sortedBy { it.date }
        var best = -1L
        var count = 0
        for (day in ordered) {
            if (day.steps <= 0L) continue
            if (day.steps > best) {
                best = day.steps
                if (YearMonth.from(day.date) == month) count++
            }
        }
        return count
    }

    /** Pas cumulés depuis le lundi de la semaine en cours (bornes ISO). */
    fun weeklyProgress(
        days: List<DaySteps>,
        today: LocalDate,
    ): Long {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return days
            .filter { !it.date.isBefore(monday) && !it.date.isAfter(today) }
            .sumOf { it.steps }
    }

    /** Progression vers l'objectif hebdomadaire, non plafonnée. */
    fun weeklyPercent(
        steps: Long,
        weeklyGoal: Int,
    ): Int = if (weeklyGoal <= 0) 0 else ((steps * 100.0) / weeklyGoal).toInt()

    /** Phrase de synthèse sur les sept derniers jours, sans valeur inventée. */
    fun weekSummary(
        days: List<DaySteps>,
        today: LocalDate,
    ): String? {
        val window = days.filter { !it.date.isBefore(today.minusDays(6)) && !it.date.isAfter(today) }
        if (window.isEmpty()) return null
        val total = window.sumOf { it.steps }
        val average = total / window.size
        val best = window.maxByOrNull { it.steps } ?: return null
        val active = window.count { it.steps > 0L }
        val plural = if (active > 1) "s" else ""
        return buildString {
            append(active).append(" jour").append(plural)
            append(" mesuré").append(plural)
            append(", ").append(Fr.number(total)).append(" pas au total, ")
            append(Fr.number(average)).append(" par jour en moyenne.")
            if (best.steps > 0L) {
                append(" Meilleure journée : ").append(Fr.shortDate(best.date))
                append(" avec ").append(Fr.number(best.steps)).append(" pas.")
            }
        }
    }

    /** Meilleure semaine glissante de sept jours, avec ses bornes. */
    fun bestWeekRange(
        days: List<DaySteps>,
        count: Int = 7,
    ): ClosedRange<LocalDate>? {
        if (days.isEmpty() || count <= 0) return null
        val byDate = days.associate { it.date to it.steps }
        val first = days.minOf { it.date }
        val last = days.maxOf { it.date }
        var bestTotal = -1L
        var bestStart = first
        var cursor = first
        while (!cursor.isAfter(last)) {
            var total = 0L
            for (offset in 0 until count) {
                total += byDate[cursor.plusDays(offset.toLong())] ?: 0L
            }
            if (total > bestTotal) {
                bestTotal = total
                bestStart = cursor
            }
            cursor = cursor.plusDays(1)
        }
        if (bestTotal <= 0L) return null
        return bestStart..bestStart.plusDays(count.toLong() - 1)
    }

    /** Répartition des journées mesurées en quatre tranches d'objectif. */
    fun goalBands(
        days: List<DaySteps>,
        goal: Int,
    ): List<Int> {
        val bands = IntArray(4)
        if (goal <= 0) return bands.toList()
        days.filter { it.steps > 0L }.forEach { day ->
            val percent = goalPercent(day.steps, goal)
            when {
                percent < 25 -> bands[0]++
                percent < 50 -> bands[1]++
                percent < 100 -> bands[2]++
                else -> bands[3]++
            }
        }
        return bands.toList()
    }

    /** Projection du total du mois : nulle avant sept journées mesurées. */
    fun monthProjection(
        stats: HistoryStats,
        month: YearMonth,
        today: LocalDate,
    ): Long? {
        val days = stats.days.filter { YearMonth.from(it.date) == month && it.steps > 0L }
        if (days.size < 7) return null
        val average = days.sumOf { it.steps } / days.size
        val length = if (month == YearMonth.from(today)) today.dayOfMonth.toLong() else month.lengthOfMonth().toLong()
        return average * length
    }

    /** Jour de la semaine le plus actif, d'après les moyennes réelles. */
    fun mostActiveWeekday(
        days: List<DaySteps>,
        today: LocalDate,
    ): WeekdayStat? = weekdayProfile(days, today).filter { it.hasData }.maxByOrNull { it.averageSteps }

    /** Écart-type des journées mesurées, arrondi ; null sous deux mesures. */
    fun stepVariability(days: List<DaySteps>): Long? {
        val values = days.filter { it.steps > 0L }.map { it.steps.toDouble() }
        if (values.size < 2) return null
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / (values.size - 1)
        return kotlin.math.sqrt(variance).roundToLong()
    }

    /** Les [count] meilleures journées mesurées, de la plus haute à la plus basse. */
    fun topDays(
        days: List<DaySteps>,
        count: Int,
    ): List<DaySteps> {
        if (count <= 0) return emptyList()
        return days
            .filter { it.steps > 0L }
            .sortedWith(compareByDescending<DaySteps> { it.steps }.thenBy { it.date })
            .take(count)
    }

    /** Jours avec au moins un pas sur la fenêtre glissante terminée à [today]. */
    fun activeDays(
        days: List<DaySteps>,
        today: LocalDate,
        lastDays: Int,
    ): Int {
        if (lastDays <= 0) return 0
        val from = today.minusDays(lastDays.toLong() - 1)
        return days.count { it.steps > 0L && !it.date.isBefore(from) && !it.date.isAfter(today) }
    }

    /** Régularité en pourcentage sur la fenêtre (0 si la fenêtre est vide). */
    fun regularityPercent(
        days: List<DaySteps>,
        today: LocalDate,
        lastDays: Int,
    ): Int {
        if (lastDays <= 0) return 0
        return (activeDays(days, today, lastDays) * 100) / lastDays
    }

    /** Écart de total avec le mois précédent. Null si le mois précédent est vide. */
    fun monthOverMonth(
        stats: HistoryStats,
        month: YearMonth,
    ): Int? {
        val current = monthSummary(stats, month).totalSteps
        val previous = monthSummary(stats, month.minusMonths(1)).totalSteps
        if (previous <= 0L) return null
        return ((current - previous) * 100.0 / previous).toInt()
    }

    /** Ancienneté du suivi : nombre de jours entre la première et la dernière mesure. */
    fun daysSinceFirst(days: List<DaySteps>): Long? {
        if (days.isEmpty()) return null
        val first = days.minOf { it.date }
        val last = days.maxOf { it.date }
        return java.time.temporal.ChronoUnit.DAYS.between(first, last) + 1
    }

    /** Texte de partage du jour, construit uniquement avec des valeurs réelles. */
    fun dailySummaryText(
        date: LocalDate,
        steps: Long,
        goal: Int,
        distanceKm: Double,
        streak: Int,
    ): String {
        val header = "ORBIT — ${com.orbit.pedometer.domain.Fr.longDate(date)}"
        val body =
            if (goal > 0 && steps >= goal) {
                "${com.orbit.pedometer.domain.Fr.number(steps)} pas, objectif atteint " +
                    "(${goalPercent(steps, goal)} %)."
            } else {
                val remaining = remainingToGoal(steps, goal)
                "${com.orbit.pedometer.domain.Fr.number(steps)} pas sur " +
                    "${com.orbit.pedometer.domain.Fr.number(goal.toLong())}, " +
                    "encore ${com.orbit.pedometer.domain.Fr.number(remaining)}."
            }
        val distance = "Distance estimée : ${com.orbit.pedometer.domain.Fr.kilometers(distanceKm)}."
        val series =
            if (streak > 1) {
                "Série en cours : $streak jours."
            } else {
                "Aucune série en cours."
            }
        return listOf(header, body, distance, series, "Données locales, sans compte ni GPS.").joinToString("\n")
    }

    /** Résumé d'un mois, calculé sur les journées mesurées de ce mois. */
    data class MonthSummary(
        val trackedDays: Int,
        val totalSteps: Long,
        val averageSteps: Long,
        val bestDay: DaySteps?,
        val goalDays: Int,
    )

    fun monthSummary(
        stats: HistoryStats,
        month: YearMonth,
    ): MonthSummary {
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

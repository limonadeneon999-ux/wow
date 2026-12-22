package com.orbit.pedometer.domain

/**
 * Catalogue des réussites. Chaque réussite est calculée à partir de
 * l'historique réel : aucune n'est débloquée artificiellement.
 */
data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val current: Long,
    val target: Long,
    val unit: String,
    val unlocked: Boolean,
) {
    val progress: Float
        get() = if (target <= 0L) 0f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

object Achievements {
    const val FIRST_DAY = "first_day"
    const val FIRST_GOAL = "first_goal"
    const val GOAL_THREE_DAYS = "goal_three_days"
    const val STEPS_5K = "steps_5k"
    const val STEPS_10K = "steps_10k"
    const val STEPS_20K = "steps_20k"
    const val STREAK_7 = "streak_7"
    const val BEST_DAY_BEATEN = "best_day_beaten"
    const val TOTAL_100K = "total_100k"
    const val WEEK_50K = "week_50k"
    const val DAYS_30 = "days_30"
    const val EARLY_BIRD = "early_start"

    /**
     * Répartition mensuelle des réussites débloquées, dans le fuseau de
     * l'utilisateur. Sert au récapitulatif « réussites par mois ».
     */
    fun byMonth(
        unlockedEpochDays: List<Long>,
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    ): Map<java.time.YearMonth, Int> {
        return unlockedEpochDays
            .map { epochDay -> java.time.YearMonth.from(java.time.LocalDate.ofEpochDay(epochDay)) }
            .groupingBy { month -> month }
            .eachCount()
            .toSortedMap()
    }

    fun evaluate(stats: HistoryStats): List<Achievement> {
        val bestDay = stats.bestDay?.steps ?: 0L
        val week = stats.bestWeek()
        val activeDays = stats.days.count { it.steps > 0 }
        val goalsReached = stats.goalReachedDays
        val firstSteps = stats.days.filter { it.steps > 0 }.minByOrNull { it.date }?.steps ?: 0L
        val hasRealSteps = stats.days.any { it.steps > 0 }
        val distinctBestDays = stats.days.count { it.steps > 0 && it.steps == bestDay }

        return listOf(
            Achievement(
                id = FIRST_DAY,
                title = "Premier pas enregistré",
                description = "Une première journée avec de vrais pas mesurés.",
                current = if (hasRealSteps) 1L else 0L,
                target = 1L,
                unit = "jour",
                unlocked = hasRealSteps,
            ),
            Achievement(
                id = FIRST_GOAL,
                title = "Premier objectif atteint",
                description = "Votre objectif quotidien complété pour la première fois.",
                current = goalsReached.toLong().coerceAtMost(1L),
                target = 1L,
                unit = "objectif",
                unlocked = goalsReached >= 1,
            ),
            Achievement(
                id = GOAL_THREE_DAYS,
                title = "Trois objectifs",
                description = "L'objectif quotidien atteint trois jours différents.",
                current = goalsReached.toLong(),
                target = 3L,
                unit = "jours",
                unlocked = goalsReached >= 3,
            ),
            Achievement(
                id = STEPS_5K,
                title = "5 000 pas",
                description = "Une journée à 5 000 pas ou plus.",
                current = bestDay.coerceAtMost(5_000L),
                target = 5_000L,
                unit = "pas",
                unlocked = bestDay >= 5_000L,
            ),
            Achievement(
                id = STEPS_10K,
                title = "10 000 pas",
                description = "Une journée à 10 000 pas ou plus.",
                current = bestDay.coerceAtMost(10_000L),
                target = 10_000L,
                unit = "pas",
                unlocked = bestDay >= 10_000L,
            ),
            Achievement(
                id = STEPS_20K,
                title = "20 000 pas",
                description = "Une journée à 20 000 pas ou plus.",
                current = bestDay.coerceAtMost(20_000L),
                target = 20_000L,
                unit = "pas",
                unlocked = bestDay >= 20_000L,
            ),
            Achievement(
                id = STREAK_7,
                title = "Semaine active",
                description = "Sept jours consécutifs avec au moins un pas.",
                current = stats.bestStreak().toLong(),
                target = 7L,
                unit = "jours",
                unlocked = stats.bestStreak() >= 7,
            ),
            Achievement(
                id = BEST_DAY_BEATEN,
                title = "Record personnel",
                description = "Battre votre meilleure journée demande au moins deux journées mesurées.",
                current = distinctBestDays.toLong(),
                target = 2L,
                unit = "jours",
                unlocked = distinctBestDays >= 2 && stats.daysTracked >= 2,
            ),
            Achievement(
                id = TOTAL_100K,
                title = "100 000 pas cumulés",
                description = "La somme de tous vos pas enregistrés.",
                current = stats.totalSteps.coerceAtMost(100_000L),
                target = 100_000L,
                unit = "pas",
                unlocked = stats.totalSteps >= 100_000L,
            ),
            Achievement(
                id = WEEK_50K,
                title = "50 000 pas en sept jours",
                description = "Une semaine bien remplie, sur sept jours consécutifs.",
                current = week.coerceAtMost(50_000L),
                target = 50_000L,
                unit = "pas",
                unlocked = week >= 50_000L,
            ),
            Achievement(
                id = DAYS_30,
                title = "Trente jours suivis",
                description = "Un mois de données réelles conservées.",
                current = activeDays.toLong(),
                target = 30L,
                unit = "jours",
                unlocked = activeDays >= 30,
            ),
            Achievement(
                id = EARLY_BIRD,
                title = "Mise en orbite",
                description = "Un premier jour avec 1 000 pas ou plus.",
                current = firstSteps.coerceAtMost(1_000L),
                target = 1_000L,
                unit = "pas",
                unlocked = firstSteps >= 1_000L,
            ),
        )
    }

    /** Jalons de la journée en cours, affichés sur l'accueil. */
    val DAILY_MILESTONES = listOf(1_000L, 2_500L, 5_000L, 7_500L, 10_000L, 15_000L, 20_000L, 25_000L, 30_000L)

    fun nextMilestone(steps: Long): Long? = DAILY_MILESTONES.firstOrNull { it > steps }

    fun reachedMilestones(steps: Long): List<Long> = DAILY_MILESTONES.filter { it <= steps }
}

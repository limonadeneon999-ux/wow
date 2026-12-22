package com.orbit.pedometer.domain

import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.GeoPoint
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/** Fenêtre hebdomadaire du lundi au dimanche, pour le zoom de l'historique. */
object WeekWindow {
    fun start(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

    fun end(date: LocalDate): LocalDate = start(date).plusDays(6)

    fun contains(
        anchor: LocalDate,
        date: LocalDate,
    ): Boolean = !date.isBefore(start(anchor)) && !date.isAfter(end(anchor))

    fun days(anchor: LocalDate): List<LocalDate> = (0L..6L).map { start(anchor).plusDays(it) }
}

/** Comparaison neutre de deux journées réellement mesurées. */
data class DayComparison(val first: DaySteps?, val second: DaySteps?) {
    val bothMeasured: Boolean get() = first != null && second != null

    val stepsDelta: Long? get() = if (bothMeasured) first!!.steps - second!!.steps else null

    val percentChange: Int?
        get() {
            val base = second?.steps ?: return null
            val delta = stepsDelta ?: return null
            if (base <= 0L) return null
            return Math.round(delta * 100.0 / base).toInt()
        }

    /** Phrase neutre : jamais « mieux » ni « pire ». */
    fun sentence(): String =
        when {
            !bothMeasured -> "Deux journées mesurées sont nécessaires pour comparer."
            stepsDelta == 0L -> "Même nombre de pas sur les deux journées."
            else -> {
                val sign = if (stepsDelta!! > 0) "de plus" else "de moins"
                "Écart de ${Fr.number(kotlin.math.abs(stepsDelta!!))} pas $sign."
            }
        }
}

/** Palier symbolique des 10 000 pas, déclenché une seule fois par journée. */
object MilestoneBadge {
    const val TEN_THOUSAND = 10_000L

    fun crossed(
        previousSteps: Long,
        currentSteps: Long,
        milestone: Long = TEN_THOUSAND,
    ): Boolean = previousSteps < milestone && currentSteps >= milestone

    fun title(steps: Long): String =
        if (steps >= TEN_THOUSAND) {
            "Palier des ${Fr.number(TEN_THOUSAND)} pas atteint"
        } else {
            "Encore ${Fr.number(TEN_THOUSAND - steps)} pas avant le palier"
        }
}

/** Nombre de réussites débloquées par mois, à partir des dates réelles. */
object AchievementsByMonth {
    data class MonthCount(val month: YearMonth, val count: Int)

    fun distribution(
        unlockDates: Map<String, Long>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<MonthCount> =
        unlockDates.values
            .groupingBy { epochDay ->
                LocalDate.ofEpochDay(epochDay).let { date ->
                    YearMonth.from(date)
                }
            }
            .eachCount()
            .map { (month, count) -> MonthCount(month, count) }
            .sortedByDescending { it.month }

    fun best(monthCounts: List<MonthCount>): MonthCount? = monthCounts.maxWithOrNull(compareBy({ it.count }, { it.month }))
}

/** Descriptions TalkBack des graphiques : fait lisible, sans emoji ni chiffre isolé. */
object ChartA11y {
    fun week(
        points: List<com.orbit.pedometer.domain.DayPoint>,
        goal: Int,
    ): String {
        if (points.isEmpty()) return "Graphique des sept derniers jours : aucune donnée."
        val measured = points.filter { it.hasData }
        if (measured.isEmpty()) return "Graphique des sept derniers jours : aucune donnée."
        val best = measured.maxByOrNull { it.steps }
        val total = measured.sumOf { it.steps }
        val average = total / measured.size
        val reached = points.count { it.hasData && goal > 0 && it.steps >= goal }
        return "Sept derniers jours : ${measured.size} jour(s) mesuré(s), " +
            "${Fr.number(total)} pas en tout, moyenne ${Fr.number(average)} pas par jour, " +
            "$reached jour(s) à l'objectif. Meilleure journée : ${Fr.longDate(best!!.date)} " +
            "avec ${Fr.number(best.steps)} pas."
    }

    fun area(points: List<com.orbit.pedometer.domain.DayPoint>): String {
        if (points.isEmpty()) return "Courbe de progression : aucune donnée."
        val first = points.first().steps
        val last = points.last().steps
        val direction =
            when {
                last > first -> "en hausse"
                last < first -> "en baisse"
                else -> "stable"
            }
        return "Courbe de progression sur ${points.size} jour(s), $direction, " +
            "de ${Fr.number(first)} à ${Fr.number(last)} pas."
    }

    fun donut(
        segments: List<Pair<String, Float>>,
        centerLabel: String,
    ): String {
        if (segments.isEmpty()) return "Répartition : aucune donnée."
        val total = segments.sumOf { it.second.toDouble() }
        if (total <= 0.0) return "Répartition : aucune donnée."
        val parts =
            segments.joinToString(", ") { (label, value) ->
                val percent = (value * 100.0 / total).roundToInt()
                "$label $percent pour cent"
            }
        return "Répartition $centerLabel : $parts."
    }

    fun heatmap(
        daysTracked: Int,
        goalsReached: Int,
    ): String =
        "Constellation des douze dernières semaines : $daysTracked jour(s) mesuré(s), " +
            "$goalsReached jour(s) à l'objectif."

    fun calendar(
        month: YearMonth,
        measuredDays: Int,
        goalsReached: Int,
    ): String =
        "Calendrier de ${Fr.monthName(month.monthValue)} ${month.year} : " +
            "$measuredDays jour(s) mesuré(s), $goalsReached à l'objectif."
}

/**
 * Détection de marche à partir de la seule cadence : aucune activité n'est
 * déduite sans mouvement réel, et la pause suit le silence du capteur.
 */
object AutoWalk {
    const val START_CADENCE_SPM = 90.0
    const val START_MOVING_MILLIS = 45_000L
    const val PAUSE_AFTER_SILENCE_MILLIS = 40_000L
    const val RESUME_CADENCE_SPM = 70.0
    const val RESUME_SILENCE_MAX_MILLIS = 120_000L

    fun shouldStart(
        cadenceSpm: Double,
        movingForMillis: Long,
    ): Boolean = cadenceSpm >= START_CADENCE_SPM && movingForMillis >= START_MOVING_MILLIS

    fun shouldPause(millisSinceLastStep: Long): Boolean = millisSinceLastStep >= PAUSE_AFTER_SILENCE_MILLIS

    fun shouldResume(
        cadenceSpm: Double,
        millisSinceLastStep: Long,
    ): Boolean = cadenceSpm >= RESUME_CADENCE_SPM && millisSinceLastStep <= RESUME_SILENCE_MAX_MILLIS
}

/** Cadence réelle d'une marche : pas par minute, 0 si la durée est inconnue. */
object WalkCadence {
    private const val MIN_DURATION_MILLIS = 10_000L

    fun spm(
        steps: Long,
        durationMillis: Long,
    ): Int =
        if (durationMillis < MIN_DURATION_MILLIS) {
            0
        } else {
            (steps.toDouble() / (durationMillis / 60_000.0)).roundToInt()
        }

    fun label(
        steps: Long,
        durationMillis: Long,
    ): String {
        val value = spm(steps, durationMillis)
        return if (value <= 0) "Cadence indisponible" else "$value pas/min"
    }
}

/** Alerte de marche très longue : optionnelle, une seule fois par session. */
object LongWalkAlert {
    const val DEFAULT_MINUTES = 120

    fun shouldAlert(
        durationMillis: Long,
        alreadyAlerted: Boolean,
        enabled: Boolean,
        thresholdMinutes: Int = DEFAULT_MINUTES,
    ): Boolean = enabled && !alreadyAlerted && durationMillis >= thresholdMinutes.coerceAtLeast(15) * 60_000L

    fun message(minutes: Long): String = "Marche de ${Fr.number(minutes)} minutes. Pensez à vous hydrater et à rentrer quand vous voulez."
}

/**
 * Fréquence GPS pendant une marche. Le mode économie espace les relevés : le
 * tracé reste lisible, la batterie respire, et rien n'est inventé entre deux
 * points (le tracé est simplement plus anguleux).
 */
object GpsSampling {
    const val NORMAL_INTERVAL_MILLIS = 1_000L
    const val ECONOMY_INTERVAL_MILLIS = 6_000L
    const val NORMAL_MIN_DISTANCE_METERS = 1f
    const val ECONOMY_MIN_DISTANCE_METERS = 6f

    fun intervalMillis(economy: Boolean): Long = if (economy) ECONOMY_INTERVAL_MILLIS else NORMAL_INTERVAL_MILLIS

    fun minDistanceMeters(economy: Boolean): Float = if (economy) ECONOMY_MIN_DISTANCE_METERS else NORMAL_MIN_DISTANCE_METERS

    /** Le mode économie s'active au-delà d'une heure de marche ou sur batterie faible. */
    fun useEconomyMode(
        elapsedMillis: Long,
        batteryPercent: Int?,
    ): Boolean = elapsedMillis >= 60 * 60_000L || (batteryPercent != null && batteryPercent <= 15)
}

/** Vérification croisée compteur / détecteur, sans jamais additionner les deux. */
object SensorReconciliation {
    private const val TOLERANCE_PERCENT = 15

    fun divergencePercent(
        counterDelta: Long,
        detectorDelta: Long,
    ): Int? {
        if (counterDelta <= 0L || detectorDelta <= 0L) return null
        val difference = kotlin.math.abs(counterDelta - detectorDelta)
        return ((difference * 100.0) / counterDelta).roundToInt()
    }

    fun note(
        counterDelta: Long,
        detectorDelta: Long,
    ): String? {
        val divergence = divergencePercent(counterDelta, detectorDelta) ?: return null
        if (divergence <= TOLERANCE_PERCENT) return null
        return "Écart de $divergence % entre le compteur et le détecteur ; " +
            "le compteur matériel reste la référence."
    }
}

/** Escalade des refus de permission : expliquer, puis proposer les réglages. */
object PermissionEscalation {
    const val DENIALS_BEFORE_SETTINGS = 2

    enum class Action { ASK, EXPLAIN, OPEN_SETTINGS }

    fun action(denials: Int): Action =
        when {
            denials <= 0 -> Action.ASK
            denials < DENIALS_BEFORE_SETTINGS -> Action.EXPLAIN
            else -> Action.OPEN_SETTINGS
        }

    fun message(action: Action): String =
        when (action) {
            Action.ASK -> "ORBIT a besoin de la reconnaissance d'activité pour compter vos pas."
            Action.EXPLAIN ->
                "Sans cette permission, aucun pas ne peut être compté. " +
                    "Vous pouvez l'accorder maintenant ou plus tard."
            Action.OPEN_SETTINGS ->
                "La permission a été refusée. Autorisez « Activité physique » " +
                    "dans les réglages Android pour qu'ORBIT compte vos pas."
        }
}

/** Bannière « nouvelle version » hors ligne, fermable et sans réseau. */
object VersionGate {
    fun isNewer(
        current: String?,
        lastSeen: String?,
    ): Boolean {
        val currentVersion = SemanticVersion.parse(current) ?: return false
        if (lastSeen.isNullOrBlank()) return false
        val seen = SemanticVersion.parse(lastSeen) ?: return true
        return currentVersion > seen
    }

    fun banner(current: String): String = "ORBIT $current est installée. Les nouveautés sont dans les notes de version."
}

/** Aperçu statique du tracé dans une carte : points normalisés dans une boîte. */
object WalkMiniMap {
    data class Point(val x: Float, val y: Float)

    fun path(
        route: List<GeoPoint>,
        padding: Float = 0.08f,
    ): List<Point> {
        if (route.size < 2) return emptyList()
        val minLat = route.minOf { it.latitude }
        val maxLat = route.maxOf { it.latitude }
        val minLon = route.minOf { it.longitude }
        val maxLon = route.maxOf { it.longitude }
        val spanLat = (maxLat - minLat).takeIf { it > 0.0 } ?: 1.0
        val spanLon = (maxLon - minLon).takeIf { it > 0.0 } ?: 1.0
        val usable = 1f - 2f * padding
        return route.map { point ->
            val x = padding + usable * ((point.longitude - minLon) / spanLon).toFloat()
            // L'axe vertical est inversé : le nord doit être en haut de l'écran.
            val y = padding + usable * (1f - ((point.latitude - minLat) / spanLat).toFloat())
            Point(x, y)
        }
    }
}

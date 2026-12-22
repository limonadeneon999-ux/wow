package com.orbit.pedometer.data.export

import com.orbit.pedometer.domain.model.DaySteps
import java.time.LocalDate

/**
 * Format JSON d'échange : lisible, versionné, sans dépendance externe.
 * Les champs inconnus sont ignorés, les champs manquants prennent une valeur
 * neutre — jamais une valeur inventée qui ressemblerait à une mesure.
 */
object JsonCodec {
    const val FORMAT = "orbit.pas"
    const val VERSION = 1

    /**
     * Écriture manuelle : l'implémentation `org.json` fournie par le SDK ne
     * sérialise pas de façon fiable hors appareil, et ce format est trivial.
     */
    fun encode(days: List<DaySteps>): String {
        val builder = StringBuilder()
        builder.append("{\"format\":\"").append(FORMAT).append("\",\"version\":").append(VERSION)
        builder.append(",\"journees\":[")
        days.sortedBy { it.date }.forEachIndexed { index, day ->
            if (index > 0) builder.append(',')
            builder.append("{\"date\":\"").append(day.date).append("\"")
                .append(",\"pas\":").append(day.steps)
                .append(",\"objectif\":").append(day.goal)
                .append(",\"minutesActives\":").append(day.activeMinutes)
                .append(",\"estimation\":").append(day.approximate)
                .append('}')
        }
        builder.append("]}")
        return builder.toString()
    }

    data class Result(val days: List<DaySteps>, val rejected: Int)

    /**
     * Lecture par expressions régulières : le format est produit et consommé
     * par ORBIT uniquement, il est volontairement minimal et sans ambiguïté.
     * Tout ce qui ne correspond pas est compté comme rejeté, jamais deviné.
     */
    fun decode(content: String): Result {
        val format =
            Regex("\"format\"\\s*:\\s*\"([^\"]+)\"").find(content)
                ?.groupValues?.get(1)
        if (format != FORMAT) return Result(emptyList(), 1)
        val arrayText =
            Regex("\"journees\"\\s*:\\s*\\[(.*)]", RegexOption.DOT_MATCHES_ALL)
                .find(content)?.groupValues?.get(1) ?: return Result(emptyList(), 1)

        val days = ArrayList<DaySteps>()
        var rejected = 0
        OBJECT.findAll(arrayText).forEach { match ->
            val item = match.value
            val date =
                stringField(item, "date")
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val steps = numberField(item, "pas")?.takeIf { it >= 0L }
            if (date == null || steps == null) {
                rejected++
                return@forEach
            }
            days +=
                DaySteps(
                    date = date,
                    steps = steps,
                    goal = numberField(item, "objectif")?.toInt()?.coerceAtLeast(0) ?: 0,
                    activeMillis = (numberField(item, "minutesActives") ?: 0L).coerceAtLeast(0L) * 60_000L,
                    approximate = boolField(item, "estimation"),
                )
        }
        return Result(days, rejected)
    }

    private val OBJECT = Regex("\\{[^{}]*}")
    private val FLAG = Regex("\"(\\w+)\"\\s*:\\s*true")

    private fun stringField(
        item: String,
        key: String,
    ): String? = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(item)?.groupValues?.get(1)

    private fun numberField(
        item: String,
        key: String,
    ): Long? = Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(item)?.groupValues?.get(1)?.toLongOrNull()

    private fun boolField(
        item: String,
        key: String,
    ): Boolean = FLAG.findAll(item).any { it.groupValues[1] == key }

    fun suggestedName(date: LocalDate): String = "orbit-pas-$date.json"
}

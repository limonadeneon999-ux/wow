package com.orbit.pedometer.data.export

import com.orbit.pedometer.domain.model.DaySteps
import java.time.LocalDate

/**
 * Relit un fichier produit par [CsvExporter]. Tolérant sur les espaces et le
 * séparateur décimal, strict sur le sens : une ligne illisible est signalée,
 * jamais remplacée par une valeur inventée.
 */
object CsvImporter {

    data class Result(val days: List<DaySteps>, val rejected: List<String>)

    fun parse(content: String): Result {
        val days = ArrayList<DaySteps>()
        val rejected = ArrayList<String>()
        content.removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                if (line.startsWith("date;")) return@forEach
                val parsed = parseLine(line)
                if (parsed == null) rejected += line else days += parsed
            }
        return Result(days, rejected)
    }

    private fun parseLine(line: String): DaySteps? {
        val parts = line.split(';').map { it.trim() }
        if (parts.size < 4) return null
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return null
        val steps = parts[1].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val goal = parts[2].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val approximate = parts.getOrElse(6) { "non" }.equals("oui", ignoreCase = true)
        val minutes = parts.getOrElse(5) { "0" }.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return DaySteps(
            date = date,
            steps = steps,
            goal = goal,
            activeMillis = minutes * 60_000L,
            approximate = approximate,
        )
    }
}

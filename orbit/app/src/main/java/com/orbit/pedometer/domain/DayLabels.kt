package com.orbit.pedometer.domain

import java.time.LocalDate

/**
 * Étiquette posée par l'utilisateur sur une journée. Facultative, locale,
 * jamais déduite automatiquement : ORBIT ne devine pas votre vie.
 */
enum class DayLabel(val text: String) {
    WORK("Travail"),
    VACATION("Vacances"),
    SICK("Maladie"),
    REST("Repos"),
    TRAVEL("Déplacement"),
    ;

    companion object {
        fun parse(raw: String?): DayLabel? = entries.firstOrNull { it.name == raw }
    }
}

/** Encodage compact des étiquettes : « 2026-12-22=WORK;2026-12-23=REST ». */
object DayLabelCodec {

    private const val SEPARATOR = ';'
    private const val KEY_VALUE = '='

    fun encode(labels: Map<LocalDate, DayLabel>): String =
        labels.entries
            .sortedBy { it.key }
            .joinToString(SEPARATOR.toString()) { "${it.key}${KEY_VALUE}${it.value.name}" }

    fun decode(raw: String?): Map<LocalDate, DayLabel> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<LocalDate, DayLabel>()
        raw.split(SEPARATOR).forEach { entry ->
            val parts = entry.split(KEY_VALUE)
            if (parts.size != 2) return@forEach
            val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@forEach
            val label = DayLabel.parse(parts[1]) ?: return@forEach
            out[date] = label
        }
        return out
    }
}

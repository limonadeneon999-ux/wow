package com.orbit.pedometer.domain

import java.time.LocalDate

/**
 * Lecture d'une date saisie à la main dans l'historique.
 *
 * Accepte le format ISO (2026-12-20), le format canadien-français (20/12/2026,
 * séparateurs / . -) et le format compact (20261220). Une date future ou
 * antérieure à 1970 est refusée : elle ne peut pas correspondre à une journée
 * réellement mesurée.
 */
object DateSearch {
    private val ISO = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")
    private val LOCAL = Regex("""^(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{4})$""")
    private val COMPACT = Regex("""^(\d{4})(\d{2})(\d{2})$""")

    private val EARLIEST = LocalDate.of(1970, 1, 1)

    fun parse(
        text: String,
        today: LocalDate,
    ): LocalDate? {
        val clean = text.trim()
        if (clean.isEmpty()) return null

        val parts: Triple<String, String, String> =
            when {
                ISO.matches(clean) -> ISO.find(clean)!!.destructured.let { (y, m, d) -> Triple(y, m, d) }
                LOCAL.matches(clean) -> LOCAL.find(clean)!!.destructured.let { (d, m, y) -> Triple(y, m, d) }
                COMPACT.matches(clean) -> COMPACT.find(clean)!!.destructured.let { (y, m, d) -> Triple(y, m, d) }
                else -> return null
            }
        val (year, month, day) = parts

        val date =
            runCatching {
                LocalDate.of(year.toInt(), month.toInt(), day.toInt())
            }.getOrNull() ?: return null

        return date.takeIf { !it.isBefore(EARLIEST) && !it.isAfter(today) }
    }
}

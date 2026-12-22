package com.orbit.pedometer.domain

import java.time.LocalDate

/**
 * Politique de conservation de l'historique. L'utilisateur choisit un nombre
 * d'années (0 = tout garder). La purge est appliquée au démarrage, jamais
 * pendant une saisie, et ne touche jamais à la journée en cours.
 */
object Retention {
    const val MIN_YEARS = 0
    const val MAX_YEARS = 10
    const val DEFAULT_MAX_DAYS = 0

    fun sanitizeYears(years: Int): Int = years.coerceIn(MIN_YEARS, MAX_YEARS)

    /** Date plancher : tout ce qui est antérieur peut être supprimé. */
    fun cutoff(
        today: LocalDate,
        years: Int,
    ): LocalDate? {
        val clean = sanitizeYears(years)
        return if (clean == 0) null else today.minusYears(clean.toLong())
    }

    /** Nombre de journées au-delà de la limite de taille configurée. */
    fun excessDays(
        storedDays: Int,
        maxDays: Int,
    ): Int {
        if (maxDays <= 0) return 0
        return (storedDays - maxDays).coerceAtLeast(0)
    }
}

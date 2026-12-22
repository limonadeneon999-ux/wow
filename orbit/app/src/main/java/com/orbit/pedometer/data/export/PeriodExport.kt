package com.orbit.pedometer.data.export

import com.orbit.pedometer.domain.model.DaySteps
import java.time.LocalDate

/** Choix de la période exportée, calculée sur les journées réellement présentes. */
sealed class ExportPeriod {
    data object Week : ExportPeriod()

    data object Month : ExportPeriod()

    data class Custom(val from: LocalDate, val to: LocalDate) : ExportPeriod()

    fun label(): String =
        when (this) {
            Week -> "7 derniers jours"
            Month -> "30 derniers jours"
            is Custom -> "du $from au $to"
        }

    companion object {
        fun filter(
            days: List<DaySteps>,
            period: ExportPeriod,
            today: LocalDate,
        ): List<DaySteps> =
            when (period) {
                Week -> days.filter { it.date in today.minusDays(6)..today }
                Month -> days.filter { it.date in today.minusDays(29)..today }
                is Custom -> days.filter { it.date in period.from..period.to }
            }.sortedBy { it.date }

        fun fileName(
            period: ExportPeriod,
            today: LocalDate,
            extension: String,
        ): String =
            when (period) {
                Week -> "orbit-pas-semaine-$today.$extension"
                Month -> "orbit-pas-mois-$today.$extension"
                is Custom -> "orbit-pas-${period.from}_${period.to}.$extension"
            }
    }
}

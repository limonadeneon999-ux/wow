package com.orbit.pedometer.domain

import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Formatage français canadien déterministe (espaces insécables, virgule
 * décimale). Les tests vérifient ces sorties caractère par caractère.
 */
object Fr {
    const val NBSP = "\u00A0"
    private val locale = Locale.CANADA_FRENCH

    private val longDate = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale)
    private val weekdayDate = DateTimeFormatter.ofPattern("EEEE d MMMM", locale)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", locale)
    private val shortDate = DateTimeFormatter.ofPattern("d MMM", locale)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    private val weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", locale)

    fun number(value: Long): String {
        val negative = value < 0
        val digits = value.toString().removePrefix("-")
        val builder = StringBuilder()
        for ((index, char) in digits.withIndex()) {
            if (index > 0 && (digits.length - index) % 3 == 0) builder.append(NBSP)
            builder.append(char)
        }
        return if (negative) "-$builder" else builder.toString()
    }

    fun number(value: Int): String = number(value.toLong())

    fun decimal(
        value: Double,
        digits: Int = 1,
    ): String {
        if (!value.isFinite()) return "0"
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val scaled = (value * factor).roundToLong()
        val whole = scaled / factor
        val fraction = kotlin.math.abs(scaled % factor)
        if (digits == 0) return number(whole)
        val sign = if (scaled < 0 && whole == 0L) "-" else ""
        return "$sign${number(whole)},${fraction.toString().padStart(digits, '0')}"
    }

    fun kilometers(km: Double): String = "${decimal(km, 2)} km"

    fun meters(m: Double): String = "${number(m.roundToInt())} m"

    fun percent(progress: Float): String = "${(progress.coerceIn(0f, 9.99f) * 100f).roundToInt()} %"

    /** Nombre compact : 9 800 → « 9 800 », 12 400 → « 12,4 k », 1 250 000 → « 1,3 M ». */
    fun compactNumber(value: Long): String =
        when {
            value >= 1_000_000L -> "${decimal(value / 1_000_000.0, 1)} M"
            value >= 10_000L -> "${decimal(value / 1_000.0, 1)} k"
            else -> number(value)
        }

    /** Pourcentage signé : « +12 % », « −8 % », « 0 % », « — » si non comparable. */
    fun signedPercent(percent: Int?): String =
        when {
            percent == null -> "—"
            percent > 0 -> "+$percent$NBSP%"
            percent < 0 -> "\u2212${-percent}$NBSP%"
            else -> "0$NBSP%"
        }

    fun minutes(totalMinutes: Int): String {
        if (totalMinutes < 60) return "$totalMinutes min"
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (minutes == 0) "$hours h" else "$hours h ${minutes.toString().padStart(2, '0')}"
    }

    fun longDate(date: LocalDate): String = capitalize(longDate.format(date))

    /** « Mardi 22 décembre » : l'année est superflue dans l'en-tête du jour. */
    fun weekdayDate(date: LocalDate): String = capitalize(weekdayDate.format(date))

    fun dayMonth(date: LocalDate): String = capitalize(dayMonth.format(date))

    fun shortDate(date: LocalDate): String = capitalize(shortDate.format(date))

    fun monthYear(month: YearMonth): String = capitalize(monthYear.format(month))

    /** Nom du mois seul, capitalisé (« Décembre »). */
    fun monthName(month: Int): String = capitalize(Month.of(month.coerceIn(1, 12)).getDisplayName(TextStyle.FULL, Locale.CANADA_FRENCH))

    fun weekday(date: LocalDate): String = capitalize(weekdayFormatter.format(date))

    fun weekdayName(dayOfWeek: java.time.DayOfWeek): String = capitalize(dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale))

    fun capitalize(text: String): String = if (text.isEmpty()) text else text[0].uppercase(locale) + text.substring(1)

    fun weekdayInitial(date: LocalDate): String =
        when (date.dayOfWeek.value) {
            1 -> "L"
            2 -> "M"
            3 -> "M"
            4 -> "J"
            5 -> "V"
            6 -> "S"
            else -> "D"
        }

    /** Fraîcheur d'une mesure : « à l'instant », « il y a 2 min », « il y a 3 h ». */
    fun relativeTime(
        sinceMillis: Long,
        nowMillis: Long,
    ): String {
        if (sinceMillis <= 0L || nowMillis < sinceMillis) return "à l'instant"
        val minutes = (nowMillis - sinceMillis) / 60_000L
        return when {
            minutes < 1L -> "à l'instant"
            minutes < 60L -> "il y a $minutes min"
            minutes < 24L * 60L -> "il y a ${minutes / 60L} h"
            else -> "il y a ${minutes / (24L * 60L)} j"
        }
    }

    /**
     * Ligne d'état du suivi, affichée sous le message d'accueil :
     * pause prolongée, ou fraîcheur de la dernière mesure. `null` = rien à dire.
     */
    fun trackingLine(
        paused: Boolean,
        pausedAtMillis: Long,
        lastReadingAtMillis: Long?,
        nowMillis: Long,
    ): String? {
        if (paused) {
            if (pausedAtMillis <= 0L || nowMillis <= pausedAtMillis) return "Suivi en pause"
            val hours = (nowMillis - pausedAtMillis) / 3_600_000L
            return when {
                hours < 1L -> "Suivi en pause depuis moins d'une heure"
                hours < 48L -> "Suivi en pause depuis $hours h"
                else -> "Suivi en pause depuis ${hours / 24L} j"
            }
        }
        if (lastReadingAtMillis == null || lastReadingAtMillis <= 0L) return null
        val minutes = (nowMillis - lastReadingAtMillis) / 60_000L
        return if (minutes < 1L) null else "Dernière mesure : ${relativeTime(lastReadingAtMillis, nowMillis)}"
    }

    /** Distance courte : mètres sous 1 km, kilomètres au-delà. */
    fun shortDistance(meters: Double): String {
        if (meters < 0.0) return "0 m"
        return if (meters < 1_000.0) {
            "${meters.roundToInt()} m"
        } else {
            decimal(meters / 1_000.0, 2) + " km"
        }
    }

    fun dayMessage(
        steps: Long,
        goal: Int,
        hasSensorData: Boolean,
    ): String {
        if (!hasSensorData) return "En attente de vos premiers pas"
        if (goal <= 0) return "Bonne journée"
        val ratio = steps.toDouble() / goal
        return when {
            steps == 0L -> "Votre journée commence ici"
            ratio >= 2.0 -> "Journée exceptionnelle"
            ratio >= 1.5 -> "Objectif largement dépassé, sans pression"
            ratio >= 1.0 -> "Objectif atteint, belle journée"
            ratio >= 0.75 -> "Vous y êtes presque"
            ratio >= 0.4 -> "Belle progression"
            else -> "Chaque pas compte"
        }
    }
}

package com.orbit.pedometer.data.export

import android.content.ContentResolver
import android.net.Uri
import com.orbit.pedometer.data.StepsRepository
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.WalkRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** Export CSV réel des journées enregistrées (séparateur « ; », UTF-8 avec BOM). */
class CsvExporter(
    private val repository: StepsRepository,
    private val walks: suspend () -> List<WalkRecord> = { emptyList() },
) {
    suspend fun export(
        resolver: ContentResolver,
        uri: Uri,
        settings: UserSettings,
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val days = repository.snapshot()
                val stream =
                    resolver.openOutputStream(uri)
                        ?: error("Impossible d'ouvrir le fichier de destination")
                stream.use { it.write(build(days, settings).toByteArray(Charsets.UTF_8)) }
                days.size
            }
        }

    /** Second fichier : les marches réellement enregistrées, tracés exclus. */
    suspend fun exportWalks(
        resolver: ContentResolver,
        uri: Uri,
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val records = walks()
                val stream =
                    resolver.openOutputStream(uri)
                        ?: error("Impossible d'ouvrir le fichier de destination")
                stream.use { it.write(buildWalks(records).toByteArray(Charsets.UTF_8)) }
                records.size
            }
        }

    fun suggestedWalksName(today: String): String = "orbit-marches-$today.csv"

    fun suggestedFileName(today: String): String = suggestedName(today)

    fun suggestedFileName(stamp: LocalDateTime): String = suggestedName(stamp)

    companion object {
        const val HEADER = "date;pas;objectif;objectif_atteint;distance_km;minutes_actives;estimation\n"
        const val WALKS_HEADER =
            "debut;fin;pas;distance_km;duree_min;vitesse_moyenne_kmh;vitesse_max_kmh;gps\n"

        /** Contenu CSV pur : testable sans ContentResolver, identique à l'export réel. */
        fun build(
            days: List<DaySteps>,
            settings: UserSettings,
        ): String {
            val builder = StringBuilder()
            builder.append('\uFEFF')
            builder.append(HEADER)
            for (day in days) {
                val km = Distance.kilometers(day.steps, settings.strideMeters)
                builder.append(day.date).append(';')
                    .append(day.steps).append(';')
                    .append(day.goal).append(';')
                    .append(if (day.goalReached) "oui" else "non").append(';')
                    .append(Fr.decimal(km, 2).replace(Fr.NBSP, "")).append(';')
                    .append(day.activeMinutes).append(';')
                    .append(if (day.approximate) "oui" else "non")
                    .append('\n')
            }
            return builder.toString()
        }

        /** Contenu CSV des marches : mêmes conventions que le fichier des journées. */
        fun buildWalks(records: List<WalkRecord>): String {
            val builder = StringBuilder()
            builder.append('\uFEFF')
            builder.append(WALKS_HEADER)
            for (record in records) {
                val start =
                    java.time.Instant.ofEpochMilli(record.startedAtMillis)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
                val end =
                    java.time.Instant.ofEpochMilli(record.endedAtMillis)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
                builder.append(start.toString()).append(';')
                    .append(end.toString()).append(';')
                    .append(record.steps).append(';')
                    .append(Fr.decimal(record.distanceKm, 2).replace(Fr.NBSP, "")).append(';')
                    .append(record.durationMillis / 60_000L).append(';')
                    .append(Fr.decimal(record.averageSpeedKmh, 1).replace(Fr.NBSP, "")).append(';')
                    .append(Fr.decimal(record.maxSpeedKmh, 1).replace(Fr.NBSP, "")).append(';')
                    .append(if (record.usedGps) "oui" else "non")
                    .append('\n')
            }
            return builder.toString()
        }

        /** Nom horodaté, sans caractère réservé sur aucun système de fichiers. */
        fun suggestedName(today: String): String = "orbit-pas-$today.csv"

        fun suggestedName(stamp: LocalDateTime): String = "orbit-pas-${stamp.toLocalDate()}_%02d-%02d.csv".format(stamp.hour, stamp.minute)
    }
}

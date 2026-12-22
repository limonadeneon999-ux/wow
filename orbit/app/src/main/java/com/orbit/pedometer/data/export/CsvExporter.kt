package com.orbit.pedometer.data.export

import android.content.ContentResolver
import android.net.Uri
import com.orbit.pedometer.data.StepsRepository
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.Fr
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Export CSV réel des journées enregistrées (séparateur « ; », UTF-8 avec BOM). */
class CsvExporter(private val repository: StepsRepository) {

    suspend fun export(resolver: ContentResolver, uri: Uri, settings: UserSettings): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val days = repository.snapshot()
                val stream = resolver.openOutputStream(uri)
                    ?: error("Impossible d'ouvrir le fichier de destination")
                stream.use { it.write(build(days, settings).toByteArray(Charsets.UTF_8)) }
                days.size
            }
        }

    fun suggestedFileName(today: String): String = suggestedName(today)

    fun suggestedFileName(stamp: LocalDateTime): String = suggestedName(stamp)

    companion object {
        const val HEADER = "date;pas;objectif;objectif_atteint;distance_km;minutes_actives;estimation\n"

        /** Contenu CSV pur : testable sans ContentResolver, identique à l'export réel. */
        fun build(days: List<DaySteps>, settings: UserSettings): String {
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

        /** Nom horodaté, sans caractère réservé sur aucun système de fichiers. */
        fun suggestedName(today: String): String = "orbit-pas-$today.csv"

        fun suggestedName(stamp: LocalDateTime): String =
            "orbit-pas-${stamp.toLocalDate()}_%02d-%02d.csv".format(stamp.hour, stamp.minute)
    }
}

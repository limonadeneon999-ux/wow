package com.orbit.pedometer.domain.walk

import com.orbit.pedometer.domain.Fr
import java.time.Instant
import java.time.ZoneId

/** Export GPX 1.1 des tracés réellement enregistrés. */
object Gpx {
    fun build(
        records: List<WalkRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val builder = StringBuilder()
        builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        builder.append("<gpx version=\"1.1\" creator=\"ORBIT\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (record in records) {
            if (record.route.isEmpty()) continue
            builder.append("  <trk>\n    <name>")
            builder.append(escape(name(record, zone)))
            builder.append("</name>\n    <trkseg>\n")
            val startMillis = record.startedAtMillis
            val span = (record.endedAtMillis - record.startedAtMillis).coerceAtLeast(0L)
            val lastIndex = (record.route.size - 1).coerceAtLeast(1)
            record.route.forEachIndexed { index, point ->
                val at = startMillis + span * index / lastIndex
                builder.append("      <trkpt lat=\"")
                    .append(coordinate(point.latitude))
                    .append("\" lon=\"")
                    .append(coordinate(point.longitude))
                    .append("\"><time>")
                    .append(Instant.ofEpochMilli(at).toString())
                    .append("</time></trkpt>\n")
            }
            builder.append("    </trkseg>\n  </trk>\n")
        }
        builder.append("</gpx>\n")
        return builder.toString()
    }

    fun name(
        record: WalkRecord,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val start = Instant.ofEpochMilli(record.startedAtMillis).atZone(zone).toLocalDateTime()
        return record.title?.takeIf { it.isNotBlank() }
            ?: "Marche du %02d/%02d à %02d h %02d".format(
                start.dayOfMonth, start.monthValue, start.hour, start.minute,
            )
    }

    fun suggestedName(
        records: List<WalkRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val first = records.minByOrNull { it.startedAtMillis }
        val date =
            first?.let {
                Instant.ofEpochMilli(it.startedAtMillis).atZone(zone).toLocalDate()
            }
        return if (date == null) "orbit-tracés.gpx" else "orbit-tracés-$date.gpx"
    }

    /** GPX impose le point décimal et six décimales, quelle que soit la locale. */
    fun coordinate(value: Double): String = String.format(java.util.Locale.ROOT, "%.6f", value)

    private fun escape(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}

/** Résumé partageable en texte : aucune donnée inventée, aucun lien de suivi. */
object ShareSummary {
    fun forDay(
        date: java.time.LocalDate,
        steps: Long,
        goal: Int,
        distanceKm: Double,
        activeMinutes: Int,
    ): String =
        buildString {
            append("ORBIT — ")
            append(Fr.longDate(date))
            append('\n')
            append(Fr.number(steps))
            append(" pas")
            if (goal > 0) {
                append(" sur un objectif de ")
                append(Fr.number(goal.toLong()))
            }
            append('\n')
            append("Distance estimée : ")
            append(Fr.kilometers(distanceKm))
            if (activeMinutes > 0) {
                append(" · Activité : ")
                append(Fr.minutes(activeMinutes))
            }
            append("\nDonnées mesurées par le capteur de pas de mon téléphone, aucune position partagée.")
        }

    fun forWalk(record: WalkRecord): String =
        buildString {
            append("ORBIT — ")
            append(Gpx.name(record))
            append('\n')
            append(Fr.number(record.steps))
            append(" pas · ")
            append(Fr.kilometers(record.distanceKm))
            append(" · ")
            append(Fr.minutes((record.durationMillis / 60_000L).toInt()))
            append("\nVitesse moyenne : ")
            append(Fr.decimal(record.averageSpeedKmh, 1).replace(Fr.NBSP, " "))
            append(" km/h")
            if (record.usedGps) append(" · tracé GPS enregistré localement")
        }
}

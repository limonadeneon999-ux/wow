package com.orbit.pedometer.walk

import android.content.Context
import com.orbit.pedometer.core.OrbitLog
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkSnapshot
import java.io.BufferedWriter
import java.io.File
import java.util.Locale

/** Marche interrompue retrouvée sur le disque. */
data class WalkDraft(
    val startedAtMillis: Long,
    val updatedAtMillis: Long,
    val steps: Long,
    val distanceMeters: Double,
    val elapsedMillis: Long,
    val movingMillis: Long,
    val maxSpeedMps: Double,
    val averageSpeedMps: Double,
    val route: List<GeoPoint>,
) {
    val usable: Boolean
        get() = elapsedMillis >= 5_000L && (steps > 0 || distanceMeters > 0.5)
}

/**
 * Filet de sécurité contre la mort du processus en pleine marche.
 *
 * Le tracé est ajouté en fin de fichier à chaque point (écriture minuscule),
 * les totaux sont réécrits régulièrement. Si le processus est tué, la marche
 * est reconstituée au démarrage suivant au lieu d'être perdue. Aucune donnée
 * n'est inventée : seuls les points réellement reçus sont conservés.
 */
class WalkDraftStore(private val context: Context) {
    private var writer: BufferedWriter? = null
    private var lastStatsAt = 0L

    private val routeFile: File get() = File(context.filesDir, ROUTE_FILE)
    private val statsFile: File get() = File(context.filesDir, STATS_FILE)

    @Synchronized
    fun begin() {
        close()
        runCatching {
            routeFile.delete()
            // Sans cela, des totaux d'une session précédente pourraient
            // s'associer à un tracé vide.
            statsFile.delete()
            lastStatsAt = 0L
            routeFile.parentFile?.mkdirs()
            writer = routeFile.bufferedWriter()
        }.onFailure { OrbitLog.w(TAG, "Ouverture du brouillon impossible", it) }
    }

    @Synchronized
    fun append(point: GeoPoint) {
        val out = writer ?: return
        runCatching {
            out.write(
                String.format(
                    Locale.US,
                    "%.6f,%.6f,%d,%.1f%n",
                    point.latitude,
                    point.longitude,
                    point.timeMillis,
                    point.accuracyMeters,
                ),
            )
            out.flush()
        }.onFailure { OrbitLog.w(TAG, "Écriture du tracé impossible", it) }
    }

    @Synchronized
    fun updateStats(
        snapshot: WalkSnapshot,
        nowMillis: Long,
    ) {
        if (nowMillis - lastStatsAt < STATS_INTERVAL_MS) return
        lastStatsAt = nowMillis
        runCatching {
            val payload =
                listOf(
                    snapshot.startedAtMillis,
                    nowMillis,
                    snapshot.steps,
                    snapshot.distanceMeters,
                    snapshot.elapsedMillis,
                    snapshot.movingMillis,
                    snapshot.maxSpeedMps,
                    snapshot.averageSpeedMps,
                    if (snapshot.usingGps) 1 else 0,
                ).joinToString("|")
            // Écriture atomique : un arrêt brutal ne laisse jamais un fichier
            // de totaux tronqué (qui rendrait la marche irrécupérable).
            val temp = File(context.filesDir, "$STATS_FILE.tmp")
            temp.writeText(payload)
            if (!temp.renameTo(statsFile)) {
                temp.delete()
                statsFile.writeText(payload)
            }
        }.onFailure { OrbitLog.w(TAG, "Écriture des totaux impossible", it) }
    }

    @Synchronized
    fun clear() {
        close()
        routeFile.delete()
        statsFile.delete()
        File(context.filesDir, "$STATS_FILE.tmp").delete()
        lastStatsAt = 0L
    }

    @Synchronized
    fun close() {
        runCatching { writer?.close() }
        writer = null
    }

    /**
     * Supprime uniquement les restes inutilisables (fichier temporaire resté
     * après une mort du processus, brouillon illisible). Un brouillon valide
     * n'est jamais touché : il contient une marche réelle à récupérer.
     */
    @Synchronized
    fun cleanupOrphans(): Boolean {
        var deleted = false
        val tmp = File(context.filesDir, "$STATS_FILE.tmp")
        if (tmp.exists()) deleted = tmp.delete() || deleted
        if (statsFile.exists() && load() == null) {
            deleted = routeFile.delete() || deleted
            deleted = statsFile.delete() || deleted
            OrbitLog.w(TAG, "Brouillon illisible supprimé")
        }
        return deleted
    }

    fun load(): WalkDraft? {
        if (!statsFile.exists()) return null
        val stats = runCatching { statsFile.readText() }.getOrNull() ?: return null
        val parts = stats.split('|')
        if (parts.size < 9) return null
        val startedAt = parts[0].toLongOrNull() ?: return null
        val updatedAt = parts[1].toLongOrNull() ?: return null
        val draft =
            WalkDraft(
                startedAtMillis = startedAt,
                updatedAtMillis = updatedAt,
                steps = parts[2].toLongOrNull() ?: 0L,
                distanceMeters = parts[3].toDoubleOrNull() ?: 0.0,
                elapsedMillis = parts[4].toLongOrNull() ?: 0L,
                movingMillis = parts[5].toLongOrNull() ?: 0L,
                maxSpeedMps = parts[6].toDoubleOrNull() ?: 0.0,
                averageSpeedMps = parts[7].toDoubleOrNull() ?: 0.0,
                route = readRoute(),
            )
        return draft.takeIf { it.usable }
    }

    private fun readRoute(): List<GeoPoint> {
        if (!routeFile.exists()) return emptyList()
        return runCatching {
            routeFile.useLines { lines ->
                lines.mapNotNull { line ->
                    val parts = line.trim().split(',')
                    if (parts.size < 3) return@mapNotNull null
                    val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
                    val lng = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                    val time = parts[2].toLongOrNull() ?: 0L
                    val accuracy = parts.getOrNull(3)?.toFloatOrNull() ?: 0f
                    if (lat.isNaN() || lng.isNaN()) return@mapNotNull null
                    GeoPoint(lat, lng, accuracy, time)
                }.toList()
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val TAG = "WalkDraftStore"
        const val ROUTE_FILE = "walk_draft_route.csv"
        const val STATS_FILE = "walk_draft_stats.txt"
        const val STATS_INTERVAL_MS = 5_000L
    }
}

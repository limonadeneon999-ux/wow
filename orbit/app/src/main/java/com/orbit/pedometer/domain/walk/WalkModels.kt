package com.orbit.pedometer.domain.walk

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f,
    val timeMillis: Long = 0L,
)

/** État immuable d'une marche, exposé à l'interface. */
data class WalkSnapshot(
    val active: Boolean = false,
    val paused: Boolean = false,
    val startedAtMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val movingMillis: Long = 0L,
    val steps: Long = 0L,
    val distanceMeters: Double = 0.0,
    val currentSpeedMps: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val maxSpeedMps: Double = 0.0,
    val gpsAccuracyMeters: Float = 0f,
    val route: List<GeoPoint> = emptyList(),
    val usingGps: Boolean = false,
    val locationDenied: Boolean = false,
    val resyncs: Int = 0,
    /** Dernier pas réellement observé dans cette session (0 = aucun). */
    val lastStepAtMillis: Long = 0L,
) {
    val distanceKm: Double get() = distanceMeters / 1000.0
    val currentSpeedKmh: Double get() = currentSpeedMps * 3.6
    val averageSpeedKmh: Double get() = averageSpeedMps * 3.6
    val maxSpeedKmh: Double get() = maxSpeedMps * 3.6
    val hasRoute: Boolean get() = route.size >= 2

    /** Vitesse moyenne calculée sur le temps réellement en mouvement. */
    val movingSpeedMps: Double
        get() = if (movingMillis >= 1_000L) distanceMeters / (movingMillis / 1000.0) else 0.0

    val movingSpeedKmh: Double get() = movingSpeedMps * 3.6
}

/** Marche terminée et enregistrée localement. */
data class WalkRecord(
    val id: Long,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val steps: Long,
    val distanceMeters: Double,
    val durationMillis: Long,
    val averageSpeedMps: Double,
    val route: List<GeoPoint>,
    val movingMillis: Long = 0L,
    val maxSpeedMps: Double = 0.0,
    val usedGps: Boolean = false,
    /** Nom donné par l'utilisateur ; vide = nom déduit de la date. */
    val title: String? = null,
) {
    val distanceKm: Double get() = distanceMeters / 1000.0
    val averageSpeedKmh: Double get() = averageSpeedMps * 3.6
    val maxSpeedKmh: Double get() = maxSpeedMps * 3.6
    val movingSpeedMps: Double
        get() = if (movingMillis >= 1_000L) distanceMeters / (movingMillis / 1000.0) else 0.0
}

/** Fraction de kilomètre parcourue entre deux bornes de distance. */
data class WalkSplit(
    val index: Int,
    val distanceMeters: Double,
    val durationMillis: Long,
) {
    val speedMps: Double
        get() = if (durationMillis >= 1_000L) distanceMeters / (durationMillis / 1000.0) else 0.0
}

object WalkMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /** Distance orthodromique réelle entre deux points GPS. */
    fun distanceMeters(
        a: GeoPoint,
        b: GeoPoint,
    ): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val h = sinHalf(dLat) + cos(lat1) * cos(lat2) * sinHalf(dLng)
        return 2 * EARTH_RADIUS_METERS * kotlin.math.asin(min(1.0, kotlin.math.sqrt(h)))
    }

    private fun sinHalf(angle: Double): Double {
        val value = kotlin.math.sin(angle / 2)
        return value * value
    }

    /** mm:ss ou h:mm:ss. */
    fun formatDuration(millis: Long): String {
        val totalSeconds = (millis / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.CANADA_FRENCH, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.CANADA_FRENCH, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * Sérialisation compacte du tracé (aucune dépendance JSON).
     * Format actuel : `lat,lng,horodatage` ; le format historique à deux
     * champs reste lisible.
     */
    fun encodeRoute(points: List<GeoPoint>): String =
        points.joinToString(";") { point ->
            if (point.timeMillis > 0L) {
                String.format(Locale.US, "%.6f,%.6f,%d", point.latitude, point.longitude, point.timeMillis)
            } else {
                String.format(Locale.US, "%.6f,%.6f", point.latitude, point.longitude)
            }
        }

    fun decodeRoute(text: String): List<GeoPoint> {
        if (text.isBlank()) return emptyList()
        return text.split(';').mapNotNull { chunk ->
            val parts = chunk.split(',')
            if (parts.size !in 2..3) return@mapNotNull null
            val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lng = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            if (abs(lat) > 90.0 || abs(lng) > 180.0) return@mapNotNull null
            val time = parts.getOrNull(2)?.toLongOrNull() ?: 0L
            GeoPoint(latitude = lat, longitude = lng, timeMillis = time)
        }
    }

    /** Allure en secondes par kilomètre, ou null si la vitesse est nulle. */
    fun paceSecondsPerKm(speedMps: Double): Double? = if (speedMps < MIN_PACE_SPEED_MPS) null else 1_000.0 / speedMps

    /** Allure lisible : « 5:42 /km », ou tiret si indéterminée. */
    fun formatPace(speedMps: Double): String {
        val pace = paceSecondsPerKm(speedMps) ?: return "—"
        val totalSeconds = pace.roundToInt().coerceAtLeast(1)
        return String.format(
            Locale.CANADA_FRENCH,
            "%d:%02d /km",
            totalSeconds / 60,
            totalSeconds % 60,
        )
    }

    /**
     * Fractions kilométriques calculées à partir des horodatages réels du
     * tracé. Retourne une liste vide si le tracé n'a pas d'horodatage
     * exploitable : on n'invente jamais d'allure.
     */
    fun splits(
        route: List<GeoPoint>,
        maxSplits: Int = 50,
    ): List<WalkSplit> {
        if (route.size < 2) return emptyList()
        val timed = route.filter { it.timeMillis > 0L }
        if (timed.size < 2) return emptyList()
        val result = ArrayList<WalkSplit>()
        var splitStartTime = timed.first().timeMillis
        var accumulated = 0.0
        var index = 1
        for (i in 1 until timed.size) {
            val step = distanceMeters(timed[i - 1], timed[i])
            accumulated += step
            if (accumulated >= 1_000.0) {
                result.add(
                    WalkSplit(
                        index = index,
                        distanceMeters = accumulated,
                        durationMillis = (timed[i].timeMillis - splitStartTime).coerceAtLeast(0),
                    ),
                )
                splitStartTime = timed[i].timeMillis
                accumulated = 0.0
                index++
                if (result.size >= maxSplits) return result
            }
        }
        if (accumulated >= 50.0) {
            result.add(
                WalkSplit(
                    index = index,
                    distanceMeters = accumulated,
                    durationMillis = (timed.last().timeMillis - splitStartTime).coerceAtLeast(0),
                ),
            )
        }
        return result
    }

    private const val MIN_PACE_SPEED_MPS = 0.25
}

data class ScreenPoint(val x: Float, val y: Float)

/**
 * Projection nord-en-haut du tracé, avec une échelle identique en X et en Y
 * (longitude corrigée par le cosinus de la latitude).
 */
class RouteProjection(private val points: List<GeoPoint>) {
    private val centerLat: Double =
        if (points.isEmpty()) 0.0 else points.sumOf { it.latitude } / points.size

    private val minLat: Double = points.minOfOrNull { it.latitude } ?: 0.0
    private val maxLat: Double = points.maxOfOrNull { it.latitude } ?: 0.0
    private val minLng: Double = points.minOfOrNull { it.longitude } ?: 0.0
    private val maxLng: Double = points.maxOfOrNull { it.longitude } ?: 0.0

    private val lngScale: Double = cos(Math.toRadians(centerLat)).coerceIn(0.1, 1.0)
    private val latSpan: Double = max(maxLat - minLat, 1e-7)
    private val lngSpan: Double = max((maxLng - minLng) * lngScale, 1e-7)

    val usable: Boolean = points.size >= 2

    fun project(
        point: GeoPoint,
        width: Float,
        height: Float,
        padding: Float,
    ): ScreenPoint {
        val usableWidth = (width - padding * 2f).coerceAtLeast(1f)
        val usableHeight = (height - padding * 2f).coerceAtLeast(1f)
        val scale = min(usableWidth / lngSpan, usableHeight / latSpan)
        val offsetX = padding + (usableWidth - lngSpan * scale) / 2.0
        val offsetY = padding + (usableHeight - latSpan * scale) / 2.0
        val x = offsetX + (point.longitude - minLng) * lngScale * scale
        val y = offsetY + (maxLat - point.latitude) * scale
        return ScreenPoint(x.toFloat(), y.toFloat())
    }

    /** Mètres réels représentés par un pixel, pour la barre d'échelle. */
    fun metersPerPixel(
        width: Float,
        height: Float,
        padding: Float,
    ): Double {
        val usableWidth = (width - padding * 2f).coerceAtLeast(1f)
        val usableHeight = (height - padding * 2f).coerceAtLeast(1f)
        val scale = min(usableWidth / lngSpan, usableHeight / latSpan)
        if (scale <= 0.0) return 0.0
        return 111_320.0 / scale
    }
}

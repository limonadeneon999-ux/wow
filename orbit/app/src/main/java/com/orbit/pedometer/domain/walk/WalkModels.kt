package com.orbit.pedometer.domain.walk

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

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
    val steps: Long = 0L,
    val distanceMeters: Double = 0.0,
    val currentSpeedMps: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val route: List<GeoPoint> = emptyList(),
    val usingGps: Boolean = false,
    val locationDenied: Boolean = false,
) {
    val distanceKm: Double get() = distanceMeters / 1000.0
    val currentSpeedKmh: Double get() = currentSpeedMps * 3.6
    val averageSpeedKmh: Double get() = averageSpeedMps * 3.6
    val hasRoute: Boolean get() = route.size >= 2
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
) {
    val distanceKm: Double get() = distanceMeters / 1000.0
    val averageSpeedKmh: Double get() = averageSpeedMps * 3.6
}

object WalkMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /** Distance orthodromique réelle entre deux points GPS. */
    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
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

    /** Sérialisation compacte du tracé (aucune dépendance JSON). */
    fun encodeRoute(points: List<GeoPoint>): String = points.joinToString(";") {
        String.format(Locale.US, "%.6f,%.6f", it.latitude, it.longitude)
    }

    fun decodeRoute(text: String): List<GeoPoint> {
        if (text.isBlank()) return emptyList()
        return text.split(';').mapNotNull { chunk ->
            val parts = chunk.split(',')
            if (parts.size != 2) return@mapNotNull null
            val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lng = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            if (abs(lat) > 90.0 || abs(lng) > 180.0) return@mapNotNull null
            GeoPoint(latitude = lat, longitude = lng)
        }
    }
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

    fun project(point: GeoPoint, width: Float, height: Float, padding: Float): ScreenPoint {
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
    fun metersPerPixel(width: Float, height: Float, padding: Float): Double {
        val usableWidth = (width - padding * 2f).coerceAtLeast(1f)
        val usableHeight = (height - padding * 2f).coerceAtLeast(1f)
        val scale = min(usableWidth / lngSpan, usableHeight / latSpan)
        if (scale <= 0.0) return 0.0
        return 111_320.0 / scale
    }
}

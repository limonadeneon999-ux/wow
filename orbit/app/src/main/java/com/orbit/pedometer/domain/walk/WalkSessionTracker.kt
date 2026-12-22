package com.orbit.pedometer.domain.walk

/**
 * Moteur pur d'une session de marche : aucun accès Android, entièrement
 * testable. Il combine les pas réels du podomètre et les points GPS filtrés.
 */
class WalkSessionTracker(private val strideMeters: Double) {

    private var startedAt = 0L
    private var pausedAccumulated = 0L
    private var pauseStartedAt: Long? = null

    private var lastRawSteps = 0L
    private var steps = 0L
    private val stepWindow = ArrayList<Pair<Long, Long>>()

    private var gpsDistance = 0.0
    private var lastAccepted: GeoPoint? = null
    private val route = ArrayList<GeoPoint>()
    private var smoothedSpeed = 0.0
    private var usingGps = false
    private var active = false

    fun start(nowMillis: Long, currentTotalSteps: Long) {
        startedAt = nowMillis
        pausedAccumulated = 0L
        pauseStartedAt = null
        lastRawSteps = currentTotalSteps
        steps = 0L
        stepWindow.clear()
        gpsDistance = 0.0
        lastAccepted = null
        route.clear()
        smoothedSpeed = 0.0
        usingGps = false
        active = true
    }

    /** Le podomètre fournit un total cumulé du jour : on ne garde que le delta. */
    fun pushSteps(totalSteps: Long, nowMillis: Long) {
        if (!active || pauseStartedAt != null) return
        val delta = totalSteps - lastRawSteps
        lastRawSteps = totalSteps
        when {
            delta in 1..MAX_PLAUSIBLE_STEP_JUMP -> steps += delta
            delta > MAX_PLAUSIBLE_STEP_JUMP -> steps += MAX_PLAUSIBLE_STEP_JUMP
            // delta < 0 : capteur réinitialisé (redémarrage) → on ignore le saut.
        }
        stepWindow.add(nowMillis to steps)
        while (stepWindow.size > 2 && nowMillis - stepWindow.first().first > STEP_SPEED_WINDOW_MS) {
            stepWindow.removeAt(0)
        }
    }

    fun pushLocation(point: GeoPoint) {
        if (!active || pauseStartedAt != null) return
        if (point.accuracyMeters > MAX_ACCURACY_METERS) return

        val previous = lastAccepted
        if (previous == null) {
            lastAccepted = point
            usingGps = true
            if (route.isEmpty()) route.add(point)
            return
        }

        val distance = WalkMath.distanceMeters(previous, point)
        if (distance < MIN_DISTANCE_BETWEEN_POINTS) return

        gpsDistance += distance
        lastAccepted = point
        usingGps = true
        if (route.size < MAX_ROUTE_POINTS) route.add(point)

        val seconds = (point.timeMillis - previous.timeMillis) / 1000.0
        if (seconds > 0.4) {
            val instant = distance / seconds
            smoothedSpeed = if (smoothedSpeed <= 0.0) instant else smoothedSpeed * 0.6 + instant * 0.4
        }
    }

    fun pause(nowMillis: Long) {
        if (!active) return
        if (pauseStartedAt == null) pauseStartedAt = nowMillis
    }

    fun resume(nowMillis: Long) {
        val pausedAt = pauseStartedAt ?: return
        pausedAccumulated += (nowMillis - pausedAt).coerceAtLeast(0)
        pauseStartedAt = null
        stepWindow.clear()
    }

    fun elapsedMillis(nowMillis: Long): Long {
        if (!active) return 0L
        val paused = pauseStartedAt?.let { (nowMillis - it).coerceAtLeast(0) } ?: 0L
        return (nowMillis - startedAt - pausedAccumulated - paused).coerceAtLeast(0)
    }

    fun snapshot(nowMillis: Long): WalkSnapshot {
        val elapsed = elapsedMillis(nowMillis)
        val distance = if (gpsDistance >= GPS_MIN_DISTANCE_METERS) gpsDistance else steps * strideMeters
        val average = if (elapsed >= 1_000L) distance / (elapsed / 1000.0) else 0.0
        val last = lastAccepted
        val speed = when {
            pauseStartedAt != null -> 0.0
            last != null && nowMillis - last.timeMillis > GPS_TIMEOUT_MS -> 0.0
            usingGps -> smoothedSpeed
            else -> stepSpeed(nowMillis)
        }
        return WalkSnapshot(
            active = active,
            paused = pauseStartedAt != null,
            startedAtMillis = startedAt,
            elapsedMillis = elapsed,
            steps = steps,
            distanceMeters = distance,
            currentSpeedMps = speed.coerceIn(0.0, MAX_SPEED_MPS),
            averageSpeedMps = average,
            route = route.toList(),
            usingGps = usingGps,
        )
    }

    fun finish(nowMillis: Long): WalkSnapshot {
        val snapshot = snapshot(nowMillis)
        active = false
        return snapshot.copy(active = false, paused = false)
    }

    fun isActive(): Boolean = active

    private fun stepSpeed(nowMillis: Long): Double {
        if (stepWindow.size < 2) return 0.0
        val first = stepWindow.first()
        val last = stepWindow.last()
        val seconds = (last.first - first.first) / 1000.0
        if (seconds <= 0.5) return 0.0
        val walked = (last.second - first.second) * strideMeters
        return (walked / seconds).coerceIn(0.0, MAX_SPEED_MPS)
    }

    companion object {
        const val MAX_ACCURACY_METERS = 35f
        const val MIN_DISTANCE_BETWEEN_POINTS = 2.5
        const val MAX_ROUTE_POINTS = 3_000
        const val GPS_MIN_DISTANCE_METERS = 5.0
        const val GPS_TIMEOUT_MS = 8_000L
        const val MAX_SPEED_MPS = 8.0
        const val STEP_SPEED_WINDOW_MS = 8_000L
        const val MAX_PLAUSIBLE_STEP_JUMP = 2_000L
    }
}

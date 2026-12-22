package com.orbit.pedometer.domain.walk

/**
 * Moteur pur d'une session de marche : aucun accès Android, entièrement
 * testable. Il combine les pas réels du podomètre et les points GPS filtrés.
 *
 * Règles de filtrage GPS :
 * - un point dont la précision dépasse [MAX_ACCURACY_METERS] est ignoré ;
 * - un point trop proche du précédent (< [MIN_DISTANCE_BETWEEN_POINTS]) est
 *   ignoré pour éviter de compter deux fois le même endroit ;
 * - un saut impliquant une vitesse supérieure à [MAX_SPEED_MPS] n'ajoute
 *   aucune distance : le point devient simplement la nouvelle référence
 *   (resynchronisation après une perte de signal). Aucune distance n'est
 *   inventée.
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
    private var maxSpeed = 0.0
    private var usingGps = false
    private var active = false

    private var movingMillis = 0L

    /** Dernier instant déjà crédité comme « en mouvement » (jamais deux fois). */
    private var lastCreditAt: Long? = null
    private var lastAccuracy = 0f
    private var resyncs = 0
    private var lastStepAt = 0L

    fun start(
        nowMillis: Long,
        currentTotalSteps: Long,
    ) {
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
        maxSpeed = 0.0
        usingGps = false
        active = true
        movingMillis = 0L
        lastCreditAt = nowMillis
        lastAccuracy = 0f
        resyncs = 0
    }

    /** Le podomètre fournit un total cumulé du jour : on ne garde que le delta. */
    fun pushSteps(
        totalSteps: Long,
        nowMillis: Long,
    ) {
        if (!active) return
        if (pauseStartedAt != null) {
            // Les pas faits pendant la pause ne font pas partie de la marche :
            // on avance simplement la référence du capteur.
            lastRawSteps = totalSteps
            return
        }
        val delta = totalSteps - lastRawSteps
        lastRawSteps = totalSteps
        when {
            delta in 1..MAX_PLAUSIBLE_STEP_JUMP -> steps += delta
            delta > MAX_PLAUSIBLE_STEP_JUMP -> steps += MAX_PLAUSIBLE_STEP_JUMP
            // delta < 0 : capteur réinitialisé (redémarrage) → on ignore le saut.
        }
        if (delta > 0) {
            lastStepAt = nowMillis
            // Un pas prouve le mouvement : on crédite l'intervalle depuis le
            // dernier instant déjà crédité (GPS ou pas), sans double compte.
            creditMovement(nowMillis, MAX_STEP_INTERVAL_MS)
        }
        stepWindow.add(nowMillis to steps)
        while (stepWindow.size > 2 && nowMillis - stepWindow.first().first > STEP_SPEED_WINDOW_MS) {
            stepWindow.removeAt(0)
        }
    }

    fun pushLocation(point: GeoPoint) {
        if (!active || pauseStartedAt != null) return
        if (point.accuracyMeters > MAX_ACCURACY_METERS) return
        lastAccuracy = point.accuracyMeters

        val previous = lastAccepted
        if (previous == null) {
            lastAccepted = point
            usingGps = true
            if (route.isEmpty()) route.add(point)
            return
        }

        val distance = WalkMath.distanceMeters(previous, point)
        if (distance < MIN_DISTANCE_BETWEEN_POINTS) return

        val seconds = (point.timeMillis - previous.timeMillis) / 1000.0
        val instant = if (seconds > 0.4) distance / seconds else null

        if (instant != null && instant > MAX_SPEED_MPS) {
            // Saut impossible à pied : on réancre sans ajouter de distance.
            lastAccepted = point
            resyncs++
            return
        }

        gpsDistance += distance
        lastAccepted = point
        usingGps = true
        if (route.size < MAX_ROUTE_POINTS) route.add(point)

        if (instant != null) {
            smoothedSpeed = if (smoothedSpeed <= 0.0) instant else smoothedSpeed * 0.6 + instant * 0.4
            val capped = smoothedSpeed.coerceIn(0.0, MAX_SPEED_MPS)
            if (capped > maxSpeed) maxSpeed = capped
            if (capped >= MIN_MOVING_SPEED_MPS) {
                creditMovement(point.timeMillis, MAX_LOCATION_INTERVAL_MS)
            }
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
        // La position GPS a vieilli pendant la pause : on repart d'une base
        // neuve pour ne pas compter le trajet effectué pendant celle-ci.
        lastAccepted = null
        lastCreditAt = nowMillis
    }

    /**
     * Ajoute à [movingMillis] uniquement le temps écoulé depuis le dernier
     * crédit. Le GPS et les pas décrivent les mêmes secondes : sans ce garde-fou
     * le temps en mouvement pouvait dépasser la durée réelle de la marche.
     */
    private fun creditMovement(
        untilMillis: Long,
        capMillis: Long,
    ) {
        val from = lastCreditAt
        if (from == null) {
            lastCreditAt = untilMillis
            return
        }
        if (untilMillis <= from) return
        movingMillis += (untilMillis - from).coerceAtMost(capMillis)
        lastCreditAt = untilMillis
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
        val speed =
            when {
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
            movingMillis = movingMillis.coerceAtMost(elapsed),
            steps = steps,
            distanceMeters = distance,
            currentSpeedMps = speed.coerceIn(0.0, MAX_SPEED_MPS),
            averageSpeedMps = average,
            maxSpeedMps = maxSpeed.coerceIn(0.0, MAX_SPEED_MPS),
            gpsAccuracyMeters = lastAccuracy,
            route = route.toList(),
            usingGps = usingGps,
            resyncs = resyncs,
            lastStepAtMillis = lastStepAt,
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
        const val MIN_MOVING_SPEED_MPS = 0.35
        const val MAX_STEP_INTERVAL_MS = 5_000L
        const val MAX_LOCATION_INTERVAL_MS = 30_000L
    }
}

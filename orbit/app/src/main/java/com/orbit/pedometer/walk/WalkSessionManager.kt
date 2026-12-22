package com.orbit.pedometer.walk

import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkSessionTracker
import com.orbit.pedometer.domain.walk.WalkSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * État partagé de la marche en cours (même processus que le service et l'UI).
 * Aucune donnée ne quitte l'appareil.
 */
object WalkSessionManager {
    private val _state = MutableStateFlow(WalkSnapshot())
    val state: StateFlow<WalkSnapshot> = _state

    private var tracker: WalkSessionTracker? = null

    val isRunning: Boolean get() = tracker?.isActive() == true

    fun begin(
        strideMeters: Double,
        currentTotalSteps: Long,
        nowMillis: Long,
    ) {
        val fresh = WalkSessionTracker(strideMeters)
        fresh.start(nowMillis, currentTotalSteps)
        tracker = fresh
        _state.value = fresh.snapshot(nowMillis)
    }

    fun pushSteps(
        totalSteps: Long,
        nowMillis: Long,
    ) {
        tracker?.pushSteps(totalSteps, nowMillis)
        refresh(nowMillis)
    }

    fun pushLocation(point: GeoPoint) {
        tracker?.pushLocation(point)
        refresh(point.timeMillis)
    }

    fun pause(nowMillis: Long) {
        tracker?.pause(nowMillis)
        refresh(nowMillis)
    }

    fun resume(nowMillis: Long) {
        tracker?.resume(nowMillis)
        refresh(nowMillis)
    }

    fun refresh(nowMillis: Long) {
        tracker?.let { _state.value = it.snapshot(nowMillis) }
    }

    /** Termine la session et renvoie l'instantané final à persister. */
    fun finish(nowMillis: Long): WalkSnapshot? {
        val current = tracker ?: return null
        val snapshot = current.finish(nowMillis)
        tracker = null
        _state.value = WalkSnapshot()
        return snapshot.takeIf { it.steps > 0 || it.distanceMeters > 0.5 || it.elapsedMillis > 5_000 }
    }

    fun reset() {
        tracker = null
        _state.value = WalkSnapshot()
    }
}

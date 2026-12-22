package com.orbit.pedometer.sensor

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.orbit.pedometer.OrbitApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tuile « Réglages rapides » : suspend ou reprend le suivi sans ouvrir l'app.
 * Elle reflète toujours la préférence réelle ; aucun état n'est dupliqué.
 */
class PauseTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val repository
        get() = (application as OrbitApplication).container.settingsRepository

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { render(repository.current().trackingPaused) }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val paused = withContext(Dispatchers.IO) { repository.current().trackingPaused }
            withContext(Dispatchers.IO) { repository.setTrackingPaused(!paused) }
            render(!paused)
        }
    }

    private fun render(paused: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = getString(com.orbit.pedometer.R.string.tile_pause_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle =
                getString(
                    if (paused) {
                        com.orbit.pedometer.R.string.tile_pause_paused
                    } else {
                        com.orbit.pedometer.R.string.tile_pause_active
                    },
                )
        }
        tile.updateTile()
    }
}

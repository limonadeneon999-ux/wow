package com.orbit.pedometer.sensor

/**
 * Règles de sobriété énergétique, isolées du service pour être testées sans
 * Android. Elles ne changent rien au comptage : seulement la fréquence des
 * effets visibles et des tentatives d'enregistrement du capteur.
 */
object NotificationCadence {
    /** Écran allumé : l'utilisateur regarde, quinze secondes suffisent. */
    const val SCREEN_ON_INTERVAL_MS = 15_000L
    const val SCREEN_ON_STEP_GAP = 100L

    /** Écran éteint : personne ne lit la notification, une minute suffit. */
    const val SCREEN_OFF_INTERVAL_MS = 60_000L
    const val SCREEN_OFF_STEP_GAP = 500L

    fun shouldUpdate(
        stepsChanged: Boolean,
        sinceLastMillis: Long,
        stepsSinceLast: Long,
        screenOn: Boolean,
    ): Boolean {
        if (!stepsChanged) return false
        val interval = if (screenOn) SCREEN_ON_INTERVAL_MS else SCREEN_OFF_INTERVAL_MS
        val gap = if (screenOn) SCREEN_ON_STEP_GAP else SCREEN_OFF_STEP_GAP
        return sinceLastMillis >= interval || stepsSinceLast >= gap
    }
}

/**
 * Reprise de l'enregistrement du capteur après un refus du système (capteur
 * occupé, limite d'écouteurs atteinte, matériel momentanément indisponible).
 * Sans cela, le service resterait vivant sans jamais recevoir de pas.
 */
object SensorRetry {
    const val BASE_DELAY_MS = 30_000L
    const val MAX_DELAY_MS = 300_000L
    private const val MAX_DOUBLINGS = 4

    fun delayFor(failures: Int): Long {
        if (failures <= 0) return 0L
        val doublings = (failures - 1).coerceAtMost(MAX_DOUBLINGS)
        return (BASE_DELAY_MS shl doublings).coerceAtMost(MAX_DELAY_MS)
    }
}

/**
 * Regroupement matériel : le capteur accumule les événements et ne réveille le
 * processeur que toutes les dix secondes. Le compteur étant cumulatif, aucun
 * pas n'est perdu.
 */
object SensorBatching {
    /** Écran éteint : le matériel regroupe, le processeur dort. */
    const val LATENCY_US = 10_000_000

    /**
     * Écran allumé : aucune latence, sinon le compteur sauterait de dix
     * secondes en dix secondes sous les yeux de l'utilisateur.
     */
    fun latencyFor(screenOn: Boolean): Int = if (screenOn) 0 else LATENCY_US
}

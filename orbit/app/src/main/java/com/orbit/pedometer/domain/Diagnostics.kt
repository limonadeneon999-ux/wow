package com.orbit.pedometer.domain

import com.orbit.pedometer.sensor.TrackingStatus

/**
 * Résumé de diagnostic copiable pour le support.
 *
 * Il ne contient aucune donnée personnelle : ni position, ni historique
 * détaillé, ni identifiant d'appareil. Seuls la version, le niveau d'Android,
 * le modèle, l'état du capteur et le nombre de journées suivies sont repris.
 */
object Diagnostics {
    fun summary(
        versionName: String,
        versionCode: Int,
        sdkInt: Int,
        device: String,
        status: TrackingStatus,
        daysTracked: Int,
    ): String =
        buildString {
            appendLine("ORBIT — diagnostic")
            appendLine("Version : $versionName ($versionCode)")
            appendLine("Android : API $sdkInt")
            appendLine("Appareil : ${device.ifBlank { "inconnu" }}")
            appendLine("Capteur de pas : ${if (status == TrackingStatus.SENSOR_UNAVAILABLE) "absent" else "disponible"}")
            appendLine("Suivi : ${statusLabel(status)}")
            append("Journées enregistrées : $daysTracked")
        }

    private fun statusLabel(status: TrackingStatus): String =
        when (status) {
            TrackingStatus.ACTIVE -> "actif"
            TrackingStatus.PAUSED -> "suspendu par l'utilisateur"
            TrackingStatus.PERMISSION_REQUIRED -> "permission de reconnaissance d'activité refusée"
            TrackingStatus.SENSOR_UNAVAILABLE -> "aucun capteur matériel détecté"
        }
}

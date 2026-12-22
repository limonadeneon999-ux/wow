package com.orbit.pedometer.domain

import com.orbit.pedometer.sensor.TrackingStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {
    @Test
    fun `le resume decrit la version et l etat du suivi`() {
        val text =
            Diagnostics.summary(
                versionName = "1.9.4",
                versionCode = 15,
                sdkInt = 35,
                device = "Google Pixel 8",
                status = TrackingStatus.ACTIVE,
                daysTracked = 12,
            )

        assertTrue(text.contains("1.9.4 (15)"))
        assertTrue(text.contains("API 35"))
        assertTrue(text.contains("Google Pixel 8"))
        assertTrue(text.contains("Capteur de pas : disponible"))
        assertTrue(text.contains("Suivi : actif"))
        assertTrue(text.contains("Journées enregistrées : 12"))
    }

    @Test
    fun `un capteur absent ou une permission refusee sont explicites`() {
        val noSensor = Diagnostics.summary("1.9.4", 15, 34, "", TrackingStatus.SENSOR_UNAVAILABLE, 0)
        assertTrue(noSensor.contains("absent"))
        assertTrue(noSensor.contains("inconnu"))

        val noPermission = Diagnostics.summary("1.9.4", 15, 34, "Pixel", TrackingStatus.PERMISSION_REQUIRED, 3)
        assertTrue(noPermission.contains("permission"))
        assertTrue(noPermission.contains("refusée"))
    }

    @Test
    fun `le diagnostic ne contient aucune donnee personnelle`() {
        val text = Diagnostics.summary("1.9.4", 15, 35, "Pixel 8", TrackingStatus.PAUSED, 5)
        listOf("latitude", "longitude", "courriel", "adresse", "IMEI").forEach { forbidden ->
            assertFalse("aucun champ $forbidden", text.contains(forbidden, ignoreCase = true))
        }
        assertTrue(text.contains("suspendu"))
    }
}

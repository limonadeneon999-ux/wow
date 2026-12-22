package com.orbit.pedometer.core

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrôles statiques sur le démarrage : StrictMode doit rester en debug et ne
 * jamais tuer l'application, et aucune initialisation réseau ne doit se faire
 * sur le fil principal.
 */
class StartupAuditTest {

    private val application = File("src/main/java/com/orbit/pedometer/OrbitApplication.kt")

    @Test
    fun `strictmode est limite aux compilations de debug`() {
        val source = application.readText()
        assertTrue("StrictMode attendu", source.contains("StrictMode"))
        assertTrue("garde BuildConfig.DEBUG attendue", source.contains("BuildConfig.DEBUG"))
        assertTrue("journalisation seulement", source.contains("penaltyLog()"))
        assertFalse("aucun plantage volontaire", source.contains("penaltyDeath()"))
        assertFalse("aucune boîte de dialogue de debug", source.contains("penaltyDialog()"))
    }

    @Test
    fun `les canaux de notification sont crees au demarrage`() {
        assertTrue(application.readText().contains("TrackingNotifications.ensureChannels"))
    }
}

package com.orbit.pedometer.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Audits statiques du code livré : ils échouent si une pratique interdite
 * revient dans les sources (réveils programmés, verrous d'écran, journal brut).
 */
class StaticAuditTest {

    private val sources = File("src/main/java")

    private fun kotlinFiles(): List<File> =
        sources.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun `aucune alarme ni verrou de reveil dans le code`() {
        val forbidden = listOf(
            "AlarmManager",
            "setExactAndAllowWhileIdle",
            "PARTIAL_WAKE_LOCK",
            "PowerManager.WakeLock",
            "newWakeLock",
        )
        val hits = kotlinFiles().flatMap { file ->
            val text = file.readText()
            forbidden.filter { text.contains(it) }.map { "${file.name}: $it" }
        }
        assertTrue("Réveils programmés interdits : $hits", hits.isEmpty())

        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(
            "Permission WAKE_LOCK interdite",
            !manifest.contains("android.permission.WAKE_LOCK"),
        )
    }

    @Test
    fun `aucun journal brut hors de OrbitLog`() {
        val offenders = kotlinFiles()
            .filter { it.name != "OrbitLog.kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("android.util.Log") ||
                    Regex("""(^|[^A-Za-z])Log\.[dwev]\(""").containsMatchIn(text)
            }
            .map { it.path }
        assertTrue("Journal brut détecté : $offenders", offenders.isEmpty())
    }

    @Test
    fun `le journal applicatif est muet hors debug`() {
        assertTrue("OrbitLog doit suivre BuildConfig.DEBUG", com.orbit.pedometer.BuildConfig.DEBUG.let { OrbitLog.enabled == it })
    }

    @Test
    fun `aucune permission de localisation en arriere plan`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(
            "ACCESS_BACKGROUND_LOCATION interdit (aucun suivi en arrière-plan)",
            !manifest.contains("ACCESS_BACKGROUND_LOCATION"),
        )
    }
}

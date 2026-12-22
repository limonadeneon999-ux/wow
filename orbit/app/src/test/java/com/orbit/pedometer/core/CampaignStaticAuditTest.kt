package com.orbit.pedometer.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Garde-fous statiques : le code source lui-même est inspecté. Ces règles
 * protègent la batterie et la confidentialité mieux qu'un commentaire.
 */
class CampaignStaticAuditTest {
    private val sources = File("src/main/java/com/orbit/pedometer")

    private fun kotlinFiles(): List<File> = sources.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun `aucune alarme ni wakelock dans l application`() {
        val banned =
            listOf(
                "AlarmManager",
                "setExactAndAllowWhileIdle",
                "PARTIAL_WAKE_LOCK",
                "PowerManager.WakeLock",
                "acquire(",
            )

        val offenders =
            kotlinFiles().flatMap { file ->
                val text = file.readText()
                banned.filter { text.contains(it) }.map { "${file.name} → $it" }
            }

        assertTrue("batterie : $offenders", offenders.isEmpty())
    }

    @Test
    fun `logcat n a qu une seule porte et elle est fermee en release`() {
        val offenders =
            kotlinFiles()
                .filter { it.name != "OrbitLog.kt" }
                .filter { it.readText().contains("android.util.Log") }
                .map { it.name }

        assertTrue("journaux directs : $offenders", offenders.isEmpty())
        val orbitLog = File(sources, "core/OrbitLog.kt").readText()
        assertTrue(orbitLog.contains("BuildConfig.DEBUG"))
    }

    @Test
    fun `aucun traqueur ni SDK publicitaire dans le code`() {
        val banned =
            listOf(
                "FirebaseAnalytics",
                "com.google.firebase.analytics",
                "com.facebook.ads",
                "AppLovin",
                "io.adjust",
                "com.amplitude",
                "sentry",
                "crashlytics",
            )

        val offenders =
            kotlinFiles().flatMap { file ->
                val text = file.readText()
                banned.filter { text.contains(it, ignoreCase = true) }.map { "${file.name} → $it" }
            }

        assertTrue("traqueur détecté : $offenders", offenders.isEmpty())
    }

    @Test
    fun `le seul client HTTP sert les tuiles de carte et rien d autre`() {
        // La carte est une fonction visible : elle a besoin d'un client HTTP.
        // Ce client doit rester confiné au moteur de carte, sans journalisation
        // des requêtes ni cookie persistant.
        val offenders =
            kotlinFiles()
                .filter { it.readText().contains("OkHttpClient") }
                .map { it.name }
                .filter { it != "OrbitApplication.kt" }
        assertTrue("client HTTP hors du moteur de carte : $offenders", offenders.isEmpty())

        val application = File(sources, "OrbitApplication.kt").readText()
        assertTrue(!application.contains("HttpLoggingInterceptor"))
        assertTrue(!application.contains("CookieJar"))
        assertTrue(application.contains("User-Agent"))
    }

    @Test
    fun `databaseBuilder n autorise jamais de migration destructive`() {
        val text = File(sources, "data/db/OrbitDatabase.kt").readText()

        assertTrue(text.contains("addMigrations("))
        assertTrue(!text.contains("fallbackToDestructiveMigration"))
    }
}

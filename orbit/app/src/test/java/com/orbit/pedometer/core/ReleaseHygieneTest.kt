package com.orbit.pedometer.core

import com.orbit.pedometer.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Garde-fous de version publiée : aucun journal en release, un seul point
 * d'écriture logcat, et aucune trace de données fictives dans le code source.
 */
class ReleaseHygieneTest {
    private val sourceRoot = File("src/main/java/com/orbit/pedometer")

    @Test
    fun `le journal suit le mode de compilation`() {
        assertEquals(BuildConfig.DEBUG, OrbitLog.enabled)
    }

    @Test
    fun `aucun log direct en dehors du journal applicatif`() {
        val offenders =
            sourceRoot.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filter { it.name != "OrbitLog.kt" }
                .filter { file ->
                    val text = file.readText()
                    text.contains("android.util.Log") ||
                        Regex("(?<!Orbit)Log\\.[dwe]\\(").containsMatchIn(text)
                }
                .map { it.path }
                .toList()
        assertTrue("Logs directs trouvés : $offenders", offenders.isEmpty())
    }

    @Test
    fun `aucune donnee de demonstration dans le code de production`() {
        // L'aléatoire visuel (particules) est permis ; jamais dans les données.
        val dataPackages = listOf("data", "domain", "sensor")
        val offenders =
            sourceRoot.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filter { file -> dataPackages.any { file.path.contains("/$it/") } }
                .filter { file ->
                    !file.path.contains("Demo") && !file.path.contains("demo") &&
                        Regex("\\bRandom\\b").containsMatchIn(file.readText())
                }
                .map { it.path }
                .toList()
        assertTrue("Aléatoire trouvé en production : $offenders", offenders.isEmpty())
    }
}

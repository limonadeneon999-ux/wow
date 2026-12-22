package com.orbit.pedometer.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Garde-fou statique : l'anneau mémorise sa cible d'animation et l'accueil
 * mémorise les séries de graphiques. Sans cela, chaque recomposition relance
 * les animations et recalcule les séries (mesuré à la main avec le profileur,
 * non reproductible dans cet environnement sans appareil).
 */
class RingMemoTest {

    private val root = File("src/main/java/com/orbit/pedometer/ui")

    @Test
    fun `la cible de l anneau est memorisee sur les pas et l objectif`() {
        val text = File(root, "components/OrbitRing.kt").readText()
        assertTrue(text.contains("remember(steps, goal)"))
        assertTrue(text.contains("animateFloatAsState"))
    }

    @Test
    fun `les series de l accueil sont memorisees sur les donnees`() {
        val text = File(root, "screens/HomeScreen.kt").readText()
        assertTrue(text.contains("remember("))
        assertTrue(text.contains("remember(state.stats.days"))
        assertTrue(text.contains("remember(state.today, state.todaySteps"))
    }
}

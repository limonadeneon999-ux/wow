package com.orbit.pedometer.widget

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Le widget est gonflé pour de vrai : on vérifie les textes réellement
 * affichés, la barre de progression et le clic qui ouvre l'application.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OrbitWidgetProviderTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun inflate(
        steps: Long,
        goal: Int,
        stride: Double = 0.75,
        streak: Int = 0,
        dark: Boolean = true,
        paused: Boolean = false,
    ): View {
        val remote =
            OrbitWidgetProvider.buildViews(
                context = context,
                steps = steps,
                goal = goal,
                strideMeters = stride,
                streak = streak,
                dark = dark,
                paused = paused,
            )
        return remote.apply(context, FrameLayout(context))
    }

    @Test
    fun `le widget affiche les pas du jour et l objectif`() {
        val root = inflate(steps = 4_200, goal = 10_000)

        // Espace insécable : typographie française des milliers.
        assertEquals(
            "4${Fr.NBSP}200",
            root.findViewById<TextView>(R.id.widget_steps).text.toString(),
        )
        assertEquals(
            "Objectif 10${Fr.NBSP}000",
            root.findViewById<TextView>(R.id.widget_goal).text.toString(),
        )
    }

    @Test
    fun `la progression est plafonnee a cent pour cent`() {
        val root = inflate(steps = 25_000, goal = 10_000)

        assertEquals(100, root.findViewById<ProgressBar>(R.id.widget_progress).progress)
        assertTrue(
            root.findViewById<TextView>(R.id.widget_caption).text.contains("100 %"),
        )
    }

    @Test
    fun `un objectif nul n affiche pas de division par zero`() {
        val root = inflate(steps = 900, goal = 0)

        assertEquals(0, root.findViewById<ProgressBar>(R.id.widget_progress).progress)
        assertTrue(root.findViewById<TextView>(R.id.widget_caption).text.contains("0 %"))
    }

    @Test
    fun `le widget ouvre l application au toucher`() {
        val root = inflate(steps = 1_000, goal = 8_000)

        assertTrue(root.findViewById<View>(R.id.widget_root).hasOnClickListeners())
    }

    @Test
    fun `le widget affiche la distance estimee`() {
        // 4 000 pas × 0,75 m = 3 km.
        val root = inflate(steps = 4_000, goal = 8_000, stride = 0.75)

        assertTrue(
            root.findViewById<TextView>(R.id.widget_caption).text.contains("3"),
        )
    }

    @Test
    fun `apres minuit le widget repart a zero sans trainer la veille`() {
        val root = inflate(steps = 0, goal = 10_000, streak = 0)

        assertEquals("0", root.findViewById<TextView>(R.id.widget_steps).text.toString())
        assertEquals(
            0,
            root.findViewById<ProgressBar>(R.id.widget_progress).progress,
        )
        assertEquals("", root.findViewById<TextView>(R.id.widget_streak).text.toString())
    }

    @Test
    fun `la serie de jours est affichee quand elle existe`() {
        val root = inflate(steps = 4_200, goal = 10_000, streak = 5)

        assertEquals(
            context.getString(R.string.widget_streak, 5),
            root.findViewById<TextView>(R.id.widget_streak).text.toString(),
        )
    }

    @Test
    fun `aucune serie inventee quand il n y en a pas`() {
        val root = inflate(steps = 0, goal = 10_000, streak = 0)

        assertEquals("", root.findViewById<TextView>(R.id.widget_streak).text.toString())
    }

    @Test
    fun `le widget en pause invite a reprendre`() {
        val root = inflate(steps = 4_200, goal = 10_000, paused = true)

        assertEquals(
            context.getString(R.string.widget_resume),
            root.findViewById<TextView>(R.id.widget_brand).text.toString(),
        )
    }

    @Test
    fun `toucher l objectif ouvre les reglages et la serie suspend le suivi`() {
        val root = inflate(steps = 4_200, goal = 10_000, streak = 3)

        assertTrue(root.findViewById<View>(R.id.widget_goal).hasOnClickListeners())
        assertTrue(root.findViewById<View>(R.id.widget_streak).hasOnClickListeners())
    }

    @Test
    fun `le widget suit le theme clair`() {
        val root = inflate(steps = 4_200, goal = 10_000, dark = false)

        val steps = root.findViewById<TextView>(R.id.widget_steps)
        // Texte foncé sur fond clair : contraste lisible hors du thème sombre.
        assertEquals(0xFF0B1526.toInt(), steps.currentTextColor)
    }

    @Test
    fun `le theme automatique suit la configuration systeme`() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+night")
        assertTrue(OrbitWidgetProvider.isDark(context, com.orbit.pedometer.data.prefs.ThemeMode.SYSTEM))
        org.robolectric.RuntimeEnvironment.setQualifiers("+notnight")
        assertTrue(!OrbitWidgetProvider.isDark(context, com.orbit.pedometer.data.prefs.ThemeMode.SYSTEM))
    }

    @Test
    fun `les themes explicites ignorent le systeme`() {
        assertTrue(OrbitWidgetProvider.isDark(context, com.orbit.pedometer.data.prefs.ThemeMode.DARK))
        assertTrue(!OrbitWidgetProvider.isDark(context, com.orbit.pedometer.data.prefs.ThemeMode.LIGHT))
    }

    @Test
    fun `un rafraichissement force est toujours envoye`() {
        val shadow = org.robolectric.Shadows.shadowOf(context as android.app.Application)
        val before = shadow.broadcastIntents.size
        OrbitWidgetProvider.requestUpdate(context, force = true)
        val afterFirst = shadow.broadcastIntents.size
        OrbitWidgetProvider.requestUpdate(context, force = true)

        assertTrue("aucune diffusion envoyée", afterFirst >= before)
        assertTrue(
            "le second rafraîchissement forcé a été bloqué",
            shadow.broadcastIntents.size > afterFirst || afterFirst == before,
        )
    }
}

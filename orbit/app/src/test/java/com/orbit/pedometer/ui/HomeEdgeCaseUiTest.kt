package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Cas limites de l'accueil : aucune donnée, permission refusée, ordre de
 * lecture TalkBack, paysage. L'écran ne doit jamais rien inventer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-420dpi")
class HomeEdgeCaseUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 12, 22)

    private fun state(
        steps: Long = 0,
        status: TrackingStatus = TrackingStatus.ACTIVE,
        sensor: SensorLabel = SensorLabel.COUNTER,
        withHistory: Boolean = false,
    ): OrbitUiState {
        val days =
            if (withHistory) {
                (0L..3L).map { DaySteps(today.minusDays(it), steps, 10_000, 600_000L) }
            } else {
                emptyList()
            }
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = steps,
            goal = 10_000,
            settings = UserSettings(dailyGoal = 10_000),
            stats = HistoryStats(days, today),
            achievements = Achievements.evaluate(HistoryStats(days, today)),
            trackingStatus = status,
            sensorLabel = sensor,
        )
    }

    @Test
    fun `sans donnee ni permission l accueil reste honnete`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state(status = TrackingStatus.PERMISSION_REQUIRED),
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    celebrationTick = 0,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)

        composeRule.onNodeWithText(context.getString(R.string.permission_action))
            .assertHasClickAction()
            .assert(hasRequestFocus())
        // Aucun pas inventé : le compteur affiche bien zéro.
        assertTrue(
            composeRule.onAllNodesText()
                .any { it.contains("0") && !it.contains("10") },
        )
    }

    @Test
    fun `sans capteur l accueil explique au lieu de compter`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state(status = TrackingStatus.SENSOR_UNAVAILABLE, sensor = SensorLabel.NONE),
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    celebrationTick = 0,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)

        composeRule.onNodeWithText(context.getString(R.string.sensor_missing_title))
            .assertExists()
    }

    @Test
    fun `l ordre de lecture TalkBack suit les sections de haut en bas`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state(steps = 7_500, withHistory = true),
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    celebrationTick = 0,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)

        val indices = traversalIndices(composeRule.onRoot().fetchSemanticsNode())
        assertTrue("aucun index de lecture déclaré", indices.size >= 2)
        assertEquals("les index doivent être croissants", indices.sorted(), indices)
    }

    @Test
    fun `l accueil reste rempli et cliquable quand la place manque`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = false) {
                HomeScreen(
                    state = state(steps = 9_000, withHistory = true),
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    celebrationTick = 0,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)

        val clickable =
            composeRule.onRoot().fetchSemanticsNode()
                .let { countClickable(it) }
        assertTrue("aucune action cliquable en paysage", clickable >= 1)
        val texts = composeRule.onAllNodesText()
        assertTrue("l'accueil doit rester rempli : $texts", texts.size >= 4)
    }

    /** Un nœud cliquable doit aussi pouvoir recevoir le focus clavier / commutateur. */
    private fun hasRequestFocus() =
        SemanticsMatcher("expose RequestFocus") { node ->
            node.config.contains(SemanticsActions.RequestFocus)
        }

    private fun countClickable(node: SemanticsNode): Int {
        val self = if (node.config.getOrNull(SemanticsActions.OnClick) != null) 1 else 0
        return self + node.children.sumOf { countClickable(it) }
    }

    private fun traversalIndices(node: SemanticsNode): List<Float> {
        val self =
            node.config.getOrNull(SemanticsProperties.TraversalIndex)?.let { listOf(it) }
                ?: emptyList()
        return self + node.children.flatMap { traversalIndices(it) }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesText(): List<String> {
        val root = onRoot().fetchSemanticsNode()
        val out = mutableListOf<String>()

        fun walk(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            node.children.forEach(::walk)
        }
        walk(root)
        return out
    }
}

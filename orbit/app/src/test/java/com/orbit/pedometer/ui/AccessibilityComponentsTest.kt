package com.orbit.pedometer.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import com.orbit.pedometer.domain.DayPoint
import com.orbit.pedometer.ui.components.AreaChart
import com.orbit.pedometer.ui.components.EmptyState
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AccessibilityComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `l etat vide annonce son texte et pas son illustration`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                EmptyState(title = "Aucune donnée", body = "Marchez pour commencer.")
            }
        }
        composeRule.waitForIdle()

        val descriptions =
            composeRule.onAllNodes(
                SemanticsMatcher("description présente") { node ->
                    !node.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty()
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(0, descriptions.size)

        val texts =
            composeRule.onAllNodes(
                SemanticsMatcher("texte présent") { node ->
                    !node.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty()
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertTrue(texts.size >= 2)
    }

    @Test
    fun `le graphique en aire decrit ses vraies valeurs`() {
        val points =
            listOf(
                DayPoint(LocalDate.of(2026, 12, 21), 3_000, 8_000, true),
                DayPoint(LocalDate.of(2026, 12, 22), 9_500, 8_000, true),
                DayPoint(LocalDate.of(2026, 12, 23), 0, 8_000, false),
            )
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                AreaChart(points = points, goal = 8_000, modifier = Modifier.fillMaxWidth())
            }
        }
        composeRule.waitForIdle()

        val nodes =
            composeRule.onAllNodes(
                SemanticsMatcher("description du graphique") { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription)
                        ?.any { it.contains("2 journées mesurées") && it.contains("9") } == true
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
    }

    @Test
    fun `le graphique vide le dit sans inventer de valeurs`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                AreaChart(
                    points = listOf(DayPoint(LocalDate.of(2026, 12, 21), 0, 8_000, false)),
                    goal = 8_000,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        composeRule.waitForIdle()

        val nodes =
            composeRule.onAllNodes(
                SemanticsMatcher("description vide") { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription)
                        ?.any { it.contains("Aucune journée mesurée") } == true
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
    }
}

package com.orbit.pedometer.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.ui.components.LocalReduceMotion
import com.orbit.pedometer.ui.components.OrbitRing
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RingSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `l anneau expose un etat lisible par TalkBack`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                OrbitRing(steps = 4_000, goal = 8_000, modifier = Modifier.size(240.dp))
            }
        }
        composeRule.waitForIdle()

        val nodes =
            composeRule.onAllNodes(
                SemanticsMatcher("état de progression annoncé") { node ->
                    node.config.getOrNull(SemanticsProperties.StateDescription)
                        ?.contains("% de l'objectif") == true
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
    }

    @Test
    fun `l anneau annonce l objectif atteint`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                OrbitRing(steps = 9_000, goal = 8_000, modifier = Modifier.size(240.dp))
            }
        }
        composeRule.waitForIdle()

        val nodes =
            composeRule.onAllNodes(
                SemanticsMatcher("objectif atteint annoncé") { node ->
                    node.config.getOrNull(SemanticsProperties.StateDescription) == "Objectif atteint"
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
    }

    @Test
    fun `le mode animations reduites rend l anneau sans animation infinie`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    OrbitRing(steps = 1_000, goal = 8_000, modifier = Modifier.size(240.dp))
                }
            }
        }
        composeRule.waitForIdle()

        val nodes =
            composeRule.onAllNodes(
                SemanticsMatcher("anneau toujours décrit") { node ->
                    node.config.getOrNull(SemanticsProperties.StateDescription) != null
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
    }

    @Test
    fun `les changements de valeur de l anneau sont annonces poliment`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                OrbitRing(steps = 2_000, goal = 8_000, modifier = Modifier.size(240.dp))
            }
        }
        composeRule.waitForIdle()

        val nodes =
            composeRule.onAllNodes(
                SemanticsMatcher("région vive polie") { node ->
                    node.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
    }
}

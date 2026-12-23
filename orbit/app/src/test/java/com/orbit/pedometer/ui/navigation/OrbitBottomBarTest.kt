package com.orbit.pedometer.ui.navigation

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * La barre du bas est le seul point d'entrée vers le mode marche : si un onglet
 * disparaît, la fonctionnalité devient inatteignable. Ces tests figent donc la
 * liste des onglets et la pastille de marche en cours.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class OrbitBottomBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun render(
        currentRoute: String? = OrbitDestination.HOME.route,
        walkActive: Boolean = false,
        onNavigate: (OrbitDestination) -> Unit = {},
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                OrbitBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = onNavigate,
                    walkActive = walkActive,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun `les cinq onglets sont présents dont la marche`() {
        render()
        val labels = listOf("Accueil", "Statistiques", "Marche", "Historique", "Réussites")
        labels.forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        assertEquals(5, OrbitDestination.entries.size)
    }

    @Test
    fun `l'onglet marche remonte bien la destination marche`() {
        var navigated: OrbitDestination? = null
        render(onNavigate = { navigated = it })

        composeRule.onNodeWithText("Marche").performClick()

        assertEquals(OrbitDestination.WALK, navigated)
        assertEquals("marche", OrbitDestination.WALK.route)
    }

    @Test
    fun `la destination courante est marquée sélectionnée`() {
        render(currentRoute = OrbitDestination.WALK.route)

        composeRule.onNodeWithText("Marche").assertIsSelected()
    }

    @Test
    fun `une marche active affiche la pastille sur l'onglet marche`() {
        render(walkActive = true)

        composeRule.onNodeWithContentDescription("Marche en cours").assertIsDisplayed()
    }

    @Test
    fun `sans marche active aucune pastille n'est affichée`() {
        render(walkActive = false)

        composeRule.onNodeWithContentDescription("Marche en cours").assertDoesNotExist()
    }

    @Test
    fun `la route de marche de la navigation est celle de l'onglet`() {
        assertEquals(OrbitDestination.WALK.route, WALK_ROUTE)
        assertEquals(listOf("accueil", "statistiques", "marche", "historique", "reussites"), OrbitDestination.entries.map { it.route })
    }
}

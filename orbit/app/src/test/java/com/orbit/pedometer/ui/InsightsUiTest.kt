package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.AchievementsScreen
import com.orbit.pedometer.ui.screens.HistoryScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.screens.StatsScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Vérifie dans l'arbre de sémantique réel les nouveautés de la V1.3. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-420dpi")
class InsightsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 22)

    private fun day(offset: Long, steps: Long) =
        DaySteps(today.minusDays(offset), steps, 10_000, activeMillis = steps * 400)

    private fun state(
        days: List<DaySteps>,
        hour: Int = 9,
        todaySteps: Long = 0L,
        goal: Int = 10_000,
        strideMeters: Double = UserSettings().strideMeters,
    ): OrbitUiState {
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = todaySteps,
            goal = goal,
            settings = UserSettings(dailyGoal = goal, strideMeters = strideMeters),
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = TrackingStatus.ACTIVE,
            hour = hour,
        )
    }

    private fun home(state: OrbitUiState) {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    celebrationTick = 0,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `la salutation du matin est affichee`() {
        home(state(listOf(day(0, 4_000)), hour = 9))

        composeRule.onNodeWithText("Bonjour", substring = true).assertExists()
    }

    @Test
    fun `la salutation du soir est affichee`() {
        home(state(listOf(day(0, 4_000)), hour = 21))

        composeRule.onNodeWithText("Bonsoir", substring = true).assertExists()
    }

    @Test
    fun `la pastille de serie apparait a partir de deux jours`() {
        home(state(listOf(day(0, 5_000), day(1, 6_000), day(2, 7_000))))

        composeRule.onNodeWithContentDescription("Série de 3 jours").assertExists()
    }

    @Test
    fun `aucune pastille pour une seule journee`() {
        home(state(listOf(day(0, 5_000))))

        val pill = composeRule.onAllNodesWithContentDescription("Série de", substring = true)
        assertTrue(pill.fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `la grille de constance annonce son resume`() {
        home(state(listOf(day(0, 5_000), day(1, 12_000), day(2, 3_000))))

        composeRule
            .onNodeWithContentDescription("jours mesurés sur douze semaines", substring = true)
            .assertExists()
    }

    @Test
    fun `l historique resume le mois affiche`() {
        val days = listOf(day(0, 9_000), day(1, 7_000), day(2, 11_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HistoryScreen(state = state(days))
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total").assertExists()
        composeRule.onNodeWithText("Moyenne").assertExists()
        composeRule.onNodeWithText("Objectifs").assertExists()
        composeRule.onNodeWithText(Fr.number(27_000L)).assertExists()
    }

    @Test
    fun `les statistiques montrent la journee type et le profil`() {
        val days = listOf(day(0, 9_000), day(1, 5_000), day(2, 11_000), day(3, 7_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Journée type", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Médiane réelle", substring = true).assertExists()
        composeRule
            .onNodeWithContentDescription("Profil de la semaine", substring = true)
            .assertExists()
    }

    @Test
    fun `l accueil annonce les pas restants puis l objectif atteint`() {
        home(state(listOf(day(1, 8_000)), todaySteps = 4_000, goal = 10_000))

        composeRule.onNodeWithText("Encore", substring = true).assertExists()
        composeRule.onNodeWithText("vs hier", substring = true).assertExists()
    }

    @Test
    fun `l accueil celebre l objectif atteint`() {
        home(state(listOf(day(1, 8_000)), todaySteps = 12_000, goal = 10_000))

        composeRule.onAllNodesWithText("Objectif atteint").fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        assertTrue(
            composeRule.onAllNodesWithText("Encore", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun `l historique affiche le meilleur jour du mois`() {
        val days = listOf(day(0, 9_000), day(1, 7_000), day(2, 11_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { HistoryScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Meilleur jour du mois", substring = true, ignoreCase = true).assertExists()
    }

    @Test
    fun `une reussite proche porte la pastille presque`() {
        val days = listOf(day(0, 9_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { AchievementsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        assertTrue(
            composeRule.onAllNodesWithText("Presque").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `les reglages proposent de retablir la foulee suggeree`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(listOf(day(0, 4_000)), strideMeters = 0.9),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Rétablir", substring = true).assertExists()
    }

    @Test
    fun `les statistiques affichent regularite et meilleures journees`() {
        val days = listOf(day(0, 9_000), day(1, 5_000), day(2, 11_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Régularité", substring = true).assertExists()
        composeRule.onNodeWithText("Vos meilleures journées", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("1. ", substring = true).assertExists()
    }

    @Test
    fun `l accueil propose de partager et de copier le resume`() {
        home(state(listOf(day(1, 8_000)), todaySteps = 4_000))

        composeRule.onNodeWithText("Résumé du jour", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Partager").assertExists()
        composeRule.onNodeWithText("Copier").assertExists()
    }

    @Test
    fun `les reussites proposent le tri et comptent les presque`() {
        val days = listOf(day(0, 9_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { AchievementsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Proches d'abord").assertExists()
        composeRule.onNodeWithText("presque débloquées", substring = true).assertExists()
    }

    @Test
    fun `l historique offre les raccourcis de periode`() {
        val days = listOf(day(0, 9_000), day(1, 7_000), day(2, 11_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { HistoryScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Cette semaine").assertExists()
        composeRule.onNodeWithText("Ce mois").assertExists()
        composeRule.onNodeWithText("Cette année").performClick()
        composeRule.waitForIdle()
        // Janvier de l'année en cours est affiché après le raccourci.
        composeRule.onNodeWithText("Janvier 2026", substring = true).assertExists()
    }

    @Test
    fun `les statistiques affichent la synthese et les reperes`() {
        val days = listOf(day(0, 9_000), day(1, 5_000), day(2, 11_000), day(3, 7_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Cette semaine", substring = true, ignoreCase = true).assertExists()
        assertTrue(
            composeRule.onAllNodesWithText("Meilleure semaine", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.onNodeWithText("Jour le plus actif", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("±", substring = true).assertExists()
    }

    @Test
    fun `les statistiques affichent objectif hebdomadaire et repartition`() {
        val days = listOf(day(0, 9_000), day(1, 5_000), day(2, 11_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Objectif de la semaine", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Répartition des journées", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Objectif atteint", substring = true, ignoreCase = true).assertExists()
    }

    @Test
    fun `les parametres exposent objectif hebdomadaire et contraste eleve`() {
        var weekly = 0
        var contrast: Boolean? = null
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(listOf(day(1, 8_000))),
                    onBack = {},
                    onSetGoal = {},
                    onSetWeeklyGoal = { weekly = it },
                    onSetHighContrast = { contrast = it },
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Objectif de la semaine", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithContentDescription("Augmenter l'objectif hebdomadaire").performClick()
        assertEquals(53_500, weekly)

        composeRule.onNodeWithText("Contraste élevé", substring = true).assertExists()
        composeRule.onNode(hasText("Contraste élevé", substring = true))
            .performScrollTo()
            .performClick()
        assertEquals(true, contrast)
    }

    @Test
    fun `l historique propose de revenir a aujourd hui`() {
        val days = listOf(day(0, 9_000), day(1, 7_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { HistoryScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Cette année").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aujourd'hui").assertExists()
        composeRule.onNodeWithText("Aujourd'hui").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aujourd'hui").assertDoesNotExist()
    }

    @Test
    fun `les reperes affichent les records du mois et le total`() {
        val days = listOf(day(0, 9_000), day(1, 12_000), day(2, 5_000))
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Records battus ce mois", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Depuis le début", substring = true, ignoreCase = true).assertExists()
    }

    @Test
    fun `la faq des parametres se deplie`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(listOf(day(1, 8_000))),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Pourquoi mes pas ne bougent pas ?").assertExists()
        composeRule.onNodeWithText("Comment sauvegarder mes données ?").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Exporter en CSV", substring = true).assertExists()
    }

    @Test
    fun `les reperes affichent meilleur mois trimestre et annee precedente`() {
        val days = listOf(
            DaySteps(LocalDate.of(2025, 12, 10), 11_000, 10_000, 0L),
            day(3, 9_000),
            day(2, 12_000),
            day(1, 7_000),
        )
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = state(days)) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Meilleur mois", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Meilleur trimestre", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Même mois l'an dernier", substring = true, ignoreCase = true).assertExists()
        composeRule.onNodeWithText("Écart à votre moyenne", substring = true, ignoreCase = true).assertExists()
    }

    @Test
    fun `les parametres proposent les couleurs du systeme`() {
        var dynamic: Boolean? = null
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(listOf(day(1, 8_000))),
                    onBack = {},
                    onSetGoal = {},
                    onSetDynamicColor = { dynamic = it },
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Couleurs du système", substring = true, ignoreCase = true).assertExists()
        composeRule.onNode(hasText("Couleurs du système", substring = true))
            .performScrollTo()
            .performClick()
        assertEquals(true, dynamic)
    }

    @Test
    fun `les parametres proposent de reduire les animations`() {
        var reduce: Boolean? = null
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(listOf(day(1, 8_000))),
                    onBack = {},
                    onSetGoal = {},
                    onSetReduceMotion = { reduce = it },
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Réduire les animations", substring = true, ignoreCase = true).assertExists()
        composeRule.onNode(hasText("Réduire les animations", substring = true))
            .performScrollTo()
            .performClick()
        assertEquals(true, reduce)
    }

    @Test
    fun `une journee estimee est signalee explicitement`() {
        val estimee = DaySteps(today, 5_000, 10_000, activeMillis = 0, approximate = true)
        home(state(listOf(estimee)))

        composeRule
            .onNodeWithText("Certaines heures ont été estimées", substring = true)
            .assertExists()
    }

    @Test
    fun `l ordre de lecture de l accueil est explicite`() {
        home(state(listOf(day(0, 4_000))))

        val indices = composeRule.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher("index de lecture") { node ->
                node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TraversalIndex) != null
            },
            useUnmergedTree = true,
        ).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TraversalIndex)
        }.sorted()

        assertEquals(listOf(0f, 1f), indices)
    }
}

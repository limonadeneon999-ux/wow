package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.AchievementsScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.screens.StatsScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Non-régressions de finition : bornes du réglage d'objectif, copie neutre de la
 * carte « Hier » et libellé des succès débloqués. Chaque test décrit un défaut
 * constaté sur les captures avant correction.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class PolishUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 12, 22)

    private fun state(
        steps: Long = 8_400,
        goal: Int = 10_000,
        yesterday: Long = 7_200,
    ): OrbitUiState {
        val days =
            listOf(
                DaySteps(today, steps, goal, 42 * 60_000L),
                DaySteps(today.minusDays(1), yesterday, goal, 35 * 60_000L),
            )
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = steps,
            goal = goal,
            settings = UserSettings(dailyGoal = goal),
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = TrackingStatus.ACTIVE,
        )
    }

    private fun renderSettings(
        state: OrbitUiState,
        onSetGoal: (Int) -> Unit = {},
    ) {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onSetGoal = onSetGoal,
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
    }

    @Test
    fun `le bouton moins est desactive a l objectif minimal`() {
        renderSettings(state(goal = UserSettings.MIN_GOAL))
        composeRule.onNodeWithContentDescription(context.getString(R.string.settings_goal_decrease))
            .assertIsNotEnabled()
    }

    @Test
    fun `le bouton plus est desactive a l objectif maximal`() {
        renderSettings(state(goal = UserSettings.MAX_GOAL))
        composeRule.onNodeWithContentDescription(context.getString(R.string.settings_goal_increase))
            .assertIsNotEnabled()
    }

    @Test
    fun `une pastille d objectif applique sa valeur`() {
        var goal = 10_000
        renderSettings(state(goal = goal)) { goal = it }
        composeRule.onNodeWithText(Fr.number(12_500)).performScrollTo().performClick()
        assertEquals(12_500, goal)
    }

    @Test
    fun `hier affiche un pourcentage neutre quand l objectif n est pas atteint`() {
        composeRule.setContent { OrbitTheme(darkTheme = true) { StatsScreen(state(yesterday = 7_200)) } }
        composeRule.waitForIdle()
        val attendu = context.getString(R.string.percent_of_goal, Fr.percent(0.72f))
        composeRule.onAllNodesWithText(attendu).fetchSemanticsNodes().let {
            assertEquals("la carte Hier doit afficher « $attendu »", 1, it.size)
        }
        // Les libellés de la légende du beignet restent inchangés : on vérifie
        // seulement que le pourcentage apparaît une fois (carte « Hier »).
    }

    @Test
    fun `hier affiche objectif atteint quand l objectif est depasse`() {
        composeRule.setContent { OrbitTheme(darkTheme = true) { StatsScreen(state(yesterday = 12_000)) } }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(context.getString(R.string.goal_reached)).fetchSemanticsNodes().let {
            assertEquals("la carte Hier doit annoncer l'objectif atteint", true, it.isNotEmpty())
        }
        val percent = context.getString(R.string.percent_of_goal, Fr.percent(0.72f))
        composeRule.onAllNodesWithText(percent).fetchSemanticsNodes().let {
            assertEquals("aucun pourcentage quand l'objectif est atteint", 0, it.size)
        }
    }

    @Test
    fun `un succes debloque porte le badge Debloquee`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { AchievementsScreen(state(steps = 12_000)) }
        }
        composeRule.waitForIdle()
        val badge = context.getString(R.string.achievement_unlocked)
        composeRule.onAllNodesWithText(badge).fetchSemanticsNodes().let {
            assertEquals("au moins un succès débloqué doit porter le badge", true, it.isNotEmpty())
        }
        composeRule.onAllNodesWithText(context.getString(R.string.goal_reached))
            .fetchSemanticsNodes()
            .let { assertEquals("le badge ne doit pas dire « Objectif atteint »", 0, it.size) }
    }
}

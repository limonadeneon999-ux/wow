package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.HistoryScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import java.time.LocalDate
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

    private fun state(days: List<DaySteps>, hour: Int = 9): OrbitUiState {
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = if (days.any { it.date == today }) 0L else 0L,
            goal = 10_000,
            settings = UserSettings(dailyGoal = 10_000),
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
}

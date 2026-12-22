package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.Insights
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.components.OrbitBackground
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Mise en page de l'accueil sur la largeur du Pixel 8 (411 dp) : la date ne doit
 * jamais passer sous la pastille de série, et les tuiles s'empilent à 200 %.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class HomeResponsiveTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 12, 22)

    private fun state(): OrbitUiState {
        val days =
            listOf(
                DaySteps(today, 8_400, 10_000, 42 * 60_000L),
                DaySteps(today.minusDays(1), 7_200, 10_000, 35 * 60_000L),
            )
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = 8_400,
            goal = 10_000,
            settings = UserSettings(dailyGoal = 10_000),
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = TrackingStatus.ACTIVE,
            hour = 14,
        )
    }

    private fun render(fontScale: Float) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                OrbitTheme(darkTheme = true) {
                    OrbitBackground(Modifier.fillMaxSize()) {
                        HomeScreen(state(), {}, {}, {}, {}, {}, celebrationTick = 0)
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_500)
    }

    @Test
    fun `la date ne passe pas sous la pastille a 100 pour cent`() {
        render(fontScale = 1f)
        val date = composeRule.onNodeWithText(Insights.greeting(14), substring = true).getUnclippedBoundsInRoot()
        val pill =
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.streak_pill_day, 2), substring = true)
                .getUnclippedBoundsInRoot()
        assertTrue(
            "la date (droite ${date.right}) chevauche la pastille (gauche ${pill.left})",
            date.right <= pill.left,
        )
    }

    @Test
    fun `les tuiles s empilent a 200 pour cent`() {
        render(fontScale = 2f)
        val distance = composeRule.onNodeWithText(context.getString(R.string.distance_label)).getUnclippedBoundsInRoot()
        val active = composeRule.onNodeWithText(context.getString(R.string.active_time_label)).getUnclippedBoundsInRoot()
        val goal = composeRule.onNodeWithText(context.getString(R.string.goal_label)).getUnclippedBoundsInRoot()
        assertTrue("les tuiles doivent être l'une sous l'autre", active.top >= distance.bottom)
        assertTrue("les tuiles doivent être l'une sous l'autre", goal.top >= active.bottom)
        // Empilées, les tuiles partagent la même marge gauche.
        assertTrue("les tuiles doivent partager la marge gauche", distance.left == active.left)
    }
}

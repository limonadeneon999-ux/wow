package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.HistoryScreen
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
 * Les trois raccourcis de période doivent tenir sur une seule ligne à la largeur
 * du Pixel 8 : un libellé qui passe à deux lignes casse l'alignement du calendrier.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class HistoryLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: android.content.Context get() = ApplicationProvider.getApplicationContext()

    private fun state(): OrbitUiState {
        val today = LocalDate.of(2026, 12, 22)
        val days = listOf(DaySteps(today, 8_400, 10_000, 42 * 60_000L))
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

    @Test
    fun `les raccourcis de periode tiennent sur une ligne`() {
        composeRule.setContent { OrbitTheme(darkTheme = true) { HistoryScreen(state()) } }
        composeRule.waitForIdle()
        val week = composeRule.onNodeWithText(context.getString(R.string.history_quick_week)).getUnclippedBoundsInRoot()
        val month = composeRule.onNodeWithText(context.getString(R.string.history_quick_month)).getUnclippedBoundsInRoot()
        val year = composeRule.onNodeWithText(context.getString(R.string.history_quick_year)).getUnclippedBoundsInRoot()
        assertEquals("les trois raccourcis doivent être alignés", week.top, month.top)
        assertEquals("les trois raccourcis doivent être alignés", week.top, year.top)
        // Deux lignes de texte dépasseraient 60 dp de haut.
        assertTrue("raccourci sur deux lignes (${week.height})", week.height < 60.dp)
    }
}

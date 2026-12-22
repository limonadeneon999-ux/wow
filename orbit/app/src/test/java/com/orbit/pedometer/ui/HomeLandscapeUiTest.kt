package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Rotation : le même accueil, dans une fenêtre paysage de Pixel 8 (411 × 914 dp). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w914dp-h411dp-420dpi")
class HomeLandscapeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `l accueil se rend en paysage sans perdre son contenu`() {
        val today = LocalDate.of(2026, 12, 22)
        val days = (0L..3L).map { DaySteps(today.minusDays(it), 8_000L, 10_000, 600_000L) }
        val stats = HistoryStats(days, today)

        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state =
                        OrbitUiState(
                            loading = false,
                            today = today,
                            todaySteps = 8_000,
                            goal = 10_000,
                            settings = UserSettings(dailyGoal = 10_000),
                            stats = stats,
                            achievements = Achievements.evaluate(stats),
                            trackingStatus = TrackingStatus.ACTIVE,
                            sensorLabel = SensorLabel.COUNTER,
                        ),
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

        val root = composeRule.onRoot().fetchSemanticsNode()
        assertTrue("l'écran paysage doit exister", root.boundsInRoot.width > 0f)
        assertTrue(
            "au moins un élément interactif doit rester accessible",
            root.children.isNotEmpty(),
        )
    }
}

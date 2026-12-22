package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Chaque ligne des paramètres doit agir : aucune décoration sans action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-420dpi")
class SettingsWiringTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val today = LocalDate.of(2026, 12, 22)

    private fun state(settings: UserSettings = UserSettings(dailyGoal = 10_000)): OrbitUiState {
        val stats = HistoryStats(emptyList(), today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = 0,
            goal = settings.dailyGoal,
            settings = settings,
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = TrackingStatus.ACTIVE,
            sensorLabel = SensorLabel.COUNTER,
        )
    }

    @Test
    fun `le plafond de conservation cycle et atteint le modele`() {
        var received = -1
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                    onSetMaxStoredDays = { received = it },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_storage_label))
            .performScrollTo()
            .performClick()

        assertEquals(UserSettings.STORAGE_OPTIONS[1], received)
    }

    @Test
    fun `la retention cycle et atteint le modele`() {
        var received = -1
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                    onSetRetention = { received = it },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_retention_label))
            .performScrollTo()
            .performClick()

        assertEquals(UserSettings.RETENTION_OPTIONS[1], received)
    }

    @Test
    fun `importer et entretenir sont exposes dans les parametres`() {
        var imports = 0
        var maintenance = 0
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                    onImport = { imports++ },
                    onRunMaintenance = { maintenance++ },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_import))
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_maintenance))
            .performScrollTo()
            .performClick()

        assertEquals(1, imports)
        assertEquals(1, maintenance)
    }
}

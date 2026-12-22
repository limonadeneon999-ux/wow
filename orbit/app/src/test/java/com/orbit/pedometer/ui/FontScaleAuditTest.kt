package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.data.prefs.UserSettings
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Vérification de mise en page à 200 % de taille de police (réglage Android).
 * Aucune capture d'image n'est produite ici : on vérifie que chaque écran se
 * compose et garde ses titres lisibles dans la hiérarchie d'accessibilité.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class FontScaleAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 22)

    private fun state(): OrbitUiState {
        val days = listOf(
            DaySteps(today, 8_400, 10_000, 42 * 60_000L),
            DaySteps(today.minusDays(1), 7_200, 10_000, 35 * 60_000L),
        )
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = 8_400,
            goal = 10_000,
            settings = UserSettings(),
            stats = HistoryStats(days, today),
            trackingStatus = TrackingStatus.ACTIVE,
        )
    }

    private fun renderAt200(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                OrbitTheme(darkTheme = true) { content() }
            }
        }
    }

    @Test
    fun `accueil lisible a 200 pour cent`() {
        renderAt200 {
            HomeScreen(
                state = state(),
                onOpenSettings = {},
                onRequestPermission = {},
                onOpenSystemSettings = {},
                onResumeTracking = {},
                onOpenStats = {},
                celebrationTick = 0,
            )
        }
        composeRule.onNodeWithText("ORBIT").assertExists()
    }

    @Test
    fun `statistiques lisibles a 200 pour cent`() {
        renderAt200 { StatsScreen(state = state()) }
        composeRule.onNodeWithText("Statistiques").assertExists()
    }

    @Test
    fun `historique lisible a 200 pour cent`() {
        renderAt200 { HistoryScreen(state = state()) }
        composeRule.onNodeWithText("Historique").assertExists()
    }

    @Test
    fun `reussites lisibles a 200 pour cent`() {
        renderAt200 { AchievementsScreen(state = state()) }
        composeRule.onNodeWithText("Réussites").assertExists()
    }

    @Test
    fun `parametres lisibles a 200 pour cent`() {
        renderAt200 {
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
            )
        }
        composeRule.onNodeWithText("Paramètres").assertExists()
    }
}

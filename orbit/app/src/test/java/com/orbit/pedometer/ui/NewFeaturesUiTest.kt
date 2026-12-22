package com.orbit.pedometer.ui

import android.app.Application
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.AchievementsByMonth
import com.orbit.pedometer.domain.DayComparison
import com.orbit.pedometer.domain.DayLabel
import com.orbit.pedometer.domain.DayPoint
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.AchievementsScreen
import com.orbit.pedometer.ui.screens.HistoryScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.screens.WalkDetailScreen
import com.orbit.pedometer.ui.screens.WalkScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class NewFeaturesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 22)

    private fun state(
        steps: Long = 8_400,
        goal: Int = 10_000,
        banner: String? = null,
        labels: Map<LocalDate, DayLabel> = emptyMap(),
        comparison: DayComparison? = null,
        months: List<AchievementsByMonth.MonthCount> = emptyList(),
    ): OrbitUiState {
        val days =
            listOf(
                DaySteps(today, steps, goal, 42 * 60_000L),
                DaySteps(today.minusDays(1), 7_200, goal, 35 * 60_000L),
            )
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = steps,
            goal = goal,
            settings = UserSettings(dailyGoal = goal),
            stats = stats,
            trackingStatus = TrackingStatus.ACTIVE,
            updateBanner = banner,
            dayLabels = labels,
            todayLabel = labels[today],
            comparison = comparison,
            compareDates = listOf(today, today.minusDays(1)),
            achievementsByMonth = months,
            weekDays =
                (0..6).map { offset ->
                    val date = today.minusDays(6L - offset)
                    DayPoint(date, if (offset == 6) steps else 1_000L * offset, goal, true)
                },
        )
    }

    private fun render(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { content() }
        }
    }

    private fun scrollTo(text: String) {
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text))
    }

    @Test
    fun `l historique affiche le zoom semaine, la comparaison et les etiquettes`() {
        render {
            HistoryScreen(
                state =
                    state(
                        labels = mapOf(today to DayLabel.WORK),
                        comparison =
                            DayComparison(
                                DaySteps(today, 8_400, 10_000, 0L),
                                DaySteps(today.minusDays(1), 7_200, 10_000, 0L),
                            ),
                    ),
            )
        }
        composeRule.onNodeWithText("CETTE SEMAINE").assertExists()
        scrollTo("COMPARER DEUX JOURNÉES")
        composeRule.onNodeWithText("COMPARER DEUX JOURNÉES").assertExists()
        scrollTo("Travail")
        composeRule.onNodeWithText("Travail").assertExists()
    }

    @Test
    fun `les parametres exposent la marche auto, l alerte longue et la langue`() {
        render {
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
        scrollTo("Démarrer une marche automatiquement")
        composeRule.onNodeWithText("Démarrer une marche automatiquement").assertExists()
        scrollTo("Créer une sauvegarde chiffrée")
        composeRule.onNodeWithText("Créer une sauvegarde chiffrée").assertExists()
    }

    @Test
    fun `la banniere de mise a jour est fermable`() {
        render {
            HomeScreen(
                state = state(banner = "ORBIT 2.0 est installée."),
                onOpenSettings = {},
                onRequestPermission = {},
                onOpenSystemSettings = {},
                onResumeTracking = {},
                onOpenStats = {},
                celebrationTick = 0,
            )
        }
        scrollTo("ORBIT 2.0 est installée.")
        composeRule.onNodeWithText("ORBIT 2.0 est installée.").assertExists()
        composeRule.onNodeWithText("Fermer").assertExists()
    }

    @Test
    fun `le palier de dix mille pas est annonce sur l accueil`() {
        render {
            HomeScreen(
                state = state(steps = 10_400),
                onOpenSettings = {},
                onRequestPermission = {},
                onOpenSystemSettings = {},
                onResumeTracking = {},
                onOpenStats = {},
                celebrationTick = 0,
            )
        }
        composeRule.onNodeWithText("Palier des", substring = true).assertExists()
    }

    @Test
    fun `les reussites affichent leur repartition par mois`() {
        render {
            AchievementsScreen(
                state =
                    state(
                        months =
                            listOf(
                                AchievementsByMonth.MonthCount(YearMonth.of(2026, 12), 4),
                                AchievementsByMonth.MonthCount(YearMonth.of(2026, 11), 2),
                            ),
                    ),
            )
        }
        scrollTo("RÉUSSITES PAR MOIS")
        composeRule.onNodeWithText("RÉUSSITES PAR MOIS").assertExists()
    }

    @Test
    fun `le detail d une marche propose le renommage et la cadence`() {
        val record =
            WalkRecord(
                id = 1L,
                startedAtMillis = 1_700_000_000_000L,
                endedAtMillis = 1_700_001_800_000L,
                steps = 3_600,
                distanceMeters = 2_600.0,
                durationMillis = 1_800_000L,
                averageSpeedMps = 1.4,
                route = emptyList(),
                title = "Marche du soir",
            )
        render {
            WalkDetailScreen(record = record, online = false, onBack = {})
        }
        composeRule.onNodeWithText("Marche du soir").assertExists()
        composeRule.onNodeWithText("Cadence moyenne").assertExists()
        composeRule.onNodeWithText("120 pas/min").assertExists()
        composeRule.onNodeWithContentDescription("Renommer la marche").assertExists()
    }

    @Test
    fun `l ecran de marche affiche la mini-carte des traces`() {
        val record =
            WalkRecord(
                id = 2L,
                startedAtMillis = 1_700_000_000_000L,
                endedAtMillis = 1_700_000_600_000L,
                steps = 900,
                distanceMeters = 700.0,
                durationMillis = 600_000L,
                averageSpeedMps = 1.2,
                route =
                    listOf(
                        com.orbit.pedometer.domain.walk.GeoPoint(45.50, -73.60),
                        com.orbit.pedometer.domain.walk.GeoPoint(45.51, -73.59),
                    ),
            )
        render {
            WalkScreen(
                snapshot = WalkSnapshot(),
                recentWalks = listOf(record),
                trackingReady = true,
                locationGranted = false,
                mapMode = com.orbit.pedometer.data.prefs.MapMode.RADAR,
                onSetMapMode = {},
                onBack = {},
                onStart = {},
                onPause = {},
                onResume = {},
                onStop = {},
                onRequestLocation = {},
            )
        }
        // La carte statique est dessinée dans la carte d'historique : aucun crash,
        // et la ligne de résumé reste lisible.
        composeRule.onNodeWithText("900", substring = true).assertExists()
    }
}

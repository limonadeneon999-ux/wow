package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.ThemeMode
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
import com.orbit.pedometer.ui.screens.WelcomeScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Tests de rendu Compose sur JVM (Robolectric). Ils vérifient que les écrans
 * affichent bien les données réelles passées en paramètre et que les actions
 * remontent au ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class UiScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 12, 22)

    private fun sampleState(
        steps: Long = 8_400,
        goal: Int = 10_000,
        status: TrackingStatus = TrackingStatus.ACTIVE,
        days: List<DaySteps> =
            listOf(
                DaySteps(today, steps, goal, 42 * 60_000L),
                DaySteps(today.minusDays(1), 7_200, goal, 35 * 60_000L),
            ),
    ): OrbitUiState {
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = steps,
            goal = goal,
            settings = UserSettings(dailyGoal = goal),
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = status,
        )
    }

    private fun renderHome(state: OrbitUiState) {
        composeRule.mainClock.autoAdvance = false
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
        composeRule.mainClock.advanceTimeBy(1_500)
    }

    @Test
    fun `pendant une marche l accueil affiche la banniere et ouvre le suivi`() {
        val state = sampleState()
        var opened = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    onOpenWalk = { opened++ },
                    walkActive = true,
                    celebrationTick = 0,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_500)

        composeRule.onNodeWithText("Marche en cours").assertIsDisplayed().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `sans marche active l accueil n affiche pas la banniere`() {
        val state = sampleState()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    onOpenWalk = {},
                    walkActive = false,
                    celebrationTick = 0,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_500)

        composeRule.onNodeWithText("Marche en cours").assertDoesNotExist()
    }

    @Test
    fun `accueil affiche le nombre de pas reel`() {
        renderHome(sampleState())
        composeRule.onNodeWithText(Fr.number(8_400)).assertIsDisplayed()
        composeRule.onAllNodesWithText("84 %").onFirst().assertIsDisplayed()
    }

    @Test
    fun `anneau expose une description accessible`() {
        renderHome(sampleState())
        val description =
            context.getString(
                R.string.ring_description,
                Fr.number(8_400),
                Fr.number(10_000),
                84,
            )
        composeRule.onNodeWithContentDescription(description).assertExists()
    }

    @Test
    fun `accueil affiche le bandeau de permission`() {
        renderHome(sampleState(status = TrackingStatus.PERMISSION_REQUIRED))
        composeRule.onNodeWithText(context.getString(R.string.permission_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.permission_action)).assertIsDisplayed()
    }

    @Test
    fun `accueil affiche le bandeau capteur absent`() {
        renderHome(sampleState(status = TrackingStatus.SENSOR_UNAVAILABLE))
        composeRule.onNodeWithText(context.getString(R.string.sensor_missing_title)).assertIsDisplayed()
    }

    @Test
    fun `accueil affiche l etat vide sans donnee`() {
        renderHome(
            sampleState(
                steps = 0,
                days = emptyList(),
            ),
        )
        composeRule.onNodeWithText(context.getString(R.string.no_data_yet)).assertIsDisplayed()
    }

    @Test
    fun `statistiques affichent les agregats reels`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { StatsScreen(state = sampleState()) }
        }
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.onNodeWithText(context.getString(R.string.stats_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(Fr.number(15_600)).onFirst().assertIsDisplayed()
    }

    @Test
    fun `un avertissement apparait quand Android bloque les notifications`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state =
                        sampleState(steps = 0, days = emptyList()).copy(
                            settings = UserSettings(notificationsEnabled = true),
                            systemNotificationsEnabled = false,
                        ),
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

        composeRule.onNodeWithText(context.getString(R.string.settings_notifications_blocked))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `aucun avertissement quand les notifications sont autorisees`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state =
                        sampleState(steps = 0, days = emptyList()).copy(
                            settings = UserSettings(notificationsEnabled = true),
                            systemNotificationsEnabled = true,
                        ),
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

        composeRule.onAllNodesWithText(context.getString(R.string.settings_notifications_blocked))
            .assertCountEquals(0)
    }

    @Test
    fun `parametres augmentent l objectif de 500 pas`() {
        var goal = 8_000
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state =
                        sampleState(steps = 0, goal = goal, days = emptyList())
                            .copy(settings = UserSettings(dailyGoal = goal)),
                    onBack = {},
                    onSetGoal = { goal = it },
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
        composeRule.onNodeWithContentDescription(context.getString(R.string.settings_goal_increase))
            .performClick()
        assertEquals(8_500, goal)
    }

    @Test
    fun `parametres changent le theme`() {
        var theme: ThemeMode? = null
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = sampleState(steps = 0, days = emptyList()),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = { theme = it },
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.theme_light)).performClick()
        assertEquals(ThemeMode.LIGHT, theme)
    }

    @Test
    fun `reussites affichent le compte debloque`() {
        val state = sampleState()
        val unlocked = state.achievements.count { it.unlocked }
        val total = state.achievements.size
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) { AchievementsScreen(state = state) }
        }
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.onNodeWithText(
            context.getString(R.string.achievements_count, unlocked, total),
        ).assertIsDisplayed()
    }

    @Test
    fun `la recherche de date ouvre le mois demande`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HistoryScreen(state = sampleState())
            }
        }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.history_search_label))
            .performTextInput("21/12/2026")
        composeRule.onNodeWithText(context.getString(R.string.history_search_action)).performClick()

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(Fr.monthYear(java.time.YearMonth.of(2026, 12)))
            .onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun `le filtre de periode change la fenetre des graphiques`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                StatsScreen(state = sampleState())
            }
        }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.range_7))
            .assertIsSelected()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.range_30))
            .performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.range_30))
            .assertIsSelected()
    }

    @Test
    fun `la bienvenue presente les trois promesses et demarre`() {
        var started = 0
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                WelcomeScreen(onStart = { started += 1 })
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.welcome_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.welcome_point_sensor_title)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.welcome_point_offline_title)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.welcome_point_control_title)).assertExists()

        composeRule.onNodeWithText(context.getString(R.string.welcome_start)).performClick()
        assertEquals(1, started)
    }

    @Test
    fun `la reinitialisation des preferences demande confirmation`() {
        var reset = 0
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = sampleState(steps = 0, days = emptyList()),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = { reset += 1 },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_reset_prefs))
            .performScrollTo()
            .performClick()
        assertEquals(0, reset)
        composeRule.onNodeWithText(context.getString(R.string.reset_prefs_dialog_body)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.reset_prefs_confirm)).performClick()
        assertEquals(1, reset)
    }

    @Test
    fun `les licences et l attribution osm sont affichees`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = sampleState(steps = 0, days = emptyList()),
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

        composeRule.onNodeWithText(
            context.getString(R.string.settings_licences_section).uppercase(),
        ).performScrollTo().assertExists()
        composeRule.onNodeWithText(com.orbit.pedometer.domain.Licences.OSM_ATTRIBUTION)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `la suppression totale demande une confirmation explicite`() {
        var deleted = 0
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = sampleState(steps = 0, days = emptyList()),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = { deleted += 1 },
                    onResetPreferences = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_delete))
            .performScrollTo()
            .performClick()
        assertEquals("rien n'est effacé avant confirmation", 0, deleted)
        composeRule.onNodeWithText(context.getString(R.string.delete_dialog_body)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.delete_confirm)).performClick()
        assertEquals(1, deleted)
    }
}

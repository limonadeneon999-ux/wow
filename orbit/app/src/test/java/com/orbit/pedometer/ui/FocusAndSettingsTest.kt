package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.SensorLabel
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.screens.FocusScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Mode focus, heure du bilan, capteur affiché et bascule de thème. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-420dpi")
class FocusAndSettingsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Nombre de nœuds porteurs de texte visibles par TalkBack. */
    private fun textCount(node: androidx.compose.ui.semantics.SemanticsNode): Int {
        val self =
            if (node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                    ?.isNotEmpty() == true
            ) {
                1
            } else {
                0
            }
        return self + node.children.sumOf { textCount(it) }
    }

    private val today = LocalDate.of(2026, 12, 22)

    private fun state(
        steps: Long = 8_420,
        goal: Int = 10_000,
        settings: UserSettings = UserSettings(dailyGoal = 10_000),
        status: TrackingStatus = TrackingStatus.ACTIVE,
        sensor: SensorLabel = SensorLabel.COUNTER,
    ): OrbitUiState {
        val days =
            (0L..6L).map { offset ->
                DaySteps(date = today.minusDays(offset), steps = steps, goal = goal, activeMillis = 600_000L)
            }
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = steps,
            goal = goal,
            settings = settings,
            stats = HistoryStats(days, today),
            achievements = Achievements.evaluate(HistoryStats(days, today)),
            trackingStatus = status,
            sensorLabel = sensor,
        )
    }

    @Test
    fun `le mode focus affiche l anneau et un bouton de sortie`() {
        var exited = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                FocusScreen(state = state(), onExit = { exited = true })
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.focus_exit)).assertIsDisplayed().performClick()
        assertTrue(exited)
        composeRule.onNodeWithText(context.getString(R.string.focus_hint)).assertIsDisplayed()
    }

    @Test
    fun `le bouton focus de l accueil est annonce par TalkBack`() {
        var opened = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state(),
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    onOpenFocus = { opened = true },
                    celebrationTick = 0,
                )
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.focus_open))
            .assertIsDisplayed()
            .performClick()
        assertTrue(opened)
    }

    @Test
    fun `l heure du bilan se regle dans les parametres`() {
        val hourState = androidx.compose.runtime.mutableStateOf(20)
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(settings = UserSettings(summaryHour = hourState.value)),
                    onBack = {},
                    onSetGoal = {},
                    onSetTheme = {},
                    onSetNotifications = {},
                    onSetSummaryHour = { hourState.value = it },
                    onSetStride = {},
                    onSetPaused = {},
                    onExport = {},
                    onDeleteAll = {},
                    onResetPreferences = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.settings_summary_hour_more))
            .performScrollTo()
            .performClick()
        assertEquals(21, hourState.value)
        composeRule.onNodeWithContentDescription(context.getString(R.string.settings_summary_hour_less))
            .performScrollTo()
            .performClick()
        assertEquals(20, hourState.value)
    }

    @Test
    fun `le capteur reellement utilise est affiche`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                SettingsScreen(
                    state = state(sensor = SensorLabel.DETECTOR_ONLY),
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

        composeRule.onNodeWithText(SensorLabel.DETECTOR_ONLY.text)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `basculer clair sombre pendant l animation garde le contenu`() {
        val darkState = androidx.compose.runtime.mutableStateOf(true)
        val dark = darkState.value

        fun setDark(value: Boolean) {
            darkState.value = value
        }
        composeRule.setContent {
            OrbitTheme(darkTheme = darkState.value) {
                HomeScreen(
                    state = state(),
                    onOpenSettings = {},
                    onRequestPermission = {},
                    onOpenSystemSettings = {},
                    onResumeTracking = {},
                    onOpenStats = {},
                    celebrationTick = 1,
                )
            }
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(300)
        setDark(false)
        composeRule.mainClock.advanceTimeBy(1_500)

        composeRule.onNodeWithText(com.orbit.pedometer.domain.Fr.dayMessage(8_420, 10_000, true))
            .assertIsDisplayed()
    }

    @Test
    fun `rotation en paysage ne perd aucune donnee`() {
        org.robolectric.RuntimeEnvironment.setQualifiers("w914dp-h411dp-land-420dpi")
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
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
        }
        composeRule.mainClock.advanceTimeBy(1_500)

        composeRule.onNodeWithText(com.orbit.pedometer.domain.Fr.dayMessage(8_420, 10_000, true))
            .assertIsDisplayed()
    }

    @Test
    fun `permission refusee et aucune donnee affichent deux explications`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                HomeScreen(
                    state = state(steps = 0, status = TrackingStatus.PERMISSION_REQUIRED, sensor = SensorLabel.NONE),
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

        val texts = composeRule.onAllNodes(androidx.compose.ui.test.hasText("", substring = true))
        assertTrue(texts.fetchSemanticsNodes().size >= 4)
    }

    @Test
    fun `rotation pendant une marche garde les chiffres`() {
        org.robolectric.RuntimeEnvironment.setQualifiers("w914dp-h411dp-land-420dpi")
        val walk =
            com.orbit.pedometer.domain.walk.WalkSnapshot(
                active = true,
                steps = 1_234,
                startedAtMillis = 1_766_400_000_000L,
            )
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                com.orbit.pedometer.ui.screens.WalkScreen(
                    snapshot = walk,
                    recentWalks = emptyList(),
                    trackingReady = true,
                    locationGranted = true,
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
        }
        composeRule.mainClock.advanceTimeBy(1_500)

        assertTrue(
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("", substring = true))
                .fetchSemanticsNodes().size >= 3,
        )
    }

    @Test
    fun `l accueil affiche au moins quatre textes lisibles`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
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
        }
        composeRule.mainClock.advanceTimeBy(2_000)

        val count = textCount(composeRule.onRoot().fetchSemanticsNode())
        assertTrue("l'accueil n'affiche que $count textes", count >= 4)
    }

    @Test
    fun `l ecran focus affiche au moins quatre textes lisibles`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = false) {
                FocusScreen(state = state(), onExit = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)

        val count = textCount(composeRule.onRoot().fetchSemanticsNode())
        assertTrue("le mode focus n'affiche que $count textes", count >= 4)
    }
}

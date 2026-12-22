package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.walk.GeoPoint
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkRecord
import com.orbit.pedometer.domain.walk.WalkSnapshot
import com.orbit.pedometer.ui.screens.WalkScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class WalkScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun render(
        snapshot: WalkSnapshot,
        recent: List<WalkRecord> = emptyList(),
        locationGranted: Boolean = true,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                WalkScreen(
                    snapshot = snapshot,
                    recentWalks = recent,
                    trackingReady = true,
                    locationGranted = locationGranted,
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
        composeRule.mainClock.advanceTimeBy(200)
    }

    @Test
    fun `le resume affiche les mesures reelles de la marche`() {
        val record =
            WalkRecord(
                id = 7,
                startedAtMillis = 1_700_000_000_000,
                endedAtMillis = 1_700_000_600_000,
                steps = 1_200,
                distanceMeters = 900.0,
                durationMillis = 600_000,
                averageSpeedMps = 1.5,
                route = listOf(GeoPoint(45.5, -73.6), GeoPoint(45.501, -73.6)),
                movingMillis = 500_000,
                maxSpeedMps = 1.9,
                usedGps = true,
            )
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                WalkScreen(
                    snapshot = WalkSnapshot(),
                    recentWalks = listOf(record),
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
                    summary = record,
                    onDismissSummary = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithText(context.getString(R.string.walk_summary_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.walk_summary_close)).assertExists()
    }

    @Test
    fun `l ecran au repos propose de demarrer une marche`() {
        render(WalkSnapshot())
        composeRule.onNodeWithText(context.getString(R.string.walk_start)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.walk_idle_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.walk_recent_empty)).assertExists()
    }

    @Test
    fun `l ecran au repos signale l absence de GPS`() {
        render(WalkSnapshot(), locationGranted = false)
        composeRule.onNodeWithText(context.getString(R.string.walk_gps_title)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.walk_gps_enable)).assertExists()
    }

    @Test
    fun `une marche active affiche chrono distance pas et vitesses`() {
        val snapshot =
            WalkSnapshot(
                active = true,
                startedAtMillis = 0L,
                elapsedMillis = 754_000L,
                steps = 1_200L,
                distanceMeters = 850.0,
                currentSpeedMps = 1.3,
                averageSpeedMps = 1.1,
                route =
                    listOf(
                        GeoPoint(45.5000, -73.6000),
                        GeoPoint(45.5002, -73.6000),
                        GeoPoint(45.5004, -73.6000),
                    ),
                usingGps = true,
            )
        render(snapshot)

        composeRule.onNodeWithText(WalkMath.formatDuration(754_000L)).assertIsDisplayed()
        composeRule.onNodeWithText(Fr.kilometers(0.85)).assertExists()
        composeRule.onNodeWithText(Fr.number(1_200)).assertExists()
        composeRule.onNodeWithText(Fr.decimal(1.1 * 3.6, 1)).assertExists()
        composeRule.onNodeWithText(Fr.decimal(1.3 * 3.6, 1)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.walk_avg_speed_short).uppercase()).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.walk_current_speed_short).uppercase()).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.walk_stop)).assertIsDisplayed()
    }

    @Test
    fun `une marche en pause propose de reprendre`() {
        render(
            WalkSnapshot(
                active = true,
                paused = true,
                elapsedMillis = 120_000L,
                steps = 300L,
                distanceMeters = 220.0,
            ),
        )
        composeRule.onNodeWithText(context.getString(R.string.walk_resume)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.walk_paused)).assertExists()
    }

    @Test
    fun `les marches passees sont listees`() {
        val record =
            WalkRecord(
                id = 1,
                startedAtMillis = 1_766_400_000_000L,
                endedAtMillis = 1_766_401_200_000L,
                steps = 1_500,
                distanceMeters = 1_125.0,
                durationMillis = 1_200_000L,
                averageSpeedMps = 0.94,
                route = listOf(GeoPoint(45.5, -73.6), GeoPoint(45.5002, -73.6)),
            )
        render(WalkSnapshot(), recent = listOf(record))
        composeRule.onNodeWithText(
            context.getString(
                R.string.walk_history_line,
                Fr.kilometers(1.125),
                WalkMath.formatDuration(1_200_000L),
                Fr.number(1_500L),
            ),
        ).assertExists()
    }
}

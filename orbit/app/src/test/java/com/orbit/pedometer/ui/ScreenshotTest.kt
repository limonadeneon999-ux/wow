package com.orbit.pedometer.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import com.orbit.pedometer.data.prefs.UserSettings
import com.orbit.pedometer.domain.Achievements
import com.orbit.pedometer.domain.HistoryStats
import com.orbit.pedometer.domain.model.DaySteps
import com.orbit.pedometer.sensor.TrackingStatus
import com.orbit.pedometer.ui.components.OrbitBackground
import com.orbit.pedometer.ui.screens.AchievementsScreen
import com.orbit.pedometer.ui.screens.HistoryScreen
import com.orbit.pedometer.ui.screens.HomeScreen
import com.orbit.pedometer.ui.screens.SettingsScreen
import com.orbit.pedometer.ui.screens.StatsScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Captures de référence rendues hors appareil (Robolectric, graphismes natifs).
 * Mêmes données, même thème, même densité : le PNG produit est reproductible et
 * référencé par `docs/CAPTURES.md`. Ce ne sont pas des captures d'un Pixel 8.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 22)
    private val output = File("build/screenshots")

    private fun state(steps: Long = 8_400): OrbitUiState {
        val days =
            listOf(
                DaySteps(today, steps, 10_000, 42 * 60_000L),
                DaySteps(today.minusDays(1), 7_200, 10_000, 35 * 60_000L),
                DaySteps(today.minusDays(2), 11_500, 10_000, 55 * 60_000L),
                DaySteps(today.minusDays(3), 4_800, 10_000, 22 * 60_000L),
                DaySteps(today.minusDays(4), 9_050, 10_000, 44 * 60_000L),
                DaySteps(today.minusDays(5), 12_400, 10_000, 58 * 60_000L),
                DaySteps(today.minusDays(6), 3_100, 10_000, 15 * 60_000L),
            )
        val stats = HistoryStats(days, today)
        return OrbitUiState(
            loading = false,
            today = today,
            todaySteps = steps,
            goal = 10_000,
            settings = UserSettings(dailyGoal = 10_000),
            stats = stats,
            achievements = Achievements.evaluate(stats),
            trackingStatus = TrackingStatus.ACTIVE,
        )
    }

    private fun capture(
        name: String,
        dark: Boolean = true,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                OrbitTheme(darkTheme = dark) {
                    // La coque réelle (MainActivity) peint ce fond : sans lui, la
                    // fenêtre sombre du thème Android transparaîtrait.
                    OrbitBackground(Modifier.fillMaxSize()) { content() }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        output.mkdirs()
        File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun accueilSombre() {
        capture("01-accueil-sombre") { HomeScreen(state(), {}, {}, {}, {}, {}, celebrationTick = 0) }
    }

    @Test
    fun accueilClair() {
        capture("02-accueil-clair", dark = false) { HomeScreen(state(), {}, {}, {}, {}, {}, celebrationTick = 0) }
    }

    @Test
    fun accueilPolice200() {
        capture("03-accueil-police-200", fontScale = 2f) {
            HomeScreen(state(), {}, {}, {}, {}, {}, celebrationTick = 0)
        }
    }

    @Test
    fun statistiques() {
        capture("04-statistiques") { StatsScreen(state()) }
    }

    @Test
    fun historique() {
        capture("05-historique") { HistoryScreen(state()) }
    }

    @Test
    fun reussites() {
        capture("06-reussites") { AchievementsScreen(state()) }
    }

    @Test
    fun parametres() {
        capture("07-parametres") {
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
                apkFingerprint = "5cbad55191a879fa56470a6f977a5c499d5e1a903592693b428e6f6506f8ce4c",
            )
        }
    }
}

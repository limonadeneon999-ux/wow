package com.carstudio.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.carstudio.app.data.Presets
import com.carstudio.app.ui.AppPickerScreen
import com.carstudio.app.ui.HomeScreen
import com.carstudio.app.ui.SettingsScreen
import com.carstudio.app.ui.components.CarBackground
import com.carstudio.app.ui.theme.CarTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rend les vrais composables avec Robolectric et écrit des PNG.
 * Aucun émulateur, aucune signature Google.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest : ScreenshotBase() {

    @Test
    fun homeDock() = screenshot("home_dock", "dock")

    @Test
    fun homeSplit() = screenshot("home_split", "split")

    @Test
    fun homeFocus() = screenshot("home_focus", "focus")

    @Test
    fun homeDay() = screenshot("home_day", "dock", nightMode = "day")

    @Test
    fun homeIvoire() = screenshot("home_ivoire", "dock", nightMode = "day", presetId = "ivoire")

    @Test
    fun homeEmber() {
        val state = newState()
        state.update {
            it.copy(layout = "dock", theme = Presets.all.first { p -> p.id == "ember" }.spec)
        }
        render("home_ember") {
            CarTheme(state.settings.theme, "night") {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, "night")
                    HomeScreen(state, onOpenSettings = {})
                }
            }
        }
    }

    @Test
    fun homePremium() {
        val state = newState()
        val premium = state.settings.theme.copy(
            glassIntensity = 1f,
            grain = 0.12f,
            shadowDepth = 1.35f,
            metalSheen = 0.8f,
            ambientLight = 0.45f,
            borderGlow = 0.5f
        )
        state.update { it.copy(layout = "dock", theme = premium) }
        render("home_premium") {
            CarTheme(state.settings.theme, "night") {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, "night")
                    HomeScreen(state, onOpenSettings = {})
                }
            }
        }
    }

    @Test
    fun homeNeon() {
        val state = newState()
        state.update {
            it.copy(layout = "dock", theme = Presets.all.first { p -> p.id == "neon" }.spec)
        }
        render("home_neon") {
            CarTheme(state.settings.theme, "night") {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, "night")
                    HomeScreen(state, onOpenSettings = {})
                }
            }
        }
    }

    @Test
    fun homeNeonFocus() {
        val state = newState()
        state.update {
            it.copy(layout = "focus", theme = Presets.all.first { p -> p.id == "neon" }.spec)
        }
        render("home_neon_focus") {
            CarTheme(state.settings.theme, "night") {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, "night")
                    HomeScreen(state, onOpenSettings = {})
                }
            }
        }
    }

    @Test
    fun appPicker() {
        val state = newState()
        render("app_picker") {
            CarTheme(state.settings.theme, "night") {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, "night")
                    AppPickerScreen(state, onClose = {})
                }
            }
        }
    }

    @Test
    fun settings() {
        val state = newState()
        render("settings") {
            CarTheme(state.settings.theme, "night") {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, "night")
                    SettingsScreen(state, onClose = {})
                }
            }
        }
    }
}

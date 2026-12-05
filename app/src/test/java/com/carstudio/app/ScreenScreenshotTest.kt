package com.carstudio.app

import com.carstudio.app.ui.AppPickerScreen
import com.carstudio.app.ui.IdleScreen
import com.carstudio.app.ui.SettingsScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pixel 8 Pro vertical : 412 × 915 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhonePortraitScreensTest : ScreenshotBase() {
    @Test
    fun settings() = screenShot("phone_settings") { SettingsScreen(it, onClose = {}) }

    @Test
    fun settingsDay() = screenShot("phone_settings_day", nightMode = "day") {
        SettingsScreen(it, onClose = {})
    }

    @Test
    fun picker() = screenShot("phone_picker") { AppPickerScreen(it, onClose = {}) }

    @Test
    fun idle() = screenShot("phone_idle") { IdleScreen(it, java.util.Calendar.getInstance()) }
}

/** Pixel 8 Pro horizontal : 915 × 412 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w915dp-h412dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneLandscapeScreensTest : ScreenshotBase() {
    @Test
    fun settings() = screenShot("phone_settings_land") { SettingsScreen(it, onClose = {}) }

    @Test
    fun picker() = screenShot("phone_picker_land") { AppPickerScreen(it, onClose = {}) }
}

/** Autoradio 1280 × 720 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CarScreensTest : ScreenshotBase() {
    @Test
    fun settings() = screenShot("car_settings") { SettingsScreen(it, onClose = {}) }

    @Test
    fun picker() = screenShot("car_picker") { AppPickerScreen(it, onClose = {}) }

    @Test
    fun idle() = screenShot("car_idle") { IdleScreen(it, java.util.Calendar.getInstance()) }
}

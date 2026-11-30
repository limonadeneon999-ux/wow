package com.carstudio.app

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Portrait téléphone (Pixel 8 Pro tenu verticalement). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w720dp-h1280dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PortraitScreenshotTest : ScreenshotBase() {
    @Test
    fun portraitDashboard() = screenshot("matrix_portrait_dock", "dock")

    @Test
    fun portraitSplit() = screenshot("matrix_portrait_split", "split")
}

/** Autoradio compact 960 × 540 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompactScreenshotTest : ScreenshotBase() {
    @Test
    fun compactDashboard() = screenshot("matrix_compact_dock", "dock")

    @Test
    fun compactFocus() = screenshot("matrix_compact_focus", "focus")
}

/** Écran ultra-large 1600 × 720 dp (écran large de voiture). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1600dp-h720dp-land-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UltrawideScreenshotTest : ScreenshotBase() {
    @Test
    fun ultrawideDashboard() = screenshot("matrix_ultrawide_dock", "dock")

    @Test
    fun ultrawideIvoire() = screenshot("matrix_ultrawide_ivoire", "dock", nightMode = "day", presetId = "ivoire")
}

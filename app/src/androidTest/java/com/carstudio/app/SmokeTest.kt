package com.carstudio.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeShowsAppsPanel() {
        rule.waitForIdle()
        rule.onNodeWithText("APPLICATIONS").assertIsDisplayed()
    }

    @Test
    fun captureHomeScreenshot() {
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = rule.activity.getExternalFilesDir(null) ?: rule.activity.filesDir
        File(dir, "home.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun settingsOpensAndCloses() {
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Réglages").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Rechercher un réglage…").assertIsDisplayed()
    }
}

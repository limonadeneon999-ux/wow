package com.carstudio.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
    fun settingsOpensAndCloses() {
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Réglages").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Rechercher un réglage…").assertIsDisplayed()
    }
}

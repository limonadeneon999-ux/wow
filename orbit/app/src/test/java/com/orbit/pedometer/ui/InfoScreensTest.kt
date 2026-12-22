package com.orbit.pedometer.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Changelog
import com.orbit.pedometer.domain.Privacy
import com.orbit.pedometer.ui.screens.ChangelogScreen
import com.orbit.pedometer.ui.screens.InfoScreen
import com.orbit.pedometer.ui.theme.OrbitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h914dp-xxhdpi")
class InfoScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `l ecran de confidentialite affiche toutes les sections`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                InfoScreen(
                    title = context.getString(R.string.privacy_title),
                    sections = Privacy.sections,
                    onBack = {},
                    footer = context.getString(R.string.privacy_footer),
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.privacy_title)).assertIsDisplayed()
        composeRule.onNodeWithText(Privacy.sections.first().title).assertIsDisplayed()
        composeRule.onNodeWithText(Privacy.sections.last().title).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `le retour est annonce et fonctionne`() {
        var back = 0
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                InfoScreen(
                    title = context.getString(R.string.privacy_title),
                    sections = Privacy.sections,
                    onBack = { back += 1 },
                )
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        assertEquals(1, back)
    }

    @Test
    fun `le journal des versions liste chaque version`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                ChangelogScreen(entries = Changelog.entries, onBack = {})
            }
        }

        Changelog.entries.forEach { entry ->
            composeRule.onNodeWithText(
                context.getString(R.string.changelog_version, entry.version),
            ).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `la premiere nouveaute est visible sans defiler`() {
        composeRule.setContent {
            OrbitTheme(darkTheme = true) {
                ChangelogScreen(entries = Changelog.entries, onBack = {})
            }
        }

        composeRule.onNodeWithText(Changelog.latest().items.first()).assertIsDisplayed()
    }
}

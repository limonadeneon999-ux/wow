package com.carstudio.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.carstudio.app.ui.HomeScreen
import com.carstudio.app.ui.components.CarBackground
import com.carstudio.app.ui.theme.CarTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule

/** Outils partagés par les captures Roborazzi. */
abstract class ScreenshotBase {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    protected fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent { content() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    protected fun newState(): CarState {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("car_studio_weather", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("cache", WEATHER_FIXTURE)
            .apply()
        val state = CarState(context)
        state.update { it.copy(demoMode = true) }
        return state
    }

    /** Rend un écran complet (réglages, sélecteur) dans le thème courant. */
    protected fun screenShot(
        name: String,
        nightMode: String = "night",
        content: @Composable (CarState) -> Unit
    ) {
        val state = newState()
        render(name) {
            CarTheme(state.settings.theme, nightMode) {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, nightMode)
                    content(state)
                }
            }
        }
    }

    protected fun screenshot(
        name: String,
        layout: String,
        nightMode: String = "night",
        presetId: String? = null
    ) {
        val state = newState()
        state.update {
            it.copy(
                layout = layout,
                theme = presetId?.let { id -> com.carstudio.app.data.Presets.all.first { p -> p.id == id }.spec }
                    ?: it.theme
            )
        }
        render(name) {
            CarTheme(state.settings.theme, nightMode) {
                Box(Modifier.fillMaxSize()) {
                    CarBackground(state.settings.theme, nightMode)
                    HomeScreen(state, onOpenSettings = {})
                }
            }
        }
    }

    private companion object {
        val WEATHER_FIXTURE = """
            {"city":"Paris","temperature":12.4,"apparent":10.1,"code":3,
             "updatedAt":${System.currentTimeMillis()},
             "maxToday":14.0,"minToday":7.0,
             "daily":[
               {"date":"2026-11-27","max":13.0,"min":6.0,"code":3},
               {"date":"2026-11-28","max":11.0,"min":5.0,"code":61},
               {"date":"2026-11-29","max":9.0,"min":4.0,"code":2}
             ],
             "hourly":[
               {"time":"2026-11-26T15:00","temperature":14.0,"code":2},
               {"time":"2026-11-26T16:00","temperature":11.0,"code":3},
               {"time":"2026-11-26T17:00","temperature":9.0,"code":61},
               {"time":"2026-11-26T18:00","temperature":8.0,"code":3}
             ]}
        """.trimIndent()
    }
}

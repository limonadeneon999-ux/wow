package com.carstudio.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.carstudio.app.CarState
import com.carstudio.app.ui.components.CarBackground
import com.carstudio.app.ui.theme.CarTheme

@Composable
fun CarStudioApp(state: CarState, initialScreen: String = "home") {
    val settings = state.settings
    var screen by remember { mutableStateOf(initialScreen) }
    var pickerFrom by remember { mutableStateOf("home") }

    LaunchedEffect(Unit) {
        state.loadApps()
    }

    // Priorité : le mode global (Jour / nuit) puis le choix de la palette, puis
    // l'intention de la palette (Ivoire et Jour restent clairs).
    val nightMode = when {
        settings.nightMode == "day" || settings.nightMode == "night" -> settings.nightMode
        settings.theme.scheme == "day" || settings.theme.scheme == "night" -> settings.theme.scheme
        settings.theme.preset in setOf("ivoire", "daylight") -> "day"
        else -> "night"
    }

    BackHandler(enabled = screen != "home") {
        screen = if (screen == "apps") pickerFrom else "home"
    }

    CarTheme(settings.theme, nightMode) {
        val view = LocalView.current
        val lightBars = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        Box(Modifier.fillMaxSize()) {
            CarBackground(settings.theme, nightMode)
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            when (screen) {
                "settings" -> SettingsScreen(
                    state,
                    onClose = { screen = "home" },
                    onOpenAppPicker = {
                        pickerFrom = "settings"
                        screen = "apps"
                    }
                )
                "apps" -> AppPickerScreen(state, onClose = { screen = pickerFrom })
                else -> HomeScreen(
                    state,
                    onOpenSettings = { screen = "settings" },
                    onOpenApps = {
                        pickerFrom = "home"
                        screen = "apps"
                    }
                )
            }
            }
        }
    }
}

package dev.cellguard.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import dev.cellguard.app.ui.theme.LocalCgPalette
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.cellguard.app.core.model.UserSettings
import dev.cellguard.app.ui.components.AppIconLoader
import dev.cellguard.app.ui.components.LocalAppIconLoader
import dev.cellguard.app.ui.navigation.CellGuardRoot
import dev.cellguard.app.ui.theme.CellGuardTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CellGuardApp).container
        setContent {
            val settings by container.settingsRepository.settings
                .collectAsStateWithLifecycle(initialValue = UserSettings())
            CellGuardTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                val palette = LocalCgPalette.current
                val view = LocalView.current
                SideEffect {
                    val window = window
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !palette.isDark
                        isAppearanceLightNavigationBars = !palette.isDark
                    }
                }
                val iconLoader = remember { AppIconLoader(container.appRepository) }
                CompositionLocalProvider(LocalAppIconLoader provides iconLoader) {
                    CellGuardRoot(container)
                }
            }
        }
    }
}

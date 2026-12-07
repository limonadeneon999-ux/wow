package dev.cellguard.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.cellguard.app.di.AppContainer
import dev.cellguard.app.ui.screens.activity.ActivityViewModel
import dev.cellguard.app.ui.screens.apps.AppsViewModel
import dev.cellguard.app.ui.screens.dashboard.DashboardViewModel
import dev.cellguard.app.ui.screens.diagnostics.DiagnosticsViewModel
import dev.cellguard.app.ui.screens.settings.SettingsViewModel

class CgViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(container) as T
        modelClass.isAssignableFrom(AppsViewModel::class.java) -> AppsViewModel(container) as T
        modelClass.isAssignableFrom(ActivityViewModel::class.java) -> ActivityViewModel(container) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container) as T
        modelClass.isAssignableFrom(DiagnosticsViewModel::class.java) -> DiagnosticsViewModel(container) as T
        else -> error("Unknown ViewModel: ${modelClass.name}")
    }
}

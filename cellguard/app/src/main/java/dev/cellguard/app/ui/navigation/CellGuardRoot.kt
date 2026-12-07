package dev.cellguard.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cellguard.app.di.AppContainer
import dev.cellguard.app.ui.CgViewModelFactory
import dev.cellguard.app.ui.components.CgBackground
import dev.cellguard.app.ui.components.CgBottomBar
import dev.cellguard.app.ui.components.CgTab
import dev.cellguard.app.ui.screens.activity.ActivityScreen
import dev.cellguard.app.ui.screens.activity.ActivityViewModel
import dev.cellguard.app.ui.screens.apps.AppsScreen
import dev.cellguard.app.ui.screens.apps.AppsViewModel
import dev.cellguard.app.ui.screens.dashboard.DashboardScreen
import dev.cellguard.app.ui.screens.dashboard.DashboardViewModel
import dev.cellguard.app.ui.screens.diagnostics.DiagnosticsScreen
import dev.cellguard.app.ui.screens.diagnostics.DiagnosticsViewModel
import dev.cellguard.app.ui.screens.settings.SettingsScreen
import dev.cellguard.app.ui.screens.settings.SettingsViewModel

@Composable
fun CellGuardRoot(container: AppContainer) {
    val factory = remember(container) { CgViewModelFactory(container) }
    var tabName by rememberSaveable { mutableStateOf(CgTab.HOME.name) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    val tab = CgTab.entries.firstOrNull { it.name == tabName } ?: CgTab.HOME

    BackHandler(enabled = diagnosticsOpen || tab != CgTab.HOME) {
        if (diagnosticsOpen) diagnosticsOpen = false else tabName = CgTab.HOME.name
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CgBackground {
            Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                Crossfade(
                    targetState = if (diagnosticsOpen) "diagnostics" else tab.name,
                    animationSpec = tween(220),
                    label = "screen",
                ) { target ->
                    when (target) {
                        "diagnostics" -> {
                            val vm: DiagnosticsViewModel = viewModel(factory = factory)
                            val state by vm.state.collectAsStateWithLifecycle()
                            DiagnosticsScreen(
                                state = state,
                                onBack = { diagnosticsOpen = false },
                                onRefresh = vm::refresh,
                                onSelfTest = vm::runSelfTest,
                                onBuildDump = vm::buildDump,
                                reportText = vm::buildReport,
                                onExported = { ok ->
                                    vm.notify(if (ok) "Rapport exporté" else "Export annulé ou échoué", !ok)
                                },
                                onDismissMessage = vm::dismissMessage,
                                onDismissSelfTest = vm::dismissSelfTest,
                            )
                        }
                        CgTab.HOME.name -> {
                            val vm: DashboardViewModel = viewModel(factory = factory)
                            val state by vm.state.collectAsStateWithLifecycle()
                            DashboardScreen(
                                state = state,
                                onRefresh = vm::refresh,
                                onToggleProtection = vm::setProtection,
                                onApply = vm::applyNow,
                                onInstall = vm::installEngine,
                                onPanic = vm::panic,
                                onOpenDiagnostics = { diagnosticsOpen = true },
                                onDismissMessage = vm::dismissMessage,
                            )
                        }
                        CgTab.APPS.name -> {
                            val vm: AppsViewModel = viewModel(factory = factory)
                            val state by vm.state.collectAsStateWithLifecycle()
                            AppsScreen(
                                state = state,
                                onQuery = vm::setQuery,
                                onFilter = vm::setFilter,
                                onScope = vm::setScope,
                                onSort = vm::setSort,
                                onToggle = vm::toggle,
                                onLongPress = { vm.startSelection(it.packageName) },
                                onClick = { entry ->
                                    if (state.selectionMode) {
                                        vm.toggleSelection(entry.packageName)
                                    } else {
                                        vm.showDetails(entry)
                                    }
                                },
                                onSelectAllVisible = vm::selectAllVisible,
                                onClearSelection = vm::clearSelection,
                                onBulkRequest = { block, packages -> vm.requestBulk(block, packages) },
                                onBulkConfirm = vm::confirmBulk,
                                onBulkCancel = vm::cancelBulk,
                                onUndo = vm::undo,
                                onDismissMessage = {
                                    vm.dismissUndo()
                                    vm.dismissMessage()
                                },
                                onShowDetails = vm::showDetails,
                                onHideDetails = vm::hideDetails,
                                isProtected = vm::isProtected,
                            )
                        }
                        CgTab.ACTIVITY.name -> {
                            val vm: ActivityViewModel = viewModel(factory = factory)
                            val state by vm.state.collectAsStateWithLifecycle()
                            ActivityScreen(
                                state = state,
                                onFilter = vm::setFilter,
                                onClear = vm::clear,
                                onDismissMessage = vm::dismissMessage,
                                exportText = vm::exportText,
                                onExported = { ok ->
                                    vm.notify(if (ok) "Journal exporté" else "Export annulé ou échoué", !ok)
                                },
                            )
                        }
                        CgTab.SETTINGS.name -> {
                            val vm: SettingsViewModel = viewModel(factory = factory)
                            val state by vm.state.collectAsStateWithLifecycle()
                            SettingsScreen(
                                state = state,
                                onTheme = vm::setTheme,
                                onDynamicColor = vm::setDynamicColor,
                                onProtectSystem = vm::setProtectSystem,
                                onShowSystemComponents = vm::setShowSystemComponents,
                                onConfirmBulk = vm::setConfirmBulk,
                                onBlockMode = vm::setBlockMode,
                                onApply = vm::applyNow,
                                onRestartDaemon = vm::restartDaemon,
                                onSelfTest = vm::runSelfTest,
                                onOpenDiagnostics = { diagnosticsOpen = true },
                                onInstall = vm::installEngine,
                                onPanic = vm::panic,
                                onDismissMessage = vm::dismissMessage,
                                onDismissSelfTest = vm::dismissSelfTest,
                            )
                        }
                    }
                }
            }
        }

        if (!diagnosticsOpen) {
            CgBottomBar(
                selected = tab,
                onSelect = { tabName = it.name },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        }
    }
}

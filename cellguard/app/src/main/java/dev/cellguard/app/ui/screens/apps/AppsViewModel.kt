package dev.cellguard.app.ui.screens.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.core.model.UiMessage
import dev.cellguard.app.core.util.AppFilter
import dev.cellguard.app.core.util.AppQuery
import dev.cellguard.app.core.util.AppScope
import dev.cellguard.app.core.util.AppSort
import dev.cellguard.app.core.util.CriticalApps
import dev.cellguard.app.core.util.EngineErrors
import dev.cellguard.app.core.util.UidValidator
import dev.cellguard.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UndoAction(val packages: Set<String>, val wasBlocked: Boolean, val label: String)

data class AppsUiState(
    val loading: Boolean = true,
    val apps: List<AppEntry> = emptyList(),
    val filtered: List<AppEntry> = emptyList(),
    val rules: RuleSet = RuleSet(),
    val protection: ProtectionState = ProtectionState.OFF,
    val protectionIssue: ProtectionIssue? = null,
    /** Last engine error, to tell a refused apply from a kernel divergence. */
    val lastError: String? = null,
    val query: String = "",
    val filter: AppFilter = AppFilter.ALL,
    val scope: AppScope = AppScope.ALL,
    val sort: AppSort = AppSort.NAME,
    val hideSystemComponents: Boolean = true,
    val protectSystemApps: Boolean = true,
    val confirmBulk: Boolean = true,
    val selectionMode: Boolean = false,
    val selected: Set<String> = emptySet(),
    val busy: Boolean = false,
    val message: UiMessage? = null,
    val undo: UndoAction? = null,
    val pendingBulk: BulkAction? = null,
    val details: AppEntry? = null,
) {
    val blocked: Set<String> get() = rules.blockedPackages
}

data class BulkAction(val block: Boolean, val packages: Set<String>)

class AppsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(AppsUiState())
    val state: StateFlow<AppsUiState> = _state.asStateFlow()

    private var messageId = 0L

    init {
        viewModelScope.launch {
            launch {
                container.rulesRepository.rules.collect { rules ->
                    _state.update { it.copy(rules = rules).recompute() }
                }
            }
            launch {
                container.settingsRepository.settings.collect { settings ->
                    _state.update {
                        it.copy(
                            hideSystemComponents = !settings.showSystemComponents,
                            protectSystemApps = settings.protectSystemApps,
                            confirmBulk = settings.confirmBulkActions,
                        ).recompute()
                    }
                }
            }
            launch {
                container.coordinator.protection.collect { protection ->
                    _state.update { it.copy(protection = protection) }
                }
            }
            launch {
                container.coordinator.protectionIssue.collect { issue ->
                    _state.update { it.copy(protectionIssue = issue) }
                }
            }
            launch {
                container.coordinator.status.collect { status ->
                    _state.update { it.copy(lastError = status.lastError) }
                }
            }
            launch {
                container.packageEvents.collect { load() }
            }
            load()
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val apps = container.appRepository.load()
            _state.update { it.copy(apps = apps, loading = false).recompute() }
        }
    }

    fun setQuery(value: String) = _state.update { it.copy(query = value).recompute() }

    fun setFilter(value: AppFilter) = _state.update { it.copy(filter = value).recompute() }

    fun setScope(value: AppScope) = _state.update { it.copy(scope = value).recompute() }

    fun setSort(value: AppSort) = _state.update { it.copy(sort = value).recompute() }

    fun isProtected(entry: AppEntry): Boolean {
        if (CriticalApps.isProtected(entry.packageName, container.ownPackage)) return true
        if (!UidValidator.isAppUid(entry.uid)) return true
        return _state.value.protectSystemApps && entry.isSystem
    }

    fun toggle(entry: AppEntry, allow: Boolean) {
        if (isProtected(entry)) {
            notify("Application système protégée : modification refusée", error = true)
            return
        }
        viewModelScope.launch {
            if (_state.value.busy) return@launch
            _state.update { it.copy(busy = true) }
            val block = !allow
            val target = setOf(entry.packageName)
            // Transactional: DataStore is only updated once the engine verified
            // the new rules. A failure leaves the committed state untouched.
            val result = container.coordinator.mutate(_state.value.apps) { rules ->
                rules.copy(
                    blockedPackages = if (block) rules.blockedPackages + target
                    else rules.blockedPackages - target
                )
            }
            if (result.success) {
                container.coordinator.record(
                    packageName = entry.packageName,
                    label = entry.label,
                    action = if (block) "BLOCK" else "ALLOW",
                    detail = if (block) "Données mobiles bloquées" else "Données mobiles autorisées",
                    success = true,
                )
                val suffix = if (block && result.state == ProtectionState.PENDING) {
                    " (en attente du réseau cellulaire)"
                } else ""
                _state.update {
                    it.copy(
                        busy = false,
                        undo = UndoAction(target, wasBlocked = block, label = entry.label),
                        message = UiMessage(
                            ++messageId,
                            "${entry.label} : ${if (block) "données mobiles bloquées" else "données mobiles autorisées"}$suffix",
                        ),
                    ).recompute()
                }
            } else {
                container.coordinator.record(
                    packageName = entry.packageName,
                    label = entry.label,
                    action = if (block) "BLOCK" else "ALLOW",
                    detail = EngineErrors.message(result.error) +
                        if (result.restored) " · état précédent conservé" else " · RESTAURATION IMPOSSIBLE",
                    success = false,
                )
                _state.update {
                    it.copy(
                        busy = false,
                        message = UiMessage(
                            ++messageId,
                            "${entry.label} : ${EngineErrors.message(result.error)}",
                            error = true,
                        ),
                    ).recompute()
                }
            }
        }
    }

    fun undo() {
        val action = _state.value.undo ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, undo = null) }
            val result = container.coordinator.mutate(_state.value.apps) { rules ->
                rules.copy(
                    blockedPackages = if (!action.wasBlocked) rules.blockedPackages + action.packages
                    else rules.blockedPackages - action.packages
                )
            }
            _state.update { it.copy(busy = false).recompute() }
            notify(
                if (result.success) "Modification annulée" else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun dismissUndo() = _state.update { it.copy(undo = null) }

    fun toggleSelection(packageName: String) = _state.update {
        val selected = if (packageName in it.selected) it.selected - packageName else it.selected + packageName
        it.copy(selected = selected, selectionMode = selected.isNotEmpty())
    }

    fun startSelection(packageName: String) = _state.update {
        it.copy(selectionMode = true, selected = it.selected + packageName)
    }

    fun clearSelection() = _state.update { it.copy(selectionMode = false, selected = emptySet()) }

    fun selectAllVisible() = _state.update {
        val selectable = it.filtered
            .filter { entry -> !isProtected(entry) }
            .map { entry -> entry.packageName }
            .toSet()
        it.copy(selected = selectable, selectionMode = selectable.isNotEmpty())
    }

    fun requestBulk(block: Boolean, packages: Set<String>) {
        val targets = packages.filterNot { pkg ->
            val entry = _state.value.apps.firstOrNull { it.packageName == pkg }
            entry == null || isProtected(entry)
        }.toSet()
        if (targets.isEmpty()) {
            notify("Aucune application modifiable dans la sélection", error = true)
            return
        }
        if (_state.value.confirmBulk) {
            _state.update { it.copy(pendingBulk = BulkAction(block, targets)) }
        } else {
            _state.update { it.copy(pendingBulk = BulkAction(block, targets)) }
            confirmBulk()
        }
    }

    fun confirmBulk() {
        val action = _state.value.pendingBulk ?: return
        _state.update { it.copy(pendingBulk = null, busy = true) }
        viewModelScope.launch {
            val result = container.coordinator.mutate(_state.value.apps) { rules ->
                rules.copy(
                    blockedPackages = if (action.block) rules.blockedPackages + action.packages
                    else rules.blockedPackages - action.packages
                )
            }
            if (result.success) {
                container.coordinator.record(
                    packageName = "bulk",
                    label = "${action.packages.size} applications",
                    action = if (action.block) "BLOCK_BULK" else "ALLOW_BULK",
                    detail = if (action.block) "Blocage groupé" else "Autorisation groupée",
                    success = true,
                )
            }
            _state.update {
                it.copy(busy = false, selectionMode = false, selected = emptySet()).recompute()
            }
            notify(
                if (result.success) {
                    "${action.packages.size} applications ${if (action.block) "bloquées" else "autorisées"}"
                } else {
                    EngineErrors.message(result.error)
                },
                error = !result.success,
            )
        }
    }

    fun cancelBulk() = _state.update { it.copy(pendingBulk = null) }

    fun showDetails(entry: AppEntry) = _state.update { it.copy(details = entry) }

    fun hideDetails() = _state.update { it.copy(details = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun notify(text: String, error: Boolean = false) {
        _state.update { it.copy(message = UiMessage(++messageId, text, error)) }
    }

    private fun AppsUiState.recompute(): AppsUiState {
        val list = AppQuery.apply(
            apps = apps,
            blocked = rules.blockedPackages,
            query = query,
            filter = filter,
            scope = scope,
            sort = sort,
            hideSystemComponents = hideSystemComponents,
        )
        return copy(filtered = list)
    }
}

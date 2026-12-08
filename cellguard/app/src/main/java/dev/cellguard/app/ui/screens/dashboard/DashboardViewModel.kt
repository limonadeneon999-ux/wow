package dev.cellguard.app.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.core.model.UiMessage
import dev.cellguard.app.core.util.EngineErrors
import dev.cellguard.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardUiState(
    val loading: Boolean = true,
    val apps: List<AppEntry> = emptyList(),
    val rules: RuleSet = RuleSet(),
    val status: EngineStatus = EngineStatus(),
    val network: NetInfo = NetInfo(),
    val protection: ProtectionState = ProtectionState.CHECKING,
    val protectionIssue: ProtectionIssue? = null,
    val rootAvailable: Boolean? = null,
    val busy: Boolean = false,
    val installing: Boolean = false,
    val message: UiMessage? = null,
) {
    val total: Int get() = apps.size
    val blockedCount: Int get() = apps.count { it.packageName in rules.blockedPackages }
    val allowedCount: Int get() = total - blockedCount
    val protectionOn: Boolean get() = protection == ProtectionState.ACTIVE
}

class DashboardViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    private var messageId = 0L

    init {
        viewModelScope.launch {
            launch {
                container.rulesRepository.rules.collect { rules ->
                    _state.update { it.copy(rules = rules) }
                }
            }
            launch {
                container.coordinator.status.collect { status ->
                    _state.update { it.copy(status = status) }
                }
            }
            launch {
                container.coordinator.network.collect { network ->
                    _state.update { it.copy(network = network) }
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
                container.packageEvents.collect { refresh() }
            }
            refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val apps = container.appRepository.load()
            val root = container.coordinator.isRootAvailable()
            var warning: String? = null
            // One verification, one published state: reconcile() queries the
            // engine, pushes the interfaces, proves the result and publishes it.
            val status = if (root) {
                val result = container.coordinator.reconcile(apps)
                if (!result.success && result.error != "module_missing") {
                    notify(EngineErrors.message(result.error), error = true)
                } else if (result.warning == "no_cell_interface") {
                    warning = "Aucune interface cellulaire détectée : les règles seront appliquées dès que les données mobiles seront actives."
                }
                result.status
            } else {
                container.coordinator.refresh(apps)
            }
            _state.update {
                it.copy(apps = apps, rootAvailable = root, status = status, loading = false)
            }
            if (warning != null) notify(warning)
        }
    }

    fun setProtection(enabled: Boolean) {
        viewModelScope.launch {
            if (_state.value.busy) return@launch
            if (enabled && !_state.value.status.moduleInstalled) {
                notify("Installez le moteur avant d'activer la protection", error = true)
                return@launch
            }
            if (enabled && _state.value.rootAvailable == false) {
                notify("Accès root requis pour activer la protection", error = true)
                return@launch
            }
            _state.update { it.copy(busy = true) }
            val apps = _state.value.apps.ifEmpty { container.appRepository.load() }
            val result = container.coordinator.mutate(apps) { it.copy(enabled = enabled) }
            _state.update { it.copy(busy = false, status = result.status) }
            if (result.success) {
                notify(
                    when {
                        !enabled -> "Protection désactivée"
                        result.state == ProtectionState.PENDING ->
                            "Protection enregistrée : elle s'appliquera dès qu'un réseau cellulaire sera disponible"
                        else -> "Protection activée et vérifiée"
                    }
                )
            } else {
                notify(EngineErrors.message(result.error), error = true)
            }
        }
    }

    fun applyNow() {
        viewModelScope.launch {
            if (_state.value.busy) return@launch
            _state.update { it.copy(busy = true) }
            val apps = _state.value.apps.ifEmpty { container.appRepository.load() }
            container.coordinator.syncInterfaces(force = true)
            val result = container.coordinator.reconcile(apps)
            _state.update { it.copy(busy = false, status = result.status, apps = apps) }
            when {
                !result.success -> notify(EngineErrors.message(result.error), error = true)
                result.warning == "no_cell_interface" ->
                    notify("Aucune interface cellulaire active : rien à appliquer pour l'instant")
                result.state == ProtectionState.PENDING ->
                    notify("Configuration enregistrée : en attente d'une interface cellulaire")
                else -> notify("${result.status.ruleCount} règles vérifiées et actives")
            }
        }
    }

    fun installEngine() {
        viewModelScope.launch {
            if (_state.value.installing) return@launch
            _state.update { it.copy(installing = true) }
            val apps = _state.value.apps.ifEmpty { container.appRepository.load() }
            val result = container.coordinator.installModule(apps)
            _state.update { it.copy(installing = false, status = result.status) }
            if (result.success) {
                notify(
                    if (result.state == ProtectionState.ACTIVE) "Moteur installé, protection active"
                    else "Moteur installé, configuration préservée"
                )
                refresh()
            } else {
                notify(EngineErrors.message(result.error), error = true)
            }
        }
    }

    fun panic() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val result = container.coordinator.panic()
            _state.update { it.copy(busy = false, status = result.status) }
            notify(
                if (result.success) "Toutes les règles CELLGUARD ont été retirées"
                else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun notify(text: String, error: Boolean = false) {
        _state.update { it.copy(message = UiMessage(++messageId, text, error)) }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }
}

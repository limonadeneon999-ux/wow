package dev.cellguard.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.core.model.ThemeMode
import dev.cellguard.app.core.model.UiMessage
import dev.cellguard.app.core.model.UserSettings
import dev.cellguard.app.core.util.EngineErrors
import dev.cellguard.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val rules: RuleSet = RuleSet(),
    val status: EngineStatus = EngineStatus(),
    val busy: Boolean = false,
    val message: UiMessage? = null,
    val selfTestReport: String? = null,
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private var messageId = 0L

    init {
        viewModelScope.launch {
            launch {
                container.settingsRepository.settings.collect { settings ->
                    _state.update { it.copy(settings = settings) }
                }
            }
            launch {
                container.coordinator.status.collect { status ->
                    _state.update { it.copy(status = status) }
                }
            }
            launch {
                container.rulesRepository.rules.collect { rules ->
                    _state.update { it.copy(rules = rules) }
                }
            }
            container.coordinator.refresh()
        }
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch {
        container.settingsRepository.setTheme(mode)
    }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setDynamicColor(enabled)
    }

    fun setProtectSystem(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setProtectSystem(enabled)
        notify(if (enabled) "Applications système protégées" else "Protection système désactivée")
    }

    fun setShowSystemComponents(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setShowSystemComponents(enabled)
    }

    fun setConfirmBulk(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setConfirmBulk(enabled)
    }

    fun setBlockMode(mode: BlockMode) {
        viewModelScope.launch {
            if (_state.value.busy) return@launch
            _state.update { it.copy(busy = true) }
            container.rulesRepository.setMode(mode)
            val apps = container.appRepository.load()
            val rules = container.rulesRepository.rules.first()
            val result = container.coordinator.applyRules(rules, apps)
            _state.update { it.copy(busy = false, status = result.status) }
            notify(
                if (result.success) "Mode de blocage : ${if (mode == BlockMode.REJECT) "rejet immédiat" else "silencieux"}"
                else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun applyNow() {
        viewModelScope.launch {
            if (_state.value.busy) return@launch
            _state.update { it.copy(busy = true) }
            val apps = container.appRepository.load()
            val rules = container.rulesRepository.rules.first()
            container.coordinator.syncInterfaces(force = true)
            val result = container.coordinator.applyRules(rules, apps)
            _state.update { it.copy(busy = false, status = result.status) }
            notify(
                if (result.success) "${result.status.ruleCount} règles actives" else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun restartDaemon() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val result = container.coordinator.restartDaemon()
            _state.update { it.copy(busy = false, status = result.status) }
            notify(
                if (result.success) "Démon redémarré" else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun runSelfTest() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val (ok, output) = container.coordinator.selfTest()
            _state.update { it.copy(busy = false, selfTestReport = output) }
            notify(if (ok) "Auto-test réussi" else "Auto-test en échec", error = !ok)
        }
    }

    fun dismissSelfTest() = _state.update { it.copy(selfTestReport = null) }

    fun panic() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val result = container.coordinator.panic()
            if (result.success) container.rulesRepository.setEnabled(false)
            _state.update { it.copy(busy = false, status = result.status) }
            notify(
                if (result.success) "Règles CELLGUARD supprimées, accès rétabli" else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun installEngine() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val result = container.coordinator.installModule()
            _state.update { it.copy(busy = false, status = result.status) }
            notify(
                if (result.success) "Moteur installé" else EngineErrors.message(result.error),
                error = !result.success,
            )
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun notify(text: String, error: Boolean = false) {
        _state.update { it.copy(message = UiMessage(++messageId, text, error)) }
    }
}

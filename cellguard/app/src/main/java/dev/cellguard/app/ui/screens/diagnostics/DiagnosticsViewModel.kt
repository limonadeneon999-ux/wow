package dev.cellguard.app.ui.screens.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.UiMessage
import dev.cellguard.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val loading: Boolean = true,
    val status: EngineStatus = EngineStatus(),
    val protection: ProtectionState = ProtectionState.CHECKING,
    val protectionIssue: ProtectionIssue? = null,
    val network: NetInfo = NetInfo(),
    val root: Boolean? = null,
    val interfaces: List<String> = emptyList(),
    /** True when Android could not report the cellular interfaces. */
    val interfacesUnknown: Boolean = false,
    val dump: String = "",
    val selfTestReport: String? = null,
    val message: UiMessage? = null,
)

class DiagnosticsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    private var messageId = 0L

    init {
        viewModelScope.launch {
            container.coordinator.network.collect { net ->
                _state.update { it.copy(network = net) }
            }
        }
        viewModelScope.launch {
            container.coordinator.protection.collect { protection ->
                _state.update { it.copy(protection = protection) }
            }
        }
        viewModelScope.launch {
            container.coordinator.protectionIssue.collect { issue ->
                _state.update { it.copy(protectionIssue = issue) }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val root = container.coordinator.isRootAvailable()
            val status = container.coordinator.refresh(container.appRepository.load())
            val interfaces = container.networkMonitor.cellularInterfaces()
            _state.update {
                it.copy(
                    loading = false,
                    root = root,
                    status = status,
                    interfaces = interfaces.orEmpty(),
                    interfacesUnknown = interfaces == null,
                    network = container.networkMonitor.snapshot(),
                )
            }
        }
    }

    fun runSelfTest() {
        viewModelScope.launch {
            val (ok, output) = container.coordinator.selfTest()
            _state.update {
                it.copy(
                    selfTestReport = output,
                    message = UiMessage(++messageId, if (ok) "Auto-test réussi" else "Auto-test en échec", !ok),
                )
            }
        }
    }

    fun buildDump() {
        viewModelScope.launch {
            val dump = container.coordinator.diagnostics()
            _state.update { it.copy(dump = dump) }
            notify("Rapport généré")
        }
    }

    /** Fetches a fresh engine dump and returns the full exportable report. */
    suspend fun buildReport(): String {
        val dump = container.coordinator.diagnostics()
        _state.update { it.copy(dump = dump) }
        return reportText(dump)
    }

    fun reportText(dump: String = _state.value.dump): String = buildString {
        appendLine("CELLGUARD — RAPPORT DE DIAGNOSTIC")
        appendLine("Date: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())}")
        appendLine("Application: ${container.ownPackage}")
        val s = _state.value.status
        appendLine("Moteur installé: ${s.moduleInstalled}")
        appendLine("Démon actif: ${s.daemonRunning}")
        appendLine("Protection: ${if (s.enabled) "activée" else "désactivée"}")
        appendLine("Version moteur: ${s.version}")
        appendLine("Protocole: ${s.proto}${if (s.complete) "" else " (réponse incomplète)"}")
        appendLine("Mode: ${s.mode?.wire ?: "inconnu"}")
        appendLine(
            "Interfaces cellulaires: " + if (_state.value.interfacesUnknown) "ILLISIBLES"
            else s.cellInterfaces.joinToString(", ").ifBlank { "aucune" }
        )
        appendLine("Règles IPv4: ${s.rulesV4} / IPv6: ${s.rulesV6}")
        appendLine("Jump OUTPUT v4: ${s.jumpV4} / v6: ${s.jumpV6}")
        appendLine("Chaînes CELLGUARD: ${s.chains.joinToString(", ").ifBlank { "aucune" }}")
        appendLine(
            "Renvois vus: " + s.jumps.joinToString(" ") { "${it.family}:${it.from}->${it.to}@${it.position}" }
                .ifBlank { "aucun" }
        )
        appendLine(
            "Renvois externes: " + s.foreignJumps.joinToString(" ") { "${it.family}:${it.from}->${it.to}" }
                .ifBlank { "aucun" }
        )
        appendLine("Règles illisibles: ${s.unparsedRules.size}")
        appendLine("iptables: ${s.iptables} / ip6tables: ${s.ip6tables}")
        appendLine("Dernière application: ${s.lastApplyAt ?: "jamais"}")
        appendLine("Dernière erreur: ${s.lastError ?: "aucune"}")
        appendLine("Avertissements: ${s.warnings.joinToString(", ").ifBlank { "aucun" }}")
        val n = _state.value.network
        appendLine("Réseau: ${n.transport} ${n.cellTech.orEmpty()}")
        appendLine("Interface active: ${n.interfaceName ?: "-"}")
        appendLine("IPv4: ${n.ipv4 ?: "-"} / IPv6: ${n.ipv6 ?: "-"}")
        appendLine("VPN actif: ${n.vpnActive}")
        appendLine("--- DUMP MOTEUR ---")
        appendLine(dump)
    }

    fun notify(text: String, error: Boolean = false) {
        _state.update { it.copy(message = UiMessage(++messageId, text, error)) }
    }

    fun dismissSelfTest() = _state.update { it.copy(selfTestReport = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }
}

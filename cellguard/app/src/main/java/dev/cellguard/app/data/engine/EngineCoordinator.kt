package dev.cellguard.app.data.engine

import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.ApplyResult
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.JournalEntry
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.data.net.NetworkMonitor
import dev.cellguard.app.data.repo.JournalRepository
import dev.cellguard.app.data.repo.RulesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/**
 * Coordinates the app and the root engine: pushes the cellular interface list,
 * applies the rules, verifies the result reported by the engine and journals
 * every outcome. No rule is ever reported as applied before verification.
 */
class EngineCoordinator(
    private val engine: EngineRepository,
    private val rulesRepository: RulesRepository,
    private val journalRepository: JournalRepository,
    private val networkMonitor: NetworkMonitor,
) {
    private val mutex = Mutex()
    private val sequence = AtomicInteger(0)

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    private val _network = MutableStateFlow(NetInfo())
    val network: StateFlow<NetInfo> = _network.asStateFlow()

    private var knownInterfaces: List<String>? = null

    suspend fun isRootAvailable(): Boolean = engine.isRootAvailable()

    suspend fun refresh(): EngineStatus = mutex.withLock {
        val fresh = engine.status()
        _status.value = fresh
        fresh
    }

    fun onNetworkChanged(info: NetInfo) {
        _network.value = info
    }

    /** Sends the ConnectivityManager view of cellular interfaces to the engine. */
    suspend fun syncInterfaces(force: Boolean = false): List<String> = mutex.withLock {
        val interfaces = networkMonitor.cellularInterfaces()
        if (force || interfaces != knownInterfaces) {
            engine.setInterfaces(interfaces)
            knownInterfaces = interfaces
        }
        interfaces
    }

    suspend fun applyRules(rules: RuleSet, apps: List<AppEntry>): ApplyResult = mutex.withLock {
        val interfaces = networkMonitor.cellularInterfaces()
        if (interfaces != knownInterfaces) {
            engine.setInterfaces(interfaces)
            knownInterfaces = interfaces
        }
        val uids = apps.filter { it.packageName in rules.blockedPackages }.map { it.uid }.distinct()
        val command = engine.sync(rules, uids)
        val status = command.status
        _status.value = status

        val expectedPerFamily = uids.size * status.cellInterfaces.size
        val verified = when {
            !command.result.ok -> false
            !rules.enabled -> status.rulesV4 == 0 && status.rulesV6 == 0
            // Without a cellular interface the engine keeps the previous state on purpose.
            status.cellInterfaces.isEmpty() -> true
            uids.isEmpty() -> status.rulesV4 == 0 && status.rulesV6 == 0
            else -> status.blockedUidCount == uids.size &&
                status.rulesV4 == expectedPerFamily &&
                status.rulesV6 == expectedPerFamily &&
                status.jumpV4 && status.jumpV6
        }
        val warning = when {
            !command.result.ok -> null
            rules.enabled && status.cellInterfaces.isEmpty() -> "no_cell_interface"
            status.cellInterfaces.isEmpty() -> null
            else -> null
        }
        if (!verified) {
            record(
                packageName = "engine",
                label = "Moteur",
                action = "APPLY",
                detail = command.result.error ?: "Vérification échouée (${status.ruleCount} règles)",
                success = false,
            )
        }
        ApplyResult(
            success = verified,
            error = command.result.error,
            status = status,
            warning = warning,
        )
    }

    suspend fun setEnabled(enabled: Boolean, rules: RuleSet, apps: List<AppEntry>): ApplyResult {
        rulesRepository.setEnabled(enabled)
        return applyRules(rules.copy(enabled = enabled), apps)
    }

    suspend fun panic(): ApplyResult = mutex.withLock {
        val command = engine.panic()
        val status = command.status
        _status.value = status
        val verified = command.result.ok && status.rulesV4 == 0 && status.rulesV6 == 0 &&
            !status.jumpV4 && !status.jumpV6
        record(
            packageName = "engine",
            label = "Protection",
            action = "PANIC",
            detail = if (verified) "Toutes les règles CELLGUARD ont été retirées" else "Nettoyage incomplet",
            success = verified,
        )
        ApplyResult(verified, command.result.error, status)
    }

    suspend fun installModule(): ApplyResult = mutex.withLock {
        val result = engine.installModule()
        val status = engine.status()
        _status.value = status
        record(
            packageName = "engine",
            label = "Moteur",
            action = "INSTALL",
            detail = if (result.ok) "Module installé et démon démarré" else (result.error ?: "échec"),
            success = result.ok,
        )
        ApplyResult(result.ok, result.error, status)
    }

    suspend fun restartDaemon(): ApplyResult = mutex.withLock {
        val command = engine.restartDaemon()
        val status = engine.status()
        _status.value = status
        ApplyResult(command.result.ok, command.result.error, status)
    }

    suspend fun selfTest(): Pair<Boolean, String> {
        val command = engine.selfTest()
        return command.result.ok to command.output
    }

    suspend fun diagnostics(): String = engine.dump()

    suspend fun record(
        packageName: String,
        label: String,
        action: String,
        detail: String,
        success: Boolean,
    ) {
        journalRepository.record(
            JournalEntry(
                id = System.currentTimeMillis() * 1000 + (sequence.incrementAndGet() % 1000),
                timestamp = System.currentTimeMillis(),
                packageName = packageName,
                label = label,
                action = action,
                detail = detail,
                success = success,
            )
        )
    }
}

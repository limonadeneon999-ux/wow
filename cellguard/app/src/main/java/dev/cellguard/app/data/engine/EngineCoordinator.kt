package dev.cellguard.app.data.engine

import dev.cellguard.app.core.engine.ApplyVerifier
import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.engine.RuleTransaction
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.ApplyResult
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.JournalEntry
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.data.net.NetworkMonitor
import dev.cellguard.app.data.repo.JournalRepository
import dev.cellguard.app.data.repo.RulesRepository
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single transactional path between the interface and the root engine.
 *
 * A rule change is applied to the engine from a staging configuration. The
 * DataStore copy is written only once the kernel accepted and verified the rules;
 * on failure the engine restores the previous configuration and the DataStore is
 * left untouched. The protection state exposed to the UI is always derived from
 * the verified engine status, never from the intent.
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

    private val _protection = MutableStateFlow(ProtectionState.OFF)
    val protection: StateFlow<ProtectionState> = _protection.asStateFlow()

    private var knownInterfaces: List<String>? = null
    private var lastApplyFailed = false

    suspend fun isRootAvailable(): Boolean = engine.isRootAvailable()

    suspend fun refresh(): EngineStatus = mutex.withLock {
        val fresh = engine.status()
        _status.value = fresh
        val rules = rulesRepository.current()
        _protection.value = ProtectionEvaluator.evaluate(rules, fresh, lastApplyFailed)
        fresh
    }

    fun onNetworkChanged(info: NetInfo) {
        _network.value = info
    }

    /** Sends the ConnectivityManager view of cellular interfaces to the engine. */
    suspend fun syncInterfaces(force: Boolean = false): List<String> = mutex.withLock {
        syncInterfacesLocked(force)
    }

    private suspend fun syncInterfacesLocked(force: Boolean = false): List<String> {
        val interfaces = networkMonitor.cellularInterfaces()
        if (force || interfaces != knownInterfaces) {
            engine.setInterfaces(interfaces)
            knownInterfaces = interfaces
        }
        return interfaces
    }

    /**
     * Applies a candidate configuration built from the committed one. Nothing is
     * committed to DataStore unless the engine accepted and verified it.
     */
    suspend fun mutate(apps: List<AppEntry>, transform: (RuleSet) -> RuleSet): ApplyResult = mutex.withLock {
        val previous = rulesRepository.current()
        val next = transform(previous)
        if (next == previous) {
            return@withLock ApplyResult(
                success = true,
                error = null,
                status = _status.value,
                state = _protection.value,
            )
        }
        syncInterfacesLocked()
        val previousUids = uidsFor(previous, apps)
        val nextUids = uidsFor(next, apps)
        val command = engine.sync(next, nextUids)
        val decision = RuleTransaction.decide(
            next = next,
            nextUidCount = nextUids.size,
            previous = previous,
            previousUidCount = previousUids.size,
            status = command.status,
            commandOk = command.result.ok,
            commandError = command.result.error,
        )

        if (decision.commit) {
            rulesRepository.replace(next)
            lastApplyFailed = false
            _status.value = command.status
            _protection.value = ProtectionEvaluator.evaluate(next, command.status, false, nextUids.size)
            return@withLock ApplyResult(
                success = true,
                error = null,
                status = command.status,
                warning = if (command.status.cellInterfaces.isEmpty()) "no_cell_interface" else null,
                state = _protection.value,
            )
        }

        // Rejected: the engine rolled back by itself. Prove it, and push the
        // previous configuration back if anything still diverges.
        var status = command.status
        var restored = !decision.restore
        if (!restored) {
            val restore = engine.sync(previous, previousUids)
            status = restore.status
            restored = ApplyVerifier.verify(previous.enabled, previousUids.size, status, restore.result.ok)
        }
        lastApplyFailed = true
        _status.value = status
        _protection.value = ProtectionState.ERROR
        record(
            packageName = "engine",
            label = "Moteur",
            action = "APPLY",
            detail = buildString {
                append(decision.error ?: "verification_failed")
                append(if (restored) " · état précédent restauré" else " · RESTAURATION IMPOSSIBLE")
            },
            success = false,
        )
        return@withLock ApplyResult(
            success = false,
            error = decision.error,
            status = status,
            state = ProtectionState.ERROR,
            restored = restored,
        )
    }

    /**
     * Re-applies the committed configuration. Used after a boot, a network change
     * or a package change: it never introduces an unvalidated configuration.
     */
    suspend fun reconcile(apps: List<AppEntry>): ApplyResult = mutex.withLock {
        reconcileLocked(apps)
    }

    private suspend fun reconcileLocked(apps: List<AppEntry>): ApplyResult {
        adoptEngineConfigurationLocked(apps)
        syncInterfacesLocked()
        val rules = rulesRepository.current()
        val uids = uidsFor(rules, apps)
        val command = engine.sync(rules, uids)
        val verified = ApplyVerifier.verify(rules.enabled, uids.size, command.status, command.result.ok)
        lastApplyFailed = !verified
        _status.value = command.status
        _protection.value = ProtectionEvaluator.evaluate(rules, command.status, !verified, uids.size)
        return ApplyResult(
            success = verified,
            error = command.result.error,
            status = command.status,
            warning = if (command.status.cellInterfaces.isEmpty()) "no_cell_interface" else null,
            state = _protection.value,
        )
    }

    suspend fun panic(): ApplyResult = mutex.withLock {
        val command = engine.panic()
        val status = command.status
        _status.value = status
        val verified = command.result.ok && status.rulesV4 == 0 && status.rulesV6 == 0 &&
            !status.jumpV4 && !status.jumpV6
        if (verified) {
            rulesRepository.replace(rulesRepository.current().copy(enabled = false))
            lastApplyFailed = false
            _protection.value = ProtectionState.OFF
        } else {
            _protection.value = ProtectionState.ERROR
        }
        record(
            packageName = "engine",
            label = "Protection",
            action = "PANIC",
            detail = if (verified) "Toutes les règles CELLGUARD ont été retirées" else "Nettoyage incomplet",
            success = verified,
        )
        ApplyResult(verified, command.result.error, status, state = _protection.value)
    }

    suspend fun installModule(apps: List<AppEntry>): ApplyResult = mutex.withLock {
        val result = engine.installModule()
        if (!result.ok) {
            val status = engine.status()
            _status.value = status
            _protection.value = ProtectionEvaluator.evaluate(rulesRepository.current(), status, true)
            record(
                packageName = "engine",
                label = "Moteur",
                action = "INSTALL",
                detail = result.error ?: "échec",
                success = false,
            )
            return@withLock ApplyResult(false, result.error, status, state = _protection.value)
        }
        // The installer keeps the validated configuration: re-apply it now.
        val applied = reconcileLocked(apps)
        record(
            packageName = "engine",
            label = "Moteur",
            action = "INSTALL",
            detail = if (applied.success) {
                "Module installé, configuration préservée (${applied.status.blockedUidCount} UID)"
            } else {
                "Module installé mais règles non appliquées"
            },
            success = applied.success,
        )
        applied
    }

    suspend fun restartDaemon(): ApplyResult = mutex.withLock {
        val command = engine.restartDaemon()
        val status = engine.status()
        _status.value = status
        _protection.value = ProtectionEvaluator.evaluate(rulesRepository.current(), status, lastApplyFailed)
        ApplyResult(command.result.ok, command.result.error, status, state = _protection.value)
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

    /**
     * When the app has no configuration but the engine still enforces one (fresh
     * install over a running module, wiped data, signature migration), adopt the
     * engine configuration instead of wiping the rules the user had chosen.
     */
    private suspend fun adoptEngineConfigurationLocked(apps: List<AppEntry>) {
        val current = rulesRepository.current()
        if (current.blockedPackages.isNotEmpty()) return
        val status = engine.status()
        if (!status.reachable || !status.moduleInstalled || status.blockedUidCount == 0) return
        val uids = engine.blockedUids().toSet()
        if (uids.isEmpty()) return
        val packages = apps.filter { it.uid in uids }.map { it.packageName }.toSet()
        if (packages.isEmpty()) return
        rulesRepository.replace(
            current.copy(
                enabled = status.enabled,
                mode = status.mode,
                blockedPackages = packages,
            )
        )
        record(
            packageName = "engine",
            label = "Configuration",
            action = "ADOPT",
            detail = "${packages.size} application(s) reprises du moteur (${uids.size} UID)",
            success = true,
        )
    }

    private fun uidsFor(rules: RuleSet, apps: List<AppEntry>): List<Int> =
        apps.filter { it.packageName in rules.blockedPackages }.map { it.uid }.distinct()
}

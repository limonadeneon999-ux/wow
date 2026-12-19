package dev.cellguard.app.data.engine

import dev.cellguard.app.core.engine.ApplyVerifier
import dev.cellguard.app.core.engine.EngineDumpParser
import dev.cellguard.app.core.engine.EngineStatusParser
import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.engine.RuleTransaction
import dev.cellguard.app.core.engine.RuleVerifier
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.ApplyResult
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.JournalEntry
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.ProtectionEvaluation
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.data.net.NetworkMonitor
import dev.cellguard.app.data.repo.JournalSink
import dev.cellguard.app.data.repo.RulesStore
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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
    private val engine: EngineApi,
    private val rulesRepository: RulesStore,
    private val journalRepository: JournalSink,
    private val networkMonitor: NetworkMonitor,
) {
    private val mutex = Mutex()
    private val sequence = AtomicInteger(0)

    /**
     * Incremented on every network event. A proof built before an event proves a
     * network that may no longer exist: it can never be published as current.
     */
    private val networkGeneration = AtomicLong(0)

    /** A proof could not be invalidated, or its verification failed: nothing is current. */
    @Volatile
    private var proofLost = false

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    private val _network = MutableStateFlow(NetInfo())
    val network: StateFlow<NetInfo> = _network.asStateFlow()

    private val _protection = MutableStateFlow(INITIAL_STATE)
    val protection: StateFlow<ProtectionState> = _protection.asStateFlow()

    private val _protectionIssue = MutableStateFlow<ProtectionIssue?>(null)
    val protectionIssue: StateFlow<ProtectionIssue?> = _protectionIssue.asStateFlow()

    /**
     * Last interface list the engine confirmed. Informational only: it is never
     * used to decide that the engine still holds it (a module reinstall or an
     * external edit of interfaces.conf makes it stale).
     */
    private var lastConfirmedInterfaces: List<String>? = null
    private var lastApplyFailed = false

    /** Android no longer reports network changes: no state is current. */
    private var networkMonitorFailed = false

    /** Why the last interface synchronisation could not be proven, if any. */
    private var interfaceIssue: ProtectionIssue? = null

    suspend fun isRootAvailable(): Boolean = engine.isRootAvailable()

    /**
     * Read-only verification: the engine is queried, the cellular interfaces are
     * pushed and read back, and exactly one state is published at the end.
     */
    suspend fun refresh(apps: List<AppEntry>, forceInterfaces: Boolean = false): EngineStatus =
        mutex.withLock {
            refreshLocked(apps, forceInterfaces)
        }

    private suspend fun refreshLocked(
        apps: List<AppEntry>,
        forceInterfaces: Boolean = false,
    ): EngineStatus {
        val generation = networkGeneration.get()
        beginCheck()
        var status = engine.status()
        if (usable(status)) {
            // Both outcomes carry a fresher listing than the one that was asked:
            // a failed sync still tells what the engine actually holds.
            status = when (val sync = syncInterfacesLocked(forceInterfaces, status)) {
                // The proof must rest on what the engine holds *after* the push,
                // not on what the push answered: a new status is read back.
                is InterfaceSync.Synced -> engine.status()
                is InterfaceSync.Failed -> sync.status
                else -> status
            }
        }
        _status.value = status
        publish(evaluate(rulesRepository.current(), status, apps, lastApplyFailed), generation)
        return status
    }

    /**
     * Publishes one state, provided its proof still describes the current network.
     * A proof built before a network event is downgraded to CHECKING instead of
     * being presented as ACTIVE or OFF: it proves a network that may be gone.
     */
    private fun publish(evaluation: ProtectionEvaluation, generation: Long) {
        // A proof that could not be invalidated is not current, and no result
        // built while it was lost may replace the explicit error.
        if (proofLost) return
        val current = generation == networkGeneration.get()
        val stale = !current &&
            (evaluation.state == ProtectionState.ACTIVE || evaluation.state == ProtectionState.OFF)
        val safe = if (stale) ProtectionEvaluation(ProtectionState.CHECKING, null) else evaluation
        _protection.value = safe.state
        _protectionIssue.value = safe.issue
    }

    /**
     * A verification is about to run. Nothing is claimed until it completes: a
     * previous ACTIVE result is a proof of the past, not of the present.
     */
    private fun beginCheck() {
        // A new verification is a fresh attempt: whatever was lost is decided
        // again by its own result.
        proofLost = false
        _protection.value = ProtectionState.CHECKING
        _protectionIssue.value = null
        // A new verification decides again whether the interfaces are confirmed.
        interfaceIssue = null
    }

    /**
     * The single evaluation path. A dead network subscription makes every state
     * stale by definition: the app would not learn that the network changed, so
     * nothing but an explicit error may be shown until it recovers.
     */
    private fun evaluate(
        rules: RuleSet,
        status: EngineStatus,
        apps: List<AppEntry>,
        lastApplyFailed: Boolean,
    ): ProtectionEvaluation {
        if (networkMonitorFailed) {
            return ProtectionEvaluation(ProtectionState.ERROR, ProtectionIssue.NETWORK_MONITOR_FAILED)
        }
        return ProtectionEvaluator.evaluate(rules, status, apps, lastApplyFailed, interfaceIssue)
    }

    /** The reply can be used as a fact: complete, unambiguous, compatible, stable. */
    private fun factStatus(status: EngineStatus?): Boolean =
        status != null && status.reachable && status.trustworthy && !status.racySnapshot &&
            status.configError == null && EngineStatusParser.protocolIssue(status) == null

    /** Same, and the module is installed: the engine can actually be driven. */
    private fun usable(status: EngineStatus?): Boolean =
        factStatus(status) && status != null && status.moduleInstalled

    /**
     * True when the kernel proves the configuration was applied: rules in force,
     * a verified absence of rules, or a verified wait for a cellular interface.
     */
    private fun proven(rules: RuleSet, apps: List<AppEntry>, status: EngineStatus): Boolean {
        val evaluation = ProtectionEvaluator.evaluate(rules, status, apps, false)
        return when (evaluation.state) {
            ProtectionState.ACTIVE, ProtectionState.OFF -> true
            ProtectionState.PENDING -> evaluation.issue == ProtectionIssue.NO_CELLULAR_INTERFACE
            else -> false
        }
    }

    fun onNetworkChanged(info: NetInfo) {
        _network.value = info
        // Whatever the event, the interface list the last proof rested on may be
        // different now: every proof built before this point is invalidated.
        networkGeneration.incrementAndGet()
        if (info.subscriptionFailed) {
            // Without a subscription the next network change would go unnoticed:
            // the last known network is a fact of the past, not of the present.
            networkMonitorFailed = true
            _protection.value = ProtectionState.ERROR
            _protectionIssue.value = ProtectionIssue.NETWORK_MONITOR_FAILED
        } else if (networkMonitorFailed) {
            // Registration is back. Nothing is claimed until the next complete
            // verification, which the caller triggers with this event.
            networkMonitorFailed = false
            _protection.value = ProtectionState.CHECKING
            _protectionIssue.value = null
            return
        }
        if (_protection.value == ProtectionState.ACTIVE || _protection.value == ProtectionState.OFF) {
            // Immediate invalidation, before the re-verification even starts: the
            // old proof is about the network that just changed.
            _protection.value = ProtectionState.CHECKING
            _protectionIssue.value = null
        }
    }

    /**
     * A network event could not invalidate the previous proof.
     *
     * The proof still describes the network the app was on before the event, and
     * nothing proves the engine followed the change. It is not current any more,
     * so no ACTIVE or OFF state may survive; the generation bump also makes any
     * verification already in flight unable to publish its result.
     */
    fun onNetworkProofLost() {
        proofLost = true
        networkGeneration.incrementAndGet()
        _protection.value = ProtectionState.ERROR
        _protectionIssue.value = ProtectionIssue.NETWORK_INVALIDATION_FAILED
    }

    /**
     * A verification threw instead of returning a status. The state is unknown
     * until the next event; it must not stay on the CHECKING it started with.
     */
    fun onVerificationFailed() {
        proofLost = true
        networkGeneration.incrementAndGet()
        _protection.value = ProtectionState.ERROR
        _protectionIssue.value = ProtectionIssue.ENGINE_UNREACHABLE
    }

    private sealed interface InterfaceSync {
        data class Synced(val status: EngineStatus) : InterfaceSync
        data object Unchanged : InterfaceSync

        /** Android could not tell us which cellular interfaces exist. */
        data object Unknown : InterfaceSync
        data class Failed(val status: EngineStatus) : InterfaceSync
    }

    /**
     * Pushes the ConnectivityManager view of cellular interfaces to the engine and
     * proves that the engine recorded exactly that list.
     *
     * What the engine holds is always read back from the engine: the list this app
     * pushed last is not evidence (a module reinstall, a wiped state directory or
     * an external edit of interfaces.conf makes it stale, and a stale cache would
     * skip a push that is still needed). A failed push is never remembered as
     * done, so the next event retries it.
     */
    private suspend fun syncInterfacesLocked(
        force: Boolean = false,
        status: EngineStatus? = null,
    ): InterfaceSync {
        val interfaces = networkMonitor.cellularInterfaces() ?: run {
            interfaceIssue = ProtectionIssue.INTERFACE_READ_FAILED
            return InterfaceSync.Unknown
        }
        // The status handed in is a hint, not a proof: it must be complete,
        // unambiguous, compatible and stable, otherwise the engine is asked again.
        val observed = status?.takeIf { usable(it) } ?: engine.status().takeIf { usable(it) }
        if (observed == null) {
            // Without a usable status the engine's list cannot be compared, and
            // pushing blind would mean pushing without being able to verify.
            interfaceIssue = ProtectionIssue.INTERFACE_SYNC_FAILED
            return InterfaceSync.Unknown
        }
        if (!force && interfaces.sorted() == observed.cellInterfaces.sorted()) {
            lastConfirmedInterfaces = interfaces
            interfaceIssue = null
            return InterfaceSync.Unchanged
        }
        val command = engine.setInterfaces(interfaces)
        val recorded = command.status.cellInterfaces
        val same = recorded.sorted() == interfaces.sorted()
        if (!command.result.ok || !usable(command.status) || !same) {
            interfaceIssue = ProtectionIssue.INTERFACE_SYNC_FAILED
            record(
                packageName = "engine",
                label = "Réseau",
                action = "INTERFACES",
                detail = "Synchronisation des interfaces non confirmée " +
                    "(demandé=[${interfaces.joinToString(",")}] confirmé=[${recorded.joinToString(",")}])",
                success = false,
            )
            // A command that failed did not change the kernel on purpose: the
            // observed state is the honest one. A command that succeeded but
            // whose list was not confirmed carries a fresher listing.
            return InterfaceSync.Failed(if (command.result.ok) command.status else observed)
        }
        lastConfirmedInterfaces = interfaces
        interfaceIssue = null
        return InterfaceSync.Synced(command.status)
    }


    /**
     * Applies a candidate configuration built from the committed one. Nothing is
     * committed to DataStore unless the engine accepted and verified it.
     */
    suspend fun mutate(apps: List<AppEntry>, transform: (RuleSet) -> RuleSet): ApplyResult = mutex.withLock {
        val generation = networkGeneration.get()
        val previous = rulesRepository.current()
        val next = transform(previous)
        if (next == previous) {
            // Nothing to apply, but the caller still deserves a proof of the
            // current state instead of a stale success.
            val status = refreshLocked(apps)
            val state = _protection.value
            return@withLock ApplyResult(
                success = state == ProtectionState.ACTIVE || state == ProtectionState.OFF,
                error = if (state == ProtectionState.ERROR) _protectionIssue.value?.name?.lowercase() else null,
                status = status,
                state = state,
            )
        }
        beginCheck()
        val initial = engine.status()
        if (!initial.reachable || !initial.moduleInstalled) {
            _status.value = initial
            publish(evaluate(previous, initial, apps, false), generation)
            return@withLock ApplyResult(
                success = false,
                error = if (!initial.reachable) "root_denied" else "module_missing",
                status = initial,
                state = _protection.value,
            )
        }
        // An empty package list is never a fact on Android: applying a
        // configuration built from it would drop every blocked UID. The engine is
        // queried so the state is not claimed from stale data, but nothing is
        // pushed and nothing is committed.
        if (next.enabled && next.blockedPackages.isNotEmpty() && apps.isEmpty()) {
            _status.value = initial
            publish(evaluate(next, initial, apps, false), generation)
            return@withLock ApplyResult(
                success = false,
                error = "apps_unreadable",
                status = initial,
                state = _protection.value,
            )
        }
        val sync = syncInterfacesLocked(status = initial)
        if (sync is InterfaceSync.Failed || sync is InterfaceSync.Unknown) {
            val status = if (sync is InterfaceSync.Failed) sync.status else initial
            _status.value = status
            publish(ProtectionEvaluation(ProtectionState.ERROR, interfaceIssue), generation)
            return@withLock ApplyResult(
                success = false,
                error = "interfaces_not_confirmed",
                status = status,
                state = ProtectionState.ERROR,
            )
        }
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

        // A zero exit code is not enough: the kernel listing must match the
        // candidate exactly before anything is committed to DataStore.
        if (decision.commit && proven(next, apps, command.status)) {
            val saved = runCatching { rulesRepository.replace(next) }.isSuccess
            if (!saved) {
                // The kernel has the new rules but the app could not persist them:
                // put the kernel back on the committed configuration so the two
                // sources cannot silently diverge.
                val restore = engine.sync(previous, previousUids)
                val restored = restore.result.ok && proven(previous, apps, restore.status)
                lastApplyFailed = true
                _status.value = restore.status
                publish(ProtectionEvaluation(ProtectionState.ERROR, ProtectionIssue.STORE_FAILED), generation)
                record(
                    packageName = "engine",
                    label = "Moteur",
                    action = "APPLY",
                    detail = "Configuration non enregistrée · " +
                        if (restored) "état précédent restauré" else "RESTAURATION IMPOSSIBLE",
                    success = false,
                )
                return@withLock ApplyResult(
                    success = false,
                    error = "store_failed",
                    status = restore.status,
                    state = ProtectionState.ERROR,
                    restored = restored,
                )
            }
            lastApplyFailed = false
            _status.value = command.status
            publish(evaluate(next, command.status, apps, false), generation)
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
        var restored = !decision.restore && proven(previous, apps, status)
        if (!restored) {
            val restore = engine.sync(previous, previousUids)
            status = restore.status
            restored = restore.result.ok && proven(previous, apps, status)
        }
        lastApplyFailed = true
        _status.value = status
        publish(ProtectionEvaluation(ProtectionState.ERROR, ProtectionIssue.APPLY_FAILED), generation)
        record(
            packageName = "engine",
            label = "Moteur",
            action = "APPLY",
            detail = buildString {
                append(decision.error ?: if (decision.commit) "kernel_mismatch" else "verification_failed")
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
    suspend fun reconcile(
        apps: List<AppEntry>,
        forceInterfaces: Boolean = false,
    ): ApplyResult = mutex.withLock {
        reconcileLocked(apps, forceInterfaces)
    }

    private suspend fun reconcileLocked(
        apps: List<AppEntry>,
        forceInterfaces: Boolean = false,
    ): ApplyResult {
        val generation = networkGeneration.get()
        beginCheck()
        // A single status query decides whether anything can be applied at all:
        // without a reachable engine or without the module, nothing is pushed and
        // the state is published once, with its real reason.
        val initial = engine.status()
        if (!initial.reachable || !initial.moduleInstalled) {
            _status.value = initial
            publish(evaluate(rulesRepository.current(), initial, apps, false), generation)
            return ApplyResult(
                success = false,
                error = if (!initial.reachable) "root_denied" else "module_missing",
                status = initial,
                state = _protection.value,
            )
        }
        if (!adoptEngineConfigurationLocked(apps, initial)) {
            val status = _status.value
            publish(ProtectionEvaluation(ProtectionState.ERROR, ProtectionIssue.ADOPTION_INCOMPLETE), generation)
            return ApplyResult(
                success = false,
                error = "adoption_incomplete",
                status = status,
                state = ProtectionState.ERROR,
            )
        }
        val rules = rulesRepository.current()
        // An empty package list is never a fact on Android: reconciling from it
        // would write an enabled configuration with no UID and remove every
        // rule. Refuse before anything is pushed.
        if (rules.enabled && rules.blockedPackages.isNotEmpty() && apps.isEmpty()) {
            _status.value = initial
            publish(evaluate(rules, initial, apps, false), generation)
            return ApplyResult(
                success = false,
                error = "apps_unreadable",
                status = initial,
                state = _protection.value,
            )
        }
        val sync = syncInterfacesLocked(forceInterfaces, initial)
        if (sync is InterfaceSync.Failed || sync is InterfaceSync.Unknown) {
            val status = if (sync is InterfaceSync.Failed) sync.status else initial
            _status.value = status
            publish(ProtectionEvaluation(ProtectionState.ERROR, interfaceIssue), generation)
            return ApplyResult(
                success = false,
                error = "interfaces_not_confirmed",
                status = status,
                state = ProtectionState.ERROR,
            )
        }
        val uids = uidsFor(rules, apps)
        val command = engine.sync(rules, uids)
        // No cellular interface is not a failure: the engine accepted the
        // configuration and keeps the previous kernel state until one appears.
        // That is a PENDING state, proven by the configuration identity, never
        // an ACTIVE one.
        val applied = ApplyVerifier.verify(rules.enabled, uids.size, command.status, true)
        val deferred = ApplyVerifier.deferred(rules.enabled, uids.size, rules.mode, command.status, true)
        val verified = command.result.ok &&
            (applied || deferred) &&
            proven(rules, apps, command.status)
        lastApplyFailed = !verified
        _status.value = command.status
        publish(evaluate(rules, command.status, apps, !verified), generation)
        return ApplyResult(
            success = verified,
            error = command.result.error,
            status = command.status,
            warning = if (command.status.cellInterfaces.isEmpty()) "no_cell_interface" else null,
            state = _protection.value,
        )
    }

    suspend fun panic(): ApplyResult = mutex.withLock {
        val generation = networkGeneration.get()
        beginCheck()
        val command = engine.panic()
        val status = command.status
        _status.value = status
        val verified = command.result.ok &&
            factStatus(status) &&
            status.rulesV4 == 0 && status.rulesV6 == 0 &&
            !status.jumpV4 && !status.jumpV6 &&
            status.chains.isEmpty() &&
            RuleVerifier.checkEmpty(4, status).ok &&
            RuleVerifier.checkEmpty(6, status).ok
        if (verified) {
            val disabled = runCatching {
                rulesRepository.replace(rulesRepository.current().copy(enabled = false))
            }.isSuccess
            lastApplyFailed = !disabled
            // A disabled engine holds no UID: the saved list is not in force.
            publish(evaluate(rulesRepository.current(), status, emptyList(), !disabled), generation)
        } else {
            publish(ProtectionEvaluation(ProtectionState.ERROR, ProtectionIssue.DISABLE_NOT_VERIFIED), generation)
        }
        record(
            packageName = "engine",
            label = "Protection",
            action = "PANIC",
            detail = if (verified) "Toutes les règles CELLGUARD ont été retirées et vérifiées"
            else "Nettoyage incomplet",
            success = verified,
        )
        ApplyResult(verified, command.result.error, status, state = _protection.value)
    }

    suspend fun installModule(apps: List<AppEntry>): ApplyResult = mutex.withLock {
        val generation = networkGeneration.get()
        beginCheck()
        val result = engine.installModule()
        if (!result.ok) {
            val status = engine.status()
            _status.value = status
            publish(evaluate(rulesRepository.current(), status, apps, true), generation)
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

    suspend fun restartDaemon(apps: List<AppEntry>): ApplyResult = mutex.withLock {
        val generation = networkGeneration.get()
        beginCheck()
        val command = engine.restartDaemon()
        val status = engine.status()
        _status.value = status
        publish(evaluate(rulesRepository.current(), status, apps, lastApplyFailed), generation)
        // The command's exit code is not a proof that a daemon is running: the
        // engine must report it alive in a complete, stable status.
        val verified = command.result.ok && factStatus(status) && status.daemonRunning
        ApplyResult(
            success = verified,
            error = if (verified) null else (command.result.error ?: "daemon_not_running"),
            status = status,
            state = _protection.value,
        )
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
     *
     * Nothing is adopted from a status that is not a fact, and nothing is written
     * to DataStore until the dump has been read back against a second status: a
     * racy, partial or contradictory reply describes a configuration the engine
     * may not hold any more.
     *
     * Returns false when the engine's configuration cannot be proven or holds UIDs
     * that cannot be mapped back to an installed application: rebuilding a partial
     * configuration would silently unblock the others.
     */
    private suspend fun adoptEngineConfigurationLocked(apps: List<AppEntry>, status: EngineStatus): Boolean {
        val current = rulesRepository.current()
        if (current.blockedPackages.isNotEmpty()) return true
        if (!status.reachable || !status.moduleInstalled) return true
        if (status.blockedUidCount == 0) return true
        val issue = adoptionStatusIssue(status)
        if (issue != null) return refuseAdoption("statut non probant (${issue.name.lowercase()})")
        _status.value = status
        val config = EngineDumpParser.config(engine.dump())
            ?: return refuseAdoption("le dump du moteur est incomplet ou illisible")
        // The status and the dump are two different commands. They describe the
        // same configuration only when the engine read the same file generation
        // for both, and when the exact UID set of the dump is the one the status
        // announced: a same-sized but different list is not a match.
        val statusGen = status.configGen
            ?: return refuseAdoption("le statut ne porte pas d'empreinte de configuration")
        if (config.configGen != statusGen) {
            return refuseAdoption("le dump appartient à une autre génération de configuration")
        }
        if (config.uids.toSet() != status.blockedSet) {
            return refuseAdoption("les UID du dump ne sont pas ceux annoncés par le statut")
        }
        val after = engine.status()
        val coherent = after.configGen == config.configGen &&
            after.enabled == config.enabled &&
            after.mode == config.mode &&
            after.blockedSet == config.uids.toSet()
        if (adoptionStatusIssue(after) != null || !coherent) {
            return refuseAdoption("la configuration du moteur n'a pas été confirmée")
        }
        val uids = config.uids.toSet()
        if (uids.isEmpty()) return true
        val mapped = apps.filter { it.uid in uids }
        val unmapped = uids - mapped.map { it.uid }.toSet()
        if (unmapped.isNotEmpty()) {
            return refuseAdoption(
                "${unmapped.size} UID du moteur sans application installée " +
                    "(${unmapped.sorted().joinToString(",")})",
            )
        }
        val packages = mapped.map { it.packageName }.toSet()
        val saved = runCatching {
            rulesRepository.replace(
                current.copy(enabled = config.enabled, mode = config.mode, blockedPackages = packages)
            )
        }.isSuccess
        record(
            packageName = "engine",
            label = "Configuration",
            action = "ADOPT",
            detail = if (saved) {
                "${packages.size} application(s) reprises du moteur (${uids.size} UID)"
            } else {
                "Reprise impossible : configuration non enregistrée"
            },
            success = saved,
        )
        return saved
    }

    private suspend fun refuseAdoption(reason: String): Boolean {
        record(
            packageName = "engine",
            label = "Configuration",
            action = "ADOPT",
            detail = "Reprise refusée : $reason",
            success = false,
        )
        return false
    }

    /** Why a status cannot be the base of an adoption, or null when it can. */
    private fun adoptionStatusIssue(status: EngineStatus): ProtectionIssue? {
        EngineStatusParser.protocolIssue(status)?.let { return it }
        if (status.invalidKeys.isNotEmpty()) return ProtectionIssue.PROTOCOL_VALUE_INVALID
        if (!status.complete) return ProtectionIssue.PROTOCOL_INCOMPLETE
        if (status.racySnapshot) return ProtectionIssue.SNAPSHOT_UNSTABLE
        if (status.configError != null) return ProtectionIssue.CONFIG_INVALID
        if (status.mode == null) return ProtectionIssue.PROTOCOL_VALUE_INVALID
        return null
    }

    private fun uidsFor(rules: RuleSet, apps: List<AppEntry>): List<Int> =
        ProtectionEvaluator.expectedUids(rules, apps)

    companion object {
        /** Nothing is claimed until the first complete verification. */
        val INITIAL_STATE: ProtectionState = ProtectionState.CHECKING
    }
}

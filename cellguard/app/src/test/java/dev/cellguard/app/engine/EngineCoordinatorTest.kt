package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.RuleVerifier
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.CommandResult
import dev.cellguard.app.core.model.EngineCommand
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.InstalledJump
import dev.cellguard.app.core.model.JournalEntry
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.core.model.Transport
import dev.cellguard.app.data.engine.EngineApi
import dev.cellguard.app.data.engine.EngineCoordinator
import dev.cellguard.app.data.net.NetworkBackend
import dev.cellguard.app.data.net.NetworkEvents
import dev.cellguard.app.data.net.NetworkMonitor
import dev.cellguard.app.data.repo.JournalSink
import dev.cellguard.app.data.repo.RulesStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The coordinator is the only path between the interface and the root engine.
 * These tests pin what it may claim: the interface list is read back from the
 * engine (never from a cache), a status obtained without the lock proves nothing,
 * and a dead network subscription stops every claim.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EngineCoordinatorTest {

    private fun app(pkg: String, uid: Int) = AppEntry(
        packageName = pkg,
        label = pkg,
        uid = uid,
        isSystem = false,
        isEnabled = true,
        hasLauncher = true,
        versionName = "1.0",
        targetSdk = 37,
        lastUpdateTime = 0L,
        sharedUid = false,
    )

    private val apps = listOf(app("com.example.app", 10123))
    private val rules = RuleSet(enabled = true, blockedPackages = setOf("com.example.app"))
    private val uids = listOf(10123)

    /** A status the kernel would report right after a correct apply. */
    private fun coherent(
        ifaces: List<String> = listOf("rmnet_data0"),
        enabled: Boolean = true,
        module: Boolean = true,
    ): EngineStatus {
        val expected = buildList {
            addAll(RuleVerifier.expected(4, "CELLGUARD4_A", uids, ifaces, BlockMode.REJECT))
            addAll(RuleVerifier.expected(6, "CELLGUARD6_A", uids, ifaces, BlockMode.REJECT))
        }
        val jumps = listOf(
            InstalledJump(4, "OUTPUT", "CELLGUARD4_A", position = 1),
            InstalledJump(6, "OUTPUT", "CELLGUARD6_A", position = 1),
        )
        return EngineStatus(
            reachable = true,
            moduleInstalled = module,
            daemonRunning = true,
            enabled = enabled,
            mode = BlockMode.REJECT,
            cellInterfaces = ifaces,
            blockedUidCount = if (enabled) uids.size else 0,
            iptables = true,
            ip6tables = true,
            jumpV4 = true,
            jumpV6 = true,
            rulesV4 = expected.count { it.family == 4 },
            rulesV6 = expected.count { it.family == 6 },
            rules = expected,
            jumps = jumps,
            rulesReadableV4 = true,
            rulesReadableV6 = true,
            proto = 2,
            complete = true,
            chains = listOf("CELLGUARD4_A", "CELLGUARD6_A"),
            interfacesSource = "app",
        ).withFacts()
    }

    private fun okCommand(status: EngineStatus) =
        EngineCommand(output = "", status = status, result = CommandResult(true, null))

    private inner class FakeEngine(var statusValue: EngineStatus) : EngineApi {
        var statusCalls = 0
        var syncCalls = 0
        val pushed = mutableListOf<List<String>>()

        /** Suspends status() until completed: simulates a slow root call. */
        var gate: CompletableDeferred<Unit>? = null

        /** Answers the next status() calls before falling back to statusValue. */
        val statusQueue = ArrayDeque<EngineStatus>()

        /** Mimics the engine: a confirmed push changes what the engine holds. */
        fun confirmPush(transform: (List<String>) -> EngineStatus = { coherent(ifaces = it) }) {
            interfacesReply = { list ->
                transform(list).also { statusValue = it }.let { okCommand(it) }
            }
        }
        var interfacesReply: (List<String>) -> EngineCommand = { okCommand(statusValue) }
        var syncReply: (RuleSet) -> EngineCommand = { okCommand(statusValue) }
        var daemonReply: EngineCommand = okCommand(statusValue)
        var panicReply: EngineCommand = okCommand(statusValue)

        override suspend fun status(): EngineStatus {
            statusCalls++
            gate?.await()
            return statusQueue.removeFirstOrNull() ?: statusValue
        }

        override suspend fun isRootAvailable() = true

        override suspend fun sync(rules: RuleSet, uids: Collection<Int>): EngineCommand {
            syncCalls++
            return syncReply(rules)
        }

        override suspend fun setInterfaces(interfaces: List<String>): EngineCommand {
            pushed += interfaces
            return interfacesReply(interfaces)
        }

        override suspend fun panic(): EngineCommand = panicReply

        override suspend fun selfTest(): EngineCommand = okCommand(statusValue)

        /** The dump the engine would produce; empty means "unreadable". */
        var dumpText: String = ""

        override suspend fun dump(): String = dumpText

        override suspend fun restartDaemon(): EngineCommand = daemonReply

        override suspend fun installModule(): CommandResult = CommandResult(true, null)
    }

    private class FakeRules(var value: RuleSet) : RulesStore {
        override suspend fun current(): RuleSet = value
        override suspend fun replace(rules: RuleSet) {
            value = rules
        }
    }

    private class FakeJournal : JournalSink {
        val entries = mutableListOf<JournalEntry>()
        override suspend fun record(entry: JournalEntry) {
            entries += entry
        }
    }

    private class FakeNet(
        var interfaces: List<String>? = listOf("rmnet_data0"),
    ) : NetworkBackend {
        override fun register(events: NetworkEvents) = true
        override fun unregister(events: NetworkEvents) = Unit
        override fun snapshot(): NetInfo = NetInfo(transport = Transport.CELLULAR)
        override fun cellularInterfaces(): List<String>? = interfaces
    }

    private fun coordinator(
        engine: FakeEngine,
        rulesStore: FakeRules = FakeRules(rules),
        net: FakeNet = FakeNet(),
    ) = EngineCoordinator(engine, rulesStore, FakeJournal(), NetworkMonitor(net))

    // --- adoption: a dump is only usable for the generation it describes ------

    private fun dumpText(gen: String, uids: List<Int>) = buildString {
        appendLine("CELLGUARD DIAGNOSTIC DUMP")
        appendLine("--- config ---")
        appendLine("config_gen=$gen")
        appendLine("CELLGUARD 1")
        appendLine("enabled=1")
        appendLine("mode=reject")
        uids.forEach { appendLine("blocked=$it") }
        appendLine("--- interfaces ---")
        appendLine("rmnet_data0")
        appendLine("RESULT=ok")
    }

    private fun adoptable(gen: String? = "gen-1", uids: Set<Int> = setOf(10123)) =
        coherent().copy(blockedUidCount = uids.size, blockedSet = uids, configGen = gen)

    private fun emptyStore() = FakeRules(RuleSet(enabled = true, blockedPackages = emptySet()))

    @Test
    fun `the engine configuration is adopted when the dump names the same generation`() = runTest {
        val engine = FakeEngine(adoptable())
        engine.confirmPush()
        engine.dumpText = dumpText("gen-1", listOf(10123))
        val store = emptyStore()
        val coordinator = coordinator(engine, store)

        coordinator.reconcile(apps)

        assertEquals(setOf("com.example.app"), store.value.blockedPackages)
    }

    @Test
    fun `a dump from another generation is never adopted`() = runTest {
        val engine = FakeEngine(adoptable("gen-2"))
        engine.dumpText = dumpText("gen-1", listOf(10123))
        val store = emptyStore()
        val coordinator = coordinator(engine, store)

        coordinator.reconcile(apps)

        assertEquals(emptySet<String>(), store.value.blockedPackages)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.ADOPTION_INCOMPLETE, coordinator.protectionIssue.value)
    }

    // Every UID used below belongs to an installed application: a refusal can
    // only come from the identity of the set, never from an unmapped UID.
    private val knownApps = listOf(
        app("com.example.app", 10123),
        app("com.example.other", 10145),
        app("com.example.third", 10199),
    )

    @Test
    fun `a same-sized uid set with a different identity is never adopted`() = runTest {
        // Two UIDs on each side, all known, same generation, same enabled, same
        // mode: a comparison on the size alone would adopt the wrong configuration.
        val engine = FakeEngine(adoptable("gen-1", setOf(10123, 10145)))
        engine.dumpText = dumpText("gen-1", listOf(10123, 10199))
        val store = emptyStore()
        val coordinator = coordinator(engine, store)

        coordinator.reconcile(knownApps)

        assertEquals(emptySet<String>(), store.value.blockedPackages)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.ADOPTION_INCOMPLETE, coordinator.protectionIssue.value)
    }

    @Test
    fun `an identical uid set is adopted`() = runTest {
        val engine = FakeEngine(adoptable("gen-1", setOf(10123, 10145)))
        engine.dumpText = dumpText("gen-1", listOf(10123, 10145))
        val store = emptyStore()
        val coordinator = coordinator(engine, store)

        coordinator.reconcile(knownApps)

        assertEquals(
            setOf("com.example.app", "com.example.other"),
            store.value.blockedPackages,
        )
    }

    @Test
    fun `a same-sized but different uid list is never adopted`() = runTest {
        // Both sides say "one UID": only the identity of the UID proves they are
        // the same configuration.
        val engine = FakeEngine(adoptable("gen-1", setOf(10123)))
        engine.dumpText = dumpText("gen-1", listOf(10145))
        val store = emptyStore()
        val coordinator = coordinator(engine, store)

        coordinator.reconcile(apps)

        assertEquals(emptySet<String>(), store.value.blockedPackages)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
    }

    @Test
    fun `a status without a configuration generation is never adopted`() = runTest {
        val engine = FakeEngine(adoptable(gen = null))
        engine.dumpText = dumpText("gen-1", listOf(10123))
        val store = emptyStore()
        val coordinator = coordinator(engine, store)

        coordinator.reconcile(apps)

        assertEquals(emptySet<String>(), store.value.blockedPackages)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
    }

    // --- interface synchronisation ---------------------------------------------

    @Test
    fun `an external edit of the engine list is corrected`() = runTest {
        // The engine says rmnet_data1 (the file was edited or restored from an old
        // backup); Android says rmnet_data0.
        val engine = FakeEngine(coherent(ifaces = listOf("rmnet_data1")))
        engine.confirmPush()
        val coordinator = coordinator(engine)

        coordinator.refresh(apps)

        assertEquals(listOf(listOf("rmnet_data0")), engine.pushed)
        assertEquals(listOf("rmnet_data0"), coordinator.status.value.cellInterfaces)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
    }

    @Test
    fun `the list this app pushed last is never used as proof`() = runTest {
        // First call: the engine already matches, so nothing is pushed.
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps)
        assertEquals(0, engine.pushed.size)
        val callsAfterFirst = engine.statusCalls

        // Second call with no hint status: the engine must be asked again, even
        // though the previous list is known.
        coordinator.refresh(apps)
        assertTrue(
            "the engine must be queried again, not answered from a cache",
            engine.statusCalls > callsAfterFirst,
        )
    }

    @Test
    fun `a stale cache does not hide a needed push`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps) // cache = [rmnet_data0], nothing pushed

        // The module is reinstalled: its state directory is gone, so the engine
        // reports no interface while Android still reports one.
        engine.statusValue = coherent(ifaces = emptyList())
        engine.confirmPush()
        coordinator.refresh(apps)

        assertEquals(1, engine.pushed.size)
        assertEquals(listOf("rmnet_data0"), coordinator.status.value.cellInterfaces)
    }

    @Test
    fun `a sync that the engine does not confirm is a failure`() = runTest {
        val engine = FakeEngine(coherent(ifaces = emptyList()))
        // The command answers "ok" but the engine still holds another list.
        engine.interfacesReply = { okCommand(coherent(ifaces = listOf("rmnet_data9"))) }
        val coordinator = coordinator(engine)

        val status = coordinator.refresh(apps)

        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.INTERFACE_SYNC_FAILED, coordinator.protectionIssue.value)
        assertEquals(listOf("rmnet_data9"), status.cellInterfaces)
    }

    @Test
    fun `a sync returning an incomplete status is a failure`() = runTest {
        val engine = FakeEngine(coherent(ifaces = emptyList()))
        engine.interfacesReply = { okCommand(coherent(ifaces = it).copy(complete = false)) }
        val coordinator = coordinator(engine)

        coordinator.refresh(apps)

        // The failure is reported with its real cause: the reply was incomplete.
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.PROTOCOL_INCOMPLETE, coordinator.protectionIssue.value)
    }

    @Test
    fun `an unusable engine status is never compared against the cache`() = runTest {
        // The engine answers with a racy listing: it proves nothing, so nothing is
        // pushed and the state cannot be ACTIVE.
        val engine = FakeEngine(coherent().copy(racySnapshot = true))
        val coordinator = coordinator(engine)

        coordinator.refresh(apps)

        assertEquals(0, engine.pushed.size)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.SNAPSHOT_UNSTABLE, coordinator.protectionIssue.value)
    }

    // --- state publication ------------------------------------------------------

    @Test
    fun `a coherent status is ACTIVE after a refresh`() = runTest {
        val coordinator = coordinator(FakeEngine(coherent()))
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
    }

    @Test
    fun `a racy status is never presented as a stable snapshot`() = runTest {
        val coordinator = coordinator(FakeEngine(coherent().copy(racySnapshot = true)))
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.SNAPSHOT_UNSTABLE, coordinator.protectionIssue.value)
    }

    @Test
    fun `an invalid protocol value is never read as zero`() = runTest {
        val coordinator = coordinator(
            FakeEngine(coherent().copy(invalidKeys = listOf("rules_v4"))),
        )
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.PROTOCOL_VALUE_INVALID, coordinator.protectionIssue.value)
    }

    @Test
    fun `a dead network subscription stops every claim and recovers to CHECKING`() = runTest {
        val coordinator = coordinator(FakeEngine(coherent()))
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)

        coordinator.onNetworkChanged(NetInfo(subscriptionFailed = true))
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.NETWORK_MONITOR_FAILED, coordinator.protectionIssue.value)

        // Even a refresh that proves the kernel must not override the error.
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.NETWORK_MONITOR_FAILED, coordinator.protectionIssue.value)

        // Registration is back: nothing is claimed until the next verification.
        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR))
        assertEquals(ProtectionState.CHECKING, coordinator.protection.value)

        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
    }

    // --- apply path -------------------------------------------------------------

    @Test
    fun `mutate refuses to apply when the interfaces cannot be confirmed`() = runTest {
        val engine = FakeEngine(coherent(ifaces = emptyList()))
        engine.interfacesReply = { okCommand(coherent(ifaces = listOf("rmnet_data9"))) }
        val coordinator = coordinator(engine)

        val result = coordinator.mutate(apps) { it.copy(blockedPackages = it.blockedPackages + "com.other") }

        assertFalse(result.success)
        assertEquals("interfaces_not_confirmed", result.error)
        assertEquals(ProtectionState.ERROR, result.state)
    }

    @Test
    fun `mutate without a cellular interface commits the configuration as pending`() = runTest {
        val store = FakeRules(rules)
        // The engine accepts the candidate but applies nothing: no interface.
        val offline = coherent(ifaces = emptyList()).copy(
            blockedUidCount = 2,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            jumps = emptyList(),
            chains = emptyList(),
        ).withFacts()
        val engine = FakeEngine(offline)
        engine.syncReply = { okCommand(offline) }
        val coordinator = coordinator(engine, store, FakeNet(interfaces = emptyList()))
        val installed = apps + app("com.other", 10500)

        val result = coordinator.mutate(installed) { it.copy(blockedPackages = it.blockedPackages + "com.other") }

        assertTrue("the accepted configuration must not be reported as a failure", result.success)
        assertEquals(ProtectionState.PENDING, result.state)
        assertEquals(ProtectionIssue.NO_CELLULAR_INTERFACE, coordinator.protectionIssue.value)
        assertEquals(setOf("com.example.app", "com.other"), store.value.blockedPackages)
    }

    @Test
    fun `reconcile without a cellular interface publishes pending, not error`() = runTest {
        val offline = coherent(ifaces = emptyList()).copy(
            blockedUidCount = 1,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            jumps = emptyList(),
            chains = emptyList(),
        ).withFacts()
        val engine = FakeEngine(offline)
        engine.syncReply = { okCommand(offline) }
        val coordinator = coordinator(engine, FakeRules(rules), FakeNet(interfaces = emptyList()))

        val result = coordinator.reconcile(apps)

        assertTrue(result.success)
        assertEquals(ProtectionState.PENDING, result.state)
        assertEquals(ProtectionIssue.NO_CELLULAR_INTERFACE, coordinator.protectionIssue.value)
    }

    @Test
    fun `an empty package list never wipes the rules`() = runTest {
        val store = FakeRules(rules)
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine, store)

        val result = coordinator.reconcile(emptyList())

        assertFalse("an unreadable package list is not a configuration", result.success)
        assertEquals("apps_unreadable", result.error)
        assertEquals("the committed configuration is untouched", rules, store.value)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.APPS_UNREADABLE, coordinator.protectionIssue.value)
        assertEquals("nothing was pushed to the engine", 0, engine.syncCalls)
    }

    @Test
    fun `an empty package list never applies a blocking configuration`() = runTest {
        val store = FakeRules(rules)
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine, store)

        val result = coordinator.mutate(emptyList()) {
            it.copy(blockedPackages = it.blockedPackages + "com.other")
        }

        assertFalse(result.success)
        assertEquals("apps_unreadable", result.error)
        assertEquals(rules, store.value)
        assertEquals(0, engine.syncCalls)
    }

    @Test
    fun `a rejected candidate keeps the committed configuration`() = runTest {
        val store = FakeRules(rules)
        val engine = FakeEngine(coherent())
        // The engine rejects the candidate and reports the previous state.
        engine.syncReply = { okCommand(coherent().copy(mode = BlockMode.DROP)) }
        val coordinator = coordinator(engine, store)

        val result = coordinator.mutate(apps) { it.copy(blockedPackages = it.blockedPackages + "com.other") }

        assertFalse(result.success)
        assertEquals(rules, store.value)
        assertEquals(ProtectionState.ERROR, result.state)
    }

    // --- daemon ------------------------------------------------------------------

    @Test
    fun `restartDaemon requires a complete status, not just a running flag`() = runTest {
        // The restart command answers, but the status that follows is truncated:
        // "daemon=1" cannot be trusted from a partial reply.
        val engine = FakeEngine(coherent().copy(complete = false, daemonRunning = true))
        engine.daemonReply = okCommand(coherent().copy(daemonRunning = true))
        val coordinator = coordinator(engine)

        val result = coordinator.restartDaemon(apps)

        assertFalse(result.success)
    }

    @Test
    fun `restartDaemon succeeds on a complete status with a running daemon`() = runTest {
        val engine = FakeEngine(coherent())
        engine.daemonReply = okCommand(coherent().copy(daemonRunning = true))
        val coordinator = coordinator(engine)

        assertTrue(coordinator.restartDaemon(apps).success)
    }

    // --- D26: a network change invalidates the previous proof -------------------

    @Test
    fun `a network event withdraws ACTIVE before any verification runs`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
        val calls = engine.statusCalls

        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data1"))

        // No engine call happened between the event and this assertion: the old
        // ACTIVE was withdrawn by the event itself, not by the next verification.
        assertEquals(calls, engine.statusCalls)
        assertEquals(ProtectionState.CHECKING, coordinator.protection.value)
        assertEquals(null, coordinator.protectionIssue.value)
    }

    @Test
    fun `a network event withdraws OFF as well`() = runTest {
        val engine = FakeEngine(
            EngineStatus(
                reachable = true, moduleInstalled = true, proto = 2, complete = true,
                iptables = true, ip6tables = true, rulesReadableV4 = true, rulesReadableV6 = true,
                interfacesSource = "app",
            ).withFacts(),
        )
        val store = FakeRules(RuleSet(enabled = false, blockedPackages = emptySet()))
        val coordinator = coordinator(engine, store)
        coordinator.refresh(apps)
        assertEquals(ProtectionState.OFF, coordinator.protection.value)

        coordinator.onNetworkChanged(NetInfo(transport = Transport.WIFI, interfaceName = "wlan0"))

        assertEquals(ProtectionState.CHECKING, coordinator.protection.value)
    }

    @Test
    fun `a network change whose sync is refused is ERROR, never ACTIVE`() = runTest {
        val engine = FakeEngine(coherent())
        val net = FakeNet()
        val coordinator = coordinator(engine, net = net)
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)

        net.interfaces = listOf("rmnet_data1")
        engine.interfacesReply = { okCommand(coherent(ifaces = listOf("rmnet_data9"))) }
        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data1"))
        coordinator.refresh(apps)

        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.INTERFACE_SYNC_FAILED, coordinator.protectionIssue.value)
    }

    @Test
    fun `an unreadable interface list after a network change is ERROR`() = runTest {
        val engine = FakeEngine(coherent())
        val net = FakeNet()
        val coordinator = coordinator(engine, net = net)
        coordinator.refresh(apps)

        net.interfaces = null
        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR))
        coordinator.refresh(apps)

        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.INTERFACE_READ_FAILED, coordinator.protectionIssue.value)
    }

    @Test
    fun `the status read after a successful sync must itself be complete`() = runTest {
        val engine = FakeEngine(coherent(ifaces = emptyList()))
        engine.confirmPush()
        // First read: the list to compare. Second read (after the push): truncated.
        engine.statusQueue.addLast(coherent(ifaces = emptyList()))
        engine.statusQueue.addLast(coherent().copy(complete = false))
        val coordinator = coordinator(engine)

        coordinator.refresh(apps)

        assertEquals(1, engine.pushed.size)
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.PROTOCOL_INCOMPLETE, coordinator.protectionIssue.value)
    }

    @Test
    fun `a proof obtained before a network event is never published as ACTIVE`() = runTest {
        val engine = FakeEngine(coherent())
        val gate = CompletableDeferred<Unit>()
        engine.gate = gate
        val coordinator = coordinator(engine)

        val slow = launch { coordinator.refresh(apps) }
        advanceUntilIdle() // suspended inside status(): the proof is being built
        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data1"))
        gate.complete(Unit)
        slow.join()

        // The answer describes the network that existed before the event.
        assertEquals(ProtectionState.CHECKING, coordinator.protection.value)

        engine.gate = null
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
    }

    @Test
    fun `rapid network events leave one consistent state and no duplicate push`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)

        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data0"))
        val first = launch { coordinator.refresh(apps) }
        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data0"))
        val second = launch { coordinator.refresh(apps) }
        first.join()
        second.join()

        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
        assertTrue("the unchanged list must not be pushed twice", engine.pushed.size <= 1)
    }

    @Test
    fun `a network event during a running verification cannot resurrect ACTIVE`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)

        val gate = CompletableDeferred<Unit>()
        engine.gate = gate
        val slow = launch { coordinator.refresh(apps) }
        advanceUntilIdle()
        coordinator.onNetworkChanged(NetInfo(transport = Transport.NONE))
        assertEquals(ProtectionState.CHECKING, coordinator.protection.value)
        gate.complete(Unit)
        slow.join()

        assertEquals(ProtectionState.CHECKING, coordinator.protection.value)
    }

    // --- D57: an invalidation that fails leaves no current proof ----------------

    @Test
    fun `a lost proof is ERROR and an in-flight verification cannot restore ACTIVE`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps)
        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)

        val gate = CompletableDeferred<Unit>()
        engine.gate = gate
        val slow = launch { coordinator.refresh(apps) }
        advanceUntilIdle() // suspended inside the root call

        // The network changed, but the event could not invalidate the proof.
        coordinator.onNetworkProofLost()
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.NETWORK_INVALIDATION_FAILED, coordinator.protectionIssue.value)

        // The blocked verification returns a complete, coherent status.
        gate.complete(Unit)
        slow.join()

        // It was built while the proof was lost: it must not replace the error,
        // and above all it must not publish ACTIVE again.
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.NETWORK_INVALIDATION_FAILED, coordinator.protectionIssue.value)
    }

    @Test
    fun `a failed verification is ERROR, not a lingering CHECKING`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps)

        coordinator.onVerificationFailed()

        assertEquals(ProtectionState.ERROR, coordinator.protection.value)
        assertEquals(ProtectionIssue.ENGINE_UNREACHABLE, coordinator.protectionIssue.value)
    }

    @Test
    fun `the next verification decides again after a lost proof`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.refresh(apps)
        coordinator.onNetworkProofLost()
        assertEquals(ProtectionState.ERROR, coordinator.protection.value)

        // A new event starts a new verification: the lost proof is not inherited.
        coordinator.onNetworkChanged(NetInfo(transport = Transport.CELLULAR, interfaceName = "rmnet_data0"))
        coordinator.refresh(apps)

        assertEquals(ProtectionState.ACTIVE, coordinator.protection.value)
    }
}

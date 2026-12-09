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
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        )
    }

    private fun okCommand(status: EngineStatus) =
        EngineCommand(output = "", status = status, result = CommandResult(true, null))

    private inner class FakeEngine(var statusValue: EngineStatus) : EngineApi {
        var statusCalls = 0
        val pushed = mutableListOf<List<String>>()
        var interfacesReply: (List<String>) -> EngineCommand = { okCommand(statusValue) }
        var syncReply: (RuleSet) -> EngineCommand = { okCommand(statusValue) }
        var daemonReply: EngineCommand = okCommand(statusValue)
        var panicReply: EngineCommand = okCommand(statusValue)

        override suspend fun status(): EngineStatus {
            statusCalls++
            return statusValue
        }

        override suspend fun isRootAvailable() = true

        override suspend fun sync(rules: RuleSet, uids: Collection<Int>): EngineCommand =
            syncReply(rules)

        override suspend fun setInterfaces(interfaces: List<String>): EngineCommand {
            pushed += interfaces
            return interfacesReply(interfaces)
        }

        override suspend fun panic(): EngineCommand = panicReply

        override suspend fun selfTest(): EngineCommand = okCommand(statusValue)

        override suspend fun dump(): String = ""

        override suspend fun blockedUids(): List<Int>? = null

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

    // --- interface synchronisation ---------------------------------------------

    @Test
    fun `an external edit of the engine list is corrected`() = runTest {
        // The engine says rmnet_data1 (the file was edited or restored from an old
        // backup); Android says rmnet_data0.
        val engine = FakeEngine(coherent(ifaces = listOf("rmnet_data1")))
        engine.interfacesReply = { okCommand(coherent(ifaces = it)) }
        val coordinator = coordinator(engine)

        val confirmed = coordinator.syncInterfaces()

        assertEquals(listOf(listOf("rmnet_data0")), engine.pushed)
        assertEquals(listOf("rmnet_data0"), confirmed)
    }

    @Test
    fun `the list this app pushed last is never used as proof`() = runTest {
        // First call: the engine already matches, so nothing is pushed.
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.syncInterfaces()
        assertEquals(0, engine.pushed.size)
        val callsAfterFirst = engine.statusCalls

        // Second call with no hint status: the engine must be asked again, even
        // though the previous list is known.
        coordinator.syncInterfaces()
        assertTrue(
            "the engine must be queried again, not answered from a cache",
            engine.statusCalls > callsAfterFirst,
        )
    }

    @Test
    fun `a stale cache does not hide a needed push`() = runTest {
        val engine = FakeEngine(coherent())
        val coordinator = coordinator(engine)
        coordinator.syncInterfaces() // cache = [rmnet_data0], nothing pushed

        // The module is reinstalled: its state directory is gone, so the engine
        // reports no interface while Android still reports one.
        engine.statusValue = coherent(ifaces = emptyList())
        engine.interfacesReply = { okCommand(coherent(ifaces = it)) }
        val confirmed = coordinator.syncInterfaces()

        assertEquals(1, engine.pushed.size)
        assertEquals(listOf("rmnet_data0"), confirmed)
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
}

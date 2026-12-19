package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.ApplyVerifier
import dev.cellguard.app.core.engine.RuleTransaction
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.RuleSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleTransactionTest {

    private fun status(
        enabled: Boolean = true,
        mode: BlockMode = BlockMode.REJECT,
        blocked: Int = 2,
        ifaces: List<String> = listOf("rmnet_data0"),
        rulesV4: Int = 2,
        rulesV6: Int = 2,
        jumpV4: Boolean = true,
        jumpV6: Boolean = true,
        iptables: Boolean = true,
        ip6tables: Boolean = true,
        proto: Int = 2,
        complete: Boolean = true,
        chains: List<String> = listOf("CELLGUARD4_A", "CELLGUARD6_A"),
    ) = EngineStatus(
        reachable = true,
        moduleInstalled = true,
        daemonRunning = true,
        enabled = enabled,
        mode = mode,
        cellInterfaces = ifaces,
        blockedUidCount = blocked,
        iptables = iptables,
        ip6tables = ip6tables,
        jumpV4 = jumpV4,
        jumpV6 = jumpV6,
        rulesV4 = rulesV4,
        rulesV6 = rulesV6,
        proto = proto,
        complete = complete,
        chains = chains,
    )

    private val previous = RuleSet(enabled = true, blockedPackages = setOf("a", "b"))
    private val next = RuleSet(enabled = true, blockedPackages = setOf("a", "b", "c"))

    @Test
    fun `verified candidate is committed`() {
        val d = RuleTransaction.decide(next, 3, previous, 2, status(blocked = 3, rulesV4 = 3, rulesV6 = 3), true, null)
        assertTrue(d.commit)
        assertFalse(d.restore)
        assertNull(d.error)
    }

    @Test
    fun `a configuration accepted without a cellular interface is committed as deferred`() {
        // No interface: the engine keeps the previous kernel state and accepts
        // the candidate for later. The configuration is committed, but the
        // decision is marked deferred so the state is PENDING, not ACTIVE.
        val offline = status(
            ifaces = emptyList(),
            blocked = 3,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            chains = emptyList(),
        )
        val d = RuleTransaction.decide(next, 3, previous, 2, offline, true, null)
        assertTrue(d.commit)
        assertTrue(d.deferred)
        assertFalse(d.restore)
        assertNull(d.error)
    }

    @Test
    fun `a failed command is never deferred`() {
        val offline = status(
            ifaces = emptyList(),
            blocked = 3,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            chains = emptyList(),
        )
        val d = RuleTransaction.decide(next, 3, previous, 2, offline, false, "apply_failed")
        assertFalse(d.commit)
        assertFalse(d.deferred)
    }

    @Test
    fun `ipv4 failure keeps the previous configuration`() {
        // The engine rolled back: it still reports the previous 2 UIDs.
        val d = RuleTransaction.decide(next, 3, previous, 2, status(blocked = 2), false, "apply_failed")
        assertFalse(d.commit)
        assertFalse("rollback already coherent, no second push", d.restore)
        assertEquals("apply_failed", d.error)
    }

    @Test
    fun `ipv6 failure without a jump asks for an explicit restore`() {
        // The previous configuration is not fully in force (IPv6 jump missing):
        // the app must push it again instead of assuming the engine restored it.
        val d = RuleTransaction.decide(
            next, 3, previous, 2,
            status(blocked = 2, rulesV6 = 2, jumpV6 = false), false, "apply_failed",
        )
        assertFalse(d.commit)
        assertTrue(d.restore)
    }

    @Test
    fun `partial apply asks for an explicit restore`() {
        // IPv4 took the candidate, IPv6 did not: the engine is neither on the
        // candidate nor on the previous configuration.
        val d = RuleTransaction.decide(
            next, 3, previous, 2,
            status(blocked = 3, rulesV4 = 3, rulesV6 = 2, jumpV6 = false), false, "apply_failed",
        )
        assertFalse(d.commit)
        assertTrue(d.restore)
    }

    @Test
    fun `verification failure without engine error is reported`() {
        val d = RuleTransaction.decide(next, 3, previous, 2, status(blocked = 2), true, null)
        assertFalse(d.commit)
        assertEquals("verification_failed", d.error)
    }

    @Test
    fun `mode change is verified against the engine mode`() {
        val dropped = next.copy(mode = BlockMode.DROP)
        val d = RuleTransaction.decide(dropped, 3, previous, 2, status(blocked = 3, mode = BlockMode.REJECT), true, null)
        assertFalse(d.commit)
        assertTrue(d.restore)
    }

    @Test
    fun `disabling protection expects zero rules`() {
        val off = previous.copy(enabled = false)
        val d = RuleTransaction.decide(
            off,
            2,
            previous,
            2,
            status(enabled = false, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false, chains = emptyList()),
            true,
            null,
        )
        assertTrue(d.commit)
    }

    @Test
    fun `configMatches compares enabled mode and uid count`() {
        assertTrue(ApplyVerifier.configMatches(previous, 2, status()))
        assertFalse(ApplyVerifier.configMatches(previous, 3, status()))
        assertFalse(ApplyVerifier.configMatches(previous.copy(mode = BlockMode.DROP), 2, status()))
        assertFalse(ApplyVerifier.configMatches(previous.copy(enabled = false), 2, status()))
        assertFalse(ApplyVerifier.configMatches(previous, 2, status().copy(reachable = false)))
    }
}

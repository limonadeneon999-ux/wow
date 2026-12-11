package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.RuleVerifier
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.InstalledJump
import dev.cellguard.app.core.model.InstalledRule
import dev.cellguard.app.core.model.ProtectionIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleVerifierTest {

    private val uids = listOf(10123, 10145)
    private val ifaces = listOf("rmnet_data0", "rmnet_data1")

    private fun rules(family: Int = 4, chain: String = "CELLGUARD4_A", mode: BlockMode = BlockMode.REJECT) =
        RuleVerifier.expected(family, chain, uids, ifaces, mode)

    private fun status(
        rules: List<InstalledRule> = rules() + rules(6, "CELLGUARD6_A"),
        jumps: List<InstalledJump> = listOf(
            InstalledJump(4, "OUTPUT", "CELLGUARD4_A", position = 1),
            InstalledJump(6, "OUTPUT", "CELLGUARD6_A", position = 1),
        ),
        chains: List<String> = listOf("CELLGUARD4_A", "CELLGUARD6_A"),
        proto: Int = 2,
        complete: Boolean = true,
        readableV4: Boolean = true,
        readableV6: Boolean = true,
        unparsed: List<String> = emptyList(),
    ) = EngineStatus(
        reachable = true,
        moduleInstalled = true,
        daemonRunning = true,
        enabled = true,
        cellInterfaces = ifaces,
        blockedUidCount = uids.size,
        iptables = true,
        ip6tables = true,
        rules = rules,
        jumps = jumps,
        unparsedRules = unparsed,
        rulesReadableV4 = readableV4,
        rulesReadableV6 = readableV6,
        proto = proto,
        complete = complete,
        chains = chains,
    ).withFacts()

    private fun checkV4(s: EngineStatus, mode: BlockMode = BlockMode.REJECT) =
        RuleVerifier.checkFamily(4, s, uids, mode)

    @Test
    fun `exact rules are accepted`() {
        assertTrue(checkV4(status()).ok)
        assertTrue(RuleVerifier.checkFamily(6, status(), uids, BlockMode.REJECT).ok)
    }

    @Test
    fun `expected rules cover every uid and interface pair`() {
        val expected = rules()
        assertEquals(4, expected.size)
        assertTrue(expected.contains(InstalledRule(4, "CELLGUARD4_A", 10145, "rmnet_data1", "REJECT", "icmp-port-unreachable")))
    }

    @Test
    fun `a missing rule is detected`() {
        val s = status(rules = rules().drop(1) + rules(6, "CELLGUARD6_A"))
        val r = checkV4(s)
        assertEquals(false, r.ok)
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `an extra rule is detected`() {
        val extra = InstalledRule(4, "CELLGUARD4_A", 10999, "rmnet_data0", "REJECT", "icmp-port-unreachable")
        val r = checkV4(status(rules = rules() + extra + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a duplicated rule is detected`() {
        val dup = rules().first()
        val r = checkV4(status(rules = rules() + dup + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a wrong interface is detected`() {
        val wrong = rules().first().copy(iface = "wlan0")
        val r = checkV4(status(rules = rules().drop(1) + wrong + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a wrong uid is detected`() {
        val wrong = rules().first().copy(uid = 10000)
        val r = checkV4(status(rules = rules().drop(1) + wrong + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a wrong target is detected`() {
        val wrong = rules().first().copy(target = "ACCEPT", rejectWith = null)
        val r = checkV4(status(rules = rules().drop(1) + wrong + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a wrong reject-with is detected`() {
        val wrong = rules().first().copy(rejectWith = "icmp-host-prohibited")
        val r = checkV4(status(rules = rules().drop(1) + wrong + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a wrong chain is detected`() {
        val r = checkV4(status(rules = rules(chain = "CELLGUARD4_B") + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, r.issue)
    }

    @Test
    fun `a reordered chain is detected`() {
        val r = checkV4(status(rules = rules().reversed() + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULE_ORDER_MISMATCH, r.issue)
    }

    @Test
    fun `REJECT requested but DROP installed is detected`() {
        val r = checkV4(status(rules = rules(mode = BlockMode.DROP) + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `DROP requested but REJECT installed is detected`() {
        val r = checkV4(status(), mode = BlockMode.DROP)
        assertEquals(ProtectionIssue.RULES_MISMATCH, r.issue)
    }

    @Test
    fun `a missing jump is detected`() {
        val r = checkV4(status(jumps = listOf(InstalledJump(6, "OUTPUT", "CELLGUARD6_A"))))
        assertEquals(ProtectionIssue.JUMP_MISSING, r.issue)
    }

    @Test
    fun `a jump to a foreign chain is detected`() {
        val r = checkV4(status(jumps = listOf(InstalledJump(4, "OUTPUT", "CELLGUARD4_C"), InstalledJump(6, "OUTPUT", "CELLGUARD6_A"))))
        assertEquals(ProtectionIssue.JUMP_MISMATCH, r.issue)
    }

    @Test
    fun `a jump from another chain is detected`() {
        val r = checkV4(status(jumps = listOf(InstalledJump(4, "FORWARD", "CELLGUARD4_A"), InstalledJump(6, "OUTPUT", "CELLGUARD6_A"))))
        assertEquals(ProtectionIssue.JUMP_MISMATCH, r.issue)
    }

    @Test
    fun `two jumps are detected`() {
        val r = checkV4(
            status(
                jumps = listOf(
                    InstalledJump(4, "OUTPUT", "CELLGUARD4_A"),
                    InstalledJump(4, "OUTPUT", "CELLGUARD4_B"),
                    InstalledJump(6, "OUTPUT", "CELLGUARD6_A"),
                )
            )
        )
        assertEquals(ProtectionIssue.JUMP_DUPLICATED, r.issue)
    }

    @Test
    fun `rules left in the inactive chain are detected`() {
        val stale = InstalledRule(4, "CELLGUARD4_B", 10123, "rmnet_data0", "REJECT", "icmp-port-unreachable")
        val r = checkV4(status(rules = rules() + stale + rules(6, "CELLGUARD6_A")))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, r.issue)
    }

    @Test
    fun `an unreadable family is never validated`() {
        val r = checkV4(status(readableV4 = false))
        assertEquals(ProtectionIssue.RULES_UNREADABLE, r.issue)
    }

    @Test
    fun `an unknown rule shape makes the family unverifiable`() {
        val r = checkV4(status(unparsed = listOf("4|CELLGUARD4_A|-A CELLGUARD4_A -j LOG")))
        assertEquals(ProtectionIssue.RULES_UNREADABLE, r.issue)
    }

    @Test
    fun `ipv6 uses the icmp6 reject code`() {
        val v6 = rules(6, "CELLGUARD6_A")
        assertEquals("icmp6-port-unreachable", v6.first().rejectWith)
        val wrong = v6.first().copy(rejectWith = "icmp-port-unreachable")
        val s = status(rules = rules() + v6.drop(1) + wrong)
        assertEquals(ProtectionIssue.RULES_MISMATCH, RuleVerifier.checkFamily(6, s, uids, BlockMode.REJECT).issue)
    }

    @Test
    fun `an empty family passes checkEmpty only when nothing is installed`() {
        assertTrue(
            RuleVerifier.checkEmpty(4, status(rules = emptyList(), jumps = emptyList(), chains = emptyList())).ok
        )
        assertEquals(
            ProtectionIssue.RESIDUAL_RULES,
            RuleVerifier.checkEmpty(4, status()).issue,
        )
        assertEquals(
            ProtectionIssue.RESIDUAL_RULES,
            RuleVerifier.checkEmpty(4, status(rules = emptyList())).issue,
        )
    }

    @Test
    fun `checkEmpty refuses a missing backend`() {
        // An absent backend proves nothing: it is not an empty family.
        val s = status(rules = emptyList(), jumps = emptyList(), chains = emptyList())
            .copy(iptables = false, rulesReadableV4 = false)
        assertEquals(ProtectionIssue.IPV4_BACKEND_MISSING, RuleVerifier.checkEmpty(4, s).issue)
    }

    @Test
    fun `checkEmpty refuses to conclude when the listing is unreadable`() {
        val s = status(rules = emptyList(), jumps = emptyList(), readableV4 = false)
        assertEquals(ProtectionIssue.RULES_UNREADABLE, RuleVerifier.checkEmpty(4, s).issue)
    }
}

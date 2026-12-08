package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.InstalledRule
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.RULE_ORDER

/** Outcome of comparing the kernel with what the configuration requires. */
data class RuleCheck(val ok: Boolean, val issue: ProtectionIssue? = null) {
    companion object {
        val OK = RuleCheck(true)
        fun bad(issue: ProtectionIssue) = RuleCheck(false, issue)
    }
}

/**
 * Structural verification of the installed rules: the kernel listing is compared
 * field by field with the rules the engine is supposed to have written (UID,
 * interface, family, chain, target, reject-with), not just counted.
 */
object RuleVerifier {

    private fun prefix(family: Int) = if (family == 6) "CELLGUARD6" else "CELLGUARD4"

    fun chainNames(family: Int): Set<String> = setOf("${prefix(family)}_A", "${prefix(family)}_B")

    private fun rejectWith(family: Int) =
        if (family == 6) "icmp6-port-unreachable" else "icmp-port-unreachable"

    /**
     * Expected rules in the exact order the engine appends them: UID first, then
     * interface, both in the order the app sent them.
     */
    fun expected(
        family: Int,
        chain: String,
        uids: List<Int>,
        ifaces: List<String>,
        mode: BlockMode,
    ): List<InstalledRule> {
        val target = if (mode == BlockMode.DROP) "DROP" else "REJECT"
        val rw = if (mode == BlockMode.DROP) null else rejectWith(family)
        return uids.flatMap { uid ->
            ifaces.map { iface -> InstalledRule(family, chain, uid, iface, target, rw) }
        }
    }

    private fun readable(family: Int, status: EngineStatus) =
        if (family == 4) status.rulesReadableV4 else status.rulesReadableV6

    private fun hasBackend(family: Int, status: EngineStatus) =
        if (family == 4) status.iptables else status.ip6tables

    /**
     * The family must be enabled with exactly the expected rules, behind exactly
     * one jump, and nothing else in the other CELLGUARD chain.
     */
    fun checkFamily(family: Int, status: EngineStatus, uids: List<Int>, mode: BlockMode): RuleCheck {
        if (!hasBackend(family, status)) {
            return RuleCheck.bad(
                if (family == 4) ProtectionIssue.IPV4_BACKEND_MISSING else ProtectionIssue.IPV6_BACKEND_MISSING
            )
        }
        if (!readable(family, status)) return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        if (status.unparsedRules.any { it.startsWith("$family|") }) {
            return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        }

        val jumps = status.jumps.filter { it.family == family }
        if (jumps.isEmpty()) return RuleCheck.bad(ProtectionIssue.JUMP_MISSING)
        if (jumps.size > 1) return RuleCheck.bad(ProtectionIssue.JUMP_DUPLICATED)
        val jump = jumps.single()
        if (jump.from != "OUTPUT" || jump.to !in chainNames(family)) {
            return RuleCheck.bad(ProtectionIssue.JUMP_MISMATCH)
        }

        val live = status.rules.filter { it.family == family && it.chain == jump.to }
        val stale = status.rules.filter { it.family == family && it.chain != jump.to }
        if (stale.isNotEmpty()) return RuleCheck.bad(ProtectionIssue.RESIDUAL_RULES)

        val expected = expected(family, jump.to, uids, status.cellInterfaces, mode)
        if (live.size != expected.size) return RuleCheck.bad(ProtectionIssue.RULES_MISMATCH)
        if (live.sortedWith(RULE_ORDER) != expected.sortedWith(RULE_ORDER)) {
            return RuleCheck.bad(ProtectionIssue.RULES_MISMATCH)
        }
        // Same content but a different order: the chain was not written by us.
        if (live != expected) return RuleCheck.bad(ProtectionIssue.RULE_ORDER_MISMATCH)
        return RuleCheck.OK
    }

    /** The family must hold no rule and no jump at all (protection disabled). */
    fun checkEmpty(family: Int, status: EngineStatus): RuleCheck {
        // Without a backend no rule of this family can exist: nothing to read.
        if (!hasBackend(family, status)) return RuleCheck.OK
        if (!readable(family, status)) return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        if (status.unparsedRules.any { it.startsWith("$family|") }) {
            return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        }
        val hasJump = status.jumps.any { it.family == family }
        val hasRule = status.rules.any { it.family == family }
        return if (!hasJump && !hasRule) RuleCheck.OK else RuleCheck.bad(ProtectionIssue.RESIDUAL_RULES)
    }
}

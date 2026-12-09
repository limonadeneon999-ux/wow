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
 * Structural verification of the installed rules.
 *
 * The kernel listing is compared field by field with the rules the engine is
 * supposed to have written (UID, interface, family, chain, target, reject-with),
 * including the position of the jump that puts them in the traffic path. A
 * missing backend, an unreadable family or an unknown rule shape is never
 * treated as "nothing installed".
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
     * Checks shared by every family, whatever the configuration: the reply must be
     * complete and use the structural protocol, the backend must answer, the
     * listing must be readable, no rule shape may be unknown, and no CELLGUARD
     * chain or jump may exist outside the ones the engine manages.
     */
    private fun common(family: Int, status: EngineStatus): RuleCheck {
        EngineStatusParser.protocolIssue(status)?.let { return RuleCheck.bad(it) }
        if (status.invalidKeys.isNotEmpty()) return RuleCheck.bad(ProtectionIssue.PROTOCOL_VALUE_INVALID)
        if (!status.complete) return RuleCheck.bad(ProtectionIssue.PROTOCOL_INCOMPLETE)
        if (status.racySnapshot) return RuleCheck.bad(ProtectionIssue.SNAPSHOT_UNSTABLE)
        if (status.configError != null) return RuleCheck.bad(ProtectionIssue.CONFIG_INVALID)
        if (!hasBackend(family, status)) {
            return RuleCheck.bad(
                if (family == 4) ProtectionIssue.IPV4_BACKEND_MISSING else ProtectionIssue.IPV6_BACKEND_MISSING
            )
        }
        if (!readable(family, status)) return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        if (status.unparsedRules.any { it.startsWith("$family|") }) {
            return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        }
        if (status.foreignJumps.any { it.family == family }) {
            return RuleCheck.bad(ProtectionIssue.FOREIGN_JUMP)
        }
        val known = chainNames(family)
        if (status.chains.filter { it.startsWith(prefix(family)) }.any { it !in known }) {
            return RuleCheck.bad(ProtectionIssue.FOREIGN_CHAIN)
        }
        return RuleCheck.OK
    }

    /**
     * The family must be enabled with exactly the expected rules, behind exactly
     * one jump, first in OUTPUT, and nothing else in the other CELLGUARD chain.
     */
    fun checkFamily(family: Int, status: EngineStatus, uids: List<Int>, mode: BlockMode): RuleCheck {
        common(family, status).let { if (!it.ok) return it }

        val jumps = status.jumps.filter { it.family == family }
        if (jumps.isEmpty()) return RuleCheck.bad(ProtectionIssue.JUMP_MISSING)
        if (jumps.size > 1) return RuleCheck.bad(ProtectionIssue.JUMP_DUPLICATED)
        val jump = jumps.single()
        if (jump.from != "OUTPUT" || jump.to !in chainNames(family)) {
            return RuleCheck.bad(ProtectionIssue.JUMP_MISMATCH)
        }
        if (jump.action != "jump") return RuleCheck.bad(ProtectionIssue.JUMP_MISMATCH)
        if (jump.conditional) return RuleCheck.bad(ProtectionIssue.JUMP_CONDITIONAL)
        // Anything before the jump can accept or return traffic without reaching
        // the CELLGUARD chain: the rules would be installed but never consulted.
        if (jump.position != 1) return RuleCheck.bad(ProtectionIssue.JUMP_NOT_FIRST)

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

    /**
     * The family must hold no rule, no jump and no CELLGUARD chain at all
     * (protection disabled). A family that cannot be inspected is an error, never
     * a clean family: an absent backend proves nothing about the kernel.
     */
    fun checkEmpty(family: Int, status: EngineStatus): RuleCheck {
        common(family, status).let { if (!it.ok) return it }
        val hasJump = status.jumps.any { it.family == family }
        val hasRule = status.rules.any { it.family == family }
        val hasChain = status.chains.any { it.startsWith(prefix(family)) }
        return if (!hasJump && !hasRule && !hasChain) RuleCheck.OK
        else RuleCheck.bad(ProtectionIssue.RESIDUAL_RULES)
    }
}

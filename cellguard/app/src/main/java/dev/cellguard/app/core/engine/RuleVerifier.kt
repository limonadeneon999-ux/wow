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

    /**
     * The counters the engine announced must describe exactly what it listed.
     *
     * A reply that announces two rules and lists one is not a short listing: it
     * is a reply whose counts and content disagree, and the missing record may be
     * the residual rule that decides between ACTIVE and ERROR. Every counter is
     * compared, including the record count each family's own marker carries.
     */
    private fun counters(family: Int, status: EngineStatus): ProtectionIssue? {
        val rules = status.rules.count { it.family == family }
        val chains = status.chains.count { it.startsWith(prefix(family)) }
        val foreign = status.foreignJumps.count { it.family == family }
        val unparsed = status.unparsedRules.count { it.startsWith("$family|") }
        val jumps = status.jumps.count { it.family == family }
        val announcedRules = if (family == 4) status.rulesV4 else status.rulesV6
        val announcedChains = if (family == 4) status.chainsV4 else status.chainsV6
        val announcedForeign = if (family == 4) status.foreignJumpCountV4 else status.foreignJumpCountV6
        val announcedUnparsed = if (family == 4) status.unparsedCountV4 else status.unparsedCountV6
        val marker = if (family == 4) status.listingRecordsV4 else status.listingRecordsV6
        if (announcedRules != rules) return ProtectionIssue.COUNTER_MISMATCH
        if (announcedChains != chains) return ProtectionIssue.COUNTER_MISMATCH
        if (announcedForeign != foreign) return ProtectionIssue.COUNTER_MISMATCH
        if (announcedUnparsed != unparsed) return ProtectionIssue.COUNTER_MISMATCH
        // The marker must exist and count every record of its family: a listing
        // cut short loses its marker or its last records, never both silently.
        if (marker == null) return ProtectionIssue.RULES_UNREADABLE
        if (marker != rules + chains + foreign + unparsed + jumps) {
            return ProtectionIssue.COUNTER_MISMATCH
        }
        return null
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
        // A record that belongs to no family cannot be attributed, and an unknown
        // line may be the very rule that changes the verdict: both make every
        // family unverifiable.
        if (status.unparsedRules.any { it.startsWith("?|") }) {
            return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
        }
        if (!status.complete) {
            // A partial listing names the family it could not read: report that
            // cause instead of a generic "incomplete" reply.
            if (status.listingPartial) {
                if (!hasBackend(family, status)) {
                    return RuleCheck.bad(
                        if (family == 4) ProtectionIssue.IPV4_BACKEND_MISSING
                        else ProtectionIssue.IPV6_BACKEND_MISSING,
                    )
                }
                if (!readable(family, status)) return RuleCheck.bad(ProtectionIssue.RULES_UNREADABLE)
            }
            return RuleCheck.bad(ProtectionIssue.PROTOCOL_INCOMPLETE)
        }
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
        counters(family, status)?.let { return RuleCheck.bad(it) }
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

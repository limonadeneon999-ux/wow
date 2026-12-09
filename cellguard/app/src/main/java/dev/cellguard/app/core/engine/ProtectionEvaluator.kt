package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionEvaluation
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet

/**
 * Turns the verified engine status into the only states the interface may
 * display. Nothing is claimed without proof:
 *
 * - ACTIVE: same mode, same UIDs, and the exact expected rules in both families,
 *   behind exactly one jump, with nothing left in the other chain;
 * - OFF: reachable engine, disabled configuration, no UID, no rule, no jump;
 * - PENDING: saved but not adopted yet, or no cellular interface;
 * - ERROR: anything that cannot be proven.
 */
object ProtectionEvaluator {

    /**
     * UIDs the engine must hold for a rule set: distinct UIDs of the installed
     * apps the user blocked. A disabled rule set enforces nothing, so it asks the
     * engine for no UID at all.
     */
    fun expectedUids(rules: RuleSet, apps: List<AppEntry>): List<Int> =
        if (!rules.enabled) {
            emptyList()
        } else {
            apps.filter { it.packageName in rules.blockedPackages }
                .map { it.uid }
                .distinct()
                .sorted()
        }

    fun evaluate(
        rules: RuleSet,
        status: EngineStatus,
        apps: List<AppEntry>,
        lastApplyFailed: Boolean,
        /** Set when the interfaces could not be read or confirmed. */
        interfaceIssue: ProtectionIssue? = null,
    ): ProtectionEvaluation {
        if (lastApplyFailed) return error(ProtectionIssue.APPLY_FAILED)
        if (!status.reachable) return error(ProtectionIssue.ENGINE_UNREACHABLE)
        EngineStatusParser.protocolIssue(status)?.let { return error(it) }
        // A specific diagnosis is more useful than "incomplete": an invalid value
        // also makes the reply incomplete, but the cause is the value.
        if (status.invalidKeys.isNotEmpty()) return error(ProtectionIssue.PROTOCOL_VALUE_INVALID)
        if (!status.complete) return error(ProtectionIssue.PROTOCOL_INCOMPLETE)
        // A listing taken without the engine lock may have caught a chain swap:
        // the rules it shows cannot be used to claim anything.
        if (status.racySnapshot) return error(ProtectionIssue.SNAPSHOT_UNSTABLE)
        // The engine reports a configuration it could not parse. The rules in
        // force are the previous ones, not what the file says: nothing is provable.
        if (status.configError != null) return error(ProtectionIssue.CONFIG_INVALID)
        if (!status.moduleInstalled) {
            // Without the module nothing is enforced; a saved "enabled" cannot be
            // honoured and must not be presented as protection.
            if (rules.enabled) return error(ProtectionIssue.MODULE_MISSING)
            // A missing module is not a proof that the kernel is clean: the chains
            // it installed can outlive it. OFF requires an independent proof that
            // both families are readable and free of CELLGUARD rules, chains and
            // jumps; anything else is reported.
            return offWithoutModule(status)
        }

        if (!rules.enabled) {
            if (status.enabled) return error(ProtectionIssue.DISABLE_NOT_VERIFIED)
            if (status.blockedUidCount != 0) return error(ProtectionIssue.DISABLE_NOT_VERIFIED)
            RuleVerifier.checkEmpty(4, status).let { if (!it.ok) return error(it.issue!!) }
            RuleVerifier.checkEmpty(6, status).let { if (!it.ok) return error(it.issue!!) }
            return ProtectionEvaluation.OFF
        }

        // Both families are required: a single backend leaves half the traffic
        // unfiltered, which is not protection.
        // The expected rules depend on the interface list Android reported: if it
        // could not be read or confirmed, nothing can be proven.
        if (interfaceIssue != null) return error(interfaceIssue)
        // The engine refuses to apply a configuration whose own interface list is
        // unusable, so the rules in force are the previous ones: not what the
        // configuration describes.
        if (status.interfacesSource == "invalid") {
            return error(ProtectionIssue.INTERFACE_SOURCE_INVALID)
        }
        if (!status.iptables) return error(ProtectionIssue.IPV4_BACKEND_MISSING)
        if (!status.ip6tables) return error(ProtectionIssue.IPV6_BACKEND_MISSING)
        if (!status.enabled) return pending(ProtectionIssue.NOT_APPLIED)
        if (status.mode != rules.mode) return error(ProtectionIssue.MODE_MISMATCH)
        if (status.cellInterfaces.isEmpty()) return pending(ProtectionIssue.NO_CELLULAR_INTERFACE)

        val uids = expectedUids(rules, apps)
        if (status.blockedUidCount != uids.size) return error(ProtectionIssue.UID_MISMATCH)

        if (uids.isEmpty()) {
            RuleVerifier.checkEmpty(4, status).let { if (!it.ok) return error(it.issue!!) }
            RuleVerifier.checkEmpty(6, status).let { if (!it.ok) return error(it.issue!!) }
            return active()
        }

        RuleVerifier.checkFamily(4, status, uids, rules.mode).let { if (!it.ok) return error(it.issue!!) }
        RuleVerifier.checkFamily(6, status, uids, rules.mode).let { if (!it.ok) return error(it.issue!!) }
        return active()
    }

    /**
     * OFF without the module: the kernel itself must prove that nothing is left.
     * Unreadable families prove nothing, and residual chains are reported as such
     * instead of being hidden behind "module absent".
     */
    private fun offWithoutModule(status: EngineStatus): ProtectionEvaluation {
        if (status.rules.isNotEmpty() || status.jumps.isNotEmpty() || status.chains.isNotEmpty()) {
            return error(ProtectionIssue.RESIDUAL_RULES)
        }
        if (!status.iptables || !status.ip6tables) return error(ProtectionIssue.MODULE_MISSING)
        if (!status.rulesReadableV4 || !status.rulesReadableV6) {
            return error(ProtectionIssue.RULES_UNREADABLE)
        }
        if (!status.complete || status.racySnapshot || status.configError != null) {
            return error(ProtectionIssue.MODULE_MISSING)
        }
        return ProtectionEvaluation.OFF
    }

    private fun active() = ProtectionEvaluation(ProtectionState.ACTIVE)
    private fun pending(issue: ProtectionIssue) = ProtectionEvaluation(ProtectionState.PENDING, issue)
    private fun error(issue: ProtectionIssue) = ProtectionEvaluation(ProtectionState.ERROR, issue)
}

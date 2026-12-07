package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionEvaluation
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet

/**
 * Turns the verified engine status into the only states the interface may
 * display. ACTIVE requires proof: same mode, same UIDs, and for each family a
 * jump plus (blocked UIDs × cellular interfaces) rules. OFF requires proof too:
 * a disabled engine with no UID, no rule and no jump.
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
    ): ProtectionEvaluation {
        if (lastApplyFailed) return error(ProtectionIssue.APPLY_FAILED)
        if (!status.reachable) return error(ProtectionIssue.ENGINE_UNREACHABLE)
        if (!status.moduleInstalled) {
            // Without the module nothing is enforced; a saved "enabled" cannot be
            // honoured and must not be presented as protection.
            return if (rules.enabled) error(ProtectionIssue.MODULE_MISSING) else ProtectionEvaluation.OFF
        }

        if (!rules.enabled) {
            val clean = !status.enabled &&
                status.blockedUidCount == 0 &&
                status.rulesV4 == 0 && status.rulesV6 == 0 &&
                !status.jumpV4 && !status.jumpV6
            return if (clean) ProtectionEvaluation.OFF else error(ProtectionIssue.DISABLE_NOT_VERIFIED)
        }

        // A missing family is never "safe by default": its traffic would escape.
        if (!status.iptables && !status.ip6tables) return error(ProtectionIssue.NO_FIREWALL_BACKEND)
        if (!status.iptables) return error(ProtectionIssue.IPV4_BACKEND_MISSING)
        if (!status.ip6tables) return error(ProtectionIssue.IPV6_BACKEND_MISSING)

        if (!status.enabled) return pending(ProtectionIssue.NOT_APPLIED)
        if (status.mode != rules.mode) return error(ProtectionIssue.MODE_MISMATCH)
        if (status.cellInterfaces.isEmpty()) return pending(ProtectionIssue.NO_CELLULAR_INTERFACE)

        val expectedUids = expectedUids(rules, apps).size
        if (status.blockedUidCount != expectedUids) return error(ProtectionIssue.UID_MISMATCH)

        if (expectedUids == 0) {
            val clean = status.rulesV4 == 0 && status.rulesV6 == 0 && !status.jumpV4 && !status.jumpV6
            return if (clean) active() else error(ProtectionIssue.RESIDUAL_RULES)
        }

        if (!status.jumpV4 || !status.jumpV6) return error(ProtectionIssue.JUMP_MISSING)

        val expected = expectedUids * status.cellInterfaces.size
        if (status.rulesV4 != expected || status.rulesV6 != expected) {
            return error(ProtectionIssue.RULES_INCOMPLETE)
        }
        return active()
    }

    private fun active() = ProtectionEvaluation(ProtectionState.ACTIVE)
    private fun pending(issue: ProtectionIssue) = ProtectionEvaluation(ProtectionState.PENDING, issue)
    private fun error(issue: ProtectionIssue) = ProtectionEvaluation(ProtectionState.ERROR, issue)
}

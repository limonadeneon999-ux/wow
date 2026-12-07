package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet

/**
 * Turns the verified engine status into the only states the interface may
 * display. ACTIVE requires proof: for every available family the jump must be in
 * place and the rule count must equal (blocked UIDs × cellular interfaces).
 * Anything less is reported as PENDING or ERROR, never as protected.
 */
object ProtectionEvaluator {

    fun evaluate(
        rules: RuleSet,
        status: EngineStatus,
        lastApplyFailed: Boolean,
        expectedUidCount: Int? = null,
    ): ProtectionState {
        if (!rules.enabled) return ProtectionState.OFF
        if (lastApplyFailed) return ProtectionState.ERROR
        if (!status.reachable || !status.moduleInstalled) return ProtectionState.ERROR
        if (!status.iptables && !status.ip6tables) return ProtectionState.ERROR

        // The engine has not adopted the saved configuration yet.
        if (!status.enabled) return ProtectionState.PENDING

        // Nothing can be enforced without a cellular interface.
        if (status.cellInterfaces.isEmpty()) return ProtectionState.PENDING

        if (rules.blockedPackages.isEmpty()) {
            // No app is blocked: the kernel must be clean, otherwise stale rules
            // are still filtering traffic the user has already allowed.
            val clean = status.blockedUidCount == 0 && status.rulesV4 == 0 && status.rulesV6 == 0
            return if (clean) ProtectionState.ACTIVE else ProtectionState.ERROR
        }

        if (status.blockedUidCount == 0) return ProtectionState.PENDING

        // The engine holds a different configuration than the one saved by the app.
        if (expectedUidCount != null && status.blockedUidCount != expectedUidCount) {
            return ProtectionState.ERROR
        }

        val expected = status.blockedUidCount * status.cellInterfaces.size
        val v4ok = !status.iptables || (status.jumpV4 && status.rulesV4 == expected)
        val v6ok = !status.ip6tables || (status.jumpV6 && status.rulesV6 == expected)
        return if (v4ok && v6ok) ProtectionState.ACTIVE else ProtectionState.ERROR
    }
}

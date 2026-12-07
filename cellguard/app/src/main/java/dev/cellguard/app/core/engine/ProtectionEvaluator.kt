package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet

/**
 * Turns the verified engine status into the only three states the interface may
 * display. PENDING is never reported as ACTIVE: a saved configuration that is not
 * backed by installed rules stays visibly pending.
 */
object ProtectionEvaluator {

    fun evaluate(rules: RuleSet, status: EngineStatus, lastApplyFailed: Boolean): ProtectionState {
        if (!rules.enabled) return ProtectionState.OFF
        if (lastApplyFailed) return ProtectionState.ERROR
        if (!status.reachable || !status.moduleInstalled) return ProtectionState.ERROR
        if (!status.iptables && !status.ip6tables) return ProtectionState.ERROR
        // No cellular interface: the rules cannot match anything yet.
        if (status.cellInterfaces.isEmpty()) return ProtectionState.PENDING
        if (status.blockedUidCount == 0) return ProtectionState.ACTIVE
        // The engine has not taken the configuration into account yet.
        if (!status.enabled) return ProtectionState.PENDING
        val v4ok = !status.iptables || status.jumpV4
        val v6ok = !status.ip6tables || status.jumpV6
        if (!v4ok || !v6ok) return ProtectionState.PENDING
        return ProtectionState.ACTIVE
    }
}

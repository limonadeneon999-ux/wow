package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.RuleSet

/**
 * Decides whether an engine reply proves that the requested rule set is really
 * installed in the kernel. A modification is never reported as successful on the
 * sole basis of a zero exit code.
 */
object ApplyVerifier {

    fun verify(
        enabled: Boolean,
        blockedUids: Collection<Int>,
        status: EngineStatus,
        commandOk: Boolean,
    ): Boolean = verify(enabled, blockedUids.distinct().size, status, commandOk)

    fun verify(
        enabled: Boolean,
        blockedUidCount: Int,
        status: EngineStatus,
        commandOk: Boolean,
    ): Boolean {
        if (!commandOk) return false
        if (!enabled) return status.rulesV4 == 0 && status.rulesV6 == 0
        // Without a cellular interface the engine deliberately keeps the previous state.
        if (status.cellInterfaces.isEmpty()) return true
        if (blockedUidCount == 0) return status.rulesV4 == 0 && status.rulesV6 == 0

        val expected = blockedUidCount * status.cellInterfaces.size
        val v4ok = !status.iptables || (status.jumpV4 && status.rulesV4 == expected)
        val v6ok = !status.ip6tables || (status.jumpV6 && status.rulesV6 == expected)
        return status.blockedUidCount == blockedUidCount && v4ok && v6ok && (status.jumpV4 || status.jumpV6)
    }

    /**
     * True when the engine status proves that a rule set is really in force: same
     * enabled flag, same mode, same number of blocked UIDs, and rules actually
     * installed for every available family. Used to prove that a rollback really
     * restored the previous configuration in both sources.
     */
    fun configMatches(rules: RuleSet, uidCount: Int, status: EngineStatus): Boolean =
        status.reachable &&
            status.moduleInstalled &&
            status.enabled == rules.enabled &&
            status.mode == rules.mode &&
            status.blockedUidCount == uidCount &&
            verify(rules.enabled, uidCount, status, commandOk = true)
}

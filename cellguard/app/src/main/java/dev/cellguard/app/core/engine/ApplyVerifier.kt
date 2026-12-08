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
        // A reply that is truncated or uses an older protocol proves nothing.
        if (status.proto < EngineStatusParser.PROTOCOL_VERSION) return false
        if (!status.complete) return false
        // Without a cellular interface the engine deliberately keeps the previous
        // state; the caller decides whether that is an acceptable outcome.
        if (status.cellInterfaces.isEmpty()) return false
        if (!enabled || blockedUidCount == 0) {
            return status.rulesV4 == 0 && status.rulesV6 == 0 &&
                !status.jumpV4 && !status.jumpV6 &&
                status.chains.isEmpty()
        }
        // Both families must answer and hold exactly the expected rules: a missing
        // backend is never proof that the other family is clean.
        if (!status.iptables || !status.ip6tables) return false
        val expected = blockedUidCount * status.cellInterfaces.size
        return status.blockedUidCount == blockedUidCount &&
            status.jumpV4 && status.jumpV6 &&
            status.rulesV4 == expected && status.rulesV6 == expected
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

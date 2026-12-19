package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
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
     * True when the engine accepted the configuration but deliberately applied no
     * rule because Android reports no cellular interface: the rules will be
     * applied by the daemon as soon as one appears. The configuration identity is
     * checked (enabled, mode, exact UID count) against the reply's configuration
     * fields, so a rejected candidate or a different mode is never read as
     * "deferred".
     *
     * This is not [verify]: nothing is proven installed. It is the proof that the
     * engine holds the requested configuration and waits, which is exactly the
     * PENDING state the interface may show.
     */
    fun deferred(
        enabled: Boolean,
        blockedUidCount: Int,
        mode: BlockMode,
        status: EngineStatus,
        commandOk: Boolean,
    ): Boolean {
        if (!commandOk) return false
        if (status.proto < EngineStatusParser.PROTOCOL_VERSION) return false
        if (!status.complete || status.configError != null || status.racySnapshot) return false
        if (!status.reachable || !status.moduleInstalled) return false
        if (status.cellInterfaces.isNotEmpty()) return false
        if (status.enabled != enabled) return false
        if (status.mode != mode) return false
        return status.blockedUidCount == if (enabled) blockedUidCount else 0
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

package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.EngineStatus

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
    ): Boolean {
        if (!commandOk) return false
        if (!enabled) return status.rulesV4 == 0 && status.rulesV6 == 0
        // Without a cellular interface the engine deliberately keeps the previous state.
        if (status.cellInterfaces.isEmpty()) return true
        val uidCount = blockedUids.distinct().size
        if (uidCount == 0) return status.rulesV4 == 0 && status.rulesV6 == 0

        val expected = uidCount * status.cellInterfaces.size
        val v4ok = !status.iptables || (status.jumpV4 && status.rulesV4 == expected)
        val v6ok = !status.ip6tables || (status.jumpV6 && status.rulesV6 == expected)
        return status.blockedUidCount == uidCount && v4ok && v6ok && (status.jumpV4 || status.jumpV6)
    }
}

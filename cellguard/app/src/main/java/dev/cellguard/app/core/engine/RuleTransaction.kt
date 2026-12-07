package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.RuleSet

/** What the coordinator must do with a candidate configuration. */
data class TransactionDecision(
    /** The candidate was applied and verified: it may be committed. */
    val commit: Boolean,
    /** The engine no longer matches the previous configuration: push it back. */
    val restore: Boolean,
    val error: String?,
)

/**
 * Pure decision table for a rule change. Kept free of Android and IO so every
 * failure path (IPv4, IPv6, jump, write, invalid config) can be unit tested.
 */
object RuleTransaction {

    fun decide(
        next: RuleSet,
        nextUidCount: Int,
        previous: RuleSet,
        previousUidCount: Int,
        status: EngineStatus,
        commandOk: Boolean,
        commandError: String?,
    ): TransactionDecision {
        if (ApplyVerifier.verify(next.enabled, nextUidCount, status, commandOk)) {
            return TransactionDecision(commit = true, restore = false, error = null)
        }
        val engineStillOnPrevious = ApplyVerifier.configMatches(previous, previousUidCount, status)
        return TransactionDecision(
            commit = false,
            restore = !engineStillOnPrevious,
            error = commandError ?: if (!commandOk) "command_failed" else "verification_failed",
        )
    }
}

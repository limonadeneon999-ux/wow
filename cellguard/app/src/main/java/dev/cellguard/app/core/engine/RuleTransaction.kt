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
    /**
     * The engine accepted the candidate but holds no cellular interface yet: the
     * configuration may be committed and the state is PENDING, not ACTIVE.
     */
    val deferred: Boolean = false,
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
        // No cellular interface: the engine keeps the previous kernel state and
        // accepts the configuration for later. It is committed as PENDING, never
        // as a verified ACTIVE, and never as a failure that would discard it.
        if (ApplyVerifier.deferred(next.enabled, nextUidCount, next.mode, status, commandOk)) {
            return TransactionDecision(commit = true, restore = false, error = null, deferred = true)
        }
        val engineStillOnPrevious = ApplyVerifier.configMatches(previous, previousUidCount, status)
        return TransactionDecision(
            commit = false,
            restore = !engineStillOnPrevious,
            error = commandError ?: if (!commandOk) "command_failed" else "verification_failed",
        )
    }
}

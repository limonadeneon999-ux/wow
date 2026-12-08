package dev.cellguard.app.core.model

/** What the interface is allowed to claim about the cellular firewall. */
enum class ProtectionState {
    /** No complete verification has been done yet: nothing may be claimed. */
    CHECKING,

    /** Protection disabled by the user, and the absence of rules is verified. */
    OFF,

    /** Configuration saved, but not (yet) enforced in the kernel. */
    PENDING,

    /** Rules are installed and verified in the kernel. */
    ACTIVE,

    /** The engine refused the configuration, or the kernel diverges from it. */
    ERROR,
}

/**
 * Why a state was chosen. Only the interface uses it, to explain a PENDING or
 * ERROR situation instead of showing a generic label.
 */
enum class ProtectionIssue {
    /** The engine could not be queried (no root, timeout, script failure). */
    ENGINE_UNREACHABLE,

    /** The Magisk module is not installed: nothing can be enforced. */
    MODULE_MISSING,

    /** Neither iptables nor ip6tables is available. */
    NO_FIREWALL_BACKEND,

    /** IPv4 traffic cannot be filtered: ip6tables alone is not enough. */
    IPV4_BACKEND_MISSING,

    /** IPv6 traffic cannot be filtered: iptables alone is not enough. */
    IPV6_BACKEND_MISSING,

    /** The last apply was refused or failed verification. */
    APPLY_FAILED,

    /** The engine applies a different blocking mode than the one requested. */
    MODE_MISMATCH,

    /** The engine holds a different number of UIDs than the installed apps. */
    UID_MISMATCH,

    /** The kernel listing could not be read or a rule shape is unknown. */
    RULES_UNREADABLE,

    /** Installed rules differ from the expected rules (field, missing, extra, duplicate). */
    RULES_MISMATCH,

    /** Same rules, unexpected order: the chain was not written by CELLGUARD. */
    RULE_ORDER_MISMATCH,

    /** Several jumps from OUTPUT to CELLGUARD chains for the same family. */
    JUMP_DUPLICATED,

    /** A jump exists but does not come from OUTPUT or does not target a CELLGUARD chain. */
    JUMP_MISMATCH,

    /** A family has no jump from OUTPUT: its rules are not in the traffic path. */
    JUMP_MISSING,

    /** Nothing is blocked, yet rules or jumps are still installed. */
    RESIDUAL_RULES,

    /** Protection is requested but the engine still reports itself disabled. */
    NOT_APPLIED,

    /** No cellular interface: the rules cannot match anything yet. */
    NO_CELLULAR_INTERFACE,

    /** Protection is disabled, but the kernel still holds CELLGUARD rules. */
    DISABLE_NOT_VERIFIED,
}

/** Result of the evaluation: the state to display and, when relevant, why. */
data class ProtectionEvaluation(
    val state: ProtectionState,
    val issue: ProtectionIssue? = null,
) {
    companion object {
        val OFF = ProtectionEvaluation(ProtectionState.OFF)
    }
}

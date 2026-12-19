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

    /**
     * Android returned no installed application at all. That is never a fact on
     * a device (system applications always exist): the package list could not be
     * read, and no package can be mapped to a UID.
     */
    APPS_UNREADABLE,

    /** The Magisk module is not installed: nothing can be enforced. */
    MODULE_MISSING,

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

    /** The installed module speaks an older protocol than this app. */
    MODULE_OUTDATED,

    /** The engine reply was truncated: no END marker. */
    PROTOCOL_INCOMPLETE,

    /** The jump to the CELLGUARD chain is not the first rule of OUTPUT. */
    JUMP_NOT_FIRST,

    /** The jump to the CELLGUARD chain carries an extra condition. */
    JUMP_CONDITIONAL,

    /** A CELLGUARD chain is referenced from a chain the engine does not manage. */
    FOREIGN_JUMP,

    /** A CELLGUARD chain exists that the engine does not manage. */
    FOREIGN_CHAIN,

    /** Android could not report the cellular interfaces. */
    INTERFACE_READ_FAILED,

    /** The engine did not confirm the interface list it was given. */
    INTERFACE_SYNC_FAILED,

    /** The kernel accepted the rules but the app could not save them. */
    STORE_FAILED,

    /** The engine holds UIDs that cannot be mapped to an installed app. */
    ADOPTION_INCOMPLETE,

    /** The engine speaks a newer protocol: its semantics cannot be assumed. */
    PROTOCOL_UNSUPPORTED,

    /** The saved engine configuration is invalid: the rules in force are unknown. */
    CONFIG_INVALID,

    /** The listing was read without the engine lock: it may catch a chain swap. */
    SNAPSHOT_UNSTABLE,

    /** A protocol value is not a valid value: it is never read as false or 0. */
    PROTOCOL_VALUE_INVALID,

    /** The engine's own interface list is unusable: no rule can be proven. */
    INTERFACE_SOURCE_INVALID,

    /** Android no longer reports network changes: no state is current. */
    NETWORK_MONITOR_FAILED,

    /** A network event could not invalidate the previous proof: it is not current. */
    NETWORK_INVALIDATION_FAILED,

    /** The engine's counters disagree with the listing it sent: partial proof. */
    COUNTER_MISMATCH,

    /** The rules are installed, but no daemon maintains them across changes. */
    DAEMON_STOPPED,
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

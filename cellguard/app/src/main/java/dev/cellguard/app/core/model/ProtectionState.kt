package dev.cellguard.app.core.model

/** What the interface is allowed to claim about the cellular firewall. */
enum class ProtectionState {
    /** Protection disabled by the user. */
    OFF,

    /** Configuration saved, but not (yet) enforced in the kernel. */
    PENDING,

    /** Rules are installed and verified in the kernel. */
    ACTIVE,

    /** The engine refused the configuration or could not apply it. */
    ERROR,
}

package dev.cellguard.app.core.model

/**
 * One rule as it really exists in the kernel, in a canonical form independent of
 * the text produced by iptables: every field that changes behaviour is kept.
 */
data class InstalledRule(
    val family: Int,
    val chain: String,
    val uid: Int,
    val iface: String,
    val target: String,
    val rejectWith: String?,
) {
    val normalizedRejectWith: String? get() = rejectWith?.takeIf { it.isNotBlank() && it != "-" }
}

/** A jump from a built-in chain to a CELLGUARD chain, as found in the kernel. */
data class InstalledJump(
    val family: Int,
    val from: String,
    val to: String,
)

/** Stable comparison order: uid first, then interface, then everything else. */
val RULE_ORDER: Comparator<InstalledRule> =
    compareBy<InstalledRule> { it.family }
        .thenBy { it.uid }
        .thenBy { it.iface }
        .thenBy { it.chain }
        .thenBy { it.target }
        .thenBy { it.normalizedRejectWith ?: "" }

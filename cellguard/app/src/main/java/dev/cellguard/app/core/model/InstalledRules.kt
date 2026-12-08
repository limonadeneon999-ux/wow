package dev.cellguard.app.core.model

/**
 * One rule as it really exists in the kernel, in a canonical form independent of
 * the text produced by iptables: every field that changes behaviour is kept.
 *
 * Only the exact shape the engine writes is ever described this way; a rule with
 * an extra condition, a negation or an unknown option is reported as unparsed and
 * makes the family unverifiable.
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

/**
 * A jump from a chain to a CELLGUARD chain, as found in the kernel. The position
 * is the 1-based rank of the rule inside its chain: a jump that is not first can
 * be bypassed by the rules before it.
 */
data class InstalledJump(
    val family: Int,
    val from: String,
    val to: String,
    val position: Int = 0,
    val action: String = "jump",
    val conditional: Boolean = false,
)

/** Stable comparison order: uid first, then interface, then everything else. */
val RULE_ORDER: Comparator<InstalledRule> =
    compareBy<InstalledRule> { it.family }
        .thenBy { it.uid }
        .thenBy { it.iface }
        .thenBy { it.chain }
        .thenBy { it.target }
        .thenBy { it.normalizedRejectWith ?: "" }

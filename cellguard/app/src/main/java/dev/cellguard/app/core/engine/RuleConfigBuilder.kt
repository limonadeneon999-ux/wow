package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.util.UidValidator

/**
 * Produces the configuration file consumed by cellguardctl.
 * The engine re-validates every line; this builder is the only writer.
 */
object RuleConfigBuilder {
    const val HEADER = "CELLGUARD 1"

    fun build(enabled: Boolean, mode: BlockMode, uids: Collection<Int>): String {
        val valid = uids.filter(UidValidator::isAppUid).distinct().sorted()
        return buildString {
            append(HEADER).append('\n')
            append("enabled=").append(if (enabled) 1 else 0).append('\n')
            append("mode=").append(mode.wire).append('\n')
            valid.forEach { append("blocked=").append(it).append('\n') }
        }
    }
}

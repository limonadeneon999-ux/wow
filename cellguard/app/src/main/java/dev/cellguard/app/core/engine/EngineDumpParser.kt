package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.util.UidValidator

/**
 * Extracts the engine configuration from `cellguardctl dump`. Used to re-adopt
 * the engine configuration after the app data was wiped or after a signature
 * change forced a reinstall: the engine keeps enforcing while the app is gone.
 *
 * The dump is only trusted as a whole. Exactly one header, exactly one `enabled`,
 * exactly one `mode`, a complete UID list and no unknown line: anything else
 * returns null ("unknown"), never a partial configuration. An empty list would
 * silently unblock every application the engine still filters, and a missing
 * `enabled` would silently disable them.
 */
object EngineDumpParser {

    /** What the dump says the engine holds. */
    data class Config(
        val enabled: Boolean,
        val mode: BlockMode,
        val uids: List<Int>,
        /** Fingerprint of the configuration file this dump was read with. */
        val configGen: String,
    )

    private const val HEADER = "CELLGUARD 1"
    private const val CONFIG_START = "--- config ---"
    private const val CONFIG_END = "--- interfaces ---"
    private val BLOCKED = Regex("^blocked=(\\d{1,10})$")
    private val CONFIG_GEN = Regex("^config_gen=([A-Za-z0-9._-]+)$")

    /** The UIDs the engine holds, or null when the dump cannot be trusted. */
    fun blockedUids(dump: String): List<Int>? = config(dump)?.uids

    /** The whole configuration the engine holds, or null when it is not provable. */
    fun config(dump: String): Config? {
        val lines = dump.lineSequence().map { it.trim() }.toList()
        // The engine prints RESULT=ok last: a dump that lost its tail (timeout,
        // truncated pipe) must not be read as if it had ended.
        if (lines.lastOrNull { it.isNotEmpty() } != "RESULT=ok") return null
        val start = lines.indexOfFirst { it == CONFIG_START }
        if (start < 0) return null
        val end = lines.drop(start + 1).indexOfFirst { it == CONFIG_END }
        if (end < 0) return null
        val section = lines.drop(start + 1).take(end)
        // The section opens with the fingerprint the engine read the file with.
        // Without it the dump cannot be tied to a generation, and a dump from
        // another instant must never be adopted.
        val gen = section.firstOrNull()?.let { CONFIG_GEN.find(it)?.groupValues?.get(1) }
            ?: return null
        if (gen == "racy" || gen == "none" || gen == "unreadable") return null
        val body = section.drop(1)
        var header = 0
        var enabled: Boolean? = null
        var mode: BlockMode? = null
        val uids = mutableListOf<Int>()
        for (line in body) {
            if (line.isEmpty() || line.startsWith("#")) continue
            when {
                line == HEADER -> header++
                line == "enabled=0" || line == "enabled=1" -> {
                    if (enabled != null) return null
                    enabled = line == "enabled=1"
                }
                line.startsWith("mode=") -> {
                    if (mode != null) return null
                    mode = BlockMode.fromWire(line.removePrefix("mode=")) ?: return null
                }
                else -> {
                    // The section is the raw rules.conf: its canonical lines are
                    // expected, any other line means the file is not the one this
                    // app writes.
                    val match = BLOCKED.find(line) ?: return null
                    val uid = match.groupValues[1].toIntOrNull() ?: return null
                    if (!UidValidator.isAppUid(uid)) return null
                    if (uid in uids) return null
                    uids += uid
                }
            }
        }
        if (header != 1) return null
        val on = enabled ?: return null
        val blockMode = mode ?: return null
        // A disabled engine enforces nothing: its list is kept for a later enable,
        // and adopting it as active rules would be a guess about intent.
        return Config(on, blockMode, uids.sorted(), gen)
    }
}

package dev.cellguard.app.core.engine

import dev.cellguard.app.core.util.UidValidator

/**
 * Extracts the blocked UID list from `cellguardctl dump`. Used to re-adopt the
 * engine configuration after the app data was wiped or after a signature change
 * forced a reinstall: the engine keeps enforcing while the app is gone.
 *
 * The dump is only trusted as a whole. A missing section, a truncated reply, an
 * invalid UID or a duplicated line returns null ("unknown"), never an empty
 * list: an empty list would silently unblock every application the engine still
 * filters.
 */
object EngineDumpParser {

    private const val CONFIG_START = "--- config ---"
    private const val CONFIG_END = "--- interfaces ---"
    private val BLOCKED = Regex("^blocked=(\\d{1,10})$")

    /** The UIDs the engine holds, or null when the dump cannot be trusted. */
    fun blockedUids(dump: String): List<Int>? {
        val lines = dump.lineSequence().map { it.trim() }.toList()
        // A dump is complete only when it ends with its own marker.
        if (lines.none { it == "RESULT=ok" }) return null
        val start = lines.indexOfFirst { it == CONFIG_START }
        if (start < 0) return null
        val end = lines.drop(start + 1).indexOfFirst { it == CONFIG_END }
        if (end < 0) return null
        val section = lines.drop(start + 1).take(end)
        val uids = mutableListOf<Int>()
        for (line in section) {
            if (line.isEmpty() || line.startsWith("#")) continue
            // The section is the raw rules.conf: its canonical lines are expected,
            // any other line means the file is not the one this app writes.
            when {
                line == "CELLGUARD 1" -> continue
                line == "enabled=0" || line == "enabled=1" -> continue
                line == "mode=reject" || line == "mode=drop" -> continue
            }
            val match = BLOCKED.find(line) ?: return null
            val uid = match.groupValues[1].toIntOrNull() ?: return null
            if (!UidValidator.isAppUid(uid)) return null
            if (uid in uids) return null
            uids += uid
        }
        return uids.sorted()
    }
}

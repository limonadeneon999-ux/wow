package dev.cellguard.app.core.engine

/**
 * Extracts the blocked UID list from `cellguardctl dump`. Used to re-adopt the
 * engine configuration after the app data was wiped or after a signature change
 * forced a reinstall: the engine keeps enforcing while the app is gone.
 */
object EngineDumpParser {

    private val CONFIG_START = "--- config ---"
    private val CONFIG_END = "--- interfaces ---"
    private val BLOCKED = Regex("^blocked=(\\d{1,10})$")

    fun blockedUids(dump: String): List<Int> {
        val lines = dump.lineSequence().map { it.trim() }
        val start = lines.indexOfFirst { it == CONFIG_START }
        if (start < 0) return emptyList()
        val end = lines.drop(start + 1).indexOfFirst { it == CONFIG_END }
        val section = if (end < 0) lines.drop(start + 1) else lines.drop(start + 1).take(end)
        return section.mapNotNull { line ->
            BLOCKED.find(line)?.groupValues?.get(1)?.toIntOrNull()
        }.distinct().sorted().toList()
    }
}

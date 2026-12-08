package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.CommandResult
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.InstalledJump
import dev.cellguard.app.core.model.InstalledRule

object EngineStatusParser {

    fun parse(raw: String): EngineStatus {
        val map = parsePairs(raw)
        val listing = ruleListing(raw)
        fun flag(key: String) = map[key] == "1"
        return EngineStatus(
            reachable = true,
            version = map["version"].orEmpty(),
            moduleInstalled = flag("module"),
            daemonRunning = flag("daemon"),
            enabled = flag("enabled"),
            mode = BlockMode.fromWire(map["mode"]),
            cellInterfaces = map["cell_ifaces"].orEmpty().split(' ').filter { it.isNotBlank() },
            blockedUidCount = map["blocked_uids"]?.toIntOrNull() ?: 0,
            iptables = flag("iptables"),
            ip6tables = flag("ip6tables"),
            jumpV4 = flag("jump_v4"),
            jumpV6 = flag("jump_v6"),
            rulesV4 = map["rules_v4"]?.toIntOrNull() ?: 0,
            rulesV6 = map["rules_v6"]?.toIntOrNull() ?: 0,
            lastApplyAt = map["last_apply"]?.toLongOrNull()?.takeIf { it > 0 },
            lastError = map["last_error"]?.takeIf { it.isNotBlank() },
            warnings = map["warnings"].orEmpty().split(' ').filter { it.isNotBlank() },
            rules = listing.rules,
            jumps = listing.jumps,
            unparsedRules = listing.unparsed,
            rulesReadableV4 = flag("rules_dump_4"),
            rulesReadableV6 = flag("rules_dump_6"),
        )
    }

    /** R|family|chain|uid|iface|target|reject-with */
    private fun parseRule(value: String): InstalledRule? {
        val parts = value.split('|')
        if (parts.size < 6) return null
        return InstalledRule(
            family = parts[0].toIntOrNull() ?: return null,
            chain = parts[1],
            uid = parts[2].toIntOrNull() ?: return null,
            iface = parts[3],
            target = parts[4],
            rejectWith = parts.getOrNull(5),
        )
    }

    /** J|family|from|to */
    private fun parseJump(value: String): InstalledJump? {
        val parts = value.split('|')
        if (parts.size < 3) return null
        return InstalledJump(
            family = parts[0].toIntOrNull() ?: return null,
            from = parts[1],
            to = parts[2],
        )
    }

    private class Listing(
        val rules: List<InstalledRule>,
        val jumps: List<InstalledJump>,
        val unparsed: List<String>,
    )

    /**
     * The engine emits one "R|" / "J|" / "U|" line per rule. They are collected in
     * order and never collapsed, so duplicates stay visible to the verifier.
     */
    private fun ruleListing(raw: String): Listing {
        val rules = mutableListOf<InstalledRule>()
        val jumps = mutableListOf<InstalledJump>()
        val unparsed = mutableListOf<String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("R|") -> parseRule(trimmed.removePrefix("R|"))?.let(rules::add)
                trimmed.startsWith("J|") -> parseJump(trimmed.removePrefix("J|"))?.let(jumps::add)
                trimmed.startsWith("U|") -> unparsed += trimmed.removePrefix("U|")
            }
        }
        return Listing(rules, jumps, unparsed)
    }

    fun result(raw: String): CommandResult {
        val map = parsePairs(raw)
        return CommandResult(ok = map["RESULT"] == "ok", error = map["ERROR"]?.takeIf { it.isNotBlank() })
    }

    fun parsePairs(raw: String): Map<String, String> =
        raw.lineSequence()
            .mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index).trim() to line.substring(index + 1).trim()
            }
            .toMap()
}

package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.CommandResult
import dev.cellguard.app.core.model.EngineStatus

object EngineStatusParser {

    fun parse(raw: String): EngineStatus {
        val map = parsePairs(raw)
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
        )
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

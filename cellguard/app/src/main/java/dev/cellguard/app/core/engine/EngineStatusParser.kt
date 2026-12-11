package dev.cellguard.app.core.engine

import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.CommandResult
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.InstalledJump
import dev.cellguard.app.core.model.InstalledRule
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.util.UidValidator

/**
 * Strict reader for the engine protocol.
 *
 * Every listing line must match the documented shape exactly: a malformed or
 * unexpected line is never dropped silently, it is reported as unparsed so the
 * family it belongs to becomes unverifiable.
 */
object EngineStatusParser {

    const val PROTOCOL_VERSION = 2

    /**
     * Keys every reply must carry. A reply missing one of them was truncated or
     * produced by another engine: its defaults must never be read as facts.
     */
    private val REQUIRED_KEYS = listOf(
        "proto", "version", "module", "daemon", "enabled", "mode", "cell_ifaces",
        "blocked_uids", "iptables", "ip6tables", "rules_dump_4", "rules_dump_6",
        "rules_v4", "rules_v6", "jump_v4", "jump_v6", "last_error", "warnings",
        // Without these two the reply says nothing about how the interfaces were
        // obtained or whether the listing was taken under the lock: a missing
        // value must never be read as the reassuring one.
        "snapshot", "interfaces_source",
    )

    /** Values `interfaces_source` may take, as emitted by `cellguardctl`. */
    private val INTERFACES_SOURCES = setOf("app", "sysfs", "invalid")

    /** The protocol issue that makes a reply unusable, or null when it is fine. */
    fun protocolIssue(status: EngineStatus): ProtectionIssue? = when {
        // A proto value that is not a number is not an older protocol: it is an
        // unreadable reply, and "older module" would be a guess.
        "proto" in status.invalidKeys -> ProtectionIssue.PROTOCOL_VALUE_INVALID
        status.proto < PROTOCOL_VERSION -> ProtectionIssue.MODULE_OUTDATED
        // A newer protocol may change the meaning of every field: accepting it
        // would mean guessing what the engine actually installed.
        status.proto > PROTOCOL_VERSION -> ProtectionIssue.PROTOCOL_UNSUPPORTED
        else -> null
    }

    fun parse(raw: String): EngineStatus {
        val pairs = parsePairsStrict(raw)
        val map = pairs.values
        val listing = ruleListing(raw)
        // A value that is not a protocol value is recorded, never read as false or
        // 0: "rules_v4=?" must not become "no rule installed".
        val invalid = mutableListOf<String>()
        fun flag(key: String): Boolean = when (map[key]) {
            "0" -> false
            "1" -> true
            null -> false
            else -> {
                invalid += key
                false
            }
        }
        fun int(key: String): Int {
            val parsed = map[key]?.toIntOrNull()
            if (map[key] != null && (parsed == null || parsed < 0)) {
                invalid += key
                return 0
            }
            return parsed ?: 0
        }
        val snapshot = map["snapshot"]
        if (snapshot != null && snapshot != "stable" && snapshot != "racy") invalid += "snapshot"
        val source = map["interfaces_source"]
        if (source != null && source !in INTERFACES_SOURCES) invalid += "interfaces_source"
        val mode = BlockMode.fromWire(map["mode"])
        if (map["mode"] != null && mode == null) invalid += "mode"
        val lastApply = map["last_apply"]?.toLongOrNull()
        if (map["last_apply"] != null && lastApply == null) invalid += "last_apply"
        return EngineStatus(
            reachable = true,
            version = map["version"].orEmpty(),
            moduleInstalled = flag("module"),
            daemonRunning = flag("daemon"),
            enabled = flag("enabled"),
            mode = mode,
            cellInterfaces = map["cell_ifaces"].orEmpty().split(' ').filter { it.isNotBlank() },
            blockedUidCount = int("blocked_uids") ?: 0,
            iptables = flag("iptables"),
            ip6tables = flag("ip6tables"),
            jumpV4 = flag("jump_v4"),
            jumpV6 = flag("jump_v6"),
            rulesV4 = int("rules_v4") ?: 0,
            rulesV6 = int("rules_v6") ?: 0,
            lastApplyAt = lastApply?.takeIf { it > 0 },
            lastError = map["last_error"]?.takeIf { it.isNotBlank() },
            warnings = map["warnings"].orEmpty().split(' ').filter { it.isNotBlank() },
            rules = listing.rules,
            jumps = listing.jumps,
            unparsedRules = listing.unparsed,
            rulesReadableV4 = flag("rules_dump_4"),
            rulesReadableV6 = flag("rules_dump_6"),
            proto = int("proto") ?: 0,
            // A reply is complete only when it ended with END=ok AND carries every
            // mandatory key exactly once, with values the protocol allows.
            complete = map["END"] == "ok" && pairs.duplicates.isEmpty() &&
                REQUIRED_KEYS.all { it in map } && invalid.isEmpty(),
            chains = listing.chains,
            foreignJumps = listing.foreignJumps,
            missingKeys = REQUIRED_KEYS.filter { it !in map },
            duplicateKeys = pairs.duplicates,
            configError = map["config_error"]?.takeIf { it.isNotBlank() },
            interfacesSource = source,
            // Only an explicit "stable" is stable: an unknown or missing value is
            // already recorded as invalid, and is never read as the good case.
            racySnapshot = snapshot != "stable",
            invalidKeys = invalid.distinct(),
        )
    }

    /** R|family|chain|uid|iface|target|reject-with — exactly seven fields. */
    private fun parseRule(value: String): InstalledRule? {
        val parts = value.split('|')
        if (parts.size != 6) return null
        val family = parts[0].toIntOrNull() ?: return null
        if (family != 4 && family != 6) return null
        val chain = parts[1]
        if (!chain.startsWith("CELLGUARD")) return null
        val uid = parts[2].toIntOrNull() ?: return null
        if (!UidValidator.isAppUid(uid)) return null
        val iface = parts[3]
        if (!UidValidator.isValidInterfaceName(iface)) return null
        val target = parts[4]
        val rejectWith = parts[5]
        return when (target) {
            "REJECT" -> {
                val expected = if (family == 6) "icmp6-port-unreachable" else "icmp-port-unreachable"
                if (rejectWith != expected) return null
                InstalledRule(family, chain, uid, iface, target, rejectWith)
            }
            "DROP" -> {
                if (rejectWith != "-") return null
                InstalledRule(family, chain, uid, iface, target, null)
            }
            else -> null
        }
    }

    /** J|family|from|to|position|action|conditional — six fields after the tag. */
    private fun parseJump(value: String): InstalledJump? {
        val parts = value.split('|')
        if (parts.size != 6) return null
        val family = parts[0].toIntOrNull() ?: return null
        if (family != 4 && family != 6) return null
        val from = parts[1]
        if (from != "OUTPUT") return null
        val to = parts[2]
        if (!to.startsWith("CELLGUARD")) return null
        val position = parts[3].toIntOrNull() ?: return null
        if (position < 1) return null
        val action = parts[4]
        if (action != "jump" && action != "goto") return null
        val conditional = when (parts[5]) {
            "0" -> false
            "1" -> true
            else -> return null
        }
        return InstalledJump(family, from, to, position, action, conditional)
    }

    /** F|family|from|to|position — four fields after the tag. */
    private fun parseForeignJump(value: String): InstalledJump? {
        val parts = value.split('|')
        if (parts.size != 4) return null
        val family = parts[0].toIntOrNull() ?: return null
        if (family != 4 && family != 6) return null
        val to = parts[2]
        if (!to.startsWith("CELLGUARD")) return null
        val position = parts[3].toIntOrNull() ?: return null
        if (position < 1) return null
        return InstalledJump(family, parts[1], to, position)
    }

    private class Listing(
        val rules: List<InstalledRule>,
        val jumps: List<InstalledJump>,
        val chains: List<String>,
        val foreignJumps: List<InstalledJump>,
        val unparsed: List<String>,
    )

    /**
     * One "R|", "J|", "C|", "F|" or "U|" line per fact. Lines are collected in
     * order and never collapsed, so duplicates stay visible to the verifier.
     */
    private fun ruleListing(raw: String): Listing {
        val rules = mutableListOf<InstalledRule>()
        val jumps = mutableListOf<InstalledJump>()
        val chains = mutableListOf<String>()
        val foreign = mutableListOf<InstalledJump>()
        val unparsed = mutableListOf<String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("R|") -> {
                    val body = trimmed.removePrefix("R|")
                    val rule = parseRule(body)
                    if (rule != null) rules += rule else unparsed += familyOf(body) + "|" + trimmed
                }
                trimmed.startsWith("J|") -> {
                    val body = trimmed.removePrefix("J|")
                    val jump = parseJump(body)
                    if (jump != null) jumps += jump else unparsed += familyOf(body) + "|" + trimmed
                }
                trimmed.startsWith("F|") -> {
                    val body = trimmed.removePrefix("F|")
                    val jump = parseForeignJump(body)
                    if (jump != null) foreign += jump else unparsed += familyOf(body) + "|" + trimmed
                }
                trimmed.startsWith("C|") -> {
                    val body = trimmed.removePrefix("C|")
                    val parts = body.split('|')
                    val chain = parts.getOrNull(1)
                    if (parts.size == 2 && (parts[0] == "4" || parts[0] == "6") &&
                        chain != null && chain.startsWith("CELLGUARD")
                    ) {
                        chains += chain
                    } else {
                        unparsed += familyOf(body) + "|" + trimmed
                    }
                }
                trimmed.startsWith("U|") -> unparsed += trimmed.removePrefix("U|")
            }
        }
        return Listing(rules, jumps, chains, foreign, unparsed)
    }

    /** Family prefix used to attach an unparsed line to its family. */
    private fun familyOf(body: String): String =
        when (body.substringBefore('|')) {
            "4" -> "4"
            "6" -> "6"
            else -> "?"
        }

    /**
     * Verdict of a command.
     *
     * An ambiguous reply is never a success: a repeated RESULT, a missing RESULT,
     * or RESULT=ok alongside an ERROR all mean the engine and this app disagree
     * on what happened.
     */
    fun result(raw: String): CommandResult {
        val pairs = parsePairsStrict(raw)
        val map = pairs.values
        val error = map["ERROR"]?.takeIf { it.isNotBlank() }
        val verdict = map["RESULT"]
        return when {
            pairs.duplicates.isNotEmpty() ->
                CommandResult(ok = false, error = error ?: "ambiguous_reply")
            verdict == null -> CommandResult(ok = false, error = error ?: "missing_result")
            verdict == "ok" && error != null ->
                CommandResult(ok = false, error = error)
            verdict == "ok" -> CommandResult(ok = true, error = null)
            else -> CommandResult(ok = false, error = error ?: "command_failed")
        }
    }

    private class Pairs(val values: Map<String, String>, val duplicates: List<String>)

    /**
     * Key=value lines, keeping track of repeated keys instead of silently letting
     * the last one win: two different values for one key is an ambiguous reply.
     */
    private fun parsePairsStrict(raw: String): Pairs {
        val values = LinkedHashMap<String, String>()
        val duplicates = mutableListOf<String>()
        raw.lineSequence().forEach { line ->
            val index = line.indexOf('=')
            if (index <= 0) return@forEach
            val key = line.substring(0, index).trim()
            val value = line.substring(index + 1).trim()
            if (key.isEmpty() || key.contains(' ')) return@forEach
            val previous = values.put(key, value)
            // Any repetition is ambiguous, even with the same value: the protocol
            // prints one line per fact, so a repeated key means a damaged reply.
            if (previous != null && key !in duplicates) duplicates += key
        }
        return Pairs(values, duplicates)
    }

    fun parsePairs(raw: String): Map<String, String> = parsePairsStrict(raw).values
}

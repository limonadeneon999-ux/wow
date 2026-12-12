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
        // The engine announces what it listed; a reply without these counters
        // cannot be checked against the listing it carries.
        "chains_v4", "chains_v6", "foreign_jumps_v4", "foreign_jumps_v6",
        "unparsed_v4", "unparsed_v6", "last_apply",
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
        // The configuration identity is optional at the protocol level: a reply
        // without it still proves the kernel, it simply cannot be adopted. A
        // malformed value is never read as a valid one.
        val blockedSetRaw = map["blocked_set"]
        val blockedSet = blockedSetRaw.orEmpty().split(',').filter { it.isNotBlank() }.mapNotNull {
            it.trim().toIntOrNull()?.takeIf { uid -> uid >= 0 }
        }.toSortedSet()
        if (blockedSetRaw != null && blockedSetRaw.isNotBlank() &&
            blockedSet.size != blockedSetRaw.split(',').count { it.isNotBlank() }
        ) {
            invalid += "blocked_set"
        }
        val configGen = map["config_gen"]?.takeIf { it.isNotEmpty() }
        if (configGen != null && !configGen.matches(Regex("[A-Za-z0-9._-]+"))) invalid += "config_gen"
        val mode = BlockMode.fromWire(map["mode"])
        if (map["mode"] != null && mode == null) invalid += "mode"
        // last_apply: the engine prints the raw content of its timestamp file.
        // An empty value is its documented "nothing applied yet" (the file does
        // not exist on a fresh install); anything that is not a positive number
        // is a malformed reply, never a missing one.
        val lastApplyRaw = map["last_apply"]
        val lastApply = lastApplyRaw?.takeIf { it.isNotEmpty() }?.toLongOrNull()?.takeIf { it > 0 }
        if (lastApplyRaw != null && lastApplyRaw.isNotEmpty() && lastApply == null) {
            invalid += "last_apply"
        }
        return EngineStatus(
            reachable = true,
            version = map["version"].orEmpty(),
            moduleInstalled = flag("module"),
            daemonRunning = flag("daemon"),
            enabled = flag("enabled"),
            mode = mode,
            cellInterfaces = map["cell_ifaces"].orEmpty().split(' ').filter { it.isNotBlank() },
            blockedUidCount = int("blocked_uids"),
            blockedSet = blockedSet,
            configGen = configGen,
            iptables = flag("iptables"),
            ip6tables = flag("ip6tables"),
            jumpV4 = flag("jump_v4"),
            jumpV6 = flag("jump_v6"),
            rulesV4 = int("rules_v4"),
            rulesV6 = int("rules_v6"),
            chainsV4 = int("chains_v4"),
            chainsV6 = int("chains_v6"),
            foreignJumpCountV4 = int("foreign_jumps_v4"),
            foreignJumpCountV6 = int("foreign_jumps_v6"),
            unparsedCountV4 = int("unparsed_v4"),
            unparsedCountV6 = int("unparsed_v6"),
            lastApplyAt = lastApply,
            lastError = map["last_error"]?.takeIf { it.isNotBlank() },
            warnings = map["warnings"].orEmpty().split(' ').filter { it.isNotBlank() },
            rules = listing.rules,
            jumps = listing.jumps,
            unparsedRules = listing.unparsed,
            rulesReadableV4 = flag("rules_dump_4"),
            rulesReadableV6 = flag("rules_dump_6"),
            proto = int("proto"),
            listingRecordsV4 = listing.markerV4,
            listingRecordsV6 = listing.markerV6,
            // END=partial: the engine could not list an accessible family. The
            // reply is readable, but it is not a complete picture of the kernel.
            listingPartial = map["END"] == "partial",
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
        /** Record count each family's own E| marker announced. */
        val markerV4: Int? = null,
        val markerV6: Int? = null,
    )

    /**
     * One "R|", "J|", "C|", "F|", "U|" or "E|" line per fact. Lines are collected in
     * order and never collapsed, so duplicates stay visible to the verifier.
     *
     * Each family block ends with its own `E|family|count` marker. A record that
     * comes after the marker of its family, a second marker, a marker without a
     * count, or any line that is neither a protocol value nor a known record makes
     * the listing unverifiable: a partial listing is never a complete one.
     */
    private fun ruleListing(raw: String): Listing {
        val rules = mutableListOf<InstalledRule>()
        val jumps = mutableListOf<InstalledJump>()
        val chains = mutableListOf<String>()
        val foreign = mutableListOf<InstalledJump>()
        val unparsed = mutableListOf<String>()
        var markerV4: Int? = null
        var markerV6: Int? = null
        var closed4 = false
        var closed6 = false
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val family = when {
                trimmed.startsWith("R|") || trimmed.startsWith("J|") || trimmed.startsWith("C|") ||
                    trimmed.startsWith("F|") || trimmed.startsWith("U|") ->
                    familyOf(trimmed.substringAfter('|'))
                else -> null
            }
            if (family != null && ((family == "4" && closed4) || (family == "6" && closed6))) {
                unparsed += "$family|$trimmed"
                return@forEach
            }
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
                trimmed.startsWith("E|") -> {
                    val body = trimmed.removePrefix("E|")
                    val parts = body.split('|')
                    val count = parts.getOrNull(1)?.toIntOrNull()
                    when {
                        parts.size != 2 || count == null || count < 0 -> unparsed += "?|$trimmed"
                        parts[0] == "4" && markerV4 == null -> {
                            markerV4 = count
                            closed4 = true
                        }
                        parts[0] == "6" && markerV6 == null -> {
                            markerV6 = count
                            closed6 = true
                        }
                        else -> unparsed += "?|$trimmed"
                    }
                }
                // A line that is neither a protocol value nor a known record is
                // never dropped: it may be exactly the rule that was added.
                !trimmed.contains('=') -> unparsed += "?|$trimmed"
            }
        }
        return Listing(rules, jumps, chains, foreign, unparsed, markerV4, markerV6)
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

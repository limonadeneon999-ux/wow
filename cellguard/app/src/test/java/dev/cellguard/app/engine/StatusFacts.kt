package dev.cellguard.app.engine

import dev.cellguard.app.core.model.EngineStatus

/**
 * Test-side mirror of the engine's producer contract: the counters a reply
 * announces are derived from the listing it carries, and each family block ends
 * with its own record marker.
 *
 * A fixture built by hand drifts from the contract silently; deriving the facts
 * here means a test that wants an incoherent reply has to say so explicitly.
 */
fun EngineStatus.withFacts(): EngineStatus {
    val rules4 = rules.count { it.family == 4 }
    val rules6 = rules.count { it.family == 6 }
    val chains4 = chains.count { it.startsWith("CELLGUARD4") }
    val chains6 = chains.count { it.startsWith("CELLGUARD6") }
    val foreign4 = foreignJumps.count { it.family == 4 }
    val foreign6 = foreignJumps.count { it.family == 6 }
    val unparsed4 = unparsedRules.count { it.startsWith("4|") }
    val unparsed6 = unparsedRules.count { it.startsWith("6|") }
    val jumps4 = jumps.count { it.family == 4 }
    val jumps6 = jumps.count { it.family == 6 }
    return copy(
        rulesV4 = rules4,
        rulesV6 = rules6,
        chainsV4 = chains4,
        chainsV6 = chains6,
        foreignJumpCountV4 = foreign4,
        foreignJumpCountV6 = foreign6,
        unparsedCountV4 = unparsed4,
        unparsedCountV6 = unparsed6,
        listingRecordsV4 = rules4 + chains4 + foreign4 + unparsed4 + jumps4,
        listingRecordsV6 = rules6 + chains6 + foreign6 + unparsed6 + jumps6,
    )
}

/**
 * A complete status reply, as `cellguardctl status` prints it. An [extra] replaces
 * the base line with the same key; counters and markers are computed from
 * [records] unless they are overridden.
 */
fun statusText(
    vararg extra: String,
    records: List<String> = DEFAULT_RECORDS,
    markers: Boolean = true,
    end: String = "END=ok",
    proto: Int = 2,
): String {
    fun count(tag: String, family: Int) = records.count { it.startsWith("$tag|$family|") }
    fun marker(family: Int) = records.count { it.substringAfter('|').substringBefore('|') == family.toString() }
    val lines = mutableListOf(
        "RESULT=ok",
        "proto=$proto",
        "version=1.0.9",
        "module=1",
        "daemon=1",
        "enabled=1",
        "mode=reject",
        "cell_ifaces=rmnet_data0",
        "blocked_uids=1",
        "blocked_set=10123",
        "config_gen=gen-1",
        "iptables=1",
        "ip6tables=1",
        "jump_v4=1",
        "jump_v6=1",
        "rules_v4=${count("R", 4)}",
        "rules_v6=${count("R", 6)}",
        "chains_v4=${count("C", 4)}",
        "chains_v6=${count("C", 6)}",
        "foreign_jumps_v4=${count("F", 4)}",
        "foreign_jumps_v6=${count("F", 6)}",
        "unparsed_v4=${count("U", 4)}",
        "unparsed_v6=${count("U", 6)}",
        "last_apply=1700000000",
        "last_error=",
        "warnings=",
        "rules_dump_4=1",
        "rules_dump_6=1",
        "snapshot=stable",
        "interfaces_source=app",
    )
    extra.forEach { e ->
        val key = e.substringBefore('=')
        lines.removeAll { it.startsWith("$key=") }
        lines += e
    }
    return buildString {
        lines.forEach { appendLine(it) }
        records.forEach { appendLine(it) }
        if (markers) {
            appendLine("E|4|${marker(4)}")
            appendLine("E|6|${marker(6)}")
        }
        appendLine(end)
    }
}

/** One rule per family, behind one jump, in one CELLGUARD chain. */
val DEFAULT_RECORDS: List<String> = listOf(
    "R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable",
    "J|4|OUTPUT|CELLGUARD4_A|1|jump|0",
    "C|4|CELLGUARD4_A",
    "R|6|CELLGUARD6_A|10123|rmnet_data0|REJECT|icmp6-port-unreachable",
    "J|6|OUTPUT|CELLGUARD6_A|1|jump|0",
    "C|6|CELLGUARD6_A",
)

package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.EngineStatusParser
import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.engine.RuleVerifier
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A reply the app cannot interpret unambiguously must never be turned into a
 * state claim. Every case here is a 1.0.5 acceptance that 1.0.6 refuses.
 */
class ProtocolStrictnessTest {

    /**
     * A complete reply. An extra replaces the base line with the same key: a test
     * that writes `snapshot=racy` means racy, not a duplicate key.
     */
    private fun status(vararg extra: String, proto: Int = 2): String {
        val lines = mutableListOf(
            "RESULT=ok",
            "proto=$proto",
            "version=1.0.6",
            "module=1",
            "daemon=1",
            "enabled=1",
            "mode=reject",
            "cell_ifaces=rmnet_data0",
            "blocked_uids=1",
            "iptables=1",
            "ip6tables=1",
            "jump_v4=1",
            "jump_v6=1",
            "rules_v4=1",
            "rules_v6=1",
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
            appendLine("R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable")
            appendLine("J|4|OUTPUT|CELLGUARD4_A|1|jump|0")
            appendLine("R|6|CELLGUARD6_A|10123|rmnet_data0|REJECT|icmp6-port-unreachable")
            appendLine("J|6|OUTPUT|CELLGUARD6_A|1|jump|0")
            appendLine("END=ok")
        }
    }

    private val apps = listOf(
        AppEntry(
            packageName = "com.youtube",
            label = "YouTube",
            uid = 10123,
            isSystem = false,
            isEnabled = true,
            hasLauncher = true,
            versionName = "1.0",
            targetSdk = 35,
            lastUpdateTime = 0,
            sharedUid = false,
        ),
    )
    private val rules = RuleSet(enabled = true, blockedPackages = setOf("com.youtube"))

    private fun evaluate(raw: String) = ProtectionEvaluator.evaluate(
        rules = rules,
        status = EngineStatusParser.parse(raw),
        apps = apps,
        lastApplyFailed = false,
    )

    @Test
    fun `a well formed reply is active`() {
        val result = evaluate(status())
        assertEquals(ProtectionState.ACTIVE, result.state)
    }

    @Test
    fun `a duplicated key is refused`() {
        // Two lines for the same fact, with different values.
        val raw = status().replaceFirst("rules_v4=1", "rules_v4=1\nrules_v4=2")
        val parsed = EngineStatusParser.parse(raw)
        assertEquals(listOf("rules_v4"), parsed.duplicateKeys)
        assertFalse(parsed.complete)
        assertFalse(parsed.trustworthy)
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.PROTOCOL_INCOMPLETE, result.issue)
    }

    @Test
    fun `a repeated key is a duplicate even with the same value`() {
        // 1.0.6 only flagged a repetition when the values differed: a reply that
        // printed the same fact twice was accepted as a single one. The protocol
        // prints one line per fact, so any repetition is a damaged reply.
        val raw = status().replaceFirst("rules_v4=1", "rules_v4=1\nrules_v4=1")
        val parsed = EngineStatusParser.parse(raw)
        assertEquals(listOf("rules_v4"), parsed.duplicateKeys)
        assertFalse(parsed.complete)
        assertFalse(parsed.trustworthy)
    }

    @Test
    fun `a missing mandatory key is refused`() {
        val raw = status().lineSequence().filterNot { it.startsWith("iptables=") }.joinToString("\n")
        val parsed = EngineStatusParser.parse(raw)
        assertTrue(parsed.missingKeys.contains("iptables"))
        assertFalse(parsed.complete)
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.PROTOCOL_INCOMPLETE, result.issue)
    }

    @Test
    fun `a newer protocol is refused instead of guessed`() {
        val result = evaluate(status(proto = 3))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.PROTOCOL_UNSUPPORTED, result.issue)
        assertEquals(
            ProtectionIssue.PROTOCOL_UNSUPPORTED,
            EngineStatusParser.protocolIssue(EngineStatusParser.parse(status(proto = 3))),
        )
        // The rule verifier must refuse it too, whatever the caller.
        val check = RuleVerifier.checkFamily(4, EngineStatusParser.parse(status(proto = 3)), listOf(10123), rules.mode)
        assertFalse(check.ok)
        assertEquals(ProtectionIssue.PROTOCOL_UNSUPPORTED, check.issue)
    }

    @Test
    fun `an older protocol is reported as an outdated module`() {
        val result = evaluate(status(proto = 1))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.MODULE_OUTDATED, result.issue)
    }

    @Test
    fun `a missing protocol is reported as an outdated module`() {
        val raw = status().lineSequence().filterNot { it.startsWith("proto=") }.joinToString("\n")
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.MODULE_OUTDATED, result.issue)
    }

    @Test
    fun `an unreadable engine configuration is an error, not pending`() {
        val result = evaluate(status("config_error=duplicate_uid"))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.CONFIG_INVALID, result.issue)
    }

    @Test
    fun `a listing taken without the lock proves nothing`() {
        val result = evaluate(status("snapshot=racy"))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.SNAPSHOT_UNSTABLE, result.issue)
        val check = RuleVerifier.checkFamily(4, EngineStatusParser.parse(status("snapshot=racy")), listOf(10123), rules.mode)
        assertFalse(check.ok)
    }

    @Test
    fun `a truncated reply is incomplete`() {
        val raw = status().lineSequence().filterNot { it == "END=ok" }.joinToString("\n")
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.PROTOCOL_INCOMPLETE, result.issue)
    }

    @Test
    fun `an unreadable family is never counted as an empty one`() {
        val raw = status().replace("rules_dump_4=1", "rules_dump_4=0")
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.RULES_UNREADABLE, result.issue)
    }

    @Test
    fun `a non numeric count is a protocol value error`() {
        val raw = status().replace("rules_v4=1", "rules_v4=?")
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.PROTOCOL_VALUE_INVALID, result.issue)
    }

    @Test
    fun `an interface source is exposed for the diagnostics`() {
        val parsed = EngineStatusParser.parse(status("interfaces_source=app"))
        assertEquals("app", parsed.interfacesSource)
    }
}

package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.EngineStatusParser
import dev.cellguard.app.core.model.BlockMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineStatusParserTest {

    private val sample = """
        RESULT=ok
        proto=2
        version=1.0.5
        module=1
        daemon=1
        enabled=1
        mode=reject
        cell_ifaces=rmnet_data0 rmnet_data1
        blocked_uids=3
        iptables=1
        ip6tables=1
        jump_v4=1
        jump_v6=1
        rules_v4=6
        rules_v6=6
        last_apply=1700000000
        last_error=
        warnings=no_cell_interface
        rules_dump_4=1
        rules_dump_6=1
        snapshot=stable
        interfaces_source=app
        R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable
        J|4|OUTPUT|CELLGUARD4_A|1|jump|0
        C|4|CELLGUARD4_A
        C|4|CELLGUARD4_B
        R|6|CELLGUARD6_A|10123|rmnet_data0|REJECT|icmp6-port-unreachable
        J|6|OUTPUT|CELLGUARD6_A|1|jump|0
        END=ok
    """.trimIndent()

    @Test
    fun `parses a full status`() {
        val status = EngineStatusParser.parse(sample)
        assertTrue(status.reachable)
        assertTrue(status.moduleInstalled)
        assertTrue(status.daemonRunning)
        assertTrue(status.enabled)
        assertEquals(BlockMode.REJECT, status.mode)
        assertEquals(listOf("rmnet_data0", "rmnet_data1"), status.cellInterfaces)
        assertEquals(3, status.blockedUidCount)
        assertEquals(6, status.rulesV4)
        assertEquals(6, status.rulesV6)
        assertEquals(1700000000L, status.lastApplyAt)
        assertNull(status.lastError)
        assertEquals(listOf("no_cell_interface"), status.warnings)
        assertEquals(12, status.ruleCount)
        assertEquals(2, status.proto)
        assertTrue(status.complete)
        assertTrue(status.rulesReadableV4)
        assertTrue(status.rulesReadableV6)
        assertEquals(2, status.rules.size)
        assertEquals(2, status.jumps.size)
        assertEquals(listOf("CELLGUARD4_A", "CELLGUARD4_B"), status.chains)
        assertTrue(status.unparsedRules.isEmpty())
    }

    @Test
    fun `a reply without the end marker is incomplete`() {
        val status = EngineStatusParser.parse("proto=2\nmodule=1\nenabled=1")
        assertFalse(status.complete)
    }

    @Test
    fun `a reply without protocol version is not structural`() {
        val status = EngineStatusParser.parse("module=1\nEND=ok")
        assertEquals(0, status.proto)
    }

    @Test
    fun `an unknown mode is not a mode`() {
        assertNull(EngineStatusParser.parse("mode=garbage").mode)
        assertNull(EngineStatusParser.parse("mode=").mode)
        assertNull(EngineStatusParser.parse("enabled=1").mode)
        assertEquals(BlockMode.DROP, EngineStatusParser.parse("mode=drop").mode)
        assertEquals(BlockMode.REJECT, EngineStatusParser.parse("mode=reject").mode)
    }

    @Test
    fun `the jump keeps its position, action and condition`() {
        val jump = EngineStatusParser.parse("J|4|OUTPUT|CELLGUARD4_B|3|goto|1").jumps.single()
        assertEquals(3, jump.position)
        assertEquals("goto", jump.action)
        assertTrue(jump.conditional)
    }

    @Test
    fun `an old jump line without position is unparsed`() {
        val status = EngineStatusParser.parse("J|4|OUTPUT|CELLGUARD4_A")
        assertTrue(status.jumps.isEmpty())
        assertEquals(1, status.unparsedRules.size)
        assertTrue(status.unparsedRules.single().startsWith("4|"))
    }

    @Test
    fun `a rule with an extra field is unparsed`() {
        val status = EngineStatusParser.parse("R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable|extra")
        assertTrue(status.rules.isEmpty())
        assertEquals(1, status.unparsedRules.size)
    }

    @Test
    fun `a rule with a wrong reject-with is unparsed`() {
        val v4 = EngineStatusParser.parse("R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp6-port-unreachable")
        assertTrue(v4.rules.isEmpty())
        assertEquals(1, v4.unparsedRules.size)
        val v6 = EngineStatusParser.parse("R|6|CELLGUARD6_A|10123|rmnet_data0|REJECT|icmp-port-unreachable")
        assertTrue(v6.rules.isEmpty())
        assertEquals(1, v6.unparsedRules.size)
    }

    @Test
    fun `a rule with a non application uid is unparsed`() {
        assertTrue(EngineStatusParser.parse("R|4|CELLGUARD4_A|0|rmnet_data0|DROP|-").rules.isEmpty())
        assertTrue(EngineStatusParser.parse("R|4|CELLGUARD4_A|10123|rmnet data0|DROP|-").rules.isEmpty())
        assertEquals(1, EngineStatusParser.parse("R|4|CELLGUARD4_A|10123|rmnet_data0|DROP|-").rules.size)
    }

    @Test
    fun `a drop rule keeps no reject-with`() {
        val rule = EngineStatusParser.parse("R|4|CELLGUARD4_A|10123|rmnet_data0|DROP|-").rules.single()
        assertEquals("DROP", rule.target)
        assertNull(rule.normalizedRejectWith)
    }

    @Test
    fun `a foreign jump is reported separately`() {
        val status = EngineStatusParser.parse("F|4|INPUT|CELLGUARD4_A|2")
        assertEquals(1, status.foreignJumps.size)
        assertEquals("INPUT", status.foreignJumps.single().from)
        assertTrue(status.jumps.isEmpty())
    }

    @Test
    fun `an unknown chain line is unparsed`() {
        val status = EngineStatusParser.parse("C|4|FW_INPUT")
        assertTrue(status.chains.isEmpty())
        assertEquals(1, status.unparsedRules.size)
    }

    // --- strict values ---------------------------------------------------------

    @Test
    fun `a flag that is not 0 or 1 is invalid, never silently false`() {
        val status = EngineStatusParser.parse(sample.replace("enabled=1", "enabled=2"))
        assertTrue("enabled must be reported as invalid", "enabled" in status.invalidKeys)
        assertFalse(status.trustworthy)
        assertFalse(status.complete)
    }

    @Test
    fun `an unreadable count is invalid, never silently zero`() {
        val status = EngineStatusParser.parse(sample.replace("rules_v4=6", "rules_v4=?"))
        assertTrue("rules_v4 must be reported as invalid", "rules_v4" in status.invalidKeys)
        assertFalse(status.trustworthy)
        assertFalse(status.complete)
    }

    @Test
    fun `a negative count is invalid`() {
        val status = EngineStatusParser.parse(sample.replace("blocked_uids=3", "blocked_uids=-1"))
        assertTrue("blocked_uids" in status.invalidKeys)
        assertFalse(status.trustworthy)
    }

    @Test
    fun `an unknown mode is invalid`() {
        val status = EngineStatusParser.parse(sample.replace("mode=reject", "mode=none"))
        assertNull(status.mode)
        assertTrue("mode" in status.invalidKeys)
        assertFalse(status.trustworthy)
    }

    @Test
    fun `a repeated key is ambiguous even with the same value`() {
        val status = EngineStatusParser.parse(sample + "\nproto=2")
        assertEquals(listOf("proto"), status.duplicateKeys)
        assertFalse(status.trustworthy)
        assertFalse(status.complete)
    }

    @Test
    fun `a valid reply carries no invalid key`() {
        val status = EngineStatusParser.parse(sample)
        assertTrue(status.invalidKeys.isEmpty())
        assertTrue(status.trustworthy)
    }

    // --- command verdicts ------------------------------------------------------

    @Test
    fun `an ambiguous command reply is never a success`() {
        val repeated = EngineStatusParser.result("RESULT=ok\nRESULT=error")
        assertFalse(repeated.ok)
        assertEquals("ambiguous_reply", repeated.error)

        val contradictory = EngineStatusParser.result("RESULT=ok\nERROR=apply_failed")
        assertFalse(contradictory.ok)
        assertEquals("apply_failed", contradictory.error)

        val missing = EngineStatusParser.result("ERROR=apply_failed")
        assertFalse(missing.ok)
        assertEquals("apply_failed", missing.error)

        val empty = EngineStatusParser.result("")
        assertFalse(empty.ok)
        assertEquals("missing_result", empty.error)
    }

    @Test
    fun `result parsing`() {
        assertTrue(EngineStatusParser.result("RESULT=ok").ok)
        val failure = EngineStatusParser.result("RESULT=error\nERROR=invalid_config")
        assertFalse(failure.ok)
        assertEquals("invalid_config", failure.error)
        assertNull(EngineStatusParser.result("RESULT=ok").error)
    }

    // --- D28: snapshot and interfaces_source are mandatory and enumerated ------

    private fun without(key: String) =
        sample.lines().filterNot { it.startsWith("$key=") }.joinToString("\n")

    private fun replacing(key: String, value: String) =
        sample.lines().map { if (it.startsWith("$key=")) "$key=$value" else it }.joinToString("\n")

    @Test
    fun `snapshot stable is accepted and racy is not a stable proof`() {
        assertTrue(EngineStatusParser.parse(sample).complete)
        assertFalse(EngineStatusParser.parse(sample).racySnapshot)

        val racy = EngineStatusParser.parse(replacing("snapshot", "racy"))
        assertTrue(racy.complete)
        assertTrue("racy must never be read as stable", racy.racySnapshot)
    }

    @Test
    fun `a reply without snapshot is incomplete and never stable`() {
        val status = EngineStatusParser.parse(without("snapshot"))
        assertFalse(status.complete)
        assertTrue("snapshot" in status.missingKeys)
        assertTrue("a missing snapshot is not stable", status.racySnapshot)
    }

    @Test
    fun `an unknown snapshot value is a protocol value error`() {
        val status = EngineStatusParser.parse(replacing("snapshot", "unknown"))
        assertTrue("snapshot" in status.invalidKeys)
        assertFalse(status.complete)
        assertTrue(status.racySnapshot)
    }

    @Test
    fun `a reply without interfaces_source is incomplete`() {
        val status = EngineStatusParser.parse(without("interfaces_source"))
        assertFalse(status.complete)
        assertTrue("interfaces_source" in status.missingKeys)
        assertNull(status.interfacesSource)
    }

    @Test
    fun `an unknown interfaces_source value is a protocol value error`() {
        val status = EngineStatusParser.parse(replacing("interfaces_source", "unknown"))
        assertTrue("interfaces_source" in status.invalidKeys)
        assertFalse(status.complete)
    }

    @Test
    fun `every value the engine really emits is accepted`() {
        listOf("app", "sysfs", "invalid").forEach { source ->
            val status = EngineStatusParser.parse(replacing("interfaces_source", source))
            assertEquals(source, status.interfacesSource)
            assertTrue("$source must be a known value", status.invalidKeys.isEmpty())
        }
        // "none" is the engine's dead default, never written to a reply.
        val none = EngineStatusParser.parse(replacing("interfaces_source", "none"))
        assertTrue("interfaces_source" in none.invalidKeys)
    }

    @Test
    fun `a negative or malformed count is refused`() {
        val negative = EngineStatusParser.parse(replacing("rules_v4", "-1"))
        assertTrue("rules_v4" in negative.invalidKeys)
        assertFalse(negative.complete)

        val malformed = EngineStatusParser.parse(replacing("rules_v4", "six"))
        assertTrue("rules_v4" in malformed.invalidKeys)
        assertFalse(malformed.complete)

        val empty = EngineStatusParser.parse(replacing("rules_v4", ""))
        assertTrue("rules_v4" in empty.invalidKeys)
    }

    @Test
    fun `a missing mandatory key is never replaced by a default`() {
        // Every key the parser requires, removed one at a time: none may leave a
        // "complete" reply behind.
        listOf(
            "proto", "version", "module", "daemon", "enabled", "mode", "cell_ifaces",
            "blocked_uids", "iptables", "ip6tables", "rules_dump_4", "rules_dump_6",
            "rules_v4", "rules_v6", "jump_v4", "jump_v6", "last_error", "warnings",
            "snapshot", "interfaces_source",
        ).forEach { key ->
            val status = EngineStatusParser.parse(without(key))
            assertFalse("a reply without $key must not be complete", status.complete)
            assertTrue(key in status.missingKeys)
        }
    }
}

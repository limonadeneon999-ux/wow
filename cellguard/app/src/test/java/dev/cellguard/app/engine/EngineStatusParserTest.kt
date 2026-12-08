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

    @Test
    fun `result parsing`() {
        assertTrue(EngineStatusParser.result("RESULT=ok").ok)
        val failure = EngineStatusParser.result("RESULT=error\nERROR=invalid_config")
        assertFalse(failure.ok)
        assertEquals("invalid_config", failure.error)
        assertNull(EngineStatusParser.result("RESULT=ok").error)
    }
}

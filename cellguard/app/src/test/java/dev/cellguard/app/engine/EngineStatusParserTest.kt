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
        version=1.0.0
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
        RESULT=ok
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
        assertTrue(status.active)
        assertEquals(12, status.ruleCount)
    }

    @Test
    fun `missing module is not active`() {
        val status = EngineStatusParser.parse("module=0\nRESULT=error\nERROR=module_missing")
        assertFalse(status.moduleInstalled)
        assertFalse(status.active)
    }

    @Test
    fun `dangling jump deactivates status`() {
        val status = EngineStatusParser.parse(
            "module=1\ndaemon=1\nenabled=1\nblocked_uids=2\niptables=1\nip6tables=1\njump_v4=1\njump_v6=0"
        )
        assertFalse(status.enforced)
        assertFalse(status.active)
    }

    @Test
    fun `enabled engine without blocked uid is enforced`() {
        val status = EngineStatusParser.parse("module=1\ndaemon=1\nenabled=1\nblocked_uids=0")
        assertTrue(status.enforced)
        assertTrue(status.active)
    }

    @Test
    fun `disabled engine is never enforced`() {
        val status = EngineStatusParser.parse("module=1\ndaemon=1\nenabled=0\nblocked_uids=0")
        assertFalse(status.enforced)
        assertFalse(status.active)
    }

    @Test
    fun `result parsing`() {
        assertTrue(EngineStatusParser.result("RESULT=ok").ok)
        val failure = EngineStatusParser.result("RESULT=error\nERROR=invalid_config")
        assertFalse(failure.ok)
        assertEquals("invalid_config", failure.error)
        assertNull(EngineStatusParser.result("RESULT=ok").error)
    }

    private val withRules = """
        enabled=1
        mode=reject
        cell_ifaces=rmnet_data0
        blocked_uids=1
        rules_v4=1
        rules_v6=1
        rules_dump_4=1
        rules_dump_6=0
        R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable
        J|4|OUTPUT|CELLGUARD4_A
        U|6|CELLGUARD6_A|-A CELLGUARD6_A -j LOG
        RESULT=ok
    """.trimIndent()

    @Test
    fun `rules and jumps are parsed field by field`() {
        val status = EngineStatusParser.parse(withRules)
        assertEquals(1, status.rules.size)
        val rule = status.rules.single()
        assertEquals(4, rule.family)
        assertEquals("CELLGUARD4_A", rule.chain)
        assertEquals(10123, rule.uid)
        assertEquals("rmnet_data0", rule.iface)
        assertEquals("REJECT", rule.target)
        assertEquals("icmp-port-unreachable", rule.rejectWith)
        assertEquals(1, status.jumps.size)
        assertEquals("OUTPUT", status.jumps.single().from)
        assertEquals("CELLGUARD4_A", status.jumps.single().to)
        assertEquals(listOf("6|CELLGUARD6_A|-A CELLGUARD6_A -j LOG"), status.unparsedRules)
        assertTrue(status.rulesReadableV4)
        assertFalse(status.rulesReadableV6)
    }

    @Test
    fun `repeated rule lines are not collapsed`() {
        val raw = """
            R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable
            R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable
        """.trimIndent()
        assertEquals(2, EngineStatusParser.parse(raw).rules.size)
    }

    @Test
    fun `a malformed rule line is dropped, never guessed`() {
        val raw = "R|4|CELLGUARD4_A|notanumber|rmnet_data0|REJECT|-"
        assertEquals(0, EngineStatusParser.parse(raw).rules.size)
    }

    @Test
    fun `garbage lines are ignored`() {
        val status = EngineStatusParser.parse("not a pair\n=\nenabled=1")
        assertTrue(status.enabled)
    }
}

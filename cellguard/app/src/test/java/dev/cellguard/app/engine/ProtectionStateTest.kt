package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionStateTest {

    private fun status(
        enabled: Boolean = true,
        ifaces: List<String> = listOf("rmnet_data0"),
        blocked: Int = 1,
        jumpV4: Boolean = true,
        jumpV6: Boolean = true,
        rulesV4: Int = 1,
        rulesV6: Int = 1,
        iptables: Boolean = true,
        ip6tables: Boolean = true,
        module: Boolean = true,
        reachable: Boolean = true,
    ) = EngineStatus(
        reachable = reachable,
        moduleInstalled = module,
        daemonRunning = true,
        enabled = enabled,
        cellInterfaces = ifaces,
        blockedUidCount = blocked,
        iptables = iptables,
        ip6tables = ip6tables,
        jumpV4 = jumpV4,
        jumpV6 = jumpV6,
        rulesV4 = rulesV4,
        rulesV6 = rulesV6,
    )

    private val rules = RuleSet(enabled = true, blockedPackages = setOf("com.example.app"))

    @Test
    fun `disabled rules are OFF`() {
        assertEquals(
            ProtectionState.OFF,
            ProtectionEvaluator.evaluate(rules.copy(enabled = false), status(enabled = false, blocked = 0), false),
        )
    }

    @Test
    fun `verified rules are ACTIVE`() {
        assertEquals(ProtectionState.ACTIVE, ProtectionEvaluator.evaluate(rules, status(), false))
    }

    @Test
    fun `no cellular interface is PENDING, never ACTIVE`() {
        val s = status(ifaces = emptyList(), blocked = 1, jumpV4 = false, jumpV6 = false, rulesV4 = 0, rulesV6 = 0)
        assertEquals(ProtectionState.PENDING, ProtectionEvaluator.evaluate(rules, s, false))
    }

    @Test
    fun `saved configuration the engine did not accept is PENDING`() {
        assertEquals(ProtectionState.PENDING, ProtectionEvaluator.evaluate(rules, status(enabled = false), false))
    }

    @Test
    fun `missing jump is PENDING`() {
        assertEquals(ProtectionState.PENDING, ProtectionEvaluator.evaluate(rules, status(jumpV6 = false), false))
    }

    @Test
    fun `last apply failure is ERROR`() {
        assertEquals(ProtectionState.ERROR, ProtectionEvaluator.evaluate(rules, status(), true))
    }

    @Test
    fun `unreachable engine is ERROR`() {
        assertEquals(ProtectionState.ERROR, ProtectionEvaluator.evaluate(rules, status(reachable = false), false))
    }

    @Test
    fun `missing module is ERROR`() {
        assertEquals(ProtectionState.ERROR, ProtectionEvaluator.evaluate(rules, status(module = false), false))
    }

    @Test
    fun `no firewall backend is ERROR`() {
        assertEquals(
            ProtectionState.ERROR,
            ProtectionEvaluator.evaluate(rules, status(iptables = false, ip6tables = false), false),
        )
    }

    @Test
    fun `nothing to block with a cellular interface is ACTIVE`() {
        assertEquals(ProtectionState.ACTIVE, ProtectionEvaluator.evaluate(rules, status(blocked = 0), false))
    }

    @Test
    fun `drop mode is evaluated like reject`() {
        val s = status()
        assertEquals(
            ProtectionState.ACTIVE,
            ProtectionEvaluator.evaluate(rules.copy(mode = BlockMode.DROP), s, false),
        )
    }
}

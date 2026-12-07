package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.ApplyVerifier
import dev.cellguard.app.core.model.EngineStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplyVerifierTest {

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
    ) = EngineStatus(
        reachable = true,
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

    @Test
    fun `matching rule count is accepted`() {
        assertTrue(ApplyVerifier.verify(true, listOf(10123), status(), true))
    }

    @Test
    fun `one rule per uid and per interface is required`() {
        val twoIfaces = status(ifaces = listOf("rmnet_data0", "rmnet_data1"), blocked = 2, rulesV4 = 4, rulesV6 = 4)
        assertTrue(ApplyVerifier.verify(true, listOf(10123, 10500), twoIfaces, true))
        val missing = twoIfaces.copy(rulesV4 = 2)
        assertFalse(ApplyVerifier.verify(true, listOf(10123, 10500), missing, true))
    }

    @Test
    fun `failed command is never accepted`() {
        assertFalse(ApplyVerifier.verify(true, listOf(10123), status(), commandOk = false))
    }

    @Test
    fun `missing jump is rejected`() {
        assertFalse(ApplyVerifier.verify(true, listOf(10123), status(jumpV6 = false), true))
    }

    @Test
    fun `missing family is tolerated when the tool is absent`() {
        val v4only = status(ip6tables = false, jumpV6 = false, rulesV6 = 0)
        assertTrue(ApplyVerifier.verify(true, listOf(10123), v4only, true))
    }

    @Test
    fun `disabled rules must leave no rule behind`() {
        assertTrue(ApplyVerifier.verify(false, emptyList(), status(enabled = false, rulesV4 = 0, rulesV6 = 0), true))
        assertFalse(ApplyVerifier.verify(false, emptyList(), status(enabled = false, rulesV4 = 1, rulesV6 = 0), true))
    }

    @Test
    fun `no blocked uid means no rule expected`() {
        val clean = status(blocked = 0, rulesV4 = 0, rulesV6 = 0)
        assertTrue(ApplyVerifier.verify(true, emptyList(), clean, true))
        assertFalse(ApplyVerifier.verify(true, emptyList(), clean.copy(rulesV4 = 2), true))
    }

    @Test
    fun `no cellular interface keeps the previous state`() {
        val offline = status(ifaces = emptyList(), blocked = 2, rulesV4 = 0, rulesV6 = 0)
        assertTrue(ApplyVerifier.verify(true, listOf(10123, 10500), offline, true))
    }

    @Test
    fun `blocked uid count must match the request`() {
        assertFalse(ApplyVerifier.verify(true, listOf(10123, 10500), status(blocked = 1), true))
    }
}

package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.ApplyVerifier
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplyVerifierTest {

    private fun status(
        enabled: Boolean = true,
        mode: BlockMode = BlockMode.REJECT,
        ifaces: List<String> = listOf("rmnet_data0"),
        blocked: Int = 1,
        jumpV4: Boolean = true,
        jumpV6: Boolean = true,
        rulesV4: Int = 1,
        rulesV6: Int = 1,
        iptables: Boolean = true,
        ip6tables: Boolean = true,
        module: Boolean = true,
        proto: Int = 2,
        complete: Boolean = true,
        chains: List<String> = listOf("CELLGUARD4_A", "CELLGUARD6_A"),
    ) = EngineStatus(
        reachable = true,
        moduleInstalled = module,
        daemonRunning = true,
        enabled = enabled,
        mode = mode,
        cellInterfaces = ifaces,
        blockedUidCount = blocked,
        iptables = iptables,
        ip6tables = ip6tables,
        jumpV4 = jumpV4,
        jumpV6 = jumpV6,
        rulesV4 = rulesV4,
        rulesV6 = rulesV6,
        proto = proto,
        complete = complete,
        chains = chains,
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
    fun `a missing family is never tolerated`() {
        // A single family would leave half the traffic unfiltered.
        val v4only = status(ip6tables = false, jumpV6 = false, rulesV6 = 0)
        assertFalse(ApplyVerifier.verify(true, listOf(10123), v4only, true))
    }

    @Test
    fun `disabled rules must leave no rule behind`() {
        assertTrue(
            ApplyVerifier.verify(
                false,
                emptyList(),
                status(enabled = false, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false, chains = emptyList()),
                true,
            )
        )
        assertFalse(ApplyVerifier.verify(false, emptyList(), status(enabled = false, rulesV4 = 1, rulesV6 = 0), true))
    }

    @Test
    fun `no blocked uid means no rule expected`() {
        val clean = status(
            blocked = 0,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            chains = emptyList(),
        )
        assertTrue(ApplyVerifier.verify(true, emptyList(), clean, true))
        assertFalse(ApplyVerifier.verify(true, emptyList(), clean.copy(rulesV4 = 2), true))
        assertFalse(ApplyVerifier.verify(true, emptyList(), clean.copy(chains = listOf("CELLGUARD4_A")), true))
    }

    @Test
    fun `no cellular interface is not a proof of success`() {
        val offline = status(ifaces = emptyList(), blocked = 2, rulesV4 = 0, rulesV6 = 0)
        assertFalse(ApplyVerifier.verify(true, listOf(10123, 10500), offline, true))
    }

    @Test
    fun `an incomplete reply is never accepted`() {
        assertFalse(ApplyVerifier.verify(true, listOf(10123), status(complete = false), true))
    }

    @Test
    fun `an outdated protocol is never accepted`() {
        assertFalse(ApplyVerifier.verify(true, listOf(10123), status(proto = 1), true))
    }

    @Test
    fun `blocked uid count must match the request`() {
        assertFalse(ApplyVerifier.verify(true, listOf(10123, 10500), status(blocked = 1), true))
    }

    @Test
    fun `a configuration accepted without a cellular interface is deferred`() {
        // The engine accepted the candidate and applied nothing: the rules wait
        // for an interface. That is PENDING, not a verified apply and not a
        // failure.
        val offline = status(
            ifaces = emptyList(),
            blocked = 2,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            chains = emptyList(),
        )
        assertTrue(ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline, true))
    }

    @Test
    fun `a deferred configuration must be the one that was requested`() {
        val offline = status(
            ifaces = emptyList(),
            blocked = 2,
            rulesV4 = 0,
            rulesV6 = 0,
            jumpV4 = false,
            jumpV6 = false,
            chains = emptyList(),
        )
        assertFalse("a different UID count was not accepted", ApplyVerifier.deferred(true, 3, BlockMode.REJECT, offline, true))
        assertFalse("a different mode was not accepted", ApplyVerifier.deferred(true, 2, BlockMode.DROP, offline, true))
        assertFalse("an interface appeared", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline.copy(cellInterfaces = listOf("rmnet_data0")), true))
        assertFalse("the command failed", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline, false))
        assertFalse("the engine is unreachable", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline.copy(reachable = false), true))
        assertFalse("the module is absent", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline.copy(moduleInstalled = false), true))
        assertFalse("the reply is incomplete", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline.copy(complete = false), true))
        assertFalse("the configuration is invalid", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline.copy(configError = "config_missing"), true))
        assertFalse("an older protocol", ApplyVerifier.deferred(true, 2, BlockMode.REJECT, offline.copy(proto = 1), true))
    }
}

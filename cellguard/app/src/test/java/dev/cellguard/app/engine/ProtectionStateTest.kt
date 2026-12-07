package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionIssue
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
        mode: BlockMode = BlockMode.REJECT,
        daemon: Boolean = true,
    ) = EngineStatus(
        reachable = reachable,
        moduleInstalled = module,
        daemonRunning = daemon,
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
    )

    private fun app(pkg: String, uid: Int) = AppEntry(
        packageName = pkg,
        label = pkg,
        uid = uid,
        isSystem = false,
        isEnabled = true,
        hasLauncher = true,
        versionName = "1.0",
        targetSdk = 37,
        lastUpdateTime = 0L,
        sharedUid = false,
    )

    private val apps = listOf(app("com.example.app", 10123))
    private val rules = RuleSet(enabled = true, blockedPackages = setOf("com.example.app"))

    private fun state(rules: RuleSet, status: EngineStatus, apps: List<AppEntry> = this.apps, failed: Boolean = false) =
        ProtectionEvaluator.evaluate(rules, status, apps, failed).state

    private fun issue(rules: RuleSet, status: EngineStatus, apps: List<AppEntry> = this.apps, failed: Boolean = false) =
        ProtectionEvaluator.evaluate(rules, status, apps, failed).issue

    // --- coherent configuration ------------------------------------------------

    @Test
    fun `fully coherent configuration is ACTIVE`() {
        assertEquals(ProtectionState.ACTIVE, state(rules, status()))
        assertEquals(null, issue(rules, status()))
    }

    @Test
    fun `two interfaces and three UIDs need six rules`() {
        val three = listOf(app("a", 1), app("b", 2), app("c", 3))
        val r = rules.copy(blockedPackages = setOf("a", "b", "c"))
        val s = status(ifaces = listOf("rmnet_data0", "rmnet_data1"), blocked = 3, rulesV4 = 6, rulesV6 = 6)
        assertEquals(ProtectionState.ACTIVE, state(r, s, three))
        assertEquals(ProtectionState.ERROR, state(r, s.copy(rulesV4 = 5), three))
    }

    @Test
    fun `drop mode is verified like reject`() {
        assertEquals(ProtectionState.ACTIVE, state(rules.copy(mode = BlockMode.DROP), status(mode = BlockMode.DROP)))
    }

    @Test
    fun `shared UID apps count once`() {
        val shared = listOf(app("a", 10000), app("b", 10000))
        val r = rules.copy(blockedPackages = setOf("a", "b"))
        val s = status(blocked = 1, rulesV4 = 1, rulesV6 = 1)
        assertEquals(ProtectionState.ACTIVE, state(r, s, shared))
    }

    @Test
    fun `blocked package no longer installed is not expected by the engine`() {
        val s = status(blocked = 0, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.ACTIVE, state(rules, s, emptyList()))
    }

    // --- mode coherence --------------------------------------------------------

    @Test
    fun `REJECT requested but DROP applied is ERROR`() {
        val s = status(mode = BlockMode.DROP)
        assertEquals(ProtectionState.ERROR, state(rules.copy(mode = BlockMode.REJECT), s))
        assertEquals(ProtectionIssue.MODE_MISMATCH, issue(rules.copy(mode = BlockMode.REJECT), s))
    }

    @Test
    fun `DROP requested but REJECT applied is ERROR`() {
        val s = status(mode = BlockMode.REJECT)
        assertEquals(ProtectionState.ERROR, state(rules.copy(mode = BlockMode.DROP), s))
        assertEquals(ProtectionIssue.MODE_MISMATCH, issue(rules.copy(mode = BlockMode.DROP), s))
    }

    // --- rule and UID verification --------------------------------------------

    @Test
    fun `incomplete IPv4 rule set is never ACTIVE`() {
        val s = status(rulesV4 = 0)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.RULES_INCOMPLETE, issue(rules, s))
    }

    @Test
    fun `incomplete IPv6 rule set is never ACTIVE`() {
        val s = status(rulesV6 = 0)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.RULES_INCOMPLETE, issue(rules, s))
    }

    @Test
    fun `wrong rule count is ERROR even with both jumps`() {
        val s = status(blocked = 1, rulesV4 = 5, rulesV6 = 1)
        assertEquals(ProtectionState.ERROR, state(rules, s))
    }

    @Test
    fun `missing IPv4 jump is ERROR`() {
        val s = status(jumpV4 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.JUMP_MISSING, issue(rules, s))
    }

    @Test
    fun `missing IPv6 jump is ERROR`() {
        val s = status(jumpV6 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.JUMP_MISSING, issue(rules, s))
    }

    @Test
    fun `wrong UID count after a refresh is ERROR`() {
        // The app blocks one package; the engine holds three UIDs (stale config).
        val s = status(blocked = 3, rulesV4 = 3, rulesV6 = 3)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.UID_MISMATCH, issue(rules, s))
    }

    @Test
    fun `blocked apps without any engine UID is ERROR`() {
        val s = status(blocked = 0, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.UID_MISMATCH, issue(rules, s))
    }

    @Test
    fun `nothing blocked with a clean kernel is ACTIVE`() {
        val empty = rules.copy(blockedPackages = emptySet())
        val s = status(blocked = 0, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.ACTIVE, state(empty, s))
    }

    @Test
    fun `stale rules while nothing is blocked is ERROR`() {
        val empty = rules.copy(blockedPackages = emptySet())
        val s = status(blocked = 0, rulesV4 = 2, rulesV6 = 2)
        assertEquals(ProtectionState.ERROR, state(empty, s))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, issue(empty, s))
    }

    // --- families --------------------------------------------------------------

    @Test
    fun `no firewall backend is ERROR`() {
        val s = status(iptables = false, ip6tables = false, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.NO_FIREWALL_BACKEND, issue(rules, s))
    }

    @Test
    fun `missing IPv4 backend is ERROR, never assumed safe`() {
        val s = status(iptables = false, rulesV4 = 0, jumpV4 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.IPV4_BACKEND_MISSING, issue(rules, s))
    }

    @Test
    fun `missing IPv6 backend is ERROR, never assumed safe`() {
        val s = status(ip6tables = false, rulesV6 = 0, jumpV6 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.IPV6_BACKEND_MISSING, issue(rules, s))
    }

    // --- pending ---------------------------------------------------------------

    @Test
    fun `no cellular interface is PENDING, never ACTIVE`() {
        val s = status(ifaces = emptyList(), blocked = 1, jumpV4 = false, jumpV6 = false, rulesV4 = 0, rulesV6 = 0)
        assertEquals(ProtectionState.PENDING, state(rules, s))
        assertEquals(ProtectionIssue.NO_CELLULAR_INTERFACE, issue(rules, s))
    }

    @Test
    fun `configuration the engine did not adopt is PENDING`() {
        val s = status(enabled = false)
        assertEquals(ProtectionState.PENDING, state(rules, s))
        assertEquals(ProtectionIssue.NOT_APPLIED, issue(rules, s))
    }

    // --- OFF is verified -------------------------------------------------------

    @Test
    fun `verified absence of protection is OFF`() {
        val off = rules.copy(enabled = false)
        val s = status(enabled = false, blocked = 0, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.OFF, state(off, s))
        assertEquals(null, issue(off, s))
    }

    @Test
    fun `engine still enabled while protection is disabled is ERROR`() {
        val off = rules.copy(enabled = false)
        val s = status(enabled = true, blocked = 0, rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.ERROR, state(off, s))
        assertEquals(ProtectionIssue.DISABLE_NOT_VERIFIED, issue(off, s))
    }

    @Test
    fun `residual rules after a disable request are ERROR`() {
        val off = rules.copy(enabled = false)
        val s = status(enabled = false, blocked = 2, rulesV4 = 2, rulesV6 = 2)
        assertEquals(ProtectionState.ERROR, state(off, s))
        assertEquals(ProtectionIssue.DISABLE_NOT_VERIFIED, issue(off, s))
    }

    @Test
    fun `unreachable engine while disabling is ERROR, not OFF`() {
        val off = rules.copy(enabled = false)
        val s = status(enabled = false, blocked = 0, reachable = false)
        assertEquals(ProtectionState.ERROR, state(off, s))
        assertEquals(ProtectionIssue.ENGINE_UNREACHABLE, issue(off, s))
    }

    // --- engine availability ---------------------------------------------------

    @Test
    fun `unreachable engine is ERROR`() {
        val s = status(reachable = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.ENGINE_UNREACHABLE, issue(rules, s))
    }

    @Test
    fun `missing module is ERROR when protection is requested`() {
        val s = status(module = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.MODULE_MISSING, issue(rules, s))
    }

    @Test
    fun `missing module with protection disabled is OFF`() {
        val off = rules.copy(enabled = false)
        assertEquals(ProtectionState.OFF, state(off, status(module = false)))
    }

    @Test
    fun `last apply failure is ERROR`() {
        assertEquals(ProtectionState.ERROR, state(rules, status(), failed = true))
        assertEquals(ProtectionIssue.APPLY_FAILED, issue(rules, status(), failed = true))
    }

    // --- daemon restart --------------------------------------------------------

    @Test
    fun `state is restored after a daemon restart`() {
        // The daemon re-applies the committed configuration on start: the engine
        // then reports the same UID count, the same rules and the same jumps.
        val after = status(daemon = true)
        assertEquals(ProtectionState.ACTIVE, state(rules, after))
    }

    @Test
    fun `daemon restart that lost the rules is ERROR`() {
        val after = status(rulesV4 = 0, rulesV6 = 0, jumpV4 = false, jumpV6 = false)
        assertEquals(ProtectionState.ERROR, state(rules, after))
    }
}

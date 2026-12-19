package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.engine.RuleVerifier
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.InstalledJump
import dev.cellguard.app.core.model.InstalledRule
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.data.engine.EngineCoordinator
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionStateTest {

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
    private val uids = listOf(10123)

    /**
     * A status that the kernel would report right after a correct apply: the
     * rules are built by the same helper the verifier uses, then tests perturb it.
     */
    private fun coherent(
        ifaces: List<String> = listOf("rmnet_data0"),
        uids: List<Int> = this.uids,
        mode: BlockMode = BlockMode.REJECT,
        withV4: Boolean = true,
        withV6: Boolean = true,
        enabled: Boolean = true,
    ): EngineStatus {
        val rules = buildList {
            if (withV4) addAll(RuleVerifier.expected(4, "CELLGUARD4_A", uids, ifaces, mode))
            if (withV6) addAll(RuleVerifier.expected(6, "CELLGUARD6_A", uids, ifaces, mode))
        }
        val jumps = buildList {
            if (withV4 && uids.isNotEmpty()) add(InstalledJump(4, "OUTPUT", "CELLGUARD4_A", position = 1))
            if (withV6 && uids.isNotEmpty()) add(InstalledJump(6, "OUTPUT", "CELLGUARD6_A", position = 1))
        }
        return EngineStatus(
            reachable = true,
            moduleInstalled = true,
            daemonRunning = true,
            enabled = enabled,
            mode = mode,
            cellInterfaces = ifaces,
            blockedUidCount = uids.size,
            iptables = withV4,
            ip6tables = withV6,
            jumpV4 = jumps.any { it.family == 4 },
            jumpV6 = jumps.any { it.family == 6 },
            rulesV4 = rules.count { it.family == 4 },
            rulesV6 = rules.count { it.family == 6 },
            rules = rules,
            jumps = jumps,
            rulesReadableV4 = withV4,
            rulesReadableV6 = withV6,
            proto = 2,
            complete = true,
            chains = buildList {
                if (withV4 && uids.isNotEmpty()) add("CELLGUARD4_A")
                if (withV6 && uids.isNotEmpty()) add("CELLGUARD6_A")
            },
        ).withFacts()
    }

    /**
     * Every status evaluated here is re-stated with the counters a real engine
     * would announce for the listing it carries: a test perturbs the kernel, not
     * the reply's arithmetic. A reply that lies about its own counters is tested
     * separately, against the evaluator directly.
     */
    private fun evaluate(
        rules: RuleSet = this.rules,
        status: EngineStatus = coherent(),
        apps: List<AppEntry> = this.apps,
        failed: Boolean = false,
    ) = ProtectionEvaluator.evaluate(rules, status.withFacts(), apps, failed)

    private fun state(rules: RuleSet = this.rules, status: EngineStatus = coherent(), apps: List<AppEntry> = this.apps, failed: Boolean = false) =
        evaluate(rules, status, apps, failed).state

    private fun issue(rules: RuleSet = this.rules, status: EngineStatus = coherent(), apps: List<AppEntry> = this.apps, failed: Boolean = false) =
        evaluate(rules, status, apps, failed).issue

    // --- startup ---------------------------------------------------------------

    @Test
    fun `the coordinator starts in CHECKING, never in OFF`() {
        assertEquals(ProtectionState.CHECKING, EngineCoordinator.INITIAL_STATE)
    }

    // --- coherent configuration ------------------------------------------------

    @Test
    fun `fully coherent configuration is ACTIVE`() {
        assertEquals(ProtectionState.ACTIVE, state())
        assertEquals(null, issue())
    }

    @Test
    fun `two interfaces and three UIDs need six rules per family`() {
        val three = listOf(app("a", 1), app("b", 2), app("c", 3))
        val r = rules.copy(blockedPackages = setOf("a", "b", "c"))
        val s = coherent(ifaces = listOf("rmnet_data0", "rmnet_data1"), uids = listOf(1, 2, 3))
        assertEquals(ProtectionState.ACTIVE, state(r, s, three))
    }

    @Test
    fun `drop mode is verified like reject`() {
        assertEquals(ProtectionState.ACTIVE, state(rules.copy(mode = BlockMode.DROP), coherent(mode = BlockMode.DROP)))
    }

    @Test
    fun `shared UID apps count once`() {
        val shared = listOf(app("a", 10000), app("b", 10000))
        val r = rules.copy(blockedPackages = setOf("a", "b"))
        assertEquals(ProtectionState.ACTIVE, state(r, coherent(uids = listOf(10000)), shared))
    }

    @Test
    fun `a rule kept for an uninstalled package is never silently accepted`() {
        // The kernel still holds the rule of a package that is gone: the expected
        // set no longer contains it, so the state is ERROR until the coordinator
        // reconciles the configuration.
        val s = coherent()
        // The app list is readable, but the blocked package is no longer in it.
        val installed = listOf(app("com.example.other", 10500))
        assertEquals(ProtectionState.ERROR, state(rules, s, installed))
        assertEquals(ProtectionIssue.UID_MISMATCH, issue(rules, s, installed))
    }

    // --- structural verification ----------------------------------------------

    @Test
    fun `one wrong rule is ERROR, not ACTIVE`() {
        val s = coherent()
        val broken = s.copy(
            rules = s.rules.map { if (it.uid == 10123) it.copy(iface = "wlan0") else it },
        )
        assertEquals(ProtectionState.ERROR, state(rules, broken))
        assertEquals(ProtectionIssue.RULES_MISMATCH, issue(rules, broken))
    }

    @Test
    fun `a missing rule is ERROR`() {
        val s = coherent()
        val broken = s.copy(rules = s.rules.drop(1), rulesV4 = s.rulesV4 - 1)
        assertEquals(ProtectionState.ERROR, state(rules, broken))
    }

    @Test
    fun `a reordered chain is ERROR`() {
        val s = coherent(ifaces = listOf("rmnet_data0", "rmnet_data1"))
        val broken = s.copy(rules = s.rules.reversed())
        assertEquals(ProtectionIssue.RULE_ORDER_MISMATCH, issue(rules, broken))
    }

    @Test
    fun `an unreadable listing is ERROR`() {
        val s = coherent().copy(rulesReadableV4 = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.RULES_UNREADABLE, issue(rules, s))
    }

    @Test
    fun `only IPv6 wrong is still ERROR`() {
        val s = coherent()
        val broken = s.copy(rules = s.rules.map { if (it.family == 6) it.copy(target = "ACCEPT", rejectWith = null) else it })
        assertEquals(ProtectionState.ERROR, state(rules, broken))
    }

    @Test
    fun `only IPv4 wrong is still ERROR`() {
        val s = coherent()
        val broken = s.copy(rules = s.rules.filterNot { it.family == 4 }, rulesV4 = 0)
        assertEquals(ProtectionState.ERROR, state(rules, broken))
    }

    @Test
    fun `an interface change without new rules is ERROR`() {
        val s = coherent().copy(cellInterfaces = listOf("rmnet_data0", "rmnet_data2"))
        assertEquals(ProtectionState.ERROR, state(rules, s))
    }

    @Test
    fun `a uid change after a refresh is ERROR`() {
        val s = coherent(uids = listOf(10123, 10999))
        assertEquals(ProtectionIssue.UID_MISMATCH, issue(rules, s))
    }

    // --- mode coherence --------------------------------------------------------

    @Test
    fun `REJECT requested but DROP applied is ERROR`() {
        val s = coherent(mode = BlockMode.DROP)
        assertEquals(ProtectionIssue.MODE_MISMATCH, issue(rules.copy(mode = BlockMode.REJECT), s))
    }

    @Test
    fun `DROP requested but REJECT applied is ERROR`() {
        val s = coherent(mode = BlockMode.REJECT)
        assertEquals(ProtectionIssue.MODE_MISMATCH, issue(rules.copy(mode = BlockMode.DROP), s))
    }

    // --- families --------------------------------------------------------------

    @Test
    fun `no firewall backend is ERROR`() {
        val s = coherent(withV4 = false, withV6 = false).copy(rules = emptyList(), jumps = emptyList())
        assertEquals(ProtectionIssue.IPV4_BACKEND_MISSING, issue(rules, s))
    }

    @Test
    fun `missing IPv4 backend is ERROR, never assumed safe`() {
        val s = coherent(withV4 = false).copy(rules = coherent(withV4 = false).rules.filter { it.family == 6 })
        assertEquals(ProtectionIssue.IPV4_BACKEND_MISSING, issue(rules, s))
    }

    @Test
    fun `missing IPv6 backend is ERROR, never assumed safe`() {
        val s = coherent(withV6 = false)
        assertEquals(ProtectionIssue.IPV6_BACKEND_MISSING, issue(rules, s))
    }

    // --- pending ---------------------------------------------------------------

    @Test
    fun `no cellular interface is PENDING, never ACTIVE`() {
        val s = coherent(ifaces = emptyList())
        assertEquals(ProtectionState.PENDING, state(rules, s))
        assertEquals(ProtectionIssue.NO_CELLULAR_INTERFACE, issue(rules, s))
    }

    @Test
    fun `configuration the engine did not adopt is PENDING`() {
        assertEquals(ProtectionState.PENDING, state(rules, coherent().copy(enabled = false)))
        assertEquals(ProtectionIssue.NOT_APPLIED, issue(rules, coherent().copy(enabled = false)))
    }

    // --- OFF is verified -------------------------------------------------------

    @Test
    fun `verified absence of protection is OFF`() {
        val off = rules.copy(enabled = false)
        val s = coherent(uids = emptyList(), enabled = false)
        assertEquals(ProtectionState.OFF, state(off, s))
        assertEquals(null, issue(off, s))
    }

    @Test
    fun `an incomplete engine reply is never ACTIVE`() {
        val s = coherent().copy(complete = false)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.PROTOCOL_INCOMPLETE, issue(rules, s))
    }

    @Test
    fun `an outdated module is never ACTIVE`() {
        val s = coherent().copy(proto = 1)
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.MODULE_OUTDATED, issue(rules, s))
    }

    @Test
    fun `a jump that is not first is never ACTIVE`() {
        val s = coherent().copy(
            jumps = coherent().jumps.map { if (it.family == 4) it.copy(position = 2) else it },
        )
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.JUMP_NOT_FIRST, issue(rules, s))
    }

    @Test
    fun `an unconfirmed interface list is never ACTIVE`() {
        assertEquals(
            ProtectionIssue.INTERFACE_SYNC_FAILED,
            ProtectionEvaluator.evaluate(
                rules,
                coherent(),
                apps,
                lastApplyFailed = false,
                interfaceIssue = ProtectionIssue.INTERFACE_SYNC_FAILED,
            ).issue,
        )
    }

    @Test
    fun `a foreign CELLGUARD chain is never ACTIVE`() {
        val s = coherent().copy(chains = listOf("CELLGUARD4_A", "CELLGUARD6_A", "CELLGUARD4_C"))
        assertEquals(ProtectionState.ERROR, state(rules, s))
        assertEquals(ProtectionIssue.FOREIGN_CHAIN, issue(rules, s))
    }

    @Test
    fun `engine still enabled while protection is disabled is ERROR`() {
        val off = rules.copy(enabled = false)
        assertEquals(ProtectionIssue.DISABLE_NOT_VERIFIED, issue(off, coherent()))
    }

    @Test
    fun `residual rules after a disable request are ERROR`() {
        val off = rules.copy(enabled = false)
        val s = coherent().copy(enabled = false)
        assertEquals(ProtectionIssue.DISABLE_NOT_VERIFIED, issue(off, s))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, issue(off, s.copy(blockedUidCount = 0)))
    }

    @Test
    fun `unreachable engine while disabling is ERROR, not OFF`() {
        val off = rules.copy(enabled = false)
        val s = coherent(uids = emptyList()).copy(reachable = false)
        assertEquals(ProtectionIssue.ENGINE_UNREACHABLE, issue(off, s))
    }

    // --- engine availability ---------------------------------------------------

    @Test
    fun `unreachable engine is ERROR`() {
        assertEquals(ProtectionIssue.ENGINE_UNREACHABLE, issue(rules, coherent().copy(reachable = false)))
    }

    @Test
    fun `missing module is ERROR when protection is requested`() {
        assertEquals(ProtectionIssue.MODULE_MISSING, issue(rules, coherent().copy(moduleInstalled = false)))
    }

    @Test
    fun `the module-absent reply names the module, not an outdated protocol`() {
        // `cellguardctl` answers `module=0` + `ERROR=module_missing` when the
        // module is gone; that reply carries no proto at all. Reading the
        // absence of proto as "module too old" hides the actionable cause.
        val absent = EngineStatus(reachable = true, moduleInstalled = false, proto = 0)
        assertEquals(ProtectionState.ERROR, state(rules, absent))
        assertEquals(ProtectionIssue.MODULE_MISSING, issue(rules, absent))
        assertEquals(ProtectionIssue.MODULE_MISSING, issue(rules.copy(enabled = false), absent))
    }

    @Test
    fun `an empty package list cannot prove an enabled configuration`() {
        // Android always reports system applications: an empty list means the
        // package query failed, not that nothing is installed.
        assertEquals(ProtectionState.ERROR, state(rules, coherent(), apps = emptyList()))
        assertEquals(ProtectionIssue.APPS_UNREADABLE, issue(rules, coherent(), apps = emptyList()))
    }

    @Test
    fun `an empty package list does not prevent a proven OFF`() {
        // The blocked list is kept while protection is disabled, but it is not
        // enforced: the kernel proof does not need the package list.
        val off = rules.copy(enabled = false)
        val clean = coherent(uids = emptyList(), enabled = false)
        assertEquals(ProtectionState.OFF, state(off, clean, apps = emptyList()))
    }

    @Test
    fun `missing module with protection disabled is not OFF without a clean kernel`() {
        // 1.0.6 answered OFF as soon as the module was absent, without looking at
        // the kernel: chains left by the module were hidden behind "module absent".
        val off = rules.copy(enabled = false)
        val status = coherent().copy(moduleInstalled = false)
        assertEquals(ProtectionState.ERROR, state(off, status))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, issue(off, status))
    }

    @Test
    fun `last apply failure is ERROR`() {
        assertEquals(ProtectionIssue.APPLY_FAILED, issue(rules, coherent(), failed = true))
    }

    // --- daemon restart --------------------------------------------------------

    @Test
    fun `state is restored after a daemon restart`() {
        // The daemon re-applies the committed configuration on start: the kernel
        // then reports the same rules, in the same order.
        assertEquals(ProtectionState.ACTIVE, state(rules, coherent()))
    }

    @Test
    fun `daemon restart that lost the rules is ERROR`() {
        val after = coherent().copy(rules = emptyList(), jumps = emptyList(), rulesV4 = 0, rulesV6 = 0)
        assertEquals(ProtectionState.ERROR, state(rules, after))
    }

    @Test
    fun `daemon restart that restored stale rules is ERROR`() {
        val s = coherent(uids = listOf(10123, 10999))
        assertEquals(ProtectionState.ERROR, state(rules, s))
    }

    @Test
    fun `expected uids come from installed apps only`() {
        assertEquals(listOf(10123), ProtectionEvaluator.expectedUids(rules, apps))
        assertEquals(emptyList<Int>(), ProtectionEvaluator.expectedUids(rules, emptyList()))
        assertEquals(emptyList<Int>(), ProtectionEvaluator.expectedUids(rules.copy(enabled = false), apps))
    }

    // --- interface list of the engine -----------------------------------------

    @Test
    fun `an invalid engine interface list forbids ACTIVE`() {
        val status = coherent().copy(interfacesSource = "invalid")
        assertEquals(ProtectionState.ERROR, state(rules, status))
        assertEquals(ProtectionIssue.INTERFACE_SOURCE_INVALID, issue(rules, status))
    }

    @Test
    fun `a sysfs or app interface list is accepted`() {
        assertEquals(ProtectionState.ACTIVE, state(rules, coherent().copy(interfacesSource = "sysfs")))
        assertEquals(ProtectionState.ACTIVE, state(rules, coherent().copy(interfacesSource = "app")))
    }

    // --- module absent ---------------------------------------------------------

    @Test
    fun `a missing module alone never proves OFF`() {
        // The module is gone, so no backend answers: the proof stops at the first
        // family that cannot be inspected, and names that family.
        val status = EngineStatus(reachable = true, moduleInstalled = false, proto = 2, complete = true)
            .withFacts()
        assertEquals(ProtectionState.ERROR, state(rules.copy(enabled = false), status))
        assertEquals(ProtectionIssue.IPV4_BACKEND_MISSING, issue(rules.copy(enabled = false), status))
    }

    @Test
    fun `a missing module with residual rules is ERROR, not OFF`() {
        val status = coherent().copy(moduleInstalled = false)
        assertEquals(ProtectionState.ERROR, state(rules.copy(enabled = false), status))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, issue(rules.copy(enabled = false), status))
    }

    @Test
    fun `a missing module with unreadable families is ERROR, not OFF`() {
        val status = EngineStatus(
            reachable = true,
            moduleInstalled = false,
            iptables = true,
            ip6tables = true,
            rulesReadableV4 = true,
            rulesReadableV6 = false,
            proto = 2,
            complete = true,
        ).withFacts()
        assertEquals(ProtectionState.ERROR, state(rules.copy(enabled = false), status))
        assertEquals(ProtectionIssue.RULES_UNREADABLE, issue(rules.copy(enabled = false), status))
    }

    @Test
    fun `a missing module with a readable clean kernel is OFF`() {
        // The module was uninstalled but its engine binary still answers: both
        // families are readable and hold nothing CELLGUARD.
        val status = EngineStatus(
            reachable = true,
            moduleInstalled = false,
            iptables = true,
            ip6tables = true,
            rulesReadableV4 = true,
            rulesReadableV6 = true,
            proto = 2,
            complete = true,
        ).withFacts()
        assertEquals(ProtectionState.OFF, state(rules.copy(enabled = false), status))
    }

    @Test
    fun `residual rules never become OFF through a missing module`() {
        val status = EngineStatus(
            reachable = true,
            moduleInstalled = false,
            iptables = true,
            ip6tables = true,
            rulesReadableV4 = true,
            rulesReadableV6 = true,
            proto = 2,
            complete = true,
            chains = listOf("CELLGUARD4_A"),
        ).withFacts()
        assertEquals(ProtectionState.ERROR, state(rules.copy(enabled = false), status))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, issue(rules.copy(enabled = false), status))
    }

    // --- protocol values -------------------------------------------------------

    @Test
    fun `an invalid protocol value forbids every claim`() {
        val status = coherent().copy(invalidKeys = listOf("rules_v4"))
        assertEquals(ProtectionState.ERROR, state(rules, status))
        assertEquals(ProtectionIssue.PROTOCOL_VALUE_INVALID, issue(rules, status))
        // Even a disabled configuration cannot be proven OFF.
        assertEquals(ProtectionState.ERROR, state(rules.copy(enabled = false), status))
    }

    @Test
    fun `installed rule model keeps every field`() {
        val rule = InstalledRule(4, "CELLGUARD4_A", 10123, "rmnet_data0", "REJECT", "icmp-port-unreachable")
        assertEquals(rule, rule.copy())
        assertEquals("icmp-port-unreachable", rule.normalizedRejectWith)
        assertEquals(null, rule.copy(rejectWith = "-").normalizedRejectWith)
    }

    // --- D27: the OFF proof when the module is absent --------------------------

    /**
     * The kernel state a module leaves behind once it is gone: nothing CELLGUARD,
     * both families readable. Only this shape may prove OFF.
     */
    private fun cleanKernel() = EngineStatus(
        reachable = true,
        moduleInstalled = false,
        iptables = true,
        ip6tables = true,
        rulesReadableV4 = true,
        rulesReadableV6 = true,
        proto = 2,
        complete = true,
        interfacesSource = "app",
    ).withFacts()

    private fun offState(status: EngineStatus) = state(rules.copy(enabled = false), status)

    private fun offIssue(status: EngineStatus) = issue(rules.copy(enabled = false), status)

    @Test
    fun `module absent plus a foreign IPv4 jump is ERROR, not OFF`() {
        // A second path into a CELLGUARD chain is not "nothing left behind".
        val status = cleanKernel().copy(
            foreignJumps = listOf(InstalledJump(4, "FORWARD", "CELLGUARD4_A", position = 2)),
        )
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.FOREIGN_JUMP, offIssue(status))
    }

    @Test
    fun `module absent plus a foreign IPv6 jump is ERROR, not OFF`() {
        val status = cleanKernel().copy(
            foreignJumps = listOf(InstalledJump(6, "FORWARD", "CELLGUARD6_B", position = 3)),
        )
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.FOREIGN_JUMP, offIssue(status))
    }

    @Test
    fun `module absent plus an unparsed IPv4 rule is ERROR, not OFF`() {
        // A rule nobody could read might be a CELLGUARD rule: it proves nothing.
        val status = cleanKernel().copy(unparsedRules = listOf("4|CELLGUARD4_A|-A CELLGUARD4_A -j ACCEPT"))
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.RULES_UNREADABLE, offIssue(status))
    }

    @Test
    fun `module absent plus an unparsed IPv6 rule is ERROR, not OFF`() {
        val status = cleanKernel().copy(unparsedRules = listOf("6|CELLGUARD6_A|-A CELLGUARD6_A -m owner --uid-owner 10123"))
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.RULES_UNREADABLE, offIssue(status))
    }

    @Test
    fun `module absent plus a residual CELLGUARD chain is ERROR, not OFF`() {
        val status = cleanKernel().copy(chains = listOf("CELLGUARD6_A"))
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, offIssue(status))
    }

    @Test
    fun `module absent plus a residual CELLGUARD jump is ERROR, not OFF`() {
        val status = cleanKernel().copy(
            jumps = listOf(InstalledJump(4, "OUTPUT", "CELLGUARD4_A", position = 1)),
        )
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.RESIDUAL_RULES, offIssue(status))
    }

    @Test
    fun `module absent plus an unavailable IPv4 backend is ERROR, not OFF`() {
        val status = cleanKernel().copy(iptables = false, rulesReadableV4 = false)
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.IPV4_BACKEND_MISSING, offIssue(status))
    }

    @Test
    fun `module absent plus an unavailable IPv6 backend is ERROR, not OFF`() {
        val status = cleanKernel().copy(ip6tables = false, rulesReadableV6 = false)
        assertEquals(ProtectionState.ERROR, offState(status))
        assertEquals(ProtectionIssue.IPV6_BACKEND_MISSING, offIssue(status))
    }

    @Test
    fun `module absent plus an unreadable family is ERROR, not OFF`() {
        assertEquals(
            ProtectionIssue.RULES_UNREADABLE,
            offIssue(cleanKernel().copy(rulesReadableV4 = false)),
        )
        assertEquals(
            ProtectionIssue.RULES_UNREADABLE,
            offIssue(cleanKernel().copy(rulesReadableV6 = false)),
        )
    }

    @Test
    fun `module absent plus a contradictory configuration is ERROR, not OFF`() {
        assertEquals(
            ProtectionIssue.CONFIG_INVALID,
            offIssue(cleanKernel().copy(configError = "duplicate_enabled")),
        )
    }

    @Test
    fun `module absent plus an unstable snapshot is ERROR, not OFF`() {
        assertEquals(
            ProtectionIssue.SNAPSHOT_UNSTABLE,
            offIssue(cleanKernel().copy(racySnapshot = true)),
        )
    }

    @Test
    fun `module absent with two readable clean families is OFF`() {
        assertEquals(ProtectionState.OFF, offState(cleanKernel()))
    }
}

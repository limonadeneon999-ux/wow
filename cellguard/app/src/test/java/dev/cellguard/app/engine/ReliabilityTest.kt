package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.EngineDumpParser
import dev.cellguard.app.core.engine.EngineStatusParser
import dev.cellguard.app.core.engine.ProtectionEvaluator
import dev.cellguard.app.core.engine.RuleVerifier
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.data.root.RootShell
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Non-regression coverage for the 1.0.9 reliability pass (D29 to D38).
 *
 * Each case is a reply or a situation that the previous release turned into a
 * claim it could not support: a partial listing read as complete, a timestamp
 * read as "never applied", a daemon counted from a recycled PID, a cancelled
 * command left running, an adoption written from a dump that does not match.
 */
class ReliabilityTest {

    private val apps = listOf(
        AppEntry(
            packageName = "com.youtube",
            label = "YouTube",
            uid = 10123,
            isSystem = false,
            isEnabled = true,
            hasLauncher = true,
            versionName = "1.0",
            targetSdk = 37,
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

    // --- D30: last_apply -------------------------------------------------------

    @Test
    fun `an empty last_apply means nothing was applied yet`() {
        val status = EngineStatusParser.parse(statusText("last_apply="))
        assertNull(status.lastApplyAt)
        assertTrue(status.invalidKeys.isEmpty())
        assertTrue(status.complete)
    }

    @Test
    fun `a non numeric last_apply is invalid, never a missing timestamp`() {
        for (value in listOf("abc", "-1", "0", "12x")) {
            val status = EngineStatusParser.parse(statusText("last_apply=$value"))
            assertTrue(
                "last_apply=$value must be reported as invalid",
                "last_apply" in status.invalidKeys,
            )
            assertNull(status.lastApplyAt)
        }
    }

    @Test
    fun `a reply without last_apply is not complete`() {
        val raw = statusText().lineSequence().filterNot { it.startsWith("last_apply=") }.joinToString("\n")
        val status = EngineStatusParser.parse(raw)
        assertFalse(status.complete)
        assertTrue("last_apply" in status.missingKeys)
    }

    // --- D29 / D31: a partial listing proves nothing ---------------------------

    @Test
    fun `a partial reply is never active even when its listing looks perfect`() {
        val result = evaluate(statusText(end = "END=partial"))
        assertEquals(ProtectionState.ERROR, result.state)
        assertNotNull(result.issue)
    }

    @Test
    fun `a partial reply names the family it could not read`() {
        val raw = statusText(
            "rules_dump_4=0",
            "rules_v4=0",
            end = "END=partial",
            records = listOf(
                "R|6|CELLGUARD6_A|10123|rmnet_data0|REJECT|icmp6-port-unreachable",
                "J|6|OUTPUT|CELLGUARD6_A|1|jump|0",
                "C|6|CELLGUARD6_A",
            ),
        )
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        // The IPv4 backend answers; it is the listing that could not be read.
        assertEquals(ProtectionIssue.RULES_UNREADABLE, result.issue)
    }

    @Test
    fun `an announced rule count above the listing is a counter mismatch`() {
        val result = evaluate(statusText("rules_v4=2"))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.COUNTER_MISMATCH, result.issue)
    }

    @Test
    fun `an announced chain count above the listing is a counter mismatch`() {
        val result = evaluate(statusText("chains_v4=2"))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.COUNTER_MISMATCH, result.issue)
    }

    @Test
    fun `a marker that counts more records than the listing is a counter mismatch`() {
        val result = evaluate(statusText().replace("E|4|3", "E|4|9"))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.COUNTER_MISMATCH, result.issue)
    }

    @Test
    fun `a listing without its marker is unreadable`() {
        val result = evaluate(statusText(markers = false))
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.RULES_UNREADABLE, result.issue)
    }

    @Test
    fun `a record after its family marker is refused`() {
        // The family block was closed, then a record appeared: the listing was
        // reassembled and cannot be trusted.
        val raw = statusText().replace(
            "E|4|3",
            "E|4|3\nR|4|CELLGUARD4_A|10999|rmnet_data0|REJECT|icmp-port-unreachable",
        )
        val status = EngineStatusParser.parse(raw)
        assertTrue(status.unparsedRules.any { it.startsWith("4|") })
        val result = evaluate(raw)
        assertEquals(ProtectionState.ERROR, result.state)
        assertEquals(ProtectionIssue.RULES_UNREADABLE, result.issue)
    }

    @Test
    fun `a duplicated marker is refused`() {
        val raw = statusText().replace("E|4|3", "E|4|3\nE|4|3")
        val status = EngineStatusParser.parse(raw)
        assertTrue(status.unparsedRules.any { it.startsWith("?|") })
        assertEquals(ProtectionState.ERROR, evaluate(raw).state)
    }

    @Test
    fun `an unknown line is never dropped`() {
        // A line the parser does not know may be the rule that changes the verdict.
        val raw = statusText().replace("E|6|3", "-A OUTPUT -j EVIL\nE|6|3")
        val status = EngineStatusParser.parse(raw)
        assertTrue(status.unparsedRules.any { it.startsWith("?|") })
        assertEquals(ProtectionIssue.RULES_UNREADABLE, evaluate(raw).issue)
    }

    // --- D34 / D38: no daemon, no ACTIVE --------------------------------------

    @Test
    fun `correct rules without a running daemon are never active`() {
        val result = evaluate(statusText("daemon=0"))
        assertEquals(ProtectionState.PENDING, result.state)
        assertEquals(ProtectionIssue.DAEMON_STOPPED, result.issue)
    }

    @Test
    fun `a daemon value that is not a flag is invalid`() {
        val status = EngineStatusParser.parse(statusText("daemon=yes"))
        assertTrue("daemon" in status.invalidKeys)
        assertFalse(status.daemonRunning)
    }

    // --- D33: a cancelled command is a stopped command ------------------------

    private fun shell(timeoutMs: Long = 5_000) =
        RootShell(timeoutMs = timeoutMs, binary = RootViewShell.binary(), arguments = listOf("-c"))

    private fun alive(pid: Long): Boolean {
        val stat = File("/proc/$pid/stat")
        if (!stat.exists()) return false
        return stat.readText().substringAfter(") ").substringBefore(' ') != "Z"
    }

    @Test
    fun `cancelling a command kills the process`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-pid", ".txt")
            try {
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    shell().exec("echo \$\$ > ${marker.path}; sleep 60")
                }
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (marker.readText().isBlank() && System.nanoTime() < deadline) Thread.sleep(20)
                val pid = marker.readText().trim().toLong()
                assertTrue("the child must be running", alive(pid))
                job.cancel()
                withTimeoutOrNull(5_000) { job.join() }
                assertFalse("the cancelled command must not keep running", alive(pid))
            } finally {
                marker.delete()
            }
        }
    }


    @Test
    fun `a cancelled command takes its grandchildren with it`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-gc", ".txt")
            try {
                // The shell exits its foreground loop only when cancelled; the
                // background sleep is the grandchild that used to survive.
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    shell().exec("sleep 37.31 & echo \$! > ${marker.path}; sleep 60")
                }
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (marker.readText().isBlank() && System.nanoTime() < deadline) Thread.sleep(20)
                val grandchild = marker.readText().trim().toLong()
                assertTrue("the grandchild must be running", alive(grandchild))
                job.cancel()
                withTimeoutOrNull(10_000) { job.join() }
                assertFalse("no descendant may outlive a cancelled command", alive(grandchild))
            } finally {
                marker.delete()
            }
        }
    }

    @Test
    fun `a timed-out command takes its grandchildren with it`() {
        runBlocking {
            // A host under load can starve the six-second cleanup budget and
            // leave the sweep without an answer. UNKNOWN is then the engine
            // refusing to claim what it could not prove — not a survivor — so an
            // answerless round is repeated once. The guarantee under test is that
            // the sweep *can* prove it, and nothing that outlived the command is
            // ever excused: the survivor check runs on every round.
            var last: RootShell.Descendants? = null
            var proven = false
            var round = 0
            while (round < 2 && !proven) {
                val marker = File.createTempFile("cellguard-gc2", ".txt")
                try {
                    val result = shell(timeoutMs = 400)
                        .exec("sleep 37.32 & echo \$! > ${marker.path}; sleep 60")
                    assertTrue(result.timedOut)
                    val grandchild = marker.readText().trim().toLong()
                    assertFalse("no descendant may outlive a timed-out command", alive(grandchild))
                    last = result.descendants
                    proven = result.descendantsGone
                } finally {
                    marker.delete()
                }
                round++
            }
            assertTrue("the cleanup must be proven: $last", proven)
        }
    }

    @Test
    fun `a clean exit keeps the background process the command started`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-bg", ".txt")
            val pid = try {
                // `cellguardctl daemon start` starts a process on purpose: a
                // successful command must not have its work undone. The process is
                // not a descendant that disappeared, so the verdict says what it is.
                // The caller says so *before* the command runs — since 1.0.14 a
                // clean exit alone no longer excuses a survivor.
                val result = shell().exec("sleep 37.33 & echo \$! > ${marker.path}", keepBackground = true)
                assertTrue(result.ok)
                assertEquals(RootShell.Descendants.INTENTIONAL_BACKGROUND, result.descendants)
                assertTrue(result.cleanupProven)
                marker.readText().trim().toLong()
            } finally {
                marker.delete()
            }
            assertTrue("a deliberate background process survives", alive(pid))
            ProcessBuilder("/bin/sh", "-c", "kill -9 $pid").start().waitFor()
        }
    }

    @Test
    fun `a grandchild holding the output pipe does not block the reply`() {
        runBlocking {
            val started = System.nanoTime()
            val result = shell(timeoutMs = 3_000).exec("echo done; sleep 30 &")
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            assertEquals(0, result.exitCode)
            assertTrue(result.output.contains("done"))
            assertTrue("the reply took ${elapsedMs}ms", elapsedMs < 3_000)
        }
    }

    @Test
    fun `a command that never ends is reported as a timeout, not as success`() {
        runBlocking {
            val result = shell(timeoutMs = 300).exec("sleep 30")
            assertTrue(result.timedOut)
            assertFalse(result.ok)
            assertEquals(-1, result.exitCode)
        }
    }

    // --- D59: a cancelled command owns everything it started -------------------

    @Test
    fun `a grandchild cannot write after the cancelled command returned`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-late", ".txt")
            val pidFile = File.createTempFile("cellguard-late-pid", ".txt")
            marker.delete()
            try {
                // The grandchild writes 600 ms after it starts, long after the
                // cancellation has returned. If it is still alive, the marker
                // appears: a cancelled command must leave nothing behind.
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    shell().exec("(sleep 0.6; echo late > ${marker.path}) & echo \$! > ${pidFile.path}; sleep 60")
                }
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (pidFile.readText().isBlank() && System.nanoTime() < deadline) Thread.sleep(20)
                val grandchild = pidFile.readText().trim().toLong()
                job.cancel()
                val finished = withTimeoutOrNull(10_000) { job.join() }
                assertNotNull("the cancellation must return", finished)
                assertFalse("the grandchild must be gone", alive(grandchild))
                Thread.sleep(900)
                assertFalse("no write may happen after the cancellation", marker.exists())
            } finally {
                marker.delete()
                pidFile.delete()
            }
        }
    }

    @Test
    fun `a detached grandchild is still found and stopped`() {
        runBlocking {
            val pidFile = File.createTempFile("cellguard-setsid", ".txt")
            try {
                // setsid puts the grandchild in its own session: killing the
                // process group is not enough, the marker is what finds it.
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    shell().exec("setsid sleep 38.4 & echo \$! > ${pidFile.path}; sleep 60")
                }
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (pidFile.readText().isBlank() && System.nanoTime() < deadline) Thread.sleep(20)
                val grandchild = pidFile.readText().trim().toLong()
                assertTrue("the detached grandchild must be running", alive(grandchild))
                job.cancel()
                withTimeoutOrNull(10_000) { job.join() }
                assertFalse("a detached descendant must not survive", alive(grandchild))
            } finally {
                pidFile.delete()
            }
        }
    }

    @Test
    fun `a cleanup that cannot finish is reported, never assumed`() {
        runBlocking {
            val hanging = File.createTempFile("cellguard-hang", ".sh")
            hanging.writeText("#!/bin/sh\nsleep 60\n")
            hanging.setExecutable(true)
            try {
                // The probe used to prove the cleanup hangs: the old reader waited
                // for its output without a bound, so the call blocked for a minute.
                val started = System.nanoTime()
                val result = RootShell(
                    timeoutMs = 300,
                    binary = hanging.absolutePath,
                    arguments = listOf("-c"),
                ).exec("true")
                val elapsedMs = (System.nanoTime() - started) / 1_000_000
                assertEquals(RootShell.Descendants.NOT_STOPPED, result.descendants)
                assertFalse(result.descendantsGone)
                assertTrue("the call took ${elapsedMs}ms", elapsedMs < 10_000)
            } finally {
                hanging.delete()
            }
        }
    }

    @Test
    fun `an unreadable process table is unknown, not stopped`() {
        runBlocking {
            val liar = File.createTempFile("cellguard-unknown", ".sh")
            // The command itself hangs (so the cleanup runs); the probe, which
            // carries the ALIVE= script, answers that /proc is unreadable.
            liar.writeText(
                "#!/bin/sh\n" +
                    "case \"\$2\" in *ALIVE=*) echo 'ALIVE=?'; exit 0 ;; esac\n" +
                    "sleep 60\n",
            )
            liar.setExecutable(true)
            try {
                // The probe answers that it could not read /proc: that is not an
                // empty process table, and it must not be reported as stopped.
                val result = RootShell(
                    timeoutMs = 300,
                    binary = liar.absolutePath,
                    arguments = listOf("-c"),
                ).exec("true")
                assertEquals(RootShell.Descendants.UNKNOWN, result.descendants)
                assertFalse(result.descendantsGone)
            } finally {
                liar.delete()
            }
        }
    }

    @Test
    fun `a huge reply is truncated and never reported as ok`() {
        runBlocking {
            val result = shell().exec("head -c 2000000 /dev/zero | tr '\\0' 'x'")
            assertTrue(result.truncated)
            assertFalse(result.ok)
        }
    }

    // --- D36: the dump is trusted as a whole ---------------------------------

    private val dump = """
        CELLGUARD DIAGNOSTIC DUMP
        time=1700000000
        version=1.0.9
        RESULT=ok
        --- config ---
        config_gen=gen-1
        CELLGUARD 1
        enabled=1
        mode=reject
        blocked=10123
        --- interfaces ---
        rmnet_data0
        --- links ---
        --- log ---
        RESULT=ok
    """.trimIndent()

    @Test
    fun `a complete dump yields the configuration`() {
        val config = EngineDumpParser.config(dump)
        assertNotNull(config)
        assertEquals(true, config!!.enabled)
        assertEquals(listOf(10123), config.uids)
    }

    @Test
    fun `a dump without enabled or mode is refused`() {
        assertNull(EngineDumpParser.config(dump.replace("enabled=1\n", "")))
        assertNull(EngineDumpParser.config(dump.replace("mode=reject\n", "")))
        assertNull(EngineDumpParser.config(dump.replace("CELLGUARD 1\n", "")))
    }

    @Test
    fun `a duplicated key in the dump is refused`() {
        assertNull(EngineDumpParser.config(dump.replace("enabled=1", "enabled=1\nenabled=0")))
        assertNull(EngineDumpParser.config(dump.replace("blocked=10123", "blocked=10123\nblocked=10123")))
    }

    @Test
    fun `a dump without its end marker is refused`() {
        assertNull(EngineDumpParser.config(dump.removeSuffix("RESULT=ok")))
    }

    @Test
    fun `a dump holding a system uid is refused`() {
        assertNull(EngineDumpParser.config(dump.replace("blocked=10123", "blocked=1000")))
    }

    @Test
    fun `a foreign line inside the dump is refused`() {
        assertNull(EngineDumpParser.config(dump.replace("blocked=10123", "blocked=10123\nallow=1")))
    }

    @Test
    fun `an unknown mode in the dump is refused`() {
        assertNull(EngineDumpParser.config(dump.replace("mode=reject", "mode=maybe")))
    }

    @Test
    fun `the empty uid list is a real answer`() {
        val config = EngineDumpParser.config(dump.replace("blocked=10123\n", ""))
        assertNotNull(config)
        assertTrue(config!!.uids.isEmpty())
    }

    // --- D31: the evaluator and the verifier read the same facts --------------

    @Test
    fun `a coherent reply is active and every family verifies`() {
        val status = EngineStatusParser.parse(statusText())
        assertEquals(ProtectionState.ACTIVE, evaluate(statusText()).state)
        assertTrue(RuleVerifier.checkFamily(4, status, listOf(10123), BlockMode.REJECT).ok)
    }
}

package dev.cellguard.app.engine

import dev.cellguard.app.data.root.RootShell
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 1.0.13 audit, C7: the identity of the process a command started is read
 * when it starts, and nothing is excused because the command's shell happened to
 * exit with a zero status.
 *
 * These are JVM tests against `/bin/sh`: they exercise the real sweep script and
 * the real process table of the host, not a model of them. They are not a
 * device test — `su`, Magisk and a phone are not involved.
 */
class RootShellCleanupTest {

    private fun shell(timeoutMs: Long = 8_000) =
        RootShell(timeoutMs = timeoutMs, binary = "/bin/sh", arguments = listOf("-c"))

    private val token = "cg" + "a1b2c3d4".repeat(4)

    private fun statOf(pid: Long): String? = runCatching {
        File("/proc/$pid/stat").readText()
    }.getOrNull()

    private fun stateOf(pid: Long): String? =
        statOf(pid)?.substringAfter(") ")?.substringBefore(' ')

    private fun alive(pid: Long): Boolean {
        val state = stateOf(pid) ?: return false
        return state != "Z" && state != "X" && state != "x"
    }

    private fun runScript(script: String): String {
        val process = ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start()
        process.outputStream.close()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(20, TimeUnit.SECONDS)
        return output
    }

    private fun verdict(vararg lines: String, finished: Boolean = true): RootShell.Descendants {
        val text = lines.joinToString("\n") + "\n"
        return shell().verdictOf(text, finished)
    }

    // --- the identity is the one read at launch -------------------------------

    @Test
    fun `the sweep is built with the identity read at launch`() {
        val script = shell().cleanupScript(token, 4242, "123456")
        assertTrue("the recorded start time must be the one carried", script.contains("start=123456\n"))
        assertTrue(script.contains("root=4242\n"))
        // The permissive form — compare only when a start time was recorded —
        // is exactly what let an empty identity pass.
        assertFalse(script.contains("[ -n \"\$start\" ] && [ \"\${2:-}\" != \"\$start\" ]"))
    }

    @Test
    fun `an identity that could not be read is never compared, and never a pass`() {
        for (start in listOf("", "abc", "-1", "12 34")) {
            val script = shell().cleanupScript(token, 4242, start)
            assertTrue("start=[$start] must be recorded as empty", script.contains("start=\n"))
            assertTrue(
                "start=[$start] must refuse to freeze the root",
                script.contains("    ident=?\n"),
            )
        }
    }

    @Test
    fun `a root that ended by itself is accounted for by the marker sweep`() {
        assertEquals(
            RootShell.Descendants.STOPPED,
            verdict("IDENTITY=gone", "FROZEN=0", "UNKNOWN=0", "ALIVE=0"),
        )
    }

    @Test
    fun `a number that now belongs to another process is never frozen`() {
        // The PID was reused: nothing is frozen, and the sweep's count is what
        // the verdict rests on.
        assertEquals(
            RootShell.Descendants.STOPPED,
            verdict("IDENTITY=0", "FROZEN=0", "UNKNOWN=0", "ALIVE=0"),
        )
        assertEquals(
            RootShell.Descendants.STILL_ALIVE,
            verdict("IDENTITY=0", "FROZEN=0", "UNKNOWN=0", "ALIVE=2"),
        )
    }

    @Test
    fun `an identity that was never read proves nothing`() {
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            verdict("IDENTITY=?", "FROZEN=0", "UNKNOWN=0", "ALIVE=0"),
        )
    }

    @Test
    fun `a root that could not be frozen proves nothing`() {
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            verdict("IDENTITY=1", "FROZEN=0", "UNKNOWN=0", "ALIVE=0"),
        )
        assertEquals(
            RootShell.Descendants.STOPPED,
            verdict("IDENTITY=1", "FROZEN=1", "UNKNOWN=0", "ALIVE=0"),
        )
    }

    @Test
    fun `an unreadable process table proves nothing`() {
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            verdict("IDENTITY=gone", "FROZEN=0", "UNKNOWN=1", "ALIVE=0"),
        )
    }

    @Test
    fun `a probe that did not finish is not a verdict`() {
        assertEquals(
            RootShell.Descendants.NOT_STOPPED,
            verdict("IDENTITY=gone", "FROZEN=0", "UNKNOWN=0", "ALIVE=0", finished = false),
        )
    }

    // --- the sweep itself, against the real process table ---------------------

    @Test
    fun `a foreign process whose number was reused is neither frozen nor killed`() {
        val foreign = ProcessBuilder("/bin/sh", "-c", "sleep 37.91").start()
        try {
            val pid = foreign.pid()
            assertTrue("the foreign process must be running", alive(pid))
            // A start time that is not its own: the PID is not the process this
            // command started, whatever the number says.
            val answer = runScript(shell().cleanupScript(token, pid, "1"))
            assertTrue("the answer must say the root is not ours: $answer", answer.contains("IDENTITY=0"))
            assertTrue("the foreign process must survive", alive(pid))
            assertNotEquals("the foreign process must not be frozen", "T", stateOf(pid))
            assertEquals(
                RootShell.Descendants.STOPPED,
                shell().verdictOf(answer, true),
            )
        } finally {
            foreign.destroyForcibly()
        }
    }

    @Test
    fun `a process carrying the marker is swept even when the root is gone`() {
        // The marker is what a child inherits from the command that started it.
        val probe = ProcessBuilder(
            "/bin/sh", "-c",
            "CELLGUARD_EXEC=$token sleep 37.93 & echo \$!",
        ).redirectErrorStream(true).start()
        probe.outputStream.close()
        val child = probe.inputStream.bufferedReader().readLine().trim().toLong()
        probe.waitFor(5, TimeUnit.SECONDS)
        try {
            assertTrue("the marked child must be running", alive(child))
            // A numeric start time for a PID that no longer exists: the root is
            // gone, so the marker sweep is the whole account.
            val answer = runScript(shell().cleanupScript(token, 999_999, "12345"))
            assertTrue("the root must be reported gone: $answer", answer.contains("IDENTITY=gone"))
            assertFalse("nothing may be left alive: $answer", alive(child))
            assertEquals(RootShell.Descendants.STOPPED, shell().verdictOf(answer, true))
        } finally {
            ProcessBuilder("/bin/sh", "-c", "kill -9 $child").start().waitFor()
        }
    }

    // --- what a clean exit is allowed to leave --------------------------------

    @Test
    fun `a clean exit without the opt-in sweeps what the command left`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-c7a", ".txt")
            val pid = try {
                val result = shell().exec("sleep 37.94 & echo \$! > ${marker.path}")
                assertEquals(0, result.exitCode)
                // The command ended by itself, but it was not allowed to keep
                // anything: the survivor is swept, and the verdict says so.
                assertEquals(RootShell.Descendants.STOPPED, result.descendants)
                assertTrue(result.cleanupProven)
                marker.readText().trim().toLong()
            } finally {
                marker.delete()
            }
            assertFalse("a survivor of an ordinary command must not outlive it", alive(pid))
        }
    }

    @Test
    fun `a failing command never keeps a background process, even with the opt-in`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-c7b", ".txt")
            val pid = try {
                val result = shell().exec("sleep 37.95 & echo \$! > ${marker.path}; exit 3", keepBackground = true)
                assertEquals(3, result.exitCode)
                assertNotEquals(
                    "a command that failed did not keep anything on purpose",
                    RootShell.Descendants.INTENTIONAL_BACKGROUND,
                    result.descendants,
                )
                assertTrue("the tree must be accounted for", result.cleanupProven)
                marker.readText().trim().toLong()
            } finally {
                marker.delete()
            }
            assertFalse("a failed command must not leave a process behind", alive(pid))
        }
    }

    @Test
    fun `the opt-in keeps the process the command started on purpose`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-c7c", ".txt")
            val pid = try {
                val result = shell().exec("sleep 37.96 & echo \$! > ${marker.path}", keepBackground = true)
                assertEquals(0, result.exitCode)
                assertEquals(RootShell.Descendants.INTENTIONAL_BACKGROUND, result.descendants)
                assertTrue(result.cleanupProven)
                marker.readText().trim().toLong()
            } finally {
                marker.delete()
            }
            assertTrue("the daemon must survive", alive(pid))
            ProcessBuilder("/bin/sh", "-c", "kill -9 $pid").start().waitFor()
        }
    }

    @Test
    fun `a cancelled command keeps nothing even when it was allowed to`() {
        runBlocking {
            val marker = File.createTempFile("cellguard-c7d", ".txt")
            val pid = try {
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    shell().exec("sleep 37.97 & echo \$! > ${marker.path}; sleep 60", keepBackground = true)
                }
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (marker.readText().isBlank() && System.nanoTime() < deadline) Thread.sleep(20)
                val child = marker.readText().trim().toLong()
                assertTrue("the child must be running", alive(child))
                job.cancel()
                withTimeoutOrNull(10_000) { job.join() }
                child
            } finally {
                marker.delete()
            }
            assertFalse("a cancelled command owns its whole tree", alive(pid))
        }
    }

    @Test
    fun `an ordinary command is still accounted for`() {
        runBlocking {
            val result = shell().exec("echo hello")
            assertEquals(0, result.exitCode)
            assertTrue(result.output.contains("hello"))
            assertEquals(RootShell.Descendants.STOPPED, result.descendants)
            assertTrue(result.cleanupProven)
        }
    }
}

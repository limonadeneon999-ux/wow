package dev.cellguard.app.engine

import dev.cellguard.app.data.root.RootShell
import java.io.File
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
 * C7: how a command reaches the engine when the su binary is Magisk's.
 *
 * Magisk 31.0 (`native/src/core/su/su.cpp`, the `-c` branch) does not exec a
 * command with arguments: it joins every argument after `-c` into a single
 * command string and runs that through a shell. A script followed by positional
 * arguments therefore runs with `$1` empty — the script executes, finds no PID,
 * sweeps nothing, and answers "0 alive", which is a false proof that the tree is
 * gone.
 *
 * The su binary below reproduces that argument handling exactly; it is a
 * compatibility test of the protocol, not a test on a device with Magisk.
 */
class MagiskSuInvocationTest {

    /** A su that behaves like Magisk 31.0: the arguments after -c are joined. */
    private fun magiskSu(): File {
        val file = File.createTempFile("cellguard-magisk-su", ".sh")
        file.writeText(
            "#!/bin/sh\n" +
                "cmd=\"\"\n" +
                "seen=0\n" +
                "for a in \"\$@\"; do\n" +
                "    if [ \"\$seen\" = 1 ]; then cmd=\"\$cmd \$a\"; continue; fi\n" +
                "    [ \"\$a\" = \"-c\" ] && seen=1\n" +
                "done\n" +
                "exec /bin/sh -c \"\$cmd\"\n",
        )
        file.setExecutable(true)
        return file
    }

    private fun alive(pid: Long): Boolean {
        val stat = File("/proc/$pid/stat")
        if (!stat.exists()) return false
        return stat.readText().substringAfter(") ").substringBefore(' ') != "Z"
    }

    private fun run(su: File, vararg argv: String): String {
        val process = ProcessBuilder(listOf(su.absolutePath) + argv).redirectErrorStream(true).start()
        process.outputStream.close()
        val text = process.inputStream.bufferedReader().readText()
        process.waitFor()
        return text
    }

    @Test
    fun `magisk su joins everything after -c into one command string`() {
        val su = magiskSu()
        try {
            // The shape the 1.0.12 cleanup used: script first, then arguments.
            val script = "printf 'ARG=%s\\n' \"\${1:-none}\""
            val text = run(su, "-c", script, "cellguard-cleanup", "12345")
            assertTrue("a positional argument does not survive su -c: $text", text.contains("ARG=none"))
        } finally {
            su.delete()
        }
    }

    @Test
    fun `the command handed to su is a single argument after -c`() {
        val shell = RootShell(binary = "su", arguments = listOf("-c"))
        val argv = shell.commandLine("echo hi")
        assertEquals(listOf("su", "-c", "echo hi"), argv)
        assertEquals(3, argv.size)
    }

    @Test
    fun `the cleanup script receives its PID inside the command string`() {
        runBlocking {
            val su = magiskSu()
            val marker = File.createTempFile("cellguard-su-pid", ".txt")
            try {
                // `env -i` clears the environment, so the marker is not inherited
                // and the sweep can only find this process through the tree that
                // starts at the PID the script was given. With the PID passed as a
                // positional argument, Magisk's su would drop it, the tree would be
                // empty, and this process would survive the cancellation.
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    RootShell(timeoutMs = 5_000, binary = su.absolutePath, arguments = listOf("-c"))
                        .exec("env -i sleep 47.91 & echo \$! > ${marker.path}; sleep 60")
                }
                val deadline = System.nanoTime() + 5_000_000_000L
                while (marker.readText().isBlank() && System.nanoTime() < deadline) Thread.sleep(20)
                val child = marker.readText().trim().toLong()
                assertTrue("the child must be running", alive(child))
                job.cancel()
                withTimeoutOrNull(20_000) { job.join() }
                assertFalse("the child of the tree must not survive", alive(child))
            } finally {
                marker.delete()
                su.delete()
            }
        }
    }

    @Test
    fun `every execution carries a different unpredictable token`() {
        runBlocking {
            val shell = RootShell(timeoutMs = 5_000, binary = "/bin/sh", arguments = listOf("-c"))
            val first = shell.exec("echo \$CELLGUARD_EXEC").output.trim()
            val second = shell.exec("echo \$CELLGUARD_EXEC").output.trim()
            assertTrue("token shape: $first", Regex("^cg[0-9a-f]{32}$").matches(first))
            assertTrue("token shape: $second", Regex("^cg[0-9a-f]{32}$").matches(second))
            assertNotEquals(first, second)
        }
    }

    @Test
    fun `a clean exit keeps the daemon and says so`() {
        runBlocking {
            val shell = RootShell(timeoutMs = 5_000, binary = "/bin/sh", arguments = listOf("-c"))
            val marker = File.createTempFile("cellguard-daemon", ".txt")
            val pid = try {
                // The caller vouches for the background process before the
                // command runs: a zero status alone no longer excuses it.
                val result = shell.exec("sleep 47.92 & echo \$! > ${marker.path}", keepBackground = true)
                assertTrue(result.ok)
                assertEquals(RootShell.Descendants.INTENTIONAL_BACKGROUND, result.descendants)
                // A live daemon is not a descendant that disappeared...
                assertFalse(result.descendantsGone)
                // ...but nothing is left unaccounted for.
                assertTrue(result.cleanupProven)
                marker.readText().trim().toLong()
            } finally {
                marker.delete()
            }
            assertTrue("the deliberate background process survives", alive(pid))
            ProcessBuilder("/bin/sh", "-c", "kill -9 $pid").start().waitFor()
        }
    }

    @Test
    fun `a probe that could not freeze the command proves nothing`() {
        val shell = RootShell()
        // ALIVE=0 is not a proof when the root could not be frozen: children may
        // have been forked after the tree was read.
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            shell.verdictOf("IDENTITY=1\nFROZEN=0\nUNKNOWN=0\nALIVE=0\n", true),
        )
    }

    @Test
    fun `a probe with a recycled PID proves nothing`() {
        val shell = RootShell()
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            shell.verdictOf("IDENTITY=0\nFROZEN=1\nUNKNOWN=0\nALIVE=0\n", true),
        )
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            shell.verdictOf("IDENTITY=?\nFROZEN=0\nUNKNOWN=1\nALIVE=?\n", true),
        )
    }

    @Test
    fun `a probe that could not read the whole table proves nothing`() {
        val shell = RootShell()
        assertEquals(
            RootShell.Descendants.UNKNOWN,
            shell.verdictOf("IDENTITY=1\nFROZEN=1\nUNKNOWN=1\nALIVE=0\n", true),
        )
    }

    @Test
    fun `a probe verdict is read strictly`() {
        val shell = RootShell()
        assertEquals(
            RootShell.Descendants.STOPPED,
            shell.verdictOf("IDENTITY=1\nFROZEN=1\nUNKNOWN=0\nALIVE=0\n", true),
        )
        assertEquals(
            RootShell.Descendants.STILL_ALIVE,
            shell.verdictOf("IDENTITY=1\nFROZEN=1\nUNKNOWN=0\nALIVE=3\n", true),
        )
        assertEquals(
            RootShell.Descendants.STILL_ALIVE,
            shell.verdictOf("ALIVE=1\nIDENTITY=1\nFROZEN=1\nUNKNOWN=0\n", true),
        )
        // A truncated answer, an answer without its keys, a probe that never
        // finished: none of them is a success.
        assertEquals(RootShell.Descendants.UNKNOWN, shell.verdictOf("ALIVE=0\n", true))
        assertEquals(RootShell.Descendants.UNKNOWN, shell.verdictOf("", true))
        assertEquals(RootShell.Descendants.NOT_STOPPED, shell.verdictOf("ALIVE=0\n", false))
    }

    @Test
    fun `a process that does not belong to the command is never killed`() {
        runBlocking {
            val foreign = ProcessBuilder("/bin/sh", "-c", "sleep 47.93").start()
            try {
                val job = launch(start = CoroutineStart.UNDISPATCHED) {
                    RootShell(timeoutMs = 5_000, binary = "/bin/sh", arguments = listOf("-c"))
                        .exec("sleep 60")
                }
                Thread.sleep(300)
                job.cancel()
                withTimeoutOrNull(20_000) { job.join() }
                assertTrue("a foreign process must survive", alive(foreign.pid()))
            } finally {
                foreign.destroyForcibly()
                foreign.waitFor()
            }
        }
    }
}

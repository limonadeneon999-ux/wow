package dev.cellguard.app.engine

import dev.cellguard.app.data.root.RootShell
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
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
        RootShell(timeoutMs = timeoutMs, binary = RootViewShell.binary(), arguments = listOf("-c"))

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

    private fun runScript(script: String, env: Map<String, String> = emptyMap()): String {
        val builder = ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true)
        builder.environment().putAll(env)
        // The sweep greps every environ. On a device it runs as root and reads
        // them all; the harness lends it that view instead of answering UNKNOWN
        // for every process of another user (see RootViewShell).
        if (!env.containsKey("PATH")) builder.environment()["PATH"] = RootViewShell.path()
        val process = builder.start()
        process.outputStream.close()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(20, TimeUnit.SECONDS)
        return output
    }

    /** A stat line: 20 fields after the command name, the last one being the start time. */
    private fun statLine(pid: Long, state: String, start: String, ppid: Long = 1): String {
        val fields = MutableList(20) { "0" }
        fields[0] = state
        fields[1] = ppid.toString()
        fields[19] = start
        return "$pid (f)a)ke) " + fields.joinToString(" ")
    }

    private fun fakeTree(rootPid: Long, rootState: String?, rootStart: String?): File {
        val tree = File.createTempFile("cg-proc", "").apply { delete(); mkdirs(); deleteOnExit() }
        File(tree, "self").mkdirs()
        File(tree, "self/stat").writeText(statLine(ProcessHandle.current().pid(), "S", "1"))
        if (rootState != null && rootStart != null) {
            File(tree, "$rootPid").mkdirs()
            File(tree, "$rootPid/stat").writeText(statLine(rootPid, rootState, rootStart))
            File(tree, "$rootPid/environ").writeText("PATH=/bin\u0000CELLGUARD_EXEC=$token\u0000")
        }
        return tree
    }

    private fun addProcess(tree: File, pid: Long, start: String, ppid: Long, marker: Boolean) {
        File(tree, "$pid").mkdirs()
        File(tree, "$pid/stat").writeText(statLine(pid, "S", start, ppid))
        File(tree, "$pid/environ").writeText(if (marker) "CELLGUARD_EXEC=$token\u0000" else "PATH=/bin\u0000")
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

    // --- the sweep reads a table it is pointed at, and signals nothing there ----

    @Test
    fun `a sweep pointed at a fake tree identifies the root and counts its tree`() {
        val tree = fakeTree(42, "S", "500")
        addProcess(tree, 43, "600", ppid = 42, marker = true)
        addProcess(tree, 44, "700", ppid = 43, marker = false)
        val out = runScript(shell().cleanupScript(token, 42, "500"), mapOf("CELLGUARD_PROC" to tree.path))
        assertTrue("the root must be identified: $out", out.contains("IDENTITY=1"))
        assertTrue("the table is readable: $out", out.contains("UNKNOWN=0"))
        // The root, its child and its grandchild, plus the marked process that is
        // already one of them: nothing is signalled on a tree that is not /proc,
        // so nothing is killed and the count is the honest answer.
        assertTrue("every process of the tree is counted: $out", out.contains("ALIVE=3"))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }

    @Test
    fun `a root that is gone is accounted for without an identity`() {
        val tree = fakeTree(42, null, null)
        addProcess(tree, 43, "600", ppid = 1, marker = true)
        val out = runScript(shell().cleanupScript(token, 42, "500"), mapOf("CELLGUARD_PROC" to tree.path))
        assertTrue("a missing root is gone, not unknown: $out", out.contains("IDENTITY=gone"))
        assertTrue("the marker is still counted: $out", out.contains("ALIVE=1"))
    }

    @Test
    fun `a root whose start time differs is another instance`() {
        val tree = fakeTree(42, "S", "999")
        val out = runScript(shell().cleanupScript(token, 42, "500"), mapOf("CELLGUARD_PROC" to tree.path))
        assertTrue("a recycled PID is never ours: $out", out.contains("IDENTITY=0"))
    }

    @Test
    fun `a root that cannot be read is unknown, not gone`() {
        val tree = fakeTree(42, null, null)
        File(tree, "42").mkdirs()
        File(tree, "42/stat").mkdirs()
        val out = runScript(shell().cleanupScript(token, 42, "500"), mapOf("CELLGUARD_PROC" to tree.path))
        assertTrue("an unreadable stat is not a death: $out", out.contains("IDENTITY=?"))
        assertTrue("and it makes the answer unknown: $out", out.contains("UNKNOWN=1"))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }

    @Test
    fun `an empty identity never claims the root, even when it exists`() {
        val tree = fakeTree(42, "S", "500")
        val out = runScript(shell().cleanupScript(token, 42, ""), mapOf("CELLGUARD_PROC" to tree.path))
        assertTrue("without an identity the root is not claimed: $out", out.contains("IDENTITY=?"))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }

    @Test
    fun `a sweep pointed at another tree never signals a host process`() {
        // The fake table claims the PID of a real process and marks it: only the
        // guard against signalling anything but /proc keeps that process alive.
        val victim = ProcessBuilder("/bin/sh", "-c", "exec sleep 30").start()
        try {
            val start = statOf(victim.pid())?.substringAfter(") ")?.split(' ')?.getOrNull(19) ?: "1"
            val tree = fakeTree(victim.pid(), "S", start)
            addProcess(tree, victim.pid() + 1, "1", ppid = victim.pid(), marker = true)
            val out = runScript(
                shell().cleanupScript(token, victim.pid(), start),
                mapOf("CELLGUARD_PROC" to tree.path),
            )
            assertTrue("the identity is read from the fake table: $out", out.contains("IDENTITY=1"))
            assertTrue("the host process must survive the sweep", victim.isAlive)
        } finally {
            victim.destroyForcibly()
        }
    }

    // --- what the sweep reads is a proof, or it is not ------------------------

    /**
     * A grep that answers what the test decides. `-qa` is the marker re-read
     * before a signal, `-la` the one scan of the whole table.
     */
    private fun fakeGrep(scanOut: String, scanRc: Int, markerRc: Int = 0): File {
        val dir = File.createTempFile("cg-grep", "").apply { delete(); mkdirs(); deleteOnExit() }
        val body = buildString {
            append("#!/bin/sh\n")
            append("case \" $* \" in\n")
            append("  *\" -qa \"*) exit ").append(markerRc).append(" ;;\n")
            append("esac\n")
            if (scanOut.isNotEmpty()) append("printf '%s\\n' '").append(scanOut).append("'\n")
            append("exit ").append(scanRc).append("\n")
        }
        File(dir, "grep").apply { writeText(body); setExecutable(true) }
        return dir
    }

    private fun sweep(tree: File?, bin: File?, rootPid: Long = 4_000_000L): String {
        val env = mutableMapOf<String, String>()
        if (tree != null) env["CELLGUARD_PROC"] = tree.path
        if (bin != null) env["PATH"] = bin.path + ":/usr/bin:/bin"
        return runScript(shell().cleanupScript(token, rootPid, "1"), env)
    }

    @Test
    fun `an error about a file that is still there is a missing proof`() {
        // The 1.0.16 sweep only believed an error when the file was ours and not
        // readable. A grep that fails on a readable file (SELinux, hidepid) left
        // the sweep blind and the verdict said STOPPED.
        val tree = fakeTree(4242, null, null)
        addProcess(tree, 5001, "1", 1, marker = true)
        val bin = fakeGrep(
            "${tree.path}/5001/environ\ngrep: ${tree.path}/5001/environ: Permission denied",
            scanRc = 2,
        )
        val out = sweep(tree, bin)
        assertTrue("the failure must be visible: $out", out.contains("UNKNOWN=1"))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }

    @Test
    fun `an error about a file that has gone is a process race`() {
        val tree = fakeTree(4242, null, null)
        val bin = fakeGrep("grep: ${tree.path}/5002/environ: No such file or directory", scanRc = 2)
        val out = sweep(tree, bin)
        assertTrue("a vanished file is not a blind sweep: $out", out.contains("UNKNOWN=0"))
        assertEquals(RootShell.Descendants.STOPPED, shell().verdictOf(out, true))
    }

    @Test
    fun `a grep that failed without naming a file is not a proof`() {
        val tree = fakeTree(4242, null, null)
        val out = sweep(tree, fakeGrep("", scanRc = 2))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }

    @Test
    fun `a real grep that cannot read an environ is a missing proof`() {
        // The same case end to end, with the real grep and real file modes.
        val tree = fakeTree(4242, null, null)
        addProcess(tree, 5005, "1", 1, marker = true)
        File(tree, "5005/environ").setReadable(false)
        val out = sweep(tree, null)
        assertTrue("the unreadable environ must be named: $out", out.contains("UNKNOWN=1"))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }

    @Test
    fun `a marked process whose marker cannot be re-read is neither killed nor stopped`() {
        // The process is real and carries no marker; the table claims it does and
        // the re-read fails. Nothing may be signalled, and the verdict may not be
        // STOPPED while the answer to "does it still carry the marker" is open.
        val victim = ProcessBuilder("/bin/sh", "-c", "exec sleep 30").start()
        try {
            val bin = fakeGrep("/proc/${victim.pid()}/environ", scanRc = 0, markerRc = 2)
            val out = sweep(null, bin)
            assertTrue("the open question must be visible: $out", out.contains("UNKNOWN=1"))
            assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
            assertTrue("a process was signalled without a fresh proof", victim.isAlive)
        } finally {
            victim.destroyForcibly()
        }
    }

    @Test
    fun `a marked process that cannot be stopped is reported alive, not stopped`() {
        // The sweep is bounded: five passes, then the count decides. A process it
        // keeps finding is still alive, whatever the budget says.
        val tree = fakeTree(4242, null, null)
        addProcess(tree, 5003, "1", 1, marker = true)
        val bin = fakeGrep("${tree.path}/5003/environ", scanRc = 0, markerRc = 0)
        val out = sweep(tree, bin)
        assertTrue("the sweep must stop on its budget: $out", out.contains("ALIVE=1"))
        assertEquals(RootShell.Descendants.STILL_ALIVE, shell().verdictOf(out, true))
    }

    @Test
    fun `a table that cannot be read is never a stopped sweep`() {
        val tree = File.createTempFile("cg-proc-locked", "").apply {
            delete(); mkdirs(); deleteOnExit()
        }
        tree.setReadable(false)
        tree.setExecutable(false)
        try {
            val out = runScript(
                shell().cleanupScript(token, 4_000_000L, "1"),
                mapOf("CELLGUARD_PROC" to tree.path),
            )
            assertTrue("the blind sweep must say so: $out", out.contains("UNKNOWN=1"))
            assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
        } finally {
            tree.setReadable(true)
            tree.setExecutable(true)
        }
    }

    // --- ownership never turns a read error into a proof ----------------------

    /** The uid that owns [path] with a leading "/" path, or null when it cannot be read. */
    private fun uidOf(path: String): Int? = runCatching {
        (Files.getAttribute(Paths.get(path), "unix:uid") as Number).toInt()
    }.getOrNull()

    /**
     * A file that exists and is owned by another user: the situation in which
     * `[ -O ]` is false, which is exactly what the sweep used to excuse.
     *
     * The harness is an ordinary user, so `chown` cannot be used; a real
     * `/proc/<pid>/environ` of another user is the same fact, produced by the
     * kernel. When running as root, a temporary file is chowned instead.
     */
    private fun fileOwnedByAnotherUser(): String {
        val ours = uidOf("/proc/self")
        val foreign = File("/proc").listFiles()?.asSequence()
            ?.filter { it.name.all(Char::isDigit) }
            ?.map { File(it, "environ") }
            ?.firstOrNull { it.exists() && ours != null && uidOf(it.path) != null && uidOf(it.path) != ours }
            ?.path
        if (foreign != null) return foreign
        val tmp = File.createTempFile("cg-foreign", "").apply { deleteOnExit() }
        val changed = runCatching {
            ProcessBuilder("chown", "nobody", tmp.path).inheritIO().start().waitFor() == 0
        }.getOrDefault(false)
        if (changed && uidOf(tmp.path) != ours) return tmp.path
        throw AssertionError(
            "no file owned by another user could be produced: neither a foreign " +
                "/proc/<pid>/environ nor a successful chown is available",
        )
    }

    @Test
    fun `an error about another user's file is not proof of absence`() {
        // The 1.0.16 sweep consulted `-O`: an error about a file that exists and
        // was not ours was filed as "foreign" and the verdict stayed STOPPED.
        // Ownership proves nothing about whether the process carries the marker.
        val foreign = fileOwnedByAnotherUser()
        assertTrue("the file must exist", File(foreign).exists())
        assertNotEquals("the file must belong to another user", uidOf(foreign), uidOf("/proc/self"))
        val victim = ProcessBuilder("/bin/sh", "-c", "exec sleep 30").start()
        try {
            val bin = fakeGrep("grep: $foreign: Permission denied", scanRc = 2, markerRc = 1)
            val out = sweep(null, bin)
            assertTrue("the failure must be visible: $out", out.contains("UNKNOWN=1"))
            assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
            assertTrue("a process was signalled without a proof", victim.isAlive)
        } finally {
            victim.destroyForcibly()
        }
    }

    @Test
    fun `the ownership exception is what turned a blind sweep into stopped`() {
        // Reintroduce `-O` in the generated script: with the very same grep
        // answer, the sweep then claims STOPPED. The test above goes red on it.
        // The exception only ever excused a file that was *not* ours: with our
        // own file, `-O` was true and the sweep was already blind. So the mutant
        // must be shown on the case it changed — another user's file.
        val foreign = fileOwnedByAnotherUser()
        val bin = fakeGrep("grep: $foreign: Permission denied", scanRc = 2, markerRc = 1)
        val script = shell().cleanupScript(token, 999_999, "1")
        assertFalse("the sweep must not consult ownership", script.contains("-O "))
        val mutated = script
            .replace("    gone=0\n", "    gone=0\n    foreign=0\n")
            .replace(
                "if [ -e \"\$p\" ]; then unk=1; else gone=1; fi",
                "if [ -e \"\$p\" ]; then if [ -O \"\$p\" ]; then unk=1; else foreign=1; fi; " +
                    "else gone=1; fi",
            )
            .replace(
                "[ \"\$unk\" = 0 ] && [ \"\$gone\" = 0 ]",
                "[ \"\$unk\" = 0 ] && [ \"\$gone\" = 0 ] && [ \"\$foreign\" = 0 ]",
            )
        assertTrue("the mutant must carry the old exception", mutated.contains("-O \"\$p\""))
        assertTrue("and its tolerance for foreign files", mutated.contains("foreign"))
        val out = runScript(mutated, mapOf("PATH" to "${bin.path}:/usr/bin:/bin"))
        assertTrue("the mutant must report what the fix refuses: $out", out.contains("UNKNOWN=0") || out.contains("UNKNOWN="))
        assertEquals(RootShell.Descendants.STOPPED, shell().verdictOf(out, true))
    }

    @Test
    fun `a grep that found nothing is an answer, not a doubt`() {
        val tree = fakeTree(4242, null, null)
        addProcess(tree, 5007, "1", 1, marker = true)
        val out = sweep(tree, fakeGrep("", scanRc = 1, markerRc = 1))
        assertTrue("no match is a complete answer: $out", out.contains("UNKNOWN=0"))
        assertEquals(RootShell.Descendants.STOPPED, shell().verdictOf(out, true))
    }

    @Test
    fun `a stat that cannot be read is a missing proof, whoever owns it`() {
        val tree = fakeTree(4242, null, null)
        addProcess(tree, 5008, "1", 1, marker = false)
        File(tree, "5008/stat").setReadable(false)
        val out = sweep(tree, null)
        assertTrue("the unreadable stat must be visible: $out", out.contains("UNKNOWN=1"))
        assertEquals(RootShell.Descendants.UNKNOWN, shell().verdictOf(out, true))
    }
}

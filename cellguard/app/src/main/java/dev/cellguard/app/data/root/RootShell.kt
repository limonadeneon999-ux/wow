package dev.cellguard.app.data.root

import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Single entry point for superuser commands. Every command is a constant
 * template built by the caller with validated arguments; user input is never
 * interpolated into a shell string.
 *
 * A cancelled coroutine is not a stopped process: whoever cancels this call must
 * be able to rely on the command having been terminated, so every exit path —
 * normal end, timeout, cancellation, exception — destroys the process and
 * accounts for the whole tree it started, within a bounded budget, before
 * returning.
 */
class RootShell(
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val binary: String = "su",
    private val arguments: List<String> = listOf("-c"),
) {

    /**
     * What happened to the processes a command started.
     *
     * "not stopped" is never folded into "stopped": a process that could not be
     * inspected, or a kill that could not be proven, leaves the caller with an
     * unknown tree, which is a failure of the command, not a detail.
     */
    enum class Descendants {
        /** Proven: no process carrying this command's marker is left. */
        STOPPED,

        /** The probe ran and found at least one marked process still alive. */
        STILL_ALIVE,

        /** The cleanup could not run or did not finish in its budget. */
        NOT_STOPPED,

        /** The probe ran but could not tell: the process table was unreadable. */
        UNKNOWN,
    }

    data class ShellResult(
        val exitCode: Int,
        val output: String,
        val timedOut: Boolean = false,
        /** The output hit the memory cap: it must never be parsed as a full reply. */
        val truncated: Boolean = false,
        val descendants: Descendants = Descendants.STOPPED,
    ) {
        val ok: Boolean get() = exitCode == 0 && !timedOut && !truncated

        /** True only when the whole tree of the command is proven gone. */
        val descendantsGone: Boolean get() = descendants == Descendants.STOPPED
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        // Every command carries a marker in its environment. Children inherit it,
        // so a cancelled command can be followed into its whole tree: killing the
        // parent shell alone leaves a grandchild applying rules on its own.
        val token = "cg" + counter.incrementAndGet() + "-" + (command.hashCode().toLong() and 0xffff)
        val marked = "$TOKEN_VAR=$token; export $TOKEN_VAR; $command"
        val process = try {
            ProcessBuilder(listOf(binary) + arguments + marked).redirectErrorStream(true).start()
        } catch (error: IOException) {
            return@withContext ShellResult(-1, "spawn_failed: ${error.message}")
        }
        runCatching { process.outputStream.close() }
        val output = StringBuilder()
        val size = AtomicInteger(0)
        val truncated = AtomicBoolean(false)
        // A plain thread, not a coroutine child: a grandchild that inherited the
        // pipe can hold it open after the command exited, and the reply must not
        // wait for it. The thread is a daemon and ends with the pipe.
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().forEachLine { line ->
                    // A hostile or broken engine must not be able to exhaust the
                    // app's heap: the cap is far above any real reply.
                    if (size.addAndGet(line.length + 1) > MAX_OUTPUT_CHARS) {
                        truncated.set(true)
                    } else {
                        synchronized(output) { output.append(line).append('\n') }
                    }
                }
            }
        }
        reader.isDaemon = true
        reader.start()
        var result: ShellResult? = null
        try {
            // Polling instead of waitFor(): a blocking wait cannot be cancelled, and
            // a cancelled verification must stop the command, not wait for it.
            val exit = awaitExit(process, timeoutMs)
            result = if (exit == null) {
                ShellResult(-1, text(output), timedOut = true, truncated = truncated.get())
            } else {
                // Give the reader a bounded chance to drain what the command wrote.
                joinBounded(reader, READ_GRACE_MS)
                ShellResult(exit, text(output), truncated = truncated.get())
            }
        } finally {
            withContext(NonCancellable) {
                // A clean end may have left a deliberate background process (the
                // daemon it started); a timeout, a cancellation or an exception
                // owns everything the command started, even when its parent had
                // already exited when the cancellation was noticed.
                val clean = result?.timedOut == false
                val cleanupDeadline = System.nanoTime() + CLEANUP_BUDGET_MS * 1_000_000L
                val descendants = terminate(process, reader, token, clean, cleanupDeadline)
                result = result?.copy(descendants = descendants)
            }
        }
        result ?: ShellResult(
            -1,
            text(output),
            timedOut = true,
            descendants = Descendants.NOT_STOPPED,
        )
    }

    suspend fun isAvailable(): Boolean {
        val result = exec("id")
        return result.ok && result.output.contains("uid=0")
    }

    private fun text(output: StringBuilder): String = synchronized(output) { output.toString() }

    /** The exit code, or null when the process is still running after [budget] ms. */
    private suspend fun awaitExit(process: Process, budget: Long): Int? {
        val deadline = System.nanoTime() + budget * 1_000_000L
        while (true) {
            runCatching { process.exitValue() }.getOrNull()?.let { return it }
            if (System.nanoTime() > deadline) return null
            delay(POLL_MS)
        }
    }

    /**
     * Destroys the process and accounts for its whole tree. Runs in a
     * non-cancellable context: the cleanup itself must never be interrupted, and
     * every step is bounded by [deadline].
     *
     * The output pipe is never closed from here: closing a process pipe drains it
     * first, which would block for as long as a grandchild keeps it open.
     */
    private suspend fun terminate(
        process: Process,
        reader: Thread,
        token: String,
        cleanExit: Boolean,
        deadline: Long,
    ): Descendants {
        // A command that ended by itself may have left a deliberate background
        // process (the daemon it started): that one is not an orphan. A command
        // that was cancelled or timed out does not get that benefit.
        if (cleanExit) {
            joinBounded(reader, minOf(READ_GRACE_MS, remaining(deadline)))
            return Descendants.STOPPED
        }
        // The tree is resolved before the parent is killed: once the parent is
        // gone its children are reparented, and the links that identify them are
        // lost. The cleanup runs first, and the destroy below is the fallback for
        // when it cannot run at all.
        val verdict = killMarkedProcesses(token, process.pid(), deadline)
        runCatching { process.destroy() }
        if (awaitExit(process, minOf(KILL_GRACE_MS, remaining(deadline))) == null) {
            runCatching { process.destroyForcibly() }
            // Bounded: an unkillable process must not hang the caller forever, but
            // the caller is told the truth by the exit code it never got.
            awaitExit(process, minOf(KILL_GRACE_MS, remaining(deadline)))
        }
        joinBounded(reader, minOf(READ_GRACE_MS, remaining(deadline)))
        return verdict
    }

    /**
     * Kills the tree the command started and every process carrying its marker,
     * then reports what the process table says.
     *
     * The marker alone is not enough: `/proc/<pid>/environ` is the environment the
     * process got at exec time, so a process that was only forked (a subshell, a
     * `cmd &`) never shows the marker its parent exported. The tree is therefore
     * resolved from the parent/child links before anything is killed, and both
     * sets are swept.
     *
     * The probe's own output is read on a daemon thread with a bounded join: a
     * survivor that holds the pipe must not be able to stall the cleanup beyond
     * its budget.
     */
    private fun killMarkedProcesses(token: String, rootPid: Long, deadline: Long): Descendants {
        val budget = remaining(deadline)
        if (budget <= 0) return Descendants.NOT_STOPPED
        val script = buildString {
            // A process table that cannot be read is not an empty one.
            append("if [ ! -r /proc/self/cmdline ]; then echo 'ALIVE=?'; exit 0; fi\n")
            append("root=\$1\n")
            // Freeze the command first: it must not be able to fork while the
            // tree is being resolved.
            append("kill -STOP \"\$root\" 2>/dev/null\n")
            append("alive() {\n")
            append("    IFS= read -r line < \"/proc/\$1/stat\" 2>/dev/null || return 1\n")
            append("    rest=\${line##*') '}\n")
            append("    [ \"\${rest%% *}\" = \"Z\" ] && return 1\n")
            append("    return 0\n")
            append("}\n")
            // Parent/child links, read without forking once per process.
            append("tree=\$root\n")
            append("pairs=\"\"\n")
            append("for d in /proc/[0-9]*; do\n")
            append("    p=\${d#/proc/}\n")
            append("    IFS= read -r line < \"\$d/stat\" 2>/dev/null || continue\n")
            append("    rest=\${line##*') '}\n")
            append("    [ \"\$rest\" = \"\$line\" ] && continue\n")
            append("    pp=\${rest#* }\n")
            append("    pp=\${pp%% *}\n")
            append("    case \"\$pp\" in ''|*[!0-9]*) continue ;; esac\n")
            // A real newline inside the quotes: `\n` would stay literal in sh.
            append("    pairs=\"\$pairs\$p \$pp\n\"\n")
            append("done\n")
            append("changed=1\n")
            append("while [ \"\$changed\" = 1 ]; do\n")
            append("    changed=0\n")
            append("    while read -r p pp; do\n")
            append("        [ -z \"\$p\" ] && continue\n")
            append("        case \" \$tree \" in *\" \$pp \"*) ;; *) continue ;; esac\n")
            append("        case \" \$tree \" in *\" \$p \"*) continue ;; esac\n")
            append("        tree=\"\$tree \$p\"; changed=1\n")
            append("    done <<EOF2\n")
            append("\$pairs\n")
            append("EOF2\n")
            append("done\n")
            append("count_alive() {\n")
            append("    n=0\n")
            append("    for d in /proc/[0-9]*; do\n")
            append("        p=\${d#/proc/}\n")
            append("        hit=0\n")
            append("        case \" \$tree \" in *\" \$p \"*) hit=1 ;; esac\n")
            append("        if [ \"\$hit\" = 0 ]; then\n")
            append("            grep -qa -- \"$TOKEN_VAR=$token\" \"\$d/environ\" 2>/dev/null && hit=1\n")
            append("        fi\n")
            append("        [ \"\$hit\" = 1 ] && alive \"\$p\" && n=\$((n+1))\n")
            append("    done\n")
            append("    echo \"\$n\"\n")
            append("}\n")
            append("for p in \$tree; do kill -9 \"\$p\" 2>/dev/null; done\n")
            append("for d in /proc/[0-9]*; do\n")
            append("    p=\${d#/proc/}\n")
            append("    grep -qa -- \"$TOKEN_VAR=$token\" \"\$d/environ\" 2>/dev/null && kill -9 \"\$p\" 2>/dev/null\n")
            append("done\n")
            append("n=1; i=0\n")
            append("while [ \"\$i\" -lt 5 ]; do\n")
            append("    n=\$(count_alive)\n")
            append("    [ \"\$n\" = 0 ] && break\n")
            append("    sleep 0.1\n")
            append("    i=\$((i+1))\n")
            append("done\n")
            append("echo \"ALIVE=\$n\"\n")
        }
        val probe = try {
            ProcessBuilder(
                listOf(binary) + arguments + listOf(script, "cellguard-cleanup", rootPid.toString()),
            ).redirectErrorStream(true).start()
        } catch (error: IOException) {
            return Descendants.NOT_STOPPED
        }
        probe.outputStream.close()
        val answer = StringBuilder()
        val reader = Thread {
            runCatching {
                probe.inputStream.bufferedReader().forEachLine { line ->
                    synchronized(answer) { answer.append(line).append('\n') }
                }
            }
        }
        reader.isDaemon = true
        reader.start()
        val finished = waitForBounded(probe, budget)
        if (!finished) runCatching { probe.destroyForcibly() }
        joinBounded(reader, minOf(READ_GRACE_MS, remaining(deadline)))
        val text = synchronized(answer) { answer.toString() }
        return when {
            !finished -> Descendants.NOT_STOPPED
            text.contains("ALIVE=?") -> Descendants.UNKNOWN
            !text.contains("ALIVE=") -> Descendants.UNKNOWN
            text.contains("ALIVE=0") -> Descendants.STOPPED
            else -> Descendants.STILL_ALIVE
        }
    }

    private fun remaining(deadline: Long): Long =
        ((deadline - System.nanoTime()) / 1_000_000L).coerceAtLeast(0)

    private fun joinBounded(thread: Thread, ms: Long) {
        if (ms > 0) runCatching { thread.join(ms) }
    }

    private fun waitForBounded(process: Process, ms: Long): Boolean =
        if (ms <= 0) {
            runCatching { process.exitValue() }.isSuccess
        } else {
            runCatching { process.waitFor(ms, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        }

    companion object {
        /** Marker variable carried by every command and inherited by its children. */
        private const val TOKEN_VAR = "CELLGUARD_EXEC"
        private val counter = AtomicLong()

        /** 1 MiB of text: the largest legitimate reply (a diagnostic dump) is ~50 KiB. */
        const val MAX_OUTPUT_CHARS = 1 shl 20
        const val DEFAULT_TIMEOUT_MS = 30_000L
        private const val KILL_GRACE_MS = 2_000L
        private const val READ_GRACE_MS = 1_000L

        /** Hard cap on the cleanup phase, whatever the command's own budget was. */
        const val CLEANUP_BUDGET_MS = 6_000L
        private const val POLL_MS = 20L
    }
}

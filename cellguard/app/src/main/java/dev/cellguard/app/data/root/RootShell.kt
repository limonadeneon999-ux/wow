package dev.cellguard.app.data.root

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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
 * normal end, timeout, cancellation, exception — destroys the process and waits
 * (bounded) for it to be gone before returning.
 */
class RootShell(
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val binary: String = "su",
    private val arguments: List<String> = listOf("-c"),
) {

    data class ShellResult(
        val exitCode: Int,
        val output: String,
        val timedOut: Boolean = false,
        /** The output hit the memory cap: it must never be parsed as a full reply. */
        val truncated: Boolean = false,
    ) {
        val ok: Boolean get() = exitCode == 0 && !timedOut && !truncated
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder(listOf(binary) + arguments + command).redirectErrorStream(true).start()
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
        try {
            // Polling instead of waitFor(): a blocking wait cannot be cancelled, and
            // a cancelled verification must stop the command, not wait for it.
            val exit = awaitExit(process, timeoutMs)
            if (exit == null) {
                ShellResult(-1, text(output), timedOut = true, truncated = truncated.get())
            } else {
                // Give the reader a bounded chance to drain what the command wrote.
                reader.join(READ_GRACE_MS)
                ShellResult(exit, text(output), truncated = truncated.get())
            }
        } finally {
            withContext(NonCancellable) { terminate(process, reader) }
        }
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
     * Destroys the process and waits for it to be really gone. Runs in a
     * non-cancellable context: the cleanup itself must never be interrupted.
     *
     * The output pipe is never closed from here: closing a process pipe drains it
     * first, which would block for as long as a grandchild keeps it open.
     */
    private suspend fun terminate(process: Process, reader: Thread) {
        if (runCatching { process.exitValue() }.isSuccess) {
            reader.join(READ_GRACE_MS)
            return
        }
        runCatching { process.destroy() }
        if (awaitExit(process, KILL_GRACE_MS) != null) {
            reader.join(READ_GRACE_MS)
            return
        }
        runCatching { process.destroyForcibly() }
        // Bounded: an unkillable process must not hang the caller forever, but the
        // caller is told the truth by the exit code it never got.
        awaitExit(process, KILL_GRACE_MS)
        reader.join(READ_GRACE_MS)
    }

    companion object {
        /** 1 MiB of text: the largest legitimate reply (a diagnostic dump) is ~50 KiB. */
        const val MAX_OUTPUT_CHARS = 1 shl 20
        const val DEFAULT_TIMEOUT_MS = 30_000L
        private const val KILL_GRACE_MS = 2_000L
        private const val READ_GRACE_MS = 1_000L
        private const val POLL_MS = 20L
    }
}

package dev.cellguard.app.data.root

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Single entry point for superuser commands. Every command is a constant
 * template built by the caller with validated arguments; user input is never
 * interpolated into a shell string.
 */
class RootShell(private val timeoutMs: Long = 30_000) {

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
        coroutineScope {
            val process = try {
                ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            } catch (error: IOException) {
                return@coroutineScope ShellResult(-1, "spawn_failed: ${error.message}")
            }
            runCatching { process.outputStream.close() }
            val output = StringBuilder()
            var truncated = false
            val reader = launch(Dispatchers.IO) {
                runCatching {
                    process.inputStream.bufferedReader().forEachLine { line ->
                        // A hostile or broken engine must not be able to exhaust the
                        // app's heap: the cap is far above any real reply.
                        if (output.length + line.length + 1 > MAX_OUTPUT_CHARS) {
                            truncated = true
                            return@forEachLine
                        }
                        if (!truncated) output.append(line).append('\n')
                    }
                }
            }
            // The reader is bounded too: a grandchild process (a daemon started by
            // the command) can hold the pipe open long after the command exited.
            val exit = withTimeoutOrNull(timeoutMs) {
                process.waitFor()
                reader.join()
                process.exitValue()
            }
            if (exit == null) {
                runCatching { process.destroyForcibly() }
                reader.cancel()
                ShellResult(-1, output.toString(), timedOut = true, truncated = truncated)
            } else {
                ShellResult(exit, output.toString(), truncated = truncated)
            }
        }
    }

    suspend fun isAvailable(): Boolean {
        val result = exec("id")
        return result.ok && result.output.contains("uid=0")
    }

    companion object {
        /** 1 MiB of text: the largest legitimate reply (a diagnostic dump) is ~50 KiB. */
        const val MAX_OUTPUT_CHARS = 1 shl 20
    }
}

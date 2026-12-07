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
    ) {
        val ok: Boolean get() = exitCode == 0 && !timedOut
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        coroutineScope {
            val process = try {
                ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            } catch (error: IOException) {
                return@coroutineScope ShellResult(-1, "spawn_failed: ${error.message}")
            }
            val output = StringBuilder()
            val reader = launch(Dispatchers.IO) {
                runCatching {
                    process.inputStream.bufferedReader().forEachLine { line ->
                        output.append(line).append('\n')
                    }
                }
            }
            val exit = withTimeoutOrNull(timeoutMs) { process.waitFor() }
            if (exit == null) {
                process.destroyForcibly()
                reader.cancel()
                ShellResult(-1, output.toString(), timedOut = true)
            } else {
                reader.join()
                ShellResult(exit, output.toString())
            }
        }
    }

    suspend fun isAvailable(): Boolean {
        val result = exec("id")
        return result.ok && result.output.contains("uid=0")
    }
}

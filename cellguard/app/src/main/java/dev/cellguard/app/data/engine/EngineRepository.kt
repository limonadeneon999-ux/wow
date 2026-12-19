package dev.cellguard.app.data.engine

import android.content.Context
import dev.cellguard.app.core.engine.EngineStatusParser
import dev.cellguard.app.core.engine.RuleConfigBuilder
import dev.cellguard.app.core.model.CommandResult
import dev.cellguard.app.core.model.EngineCommand
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.RuleSet
import dev.cellguard.app.core.util.UidValidator
import dev.cellguard.app.data.root.RootShell
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EngineRepository(
    private val context: Context,
    private val shell: RootShell,
) : EngineApi {
    companion object {
        const val MODULE_DIR = "/data/adb/modules/cellguard"
        const val CTL = "$MODULE_DIR/bin/cellguardctl"
        const val MODULE_ZIP_ASSET = "cellguard-module.zip"
        private val SAFE_CACHE_FILE =
            Regex("^/data/(?:user/\\d+|data)/[A-Za-z0-9._]+/cache/[A-Za-z0-9._-]{1,80}$")

        /**
         * The installer's verdict. A truncated or failed run is never a success,
         * whatever the text it managed to print: the tail of the output could have
         * reported the opposite.
         */
        internal fun installOutcome(result: RootShell.ShellResult): CommandResult = when {
            result.timedOut -> CommandResult(false, "timeout")
            result.truncated -> CommandResult(false, "truncated")
            // A command whose survivors are not accounted for has not finished:
            // its verdict is not the verdict of a completed install. A process the
            // command started on purpose (the daemon) is accounted for.
            !result.cleanupProven ->
                CommandResult(false, "descendants_" + result.descendants.name.lowercase())
            !result.ok -> CommandResult(
                false,
                EngineStatusParser.result(result.output).error ?: "install_failed",
            )
            else -> EngineStatusParser.result(result.output)
        }
    }

    override suspend fun status(): EngineStatus {
        val result = shell.exec(
            "if [ -x $CTL ]; then $CTL status; else echo module=0; echo RESULT=error; echo ERROR=module_missing; fi"
        )
        if (result.timedOut) return EngineStatus(reachable = false, lastError = "timeout")
        // A truncated reply is not a short one: the rest of it may have carried a
        // different verdict, so it is discarded rather than parsed.
        if (result.truncated) return EngineStatus(reachable = false, lastError = "truncated")
        if (!result.ok) {
            val reason = if (result.exitCode == -1) "spawn_failed" else "root_denied"
            return EngineStatus(reachable = false, lastError = reason)
        }
        val status = EngineStatusParser.parse(result.output)
        // `module=` is the engine's own answer. It is never overridden from the
        // text of the reply: a status that says module=0 means the module is not
        // installed, even when the engine binary still answers.
        return status.copy(reachable = true)
    }

    override suspend fun isRootAvailable(): Boolean = shell.isAvailable()

    override suspend fun sync(rules: RuleSet, uids: Collection<Int>): EngineCommand = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "cellguard-rules.conf")
        file.writeText(RuleConfigBuilder.build(rules.enabled, rules.mode, uids))
        if (!SAFE_CACHE_FILE.matches(file.absolutePath)) return@withContext failure("bad_path")
        execute("$CTL sync '${file.absolutePath}'")
    }

    override suspend fun setInterfaces(interfaces: List<String>): EngineCommand {
        val list = interfaces.distinct()
        // One invalid name makes the whole list only partly known: sending the
        // valid ones would filter some interfaces and silently leave the others
        // out. The engine refuses such a list; the app must not narrow it first.
        if (list.any { !UidValidator.isValidInterfaceName(it) }) return failure("bad_interface")
        return execute("$CTL interfaces '${list.joinToString(",")}'")
    }

    /** Interfaces the engine actually recorded, read back from its own status. */
    suspend fun recordedInterfaces(): List<String> = status().cellInterfaces

    suspend fun apply(): EngineCommand = execute("$CTL apply")

    suspend fun enable(): EngineCommand = execute("$CTL enable")

    override suspend fun panic(): EngineCommand = execute("$CTL panic")

    override suspend fun selfTest(): EngineCommand = execute("$CTL selftest")

    override suspend fun dump(): String = shell.exec("$CTL dump").output

    /**
     * UIDs the engine is currently configured to block, or null when the dump
     * cannot be read as a whole. Null is "unknown", never "nothing blocked".
     */
    /**
     * The daemon is the one process CELLGUARD starts on purpose: the caller says
     * so before the command runs, so a successful restart is not undone by the
     * cleanup. A restart that fails keeps nothing: its tree is swept.
     */
    override suspend fun restartDaemon(): EngineCommand =
        execute("$CTL daemon restart", keepBackground = true)

    override suspend fun installModule(): CommandResult = withContext(Dispatchers.IO) {
        val zip = File(context.cacheDir, "cellguard-module.zip")
        context.assets.open(MODULE_ZIP_ASSET).use { input -> zip.outputStream().use { input.copyTo(it) } }
        if (!SAFE_CACHE_FILE.matches(zip.absolutePath)) return@withContext CommandResult(false, "bad_path")
        val digest = sha256(zip)
        val script = File(context.cacheDir, "cellguard-install.sh")
        ZipFile(zip).use { archive ->
            val entry = archive.getEntry("bin/cellguard-install.sh")
                ?: return@withContext CommandResult(false, "bad_module")
            archive.getInputStream(entry).use { input -> script.outputStream().use { input.copyTo(it) } }
        }
        if (!SAFE_CACHE_FILE.matches(script.absolutePath)) return@withContext CommandResult(false, "bad_path")
        // The installer starts the engine daemon and proves it runs: that daemon
        // is expected, and only a successful install is allowed to keep it.
        installOutcome(
            shell.exec(
                "sh '${script.absolutePath}' '${zip.absolutePath}' '$digest'",
                keepBackground = true,
            ),
        )
    }

    private suspend fun execute(command: String, keepBackground: Boolean = false): EngineCommand {
        val result = shell.exec(command, keepBackground)
        if (!result.cleanupProven) {
            // The command was stopped but its tree is not accounted for: nothing it
            // printed can be trusted as its final word.
            val reason = "descendants_" + result.descendants.name.lowercase()
            return EngineCommand(
                output = result.output,
                status = EngineStatus(reachable = false, lastError = reason),
                result = CommandResult(false, reason),
            )
        }
        if (result.timedOut) {
            return EngineCommand(
                output = result.output,
                status = EngineStatus(reachable = false, lastError = "timeout"),
                result = CommandResult(false, "timeout"),
            )
        }
        if (!result.ok) {
            // A non-zero exit code or a truncated reply is never a success,
            // whatever the script printed before dying.
            val reason = when {
                result.truncated -> "truncated"
                result.exitCode == -1 -> "spawn_failed"
                else -> "command_failed"
            }
            return EngineCommand(
                output = result.output,
                status = EngineStatusParser.parse(result.output),
                result = CommandResult(false, EngineStatusParser.result(result.output).error ?: reason),
            )
        }
        return EngineCommand(
            output = result.output,
            status = EngineStatusParser.parse(result.output),
            result = EngineStatusParser.result(result.output),
        )
    }

    private fun failure(code: String) = EngineCommand(
        output = "",
        status = EngineStatus(reachable = true, lastError = code),
        result = CommandResult(false, code),
    )

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

package dev.cellguard.app.data.root

import java.io.IOException
import java.util.concurrent.TimeUnit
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
        /** Proven: the command's tree was frozen, swept, and nothing is left. */
        STOPPED,

        /**
         * The command ended by itself and left the process it deliberately
         * started (the engine daemon). Nothing is unproven — but a daemon is not
         * a descendant that disappeared, and saying so would be false.
         */
        INTENTIONAL_BACKGROUND,

        /** The probe ran and found at least one process of the tree still alive. */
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

        /** True only when the tree is proven gone — a daemon left on purpose is not gone. */
        val descendantsGone: Boolean get() = descendants == Descendants.STOPPED

        /**
         * True when no survivor is *unaccounted for*: either the tree was proven
         * gone, or the command ended by itself and kept the process it started on
         * purpose. This is the predicate a consumer may treat as "nothing is left
         * running behind my back"; it is deliberately not named "gone".
         */
        val cleanupProven: Boolean
            get() = descendants == Descendants.STOPPED ||
                descendants == Descendants.INTENTIONAL_BACKGROUND
    }

    /**
     * Runs [command] and accounts for everything it started.
     *
     * [keepBackground] is the caller saying, before the command runs, that this
     * command is *allowed* to leave a process behind on purpose (the engine
     * daemon). Without it a survivor is never excused: a command that ends with
     * a zero status still owns its tree, and anything left alive is swept.
     */
    suspend fun exec(command: String, keepBackground: Boolean = false): ShellResult = withContext(Dispatchers.IO) {
        // Every command carries a marker in its environment, so a cancelled
        // command can be followed into the processes that were exec'd from it.
        // The token is unpredictable: another process on the device must not be
        // able to guess the marker and be taken for this command's child.
        val token = newToken()
        val marked = "$TOKEN_VAR=$token; export $TOKEN_VAR; $command"
        val process = try {
            ProcessBuilder(commandLine(marked)).redirectErrorStream(true).start()
        } catch (error: IOException) {
            return@withContext ShellResult(-1, "spawn_failed: ${error.message}")
        }
        runCatching { process.outputStream.close() }
        // The identity of the process this command started is read *now*, once,
        // and carried unchanged to the cleanup. Reading it later would read
        // whatever process holds that PID by then — the reuse the cleanup is
        // supposed to detect.
        val rootPid = pidOf(process)
        val rootStart = startTimeOf(rootPid)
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
                val clean = result?.timedOut == false && result?.exitCode == 0
                val cleanupDeadline = System.nanoTime() + CLEANUP_BUDGET_MS * 1_000_000L
                val descendants = terminate(
                    process = process,
                    reader = reader,
                    token = token,
                    rootPid = rootPid,
                    rootStart = rootStart,
                    keepBackground = keepBackground,
                    cleanExit = clean,
                    deadline = cleanupDeadline,
                )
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
        rootPid: Long,
        rootStart: String,
        keepBackground: Boolean,
        cleanExit: Boolean,
        deadline: Long,
    ): Descendants {
        // One path leaves a process behind on purpose: the command ended with a
        // zero status *and* the caller said beforehand that it may keep what it
        // started (the engine daemon). That process is not an orphan and must not
        // be killed — but calling it "stopped" would claim a live daemon is gone,
        // so the verdict names what it is.
        //
        // A clean exit the caller did not vouch for, and every failure — a
        // non-zero status, a timeout, a cancellation — own their tree: a process
        // left behind by a command that failed is not a deliberate one.
        if (cleanExit && keepBackground) {
            joinBounded(reader, minOf(READ_GRACE_MS, remaining(deadline)))
            return Descendants.INTENTIONAL_BACKGROUND
        }
        // The tree is resolved before the parent is killed: once the parent is
        // gone its children are reparented, and the links that identify them are
        // lost. The cleanup runs first, and the destroy below is the fallback for
        // when it cannot run at all.
        val verdict = killMarkedProcesses(token, rootPid, rootStart, deadline)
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
     * Two mechanisms, because neither is sufficient:
     *  - `/proc/<pid>/environ` is the environment the process received at *exec*
     *    time, so a process that was only forked (a subshell, `cmd &`) may never
     *    show the marker its parent exported;
     *  - the parent/child links in `/proc/<pid>/stat` cover forked descendants,
     *    but only while the parent exists: once it dies they are reparented.
     *
     * The order is therefore imposed: freeze the root (it can no longer fork),
     * resolve the tree, kill the tree and the marked processes, recount.
     *
     * The script is passed as *one* command string, with the PID, the start time
     * and the token interpolated as validated literals. Magisk's `su -c` joins
     * every remaining argument into one command line, so a script followed by
     * positional arguments would run with `$1` empty — the sweep would then do
     * nothing and answer "0 alive", which is a false proof. Nothing is passed as
     * a positional argument here.
     */
    private fun killMarkedProcesses(
        token: String,
        rootPid: Long,
        rootStart: String,
        deadline: Long,
    ): Descendants {
        val budget = remaining(deadline)
        if (budget <= 0) return Descendants.NOT_STOPPED
        if (rootPid <= 0) return Descendants.NOT_STOPPED
        require(TOKEN_PATTERN.matches(token)) { "invalid token" }
        // The identity read at launch is the only one used. When it could not be
        // read, the sweep still runs on the marker — that needs no PID — but the
        // root is never frozen and the verdict cannot be "stopped".
        val script = cleanupScript(token, rootPid, rootStart)
        val probe = try {
            ProcessBuilder(commandLine(script)).redirectErrorStream(true).start()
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
        return verdictOf(text, finished)
    }

    /**
     * The probe's verdict. Every answer that is not a complete, coherent
     * "identified as far as it can be, nothing alive, table fully readable" is a
     * failure to prove — never a success by default.
     *
     * The root is expected to be gone: a command that ended by itself leaves
     * nothing to freeze, and the marker sweep is the whole account. A root that
     * could not be identified at launch ("?") is the opposite case: the PID may
     * be anyone's, so nothing is claimed whatever the counters say.
     */
    internal fun verdictOf(text: String, finished: Boolean): Descendants {
        if (!finished) return Descendants.NOT_STOPPED
        fun field(key: String): String? =
            text.lineSequence().firstOrNull { it.startsWith("$key=") }?.substringAfter('=')
        val identity = field("IDENTITY") ?: return Descendants.UNKNOWN
        val frozen = field("FROZEN") ?: return Descendants.UNKNOWN
        val unknown = field("UNKNOWN") ?: return Descendants.UNKNOWN
        val alive = field("ALIVE") ?: return Descendants.UNKNOWN
        // A process table that could not be read in full is never a proof.
        if (unknown != "0") return Descendants.UNKNOWN
        when (identity) {
            // Proven to be the process this command started: it must also have
            // been frozen, or the tree could have grown under the sweep.
            "1" -> if (frozen != "1") return Descendants.UNKNOWN
            // Gone by itself, or the number now belongs to another process: there
            // is nothing to freeze and no tree of ours to walk. A probe that says
            // it froze such a root is incoherent, and an incoherent answer is not
            // a proof.
            "gone", "0" -> if (frozen != "0") return Descendants.UNKNOWN
            else -> return Descendants.UNKNOWN
        }
        if (alive == "0") return Descendants.STOPPED
        return if (alive.toIntOrNull() != null) Descendants.STILL_ALIVE else Descendants.UNKNOWN
    }

    /**
     * The PID of a started process.
     *
     * `Process.pid()` is not part of every Android API level this app supports,
     * so a direct call would fail at runtime on the older ones. The method is
     * used when the platform has it, and libcore's field is the fallback.
     */
    private fun pidOf(process: Process): Long = runCatching {
        (Process::class.java.getMethod("pid").invoke(process) as Number).toLong()
    }.recoverCatching {
        val field = process.javaClass.getDeclaredField("pid").apply { isAccessible = true }
        (field.get(process) as Number).toLong()
    }.getOrDefault(-1L)

    /** Start time of a PID (field 22 of /proc/<pid>/stat), or "" when unknown. */
    private fun startTimeOf(pid: Long): String = runCatching {
        val stat = java.io.File("/proc/$pid/stat").readText()
        val rest = stat.substringAfterLast(") ").trim()
        rest.split(' ').getOrNull(19)?.takeIf { it.all(Char::isDigit) } ?: ""
    }.getOrDefault("")

    internal fun cleanupScript(token: String, rootPid: Long, rootStart: String): String {
        // An identity that is not a number is no identity: the script then
        // compares nothing and refuses to treat the root as this command's.
        val start = if (rootStart.isNotEmpty() && rootStart.all(Char::isDigit)) rootStart else ""
        return buildString {
            // Literals, never positional parameters: Magisk's su -c glues
            // everything after the command onto the command itself.
            append("root=").append(rootPid).append('\n')
            append("start=").append(start).append('\n')
            append("token=").append(token).append('\n')
            // The tree is read from this root. Only a real /proc is ever
            // signalled: a test that points the sweep at a fake tree must not be
            // able to kill a host process that happens to carry the same number.
            append("proc=\${CELLGUARD_PROC:-/proc}\n")
            append("signals=1\n")
            append("[ \"\$proc\" = /proc ] || signals=0\n")
            // Pre-seeded so an early exit still answers: "?" is never a claim.
            append("ident=?\nfrozen=0\nunk=0\n")
            append("if [ ! -r \"\$proc/self/stat\" ]; then echo 'IDENTITY=?'; echo 'FROZEN=0'; echo 'UNKNOWN=1'; echo 'ALIVE=?'; exit 0; fi\n")
            // "state starttime" of a PID. Returns 1 when the process is gone and
            // 2 when it exists but its stat cannot be read: those are not the
            // same fact, and only the first one is a death.
            append("stat_of() {\n")
            append("    line=\"\"\n")
            // read returns non-zero at a last line that has no newline: the line
            // is there all the same, and only an empty answer is no answer.
            append("    IFS= read -r line < \"\$proc/\$1/stat\" 2>/dev/null\n")
            append("    if [ -z \"\$line\" ]; then\n")
            append("        [ -e \"\$proc/\$1/stat\" ] && return 2\n")
            append("        return 1\n")
            append("    fi\n")
            append("    rest=\${line##*) }\n")
            append("    [ \"\$rest\" = \"\$line\" ] && return 2\n")
            append("    set -- \$rest\n")
            append("    [ \$# -ge 20 ] || return 2\n")
            // ${20}: "$20" would be read as "$2" followed by "0" by dash.
            append("    printf '%s %s\\n' \"\$1\" \"\${20}\"\n")
            append("}\n")
            // alive / dead / unknown: a process that cannot be inspected is not
            // counted as dead, and a zombie is dead whatever its stat still says.
            append("alive_state() {\n")
            // A table that cannot be read says nothing about any PID. Without
            // this, a hidden or unmounted /proc would make every process dead.
            append("    [ -r \"\$proc/self/stat\" ] || { echo unknown; return; }\n")
            append("    if [ ! -e \"\$proc/\$1\" ]; then echo dead; return; fi\n")
            append("    st=\"\"\n")
            append("    IFS= read -r st < \"\$proc/\$1/stat\" 2>/dev/null\n")
            append("    if [ -z \"\$st\" ]; then\n")
            append("        if [ -e \"\$proc/\$1/stat\" ]; then echo unknown; else echo dead; fi\n")
            append("        return\n")
            append("    fi\n")
            append("    rest=\${st##*) }\n")
            append("    [ \"\$rest\" = \"\$st\" ] && { echo unknown; return; }\n")
            append("    set -- \$rest\n")
            append("    case \"\${1:-}\" in Z|X|x) echo dead ;; *) echo alive ;; esac\n")
            append("}\n")
            // Does this PID still carry this run's marker? Checked again right
            // before a signal, because the list may be stale by then.
            // 0: carries the marker. 1: does not (or the process is gone).
            // 2: the environ could not be read, so the question is open — and an
            // open question is never answered by killing, nor by "stopped".
            append("marker_of() {\n")
            append("    [ -d \"\$proc/\$1\" ] || return 1\n")
            append("    [ -e \"\$proc/\$1/environ\" ] || return 2\n")
            append("    grep -qa -- \"CELLGUARD_EXEC=\$token\" \"\$proc/\$1/environ\" 2>/dev/null\n")
            append("    case \$? in 0) return 0 ;; 1) return 1 ;; *) return 2 ;; esac\n")
            append("}\n")
            // One grep for every candidate: a fork per PID costs about a
            // millisecond each, and this runs after every command. The status is
            // read on its own, never from the last stage of a pipeline, and the
            // matches and the errors are told apart by their shape.
            append("scan_marked() {\n")
            append("    marked=\"\"\n")
            append("    gone=0\n")
            append("    foreign=0\n")
            append("    out=\$(grep -la -- \"CELLGUARD_EXEC=\$token\" \"\$proc\"/[0-9]*/environ 2>&1)\n")
            append("    rc=\$?\n")
            append("    while IFS= read -r line; do\n")
            append("        case \"\$line\" in\n")
            append("            '') continue ;;\n")
            append("            \"\$proc\"/*/environ)\n")
            append("                p=\${line#\"\$proc\"/}\n")
            append("                marked=\"\$marked \${p%/environ}\"\n")
            append("                ;;\n")
            append("            *)\n")
            // A line that is not a match is an error about one file. A file that
            // is gone is a process that went away; a file that is still there,
            // ours, and unreadable is an inspection we could not finish.
            append("                p=\${line#*: }\n")
            append("                p=\${p%%: *}\n")
            append("                case \"\$p\" in\n")
            append("                    \"\$proc\"/*/environ)\n")
            // An error about a file that is still there is a proof we do not
            // have, whatever the reason (SELinux, mode, hidepid): readability is
            // never the test. Ownership only scopes *whose* process the sweep is
            // responsible for — the ones running as our user, the only ones that
            // can carry this run's marker. A file that is really gone is a
            // process race, not a blind sweep.
            append("                        if [ -e \"\$p\" ]; then\n")
            append("                            if [ -O \"\$p\" ]; then unk=1; else foreign=1; fi\n")
            append("                        else gone=1; fi\n")
            append("                        ;;\n")
            append("                    *) unk=1 ;;\n")
            append("                esac\n")
            append("                ;;\n")
            append("        esac\n")
            append("    done <<EOF2\n")
            append("\$out\n")
            append("EOF2\n")
            // A grep that failed left the sweep blind unless every error it
            // reported was about a file it is not responsible for (another
            // user's process, or one that had already gone). A partial answer —
            // matches, plus an error it could not explain — is a missing proof.
            append("    if [ \"\$rc\" -gt 1 ] && [ \"\$unk\" = 0 ] && [ \"\$gone\" = 0 ] && [ \"\$foreign\" = 0 ]; then unk=1; fi\n")
            append("}\n")
            append("cur=\$(stat_of \"\$root\"); crc=\$?\n")
            append("if [ \"\$crc\" = 1 ]; then\n")
            // The process ended by itself. There is nothing to freeze and no tree
            // of ours to walk; the marker sweep below is the whole account, and
            // it needs no identity.
            append("    ident=gone\n")
            append("elif [ \"\$crc\" != 0 ]; then\n")
            // It exists and cannot be read: neither ours nor gone.
            append("    ident=?\n")
            append("    unk=1\n")
            append("elif [ -z \"\$start\" ]; then\n")
            // It exists and its identity was never read at launch: nothing here
            // can prove the PID is ours, so it is never frozen and never killed
            // as the root.
            append("    ident=?\n")
            append("else\n")
            append("    set -- \$cur\n")
            append("    if [ \"\${2:-}\" = \"\$start\" ]; then ident=1; else ident=0; fi\n")
            append("fi\n")
            append("if [ \"\$ident\" = 1 ]; then\n")
            append("    [ \"\$signals\" = 1 ] && kill -STOP \"\$root\" 2>/dev/null && frozen=1\n")
            append("    cur=\$(stat_of \"\$root\"); crc=\$?\n")
            append("    if [ \"\$crc\" = 0 ]; then\n")
            append("        case \"\${cur%% *}\" in T|t) frozen=1 ;; *) frozen=0 ;; esac\n")
            append("    elif [ \"\$crc\" = 2 ]; then\n")
            // Whether the freeze took cannot be read: that is not a proof.
            append("        frozen=0; unk=1\n")
            append("    else\n")
            append("        frozen=0\n")
            append("    fi\n")
            append("fi\n")
            append("tree=\"\"\n")
            append("case \"\$ident\" in 1) tree=\$root ;; esac\n")
            append("pairs=\"\"\n")
            append("for d in \"\$proc\"/[0-9]*; do\n")
            append("    p=\${d#\"\$proc\"/}\n")
            append("    line=\"\"\n")
            append("    IFS= read -r line < \"\$d/stat\" 2>/dev/null\n")
            append("    if [ -z \"\$line\" ]; then [ -O \"\$d\" ] && unk=1; continue; fi\n")
            append("    rest=\${line##*) }\n")
            append("    [ \"\$rest\" = \"\$line\" ] && { unk=1; continue; }\n")
            append("    pp=\${rest#* }\n")
            append("    pp=\${pp%% *}\n")
            append("    case \"\$pp\" in ''|*[!0-9]*) continue ;; esac\n")
            append("    pairs=\"\$pairs\$p \$pp\n")
            append("\"\n")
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
            // "<n> <unk>": how many of the processes we know of are still alive,
            // and whether one of them could not be inspected at all.
            append("count_alive() {\n")
            append("    n=0; u=0; seen=\" \"\n")
            append("    for p in \$tree \$marked; do\n")
            append("        case \"\$seen\" in *\" \$p \"*) continue ;; esac\n")
            append("        seen=\"\$seen\$p \"\n")
            append("        case \"\$(alive_state \"\$p\")\" in\n")
            append("            alive) n=\$((n+1)) ;;\n")
            append("            unknown) u=1 ;;\n")
            append("        esac\n")
            append("    done\n")
            append("    echo \"\$n \$u\"\n")
            append("}\n")
            append("for p in \$tree; do\n")
            append("    [ \"\$signals\" = 1 ] || break\n")
            append("    kill -9 \"\$p\" 2>/dev/null\n")
            append("done\n")
            // A child forked between the grep and the kill is caught by the next
            // pass: each pass is one grep, so repeating it is cheap.
            append("marked=\"\"; i=0\n")
            append("while [ \"\$i\" -lt 5 ]; do\n")
            append("    scan_marked\n")
            append("    [ -z \"\$marked\" ] && break\n")
            append("    for p in \$marked; do\n")
            append("        [ \"\$signals\" = 1 ] || break\n")
            append("        marker_of \"\$p\"; mrc=\$?\n")
            // Never signal without a fresh proof, and never call it stopped
            // when the proof could not be read.
            append("        case \"\$mrc\" in 0) kill -9 \"\$p\" 2>/dev/null ;; 2) unk=1 ;; esac\n")
            append("    done\n")
            // A killed process that is not reaped yet is a zombie, and a zombie
            // is dead: stop as soon as the set holds no live process.
            append("    any=0\n")
            append("    for p in \$marked; do\n")
            append("        [ \"\$(alive_state \"\$p\")\" = alive ] && { any=1; break; }\n")
            append("    done\n")
            append("    [ \"\$any\" = 0 ] && break\n")
            append("    sleep 0.1\n")
            append("    i=\$((i+1))\n")
            append("done\n")
            append("n=1; i=0\n")
            append("while [ \"\$i\" -lt 5 ]; do\n")
            append("    set -- \$(count_alive)\n")
            append("    n=\$1\n")
            append("    [ \"\${2:-0}\" = 1 ] && unk=1\n")
            append("    [ \"\$n\" = 0 ] && break\n")
            append("    sleep 0.1\n")
            append("    i=\$((i+1))\n")
            append("done\n")
            append("echo \"IDENTITY=\$ident\"\n")
            append("echo \"FROZEN=\$frozen\"\n")
            append("echo \"UNKNOWN=\$unk\"\n")
            append("echo \"ALIVE=\$n\"\n")
        }
    }

    /**
     * The argv handed to the su binary.
     *
     * Magisk's `su` concatenates every argument after `-c` into one command
     * string, so the command is passed as exactly one argument: anything appended
     * after it would be glued onto the end of the script instead of becoming a
     * positional parameter.
     */
    internal fun commandLine(command: String): List<String> {
        require(arguments.isNotEmpty() && arguments.last() == "-c") {
            "the last su argument must be -c"
        }
        return listOf(binary) + arguments + listOf(command)
    }

    private fun newToken(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return "cg" + bytes.joinToString("") { "%02x".format(it) }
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
        private val TOKEN_PATTERN = Regex("^cg[0-9a-f]{32}$")
        private val secureRandom = java.security.SecureRandom()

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

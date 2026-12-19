package dev.cellguard.app.engine

import java.io.File

/**
 * A shell whose post-command sweep sees what root sees on a device.
 *
 * The sweep greps every `/proc/<pid>/environ`. On a phone it runs as root, and
 * every environ it has to account for is readable; in a JVM test the harness is
 * an ordinary user and `grep` reports "Permission denied" for every process of
 * another user. The engine's rule is that an error about a file that still
 * exists is a missing proof, so an unprivileged harness would answer UNKNOWN for
 * every command — a fact about the harness, not about the engine.
 *
 * This wrapper puts a `grep` on PATH that only ever looks at the environs this
 * user owns: exactly the population root sees on a device. The real grep still
 * runs, over real files, and its exit code is still the one the sweep reads.
 */
internal object RootViewShell {

    private fun realGrep(): String =
        System.getenv("PATH").orEmpty().split(':').filter { it.isNotEmpty() }
            .map { File(it, "grep") }
            .firstOrNull { it.canExecute() && it.isFile }
            ?.absolutePath
            ?: "/bin/grep"

    private val dir: File by lazy {
        val dir = File.createTempFile("cg-rootview", "").apply { delete(); mkdirs(); deleteOnExit() }
        val grep = realGrep()
        // The real grep is named by path: called as `grep`, it would find this
        // very wrapper first and loop.
        File(dir, "grep").apply {
            writeText(
                """
                #!/bin/sh
                # -qa is the marker re-read of a single file the scan already
                # returned: read it as it is.
                if [ "${'$'}{1:-}" = "-qa" ]; then exec $grep "${'$'}@"; fi
                pat=${'$'}{3:-}; shift 3
                files=""
                me=${'$'}(id -u)
                # Ownership by uid, not `[ -O ]`: dash does not implement -O and
                # treats it as a non-empty string, which would let every process
                # of every user through and make the sweep answer UNKNOWN.
                for f in "${'$'}@"; do
                    owner=${'$'}(stat -c %u "${'$'}f" 2>/dev/null)
                    [ "${'$'}owner" = "${'$'}me" ] && files="${'$'}files ${'$'}f"
                done
                [ -n "${'$'}files" ] || exit 1
                # Every path is a /proc entry: no space can break this list.
                exec $grep -la -- "${'$'}pat" ${'$'}files
                """.trimIndent() + "\n",
            )
            setExecutable(true)
        }
        File(dir, "sh").apply {
            writeText(
                "#!/bin/sh\nPATH=\"${dir.path}:${'$'}PATH\"; export PATH\nexec /bin/sh \"${'$'}@\"\n",
            )
            setExecutable(true)
        }
        dir
    }

    /** The wrapper shell: `RootShell(binary = binary(), arguments = listOf("-c"))`. */
    fun binary(): String = File(dir, "sh").absolutePath

    /** A PATH whose `grep` is the root-view one. */
    fun path(): String = "${dir.path}:${System.getenv("PATH").orEmpty()}"
}

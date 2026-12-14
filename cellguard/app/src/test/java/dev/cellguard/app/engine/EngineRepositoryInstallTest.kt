package dev.cellguard.app.engine

import dev.cellguard.app.data.engine.EngineRepository
import dev.cellguard.app.data.root.RootShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The module installer runs as root and prints its verdict on the last line. A
 * reply that hit the memory cap may have lost that line, so it must never be
 * read as a success.
 */
class EngineRepositoryInstallTest {

    private fun result(
        output: String,
        exitCode: Int = 0,
        truncated: Boolean = false,
        timedOut: Boolean = false,
    ) = RootShell.ShellResult(exitCode, output, timedOut = timedOut, truncated = truncated)

    @Test
    fun `an install whose command never stopped is refused`() {
        // Something the installer started survived the cancellation: its verdict
        // is not the verdict of a finished install.
        val outcome = EngineRepository.installOutcome(
            RootShell.ShellResult(0, "RESULT=ok", descendants = RootShell.Descendants.STILL_ALIVE),
        )
        assertFalse(outcome.ok)
        assertEquals("descendants_still_alive", outcome.error)
    }

    @Test
    fun `a complete successful install is accepted`() {
        val outcome = EngineRepository.installOutcome(result("installed\nRESULT=ok"))
        assertTrue(outcome.ok)
    }

    @Test
    fun `a truncated install is refused even when it printed ok`() {
        val outcome = EngineRepository.installOutcome(result("RESULT=ok\n", truncated = true))
        assertFalse(outcome.ok)
        assertEquals("truncated", outcome.error)
    }

    @Test
    fun `a failed install is refused`() {
        val outcome = EngineRepository.installOutcome(
            result("RESULT=error\nERROR=bad_module", exitCode = 1),
        )
        assertFalse(outcome.ok)
        assertEquals("bad_module", outcome.error)
    }

    @Test
    fun `a failed install without a printed verdict still fails`() {
        val outcome = EngineRepository.installOutcome(result("", exitCode = 1))
        assertFalse(outcome.ok)
        assertEquals("missing_result", outcome.error)
    }

    @Test
    fun `a timed out install is refused`() {
        val outcome = EngineRepository.installOutcome(result("RESULT=ok", timedOut = true))
        assertFalse(outcome.ok)
        assertEquals("timeout", outcome.error)
    }

    @Test
    fun `an ambiguous install reply is refused`() {
        val outcome = EngineRepository.installOutcome(result("RESULT=ok\nRESULT=error"))
        assertFalse(outcome.ok)
    }
}

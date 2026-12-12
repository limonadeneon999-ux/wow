package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.EngineDumpParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EngineDumpParserTest {

    private val dump = """
        CELLGUARD DIAGNOSTIC DUMP
        time=2026-12-07
        version=1.0.6
        enabled=1
        --- config ---
        config_gen=gen-1
        CELLGUARD 1
        enabled=1
        mode=reject
        blocked=10123
        blocked=10145
        --- interfaces ---
        rmnet_data0
        --- links ---
        blocked=10999
        RESULT=ok
    """.trimIndent()

    @Test
    fun `extracts the blocked uids of the config section only`() {
        assertEquals(listOf(10123, 10145), EngineDumpParser.blockedUids(dump))
    }

    @Test
    fun `the dump carries the generation it was read with`() {
        assertEquals("gen-1", EngineDumpParser.config(dump)!!.configGen)
    }

    @Test
    fun `a dump without a configuration generation is unknown`() {
        assertNull(EngineDumpParser.config(dump.replace("config_gen=gen-1\n", "")))
        // A generation the engine could not read is not a generation.
        assertNull(EngineDumpParser.config(dump.replace("config_gen=gen-1", "config_gen=racy")))
        assertNull(EngineDumpParser.config(dump.replace("config_gen=gen-1", "config_gen=none")))
    }

    @Test
    fun `an absent config section is unknown, never empty`() {
        assertNull(EngineDumpParser.blockedUids("no config here"))
        assertNull(EngineDumpParser.blockedUids(""))
        assertNull(EngineDumpParser.blockedUids("--- config ---\nblocked=10123\nRESULT=ok"))
    }

    @Test
    fun `a truncated dump is unknown`() {
        // No RESULT=ok marker: the dump may have been cut before the config.
        val truncated = "--- config ---\nblocked=10123\n--- interfaces ---\n"
        assertNull(EngineDumpParser.blockedUids(truncated))
    }

    @Test
    fun `an empty configuration is an empty list, not an unknown`() {
        val text = "--- config ---\nconfig_gen=gen-1\nCELLGUARD 1\nenabled=1\nmode=reject\n--- interfaces ---\nRESULT=ok\n"
        assertEquals(emptyList<Int>(), EngineDumpParser.blockedUids(text))
    }

    @Test
    fun `a malformed or duplicated entry makes the dump unusable`() {
        val malformed = "--- config ---\nconfig_gen=g\nblocked=10123\nblocked=abc\n--- interfaces ---\nRESULT=ok\n"
        assertNull(EngineDumpParser.blockedUids(malformed))
        val duplicated = "--- config ---\nconfig_gen=g\nblocked=10123\nblocked=10123\n--- interfaces ---\nRESULT=ok\n"
        assertNull(EngineDumpParser.blockedUids(duplicated))
    }

    @Test
    fun `a non application uid makes the dump unusable`() {
        val systemUid = "--- config ---\nconfig_gen=g\nblocked=1000\n--- interfaces ---\nRESULT=ok\n"
        assertNull(EngineDumpParser.blockedUids(systemUid))
        val unknownLine = "--- config ---\nconfig_gen=g\nfoo=bar\n--- interfaces ---\nRESULT=ok\n"
        assertNull(EngineDumpParser.blockedUids(unknownLine))
    }
}

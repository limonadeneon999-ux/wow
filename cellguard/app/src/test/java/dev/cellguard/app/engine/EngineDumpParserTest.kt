package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.EngineDumpParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineDumpParserTest {

    private val dump = """
        CELLGUARD DIAGNOSTIC DUMP
        time=2026-12-07
        version=1.0.1
        enabled=1
        --- config ---
        CELLGUARD 1
        enabled=1
        mode=reject
        blocked=10123
        blocked=10145
        --- interfaces ---
        rmnet_data0
        --- links ---
        blocked=10999
    """.trimIndent()

    @Test
    fun `extracts the blocked uids of the config section only`() {
        assertEquals(listOf(10123, 10145), EngineDumpParser.blockedUids(dump))
    }

    @Test
    fun `returns an empty list without a config section`() {
        assertTrue(EngineDumpParser.blockedUids("no config here").isEmpty())
        assertTrue(EngineDumpParser.blockedUids("").isEmpty())
    }

    @Test
    fun `ignores malformed and duplicate entries`() {
        val text = "--- config ---\nblocked=10123\nblocked=abc\nblocked=10123\n--- interfaces ---\n"
        assertEquals(listOf(10123), EngineDumpParser.blockedUids(text))
    }
}

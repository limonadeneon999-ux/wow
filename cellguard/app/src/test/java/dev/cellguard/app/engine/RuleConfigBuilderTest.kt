package dev.cellguard.app.engine

import dev.cellguard.app.core.engine.RuleConfigBuilder
import dev.cellguard.app.core.model.BlockMode
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleConfigBuilderTest {

    @Test
    fun `builds header and flags`() {
        val config = RuleConfigBuilder.build(enabled = true, mode = BlockMode.REJECT, uids = listOf(10123))
        val lines = config.lines().filter { it.isNotBlank() }
        assertEquals("CELLGUARD 1", lines[0])
        assertEquals("enabled=1", lines[1])
        assertEquals("mode=reject", lines[2])
        assertEquals("blocked=10123", lines[3])
    }

    @Test
    fun `disabled engine still writes a valid header`() {
        val config = RuleConfigBuilder.build(enabled = false, mode = BlockMode.DROP, uids = emptyList())
        assertEquals(
            listOf("CELLGUARD 1", "enabled=0", "mode=drop"),
            config.lines().filter { it.isNotBlank() },
        )
    }

    @Test
    fun `uids are sorted deduplicated and validated`() {
        val config = RuleConfigBuilder.build(
            enabled = true,
            mode = BlockMode.REJECT,
            uids = listOf(10500, 10123, 10500, 0, 1000, 99999, 10123),
        )
        val blocked = config.lines().filter { it.startsWith("blocked=") }
        assertEquals(listOf("blocked=10123", "blocked=10500"), blocked)
    }

    @Test
    fun `every line is newline terminated`() {
        val config = RuleConfigBuilder.build(true, BlockMode.REJECT, listOf(10001))
        assertEquals(4, config.count { it == '\n' })
    }
}

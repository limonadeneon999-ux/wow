package com.orbit.pedometer.walk

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OrphanDraftsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 1_800_000_000_000L

    @Test
    fun `un brouillon ancien est supprime`() {
        val dir = tempFolder.newFolder()
        val old = File(dir, "walk-draft-route.txt").apply { writeText("x") }
        old.setLastModified(now - 30L * 24 * 60 * 60 * 1000)

        assertEquals(1, OrphanDrafts.purge(dir, now))
        assertFalse(old.exists())
    }

    @Test
    fun `un brouillon recent est conserve`() {
        val dir = tempFolder.newFolder()
        val recent = File(dir, "walk-draft-stats.json").apply { writeText("{}") }
        recent.setLastModified(now - 60_000L)

        assertEquals(0, OrphanDrafts.purge(dir, now))
        assertTrue(recent.exists())
    }

    @Test
    fun `les fichiers sans rapport ne sont jamais touches`() {
        val dir = tempFolder.newFolder()
        val other = File(dir, "orbit.preferences_pb").apply { writeText("x") }
        other.setLastModified(now - 365L * 24 * 60 * 60 * 1000)

        assertEquals(0, OrphanDrafts.purge(dir, now))
        assertTrue(other.exists())
    }

    @Test
    fun `un dossier absent ne provoque pas d erreur`() {
        assertEquals(0, OrphanDrafts.purge(File(tempFolder.root, "absent"), now))
    }
}

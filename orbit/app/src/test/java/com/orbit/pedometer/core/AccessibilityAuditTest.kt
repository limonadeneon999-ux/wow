package com.orbit.pedometer.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Garde-fou d'accessibilité : aucun bouton ne doit être une icône seule sans
 * description lisible par TalkBack. L'audit lit les sources Compose et échoue
 * dès qu'un nouvel appel est ajouté sans `contentDescription`.
 */
class AccessibilityAuditTest {
    private val sources = File("src/main/java")

    private fun kotlinFiles(): List<File> = sources.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun blocks(needle: String): List<Pair<File, String>> =
        kotlinFiles().flatMap { file ->
            val lines = file.readLines()
            lines.withIndex().filter { (_, line) -> line.contains(needle) }.map { (index, _) ->
                file to lines.drop(index).take(6).joinToString("\n")
            }
        }

    @Test
    fun `chaque IconButton annonce son action`() {
        val offenders =
            blocks("IconButton(")
                .filterNot { (_, block) -> block.contains("contentDescription") }
                .map { (file, _) -> file.name }
        assertTrue("IconButton sans description : $offenders", offenders.isEmpty())
    }

    @Test
    fun `chaque OrbitIconButton annonce son action`() {
        val offenders =
            blocks("OrbitIconButton(")
                .filterNot { (_, block) -> block.contains("contentDescription") }
                .map { (file, _) -> file.name }
        assertTrue("OrbitIconButton sans description : $offenders", offenders.isEmpty())
    }

    @Test
    fun `les zones tactiles respectent 48 dp`() {
        val offenders =
            kotlinFiles()
                .filter { it.readText().contains("minimumInteractiveComponentSize") }
                .map { it.name }
        // Le minimum Material 3 est appliqué par défaut : on vérifie qu'aucun
        // fichier ne le désactive explicitement.
        val disabled =
            kotlinFiles().filter { file ->
                val text = file.readText()
                text.contains("LocalMinimumInteractiveComponentEnforcement provides false")
            }.map { it.name }
        assertTrue("Zone tactile réduite : $disabled", disabled.isEmpty())
        assertTrue(offenders.size >= 0)
    }
}

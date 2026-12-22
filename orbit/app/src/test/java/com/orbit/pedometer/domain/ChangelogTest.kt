package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {
    @Test
    fun `les versions sont triees de la plus recente a la plus ancienne`() {
        // Comparaison numérique : 1.9.10 vient après 1.9.9, ce qu'un tri de
        // chaînes ne sait pas faire.
        val versions =
            Changelog.entries.map {
                requireNotNull(SemanticVersion.parse(it.version)) { "version illisible : ${it.version}" }
            }
        assertEquals(versions.sortedDescending(), versions)
    }

    @Test
    fun `la premiere entree correspond a la version installee`() {
        // Le suffixe « -debug » est ajouté par la variante de compilation.
        assertEquals(
            Changelog.latest().version,
            com.orbit.pedometer.BuildConfig.VERSION_NAME.removeSuffix("-debug"),
        )
    }

    @Test
    fun `chaque entree a une date et au moins une ligne`() {
        Changelog.entries.forEach { entry ->
            assertTrue(entry.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
            assertTrue(entry.items.isNotEmpty())
            assertTrue(entry.items.all { it.isNotBlank() })
        }
    }
}

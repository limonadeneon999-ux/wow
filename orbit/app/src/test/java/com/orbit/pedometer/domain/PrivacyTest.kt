package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyTest {

    @Test
    fun `chaque section est renseignee`() {
        assertTrue(Privacy.sections.size >= 5)
        Privacy.sections.forEach {
            assertTrue(it.title.isNotBlank())
            assertTrue(it.body.length > 40)
        }
    }

    @Test
    fun `la politique decrit les engagements reels`() {
        val text = Privacy.sections.joinToString(" ") { it.title + " " + it.body }
        assertTrue(text.contains("hors ligne"))
        assertTrue(text.contains("Aucune publicité"))
        assertTrue(text.contains("ACTIVITY_RECOGNITION"))
        assertTrue(text.contains("OpenStreetMap"))
        assertTrue(text.contains("ODbL"))
        assertTrue(text.contains("supprimer"))
    }

    @Test
    fun `la politique ne promet ni cloud ni compte`() {
        val text = Privacy.sections.joinToString(" ") { it.body }.lowercase()
        assertTrue(!text.contains("synchronisation cloud"))
        assertTrue(!text.contains("créez un compte"))
    }

    @Test
    fun `la version de la politique suit celle de l application`() {
        val appVersion = com.orbit.pedometer.BuildConfig.VERSION_NAME.removeSuffix("-debug")
        assertEquals(appVersion, Privacy.VERSION)
        assertEquals(Privacy.VERSION, Changelog.latest().version)
    }
}

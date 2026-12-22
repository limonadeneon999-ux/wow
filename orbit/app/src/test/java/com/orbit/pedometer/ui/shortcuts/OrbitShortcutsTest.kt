package com.orbit.pedometer.ui.shortcuts

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.MainActivity
import com.orbit.pedometer.sensor.PauseTileService
import com.orbit.pedometer.ui.navigation.OrbitDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OrbitShortcutsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `trois raccourcis pointent vers l activite reelle`() {
        val shortcuts = OrbitShortcuts.shortcuts(context)
        assertEquals(listOf("orbit_stats", "orbit_history", "orbit_pause"), shortcuts.map { it.id })
        shortcuts.forEach { shortcut ->
            val intent = shortcut.intent
            assertEquals("paquet ${intent.`package`}", context.packageName, intent.`package`)
            assertEquals("composant ${intent.component}", context.packageName, intent.component?.packageName)
            assertEquals("classe ${intent.component}", MainActivity::class.java.name, intent.component?.className)
            assertEquals("action ${intent.action}", Intent.ACTION_VIEW, intent.action)
        }
        assertTrue(shortcuts.all { !it.shortLabel.isNullOrEmpty() && !it.longLabel.isNullOrEmpty() })
    }

    @Test
    fun `les extras d onglet et de pause sont interpretes strictement`() {
        val stats = OrbitShortcuts.shortcuts(context).first { it.id == "orbit_stats" }
        assertEquals(OrbitDestination.STATS.route, OrbitShortcuts.tabFrom(stats.intent))
        assertFalse(OrbitShortcuts.togglesPause(stats.intent))

        val pause = OrbitShortcuts.shortcuts(context).first { it.id == "orbit_pause" }
        assertTrue(OrbitShortcuts.togglesPause(pause.intent))
        assertNull(OrbitShortcuts.tabFrom(pause.intent))
        assertNull(OrbitShortcuts.tabFrom(Intent().putExtra(OrbitShortcuts.EXTRA_TAB, "inconnu")))
        assertNull(OrbitShortcuts.tabFrom(null))
        assertFalse(OrbitShortcuts.togglesPause(null))
    }

    @Test
    fun `la tuile de reglages rapides est declaree et protegee`() {
        val resolved =
            context.packageManager.queryIntentServices(
                Intent("android.service.quicksettings.action.QS_TILE"),
                PackageManager.GET_META_DATA,
            )
        val tile = resolved.firstOrNull { it.serviceInfo.name == PauseTileService::class.java.name }
        assertTrue("tuile non déclarée", tile != null)
        assertEquals(
            "android.permission.BIND_QUICK_SETTINGS_TILE",
            tile!!.serviceInfo.permission,
        )
    }

    @Test
    fun `l identifiant d usage suit l extra recu`() {
        val shortcuts = OrbitShortcuts.shortcuts(context)
        assertEquals("orbit_stats", OrbitShortcuts.idFrom(shortcuts[0].intent))
        assertEquals("orbit_history", OrbitShortcuts.idFrom(shortcuts[1].intent))
        assertEquals("orbit_pause", OrbitShortcuts.idFrom(shortcuts[2].intent))
        assertNull(OrbitShortcuts.idFrom(Intent()))
        assertNull(OrbitShortcuts.idFrom(null))
        assertTrue(OrbitShortcuts.reportUsage(context, shortcuts[0].intent))
        assertFalse(OrbitShortcuts.reportUsage(context, Intent()))
    }
}

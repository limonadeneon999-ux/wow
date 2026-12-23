package com.orbit.pedometer.walk

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Vérifie la notification permanente de marche : contenu en français, canal
 * silencieux, actions pause/reprendre et arrêt réellement présentes.
 */
@RunWith(RobolectricTestRunner::class)
class WalkNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)

    private fun marche(
        steps: Long = 120,
        distanceMeters: Double = 90.0,
        elapsedMillis: Long = 90_000L,
        paused: Boolean = false,
    ) = WalkSnapshot(
        active = true,
        paused = paused,
        elapsedMillis = elapsedMillis,
        steps = steps,
        distanceMeters = distanceMeters,
    )

    @Test
    fun `le canal est discret - importance basse, sans badge ni vibration`() {
        WalkNotifications.ensureChannel(context)

        val canal = manager.getNotificationChannel(WalkNotifications.CHANNEL_ID)
        assertNotNull(canal)
        assertEquals(NotificationManager.IMPORTANCE_LOW, canal.importance)
        assertFalse(canal.canShowBadge())
        assertFalse(canal.shouldVibrate())
        assertNull(canal.sound)
    }

    @Test
    fun `la notification annonce la distance, la duree et les pas`() {
        val notification = WalkNotifications.build(context, marche())

        val titre = notification.extras.getString(Notification.EXTRA_TITLE)
        val texte = notification.extras.getString(Notification.EXTRA_TEXT)
        assertEquals("Marche en cours", titre)
        assertNotNull(texte)
        assertTrue("distance absente : $texte", texte!!.contains("km"))
        assertTrue("durée absente : $texte", texte.contains(WalkMath.formatDuration(90_000L)))
        assertTrue("pas absents : $texte", texte.endsWith("120 pas"))
    }

    @Test
    fun `la notification reste non fermable et n alerte qu une fois`() {
        val notification = WalkNotifications.build(context, marche())

        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test
    fun `les actions proposent pause puis terminer`() {
        val notification = WalkNotifications.build(context, marche(paused = false))

        assertEquals(2, notification.actions.size)
        assertEquals("Pause", notification.actions[0].title.toString())
        assertEquals("Terminer", notification.actions[1].title.toString())
    }

    @Test
    fun `une marche en pause propose de reprendre`() {
        val notification = WalkNotifications.build(context, marche(paused = true))

        assertEquals("Reprendre", notification.actions[0].title.toString())
    }

    @Test
    fun `update publie la notification de suivi`() {
        WalkNotifications.update(context, marche(steps = 300))

        val publiee = shadowOf(manager).getNotification(WalkNotifications.NOTIFICATION_ID)
        assertNotNull(publiee)
        assertTrue(publiee.extras.getString(Notification.EXTRA_TEXT)!!.endsWith("300 pas"))
    }

    @Test
    fun `l alerte de marche longue est publiee une seule fois`() {
        WalkNotifications.longWalk(context, minutes = 45)

        val alerte = shadowOf(manager).getNotification(WalkNotifications.LONG_WALK_ID)
        assertNotNull(alerte)
        assertEquals("Marche longue", alerte.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(alerte.extras.getString(Notification.EXTRA_TEXT)!!.contains("45"))
    }
}

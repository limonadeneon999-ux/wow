package com.orbit.pedometer.sensor

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.domain.Fr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Les actions de la notification sont construites puis inspectées : une action
 * muette (mauvais PendingIntent, libellé vide) ne serait visible qu'en test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TrackingNotificationActionsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `le suivi actif propose suspendre, une heure et les statistiques`() {
        val notification =
            TrackingNotifications.tracking(
                context,
                steps = 1_234,
                goal = 8_000,
                paused = false,
                hasSensor = true,
            )

        val titles = notification.actions.map { it.title.toString() }
        assertEquals(listOf("Suspendre", "1 h", "Stats"), titles)
        notification.actions.forEach { assertTrue(it.actionIntent != null) }
    }

    @Test
    fun `le suivi en pause propose reprendre`() {
        val notification =
            TrackingNotifications.tracking(
                context,
                steps = 1_234,
                goal = 8_000,
                paused = true,
                hasSensor = true,
            )

        assertEquals("Reprendre", notification.actions.first().title.toString())
    }

    @Test
    fun `le texte affiche les pas reels sans valeur inventee`() {
        val notification =
            TrackingNotifications.tracking(
                context,
                steps = 1_234,
                goal = 8_000,
                paused = false,
                hasSensor = true,
            )

        val text = notification.extras.getCharSequence("android.text").toString()
        assertTrue(text.contains(Fr.number(1_234)))
        assertTrue(text.contains(Fr.number(8_000)))
    }

    @Test
    fun `un appareil sans capteur est annonce clairement`() {
        val notification =
            TrackingNotifications.tracking(
                context,
                steps = 0,
                goal = 8_000,
                paused = false,
                hasSensor = false,
            )

        val text = notification.extras.getCharSequence("android.text").toString()
        assertTrue(text.contains("Aucun capteur"))
    }
}

package com.orbit.pedometer.sensor

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Bilan du soir, rappel de données manquantes et annonce d'objectif atteint :
 * trois messages visibles par l'utilisateur, construits à partir des
 * ressources françaises et publiés sur le bon canal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TrackingSummaryNotificationsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val manager: NotificationManager get() = context.getSystemService(NotificationManager::class.java)

    private fun texte(notification: Notification): String = notification.extras.getString(Notification.EXTRA_TEXT).orEmpty()

    @Test
    fun `les trois canaux sont crees avec la bonne importance`() {
        TrackingNotifications.ensureChannels(context)

        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            manager.getNotificationChannel(TrackingNotifications.CHANNEL_TRACKING).importance,
        )
        assertEquals(
            NotificationManager.IMPORTANCE_DEFAULT,
            manager.getNotificationChannel(TrackingNotifications.CHANNEL_ACHIEVEMENTS).importance,
        )
        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            manager.getNotificationChannel(TrackingNotifications.CHANNEL_SUMMARY).importance,
        )
    }

    @Test
    fun `le bilan du soir affiche les pas reels et le pourcentage`() {
        TrackingNotifications.dailySummary(context, steps = 4_321, goal = 8_000)

        val bilan = shadowOf(manager).getNotification(TrackingNotifications.SUMMARY_ID)
        assertNotNull(bilan)
        assertEquals(context.getString(R.string.summary_title), bilan.extras.getString(Notification.EXTRA_TITLE))
        val corps = texte(bilan)
        assertTrue("pas absents : $corps", corps.contains(Fr.number(4_321)))
        assertTrue("pourcentage absent : $corps", corps.contains("54"))
    }

    @Test
    fun `le pourcentage du bilan est plafonne a 999`() {
        TrackingNotifications.dailySummary(context, steps = 100_000, goal = 500)

        val corps = texte(shadowOf(manager).getNotification(TrackingNotifications.SUMMARY_ID))
        assertTrue("plafond absent : $corps", corps.contains("999"))
        assertTrue("valeur non plafonnée : $corps", !corps.contains("20000"))
    }

    @Test
    fun `sans objectif le bilan affiche zero pour cent`() {
        TrackingNotifications.dailySummary(context, steps = 700, goal = 0)

        val corps = texte(shadowOf(manager).getNotification(TrackingNotifications.SUMMARY_ID))
        assertTrue("pourcentage absent : $corps", corps.contains("0"))
        assertTrue("pas absents : $corps", corps.contains(Fr.number(700)))
    }

    @Test
    fun `le rappel de donnees manquantes reprend le message fourni`() {
        val message = "Aucun pas enregistré depuis 3 jours. Vérifiez le suivi."

        TrackingNotifications.dataGap(context, message)

        val rappel = shadowOf(manager).getNotification(TrackingNotifications.SUMMARY_ID)
        assertNotNull(rappel)
        assertEquals(message, texte(rappel))
        assertEquals(context.getString(R.string.summary_title), rappel.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun `l objectif atteint annonce les pas et l objectif en francais`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        TrackingNotifications.goalReached(context, steps = 8_040, goal = 8_000)

        val annonce = shadowOf(manager).getNotification(TrackingNotifications.GOAL_ID)
        assertNotNull(annonce)
        assertEquals("Objectif atteint", annonce.extras.getString(Notification.EXTRA_TITLE))
        val corps = texte(annonce)
        assertTrue("pas absents : $corps", corps.contains(Fr.number(8_040)))
        assertTrue("objectif absent : $corps", corps.contains(Fr.number(8_000)))
        assertTrue("formule de félicitation absente : $corps", corps.contains("Bravo"))
    }

    @Test
    fun `l objectif atteint respecte le refus des notifications`() {
        TrackingNotifications.goalReached(context, steps = 9_000, goal = 8_000)

        assertNull(shadowOf(manager).getNotification(TrackingNotifications.GOAL_ID))
    }
}

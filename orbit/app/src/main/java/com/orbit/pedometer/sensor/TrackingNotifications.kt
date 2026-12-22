package com.orbit.pedometer.sensor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.orbit.pedometer.MainActivity
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr

object TrackingNotifications {
    const val CHANNEL_TRACKING = "orbit_tracking"
    const val CHANNEL_ACHIEVEMENTS = "orbit_achievements"
    const val TRACKING_ID = 1001
    const val GOAL_ID = 1002

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val tracking = NotificationChannel(
            CHANNEL_TRACKING,
            "Suivi des pas",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notification discrète du suivi en arrière-plan."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val achievements = NotificationChannel(
            CHANNEL_ACHIEVEMENTS,
            "Objectifs et réussites",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Messages lorsque vous atteignez votre objectif quotidien."
        }

        manager.createNotificationChannel(tracking)
        manager.createNotificationChannel(achievements)
    }

    fun tracking(
        context: Context,
        steps: Long,
        goal: Int,
        paused: Boolean,
        hasSensor: Boolean,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, StepTrackingService::class.java).setAction(StepTrackingService.ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val text = when {
            !hasSensor -> "Aucun capteur de pas détecté sur cet appareil"
            paused -> "Suivi suspendu — reprenez quand vous voulez"
            goal > 0 -> "${Fr.number(steps)} pas aujourd'hui · objectif ${Fr.number(goal)}"
            else -> "${Fr.number(steps)} pas aujourd'hui"
        }

        return NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("ORBIT")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                0,
                if (paused) "Reprendre" else "Suspendre",
                toggleIntent,
            )
            .build()
    }

    fun goalReached(context: Context, steps: Long, goal: Int) {
        val openIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Objectif atteint")
            .setContentText("${Fr.number(steps)} pas sur un objectif de ${Fr.number(goal)}. Bravo !")
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (ActivityRecognitionPermission.canPostNotifications(context)) {
            manager.notify(GOAL_ID, notification)
        }
    }

    fun notifyTracking(context: Context, notification: Notification) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(TRACKING_ID, notification)
    }
}

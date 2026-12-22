package com.orbit.pedometer.walk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.orbit.pedometer.MainActivity
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.walk.WalkMath
import com.orbit.pedometer.domain.walk.WalkSnapshot

/** Notification permanente de la marche : discrète, informative, actionnable. */
object WalkNotifications {
    const val CHANNEL_ID = "orbit_marche"
    const val NOTIFICATION_ID = 42

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.walk_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.walk_notification_channel_desc)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
        manager.createNotificationChannel(channel)
    }

    const val LONG_WALK_ID = 43

    /** Rappel unique de marche longue : discret, sans son ni vibration. */
    fun longWalk(
        context: Context,
        minutes: Long,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)
        val notification =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.long_walk_title))
                .setContentText(com.orbit.pedometer.domain.LongWalkAlert.message(minutes))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        3,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(LONG_WALK_ID, notification)
        }
    }

    fun build(
        context: Context,
        snapshot: WalkSnapshot,
    ): Notification {
        val openApp =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val toggleAction =
            if (snapshot.paused) {
                NotificationCompat.Action(
                    0,
                    context.getString(R.string.walk_resume),
                    serviceIntent(context, WalkSessionService.ACTION_RESUME, 1),
                )
            } else {
                NotificationCompat.Action(
                    0,
                    context.getString(R.string.walk_pause),
                    serviceIntent(context, WalkSessionService.ACTION_PAUSE, 2),
                )
            }

        val text =
            context.getString(
                R.string.walk_notification_text,
                Fr.kilometers(snapshot.distanceKm),
                WalkMath.formatDuration(snapshot.elapsedMillis),
                Fr.number(snapshot.steps),
            )

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.walk_notification_title))
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(toggleAction)
            .addAction(
                NotificationCompat.Action(
                    0,
                    context.getString(R.string.walk_stop),
                    serviceIntent(context, WalkSessionService.ACTION_STOP, 3),
                ),
            )
            .build()
    }

    fun update(
        context: Context,
        snapshot: WalkSnapshot,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, build(context, snapshot))
        } catch (_: SecurityException) {
            // Notification masquée par l'utilisateur : la marche continue.
        }
    }

    private fun serviceIntent(
        context: Context,
        action: String,
        requestCode: Int,
    ): PendingIntent =
        PendingIntent.getService(
            context,
            requestCode,
            Intent(context, WalkSessionService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

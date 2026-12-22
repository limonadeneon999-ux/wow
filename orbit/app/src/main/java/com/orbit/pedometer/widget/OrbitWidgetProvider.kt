package com.orbit.pedometer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.orbit.pedometer.MainActivity
import com.orbit.pedometer.OrbitApplication
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.domain.Distance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget d'écran d'accueil : pas du jour, objectif et distance estimée.
 * Il lit la même base locale que l'application, sans réseau ni compte.
 */
class OrbitWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        val app = context.applicationContext as? OrbitApplication
        if (app == null) {
            pending.finish()
            return
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = app.container.settingsRepository.current()
                val todaySteps = app.container.stepsRepository.todaySteps()
                val views = buildViews(context, todaySteps, settings.dailyGoal, settings.strideMeters)
                appWidgetManager.updateAppWidget(appWidgetIds, views)
            } catch (error: Exception) {
                // Un widget ne doit jamais faire planter le lanceur.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val MIN_UPDATE_INTERVAL_MS = 60_000L
        private var lastUpdateAt = 0L

        /**
         * Met à jour tous les widgets posés, sans réveiller le téléphone.
         * Limité à une fois par minute : le service de suivi met la
         * notification à jour toutes les 15 s, ce qui suffit largement.
         */
        fun requestUpdate(context: Context) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastUpdateAt < MIN_UPDATE_INTERVAL_MS) return
            lastUpdateAt = now
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, OrbitWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val intent = Intent(context, OrbitWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }

        fun buildViews(
            context: Context,
            steps: Long,
            goal: Int,
            strideMeters: Double,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_orbit)
            val progress = if (goal > 0) (steps * 100 / goal).coerceIn(0L, 100L).toInt() else 0
            views.setTextViewText(R.id.widget_steps, Fr.number(steps))
            views.setTextViewText(
                R.id.widget_goal,
                context.getString(R.string.widget_goal_line, Fr.number(goal.toLong())),
            )
            views.setProgressBar(R.id.widget_progress, 100, progress, false)
            views.setTextViewText(
                R.id.widget_caption,
                context.getString(
                    R.string.widget_caption,
                    Fr.kilometers(Distance.kilometers(steps, strideMeters)),
                    progress,
                ),
            )
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            return views
        }
    }
}

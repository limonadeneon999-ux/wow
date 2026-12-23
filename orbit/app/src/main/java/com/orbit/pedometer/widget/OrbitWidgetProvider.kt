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
import com.orbit.pedometer.data.prefs.ThemeMode
import com.orbit.pedometer.domain.Distance
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.sensor.StepTrackingService
import com.orbit.pedometer.ui.navigation.SETTINGS_ROUTE
import com.orbit.pedometer.ui.shortcuts.OrbitShortcuts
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
                val streak =
                    com.orbit.pedometer.domain.HistoryStats(
                        app.container.stepsRepository.snapshot(),
                        app.container.clock.today(),
                    ).currentStreak()
                val views =
                    buildViews(
                        context = context,
                        steps = todaySteps,
                        goal = settings.dailyGoal,
                        strideMeters = settings.strideMeters,
                        streak = streak,
                        dark = isDark(context, settings.theme),
                        paused = settings.trackingPaused,
                    )
                appWidgetManager.updateAppWidget(appWidgetIds, views)
            } catch (error: Exception) {
                // Un widget ne doit jamais faire planter le lanceur.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val MIN_UPDATE_INTERVAL_MS = WidgetRefreshPolicy.MIN_INTERVAL_MS
        private var lastUpdateAt = 0L

        /**
         * Met à jour tous les widgets posés, sans réveiller le téléphone.
         * Limité à une fois par minute : le service de suivi met la
         * notification à jour toutes les 15 s, ce qui suffit largement.
         */
        fun requestUpdate(
            context: Context,
            force: Boolean = false,
        ) {
            val now = android.os.SystemClock.elapsedRealtime()
            val allowed =
                WidgetRefreshPolicy.shouldBroadcast(
                    force = force,
                    screenOn = com.orbit.pedometer.core.ScreenState.isInteractive(context),
                    elapsedSinceLastMillis = now - lastUpdateAt,
                    minIntervalMillis = MIN_UPDATE_INTERVAL_MS,
                )
            if (!allowed) return
            lastUpdateAt = now
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, OrbitWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val intent =
                Intent(context, OrbitWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
            context.sendBroadcast(intent)
        }

        /** Le thème AUTO suit le système ; les deux autres sont explicites. */
        fun isDark(
            context: Context,
            mode: ThemeMode,
        ): Boolean =
            when (mode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM ->
                    (
                        context.resources.configuration.uiMode and
                            android.content.res.Configuration.UI_MODE_NIGHT_MASK
                    ) ==
                        android.content.res.Configuration.UI_MODE_NIGHT_YES
            }

        fun buildViews(
            context: Context,
            steps: Long,
            goal: Int,
            strideMeters: Double,
            streak: Int = 0,
            dark: Boolean = true,
            paused: Boolean = false,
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
            views.setTextViewText(
                R.id.widget_streak,
                if (streak > 0) context.getString(R.string.widget_streak, streak) else "",
            )
            views.setTextViewText(
                R.id.widget_brand,
                if (paused) context.getString(R.string.widget_resume) else context.getString(R.string.widget_brand),
            )

            val open =
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            views.setOnClickPendingIntent(R.id.widget_root, open)

            // Toucher l'objectif ouvre directement les réglages pour le changer.
            val goalSettings =
                PendingIntent.getActivity(
                    context,
                    6,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(OrbitShortcuts.EXTRA_TAB, SETTINGS_ROUTE)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            views.setOnClickPendingIntent(R.id.widget_goal, goalSettings)

            val toggle =
                PendingIntent.getService(
                    context,
                    7,
                    Intent(context, StepTrackingService::class.java)
                        .setAction(StepTrackingService.ACTION_TOGGLE_PAUSE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            views.setOnClickPendingIntent(R.id.widget_streak, toggle)

            applyTheme(context, views, dark)
            return views
        }

        /** Le widget suit le thème choisi dans l'application, pas celui du lanceur. */
        private fun applyTheme(
            context: Context,
            views: RemoteViews,
            dark: Boolean,
        ) {
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (dark) R.drawable.widget_background else R.drawable.widget_background_light,
            )
            val primary = if (dark) 0xFFF3F7FF.toInt() else 0xFF0B1526.toInt()
            val secondary = if (dark) 0xFF9AA9C6.toInt() else 0xFF44546F.toInt()
            val accent = if (dark) 0xFF7FE9FF.toInt() else 0xFF0A7C99.toInt()
            views.setTextColor(R.id.widget_steps, primary)
            views.setTextColor(R.id.widget_goal, secondary)
            views.setTextColor(R.id.widget_caption, secondary)
            views.setTextColor(R.id.widget_brand, accent)
            views.setTextColor(R.id.widget_streak, if (dark) 0xFF6FE3C8.toInt() else 0xFF0F7A63.toInt())
        }
    }
}

package com.orbit.pedometer.ui.shortcuts

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.orbit.pedometer.MainActivity
import com.orbit.pedometer.R
import com.orbit.pedometer.ui.navigation.OrbitDestination

/**
 * Raccourcis d'application construits à l'exécution : le nom de paquet réel est
 * celui du build en cours, ce qu'un fichier XML statique ne peut pas garantir
 * avec une variante suffixée.
 */
object OrbitShortcuts {
    const val EXTRA_TAB = "orbit.tab"
    const val EXTRA_ACTION = "orbit.action"
    const val ACTION_TOGGLE_PAUSE = "toggle_pause"

    fun shortcuts(context: Context): List<ShortcutInfoCompat> {
        val component = ComponentName(context, MainActivity::class.java)

        fun shortcut(
            id: String,
            shortLabel: Int,
            longLabel: Int,
            extraKey: String,
            extraValue: String,
        ): ShortcutInfoCompat {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    this.component = component
                    // paquet explicite : le lanceur résout toujours le bon build
                    setPackage(context.packageName)
                    putExtra(extraKey, extraValue)
                }
            return ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(context.getString(shortLabel))
                .setLongLabel(context.getString(longLabel))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_launcher_foreground))
                .setIntent(intent)
                .build()
        }
        return listOf(
            shortcut(
                "orbit_stats",
                R.string.shortcut_stats_short,
                R.string.shortcut_stats_long,
                EXTRA_TAB,
                OrbitDestination.STATS.route,
            ),
            shortcut(
                "orbit_history",
                R.string.shortcut_history_short,
                R.string.shortcut_history_long,
                EXTRA_TAB,
                OrbitDestination.HISTORY.route,
            ),
            shortcut(
                "orbit_pause",
                R.string.shortcut_pause_short,
                R.string.shortcut_pause_long,
                EXTRA_ACTION,
                ACTION_TOGGLE_PAUSE,
            ),
        )
    }

    /** Publie les raccourcis ; un échec du lanceur ne doit jamais planter l'app. */
    fun publish(context: Context): Boolean =
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts(context))
            true
        }.getOrDefault(false)

    /** Identifiant du raccourci d'origine, s'il est connu. */
    fun idFrom(intent: Intent?): String? {
        intent ?: return null
        return when {
            togglesPause(intent) -> "orbit_pause"
            else ->
                when (tabFrom(intent)) {
                    OrbitDestination.STATS.route -> "orbit_stats"
                    OrbitDestination.HISTORY.route -> "orbit_history"
                    else -> null
                }
        }
    }

    /** Signale l'usage réel : le lanceur peut alors classer les raccourcis. */
    fun reportUsage(
        context: Context,
        intent: Intent?,
    ): Boolean {
        val id = idFrom(intent) ?: return false
        return runCatching { ShortcutManagerCompat.reportShortcutUsed(context, id) }
            .isSuccess
    }

    /** Onglet demandé par un raccourci, ou null. */
    fun tabFrom(intent: Intent?): String? {
        val route = intent?.getStringExtra(EXTRA_TAB) ?: return null
        return OrbitDestination.entries.firstOrNull { it.route == route }?.route
    }

    fun togglesPause(intent: Intent?): Boolean = intent?.getStringExtra(EXTRA_ACTION) == ACTION_TOGGLE_PAUSE
}

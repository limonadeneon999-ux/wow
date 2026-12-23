package com.orbit.pedometer.core

import android.content.Context
import android.os.PowerManager

/** Écran allumé ? En cas de doute, on répond oui : jamais de mise à jour perdue. */
object ScreenState {
    fun isInteractive(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return true
        return runCatching { power.isInteractive }.getOrDefault(true)
    }
}

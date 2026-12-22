package com.orbit.pedometer.core

import android.util.Log
import com.orbit.pedometer.BuildConfig

/**
 * Journal unique de l'application : muet en release, donc aucune donnée
 * d'exécution ne peut fuir par logcat dans une version publiée.
 */
object OrbitLog {
    val enabled: Boolean = BuildConfig.DEBUG

    fun d(
        tag: String,
        message: String,
    ) {
        if (enabled) Log.d(tag, message)
    }

    fun w(
        tag: String,
        message: String,
        error: Throwable? = null,
    ) {
        if (enabled) Log.w(tag, message, error)
    }

    fun e(
        tag: String,
        message: String,
        error: Throwable? = null,
    ) {
        if (enabled) Log.e(tag, message, error)
    }
}

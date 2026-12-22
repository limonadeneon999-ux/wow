package com.orbit.pedometer.sensor

import android.content.Context
import com.orbit.pedometer.BuildConfig
import java.io.File
import java.io.OutputStream

/**
 * Journal de capteur réservé aux builds de debug.
 *
 * Il sert à comprendre un comportement anormal sur un appareil réel : aucune
 * donnée n'est écrite en production, aucune position n'y figure.
 */
object SensorJournal {
    const val FILE_NAME = "sensor-journal.log"
    private const val MAX_BYTES = 256 * 1024

    fun isAvailable(): Boolean = BuildConfig.DEBUG

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun record(
        context: Context,
        line: String,
    ) {
        if (!isAvailable()) return
        runCatching {
            val target = file(context)
            if (target.length() > MAX_BYTES) target.delete()
            target.appendText("${System.currentTimeMillis()} $line\n")
        }
    }

    /** Copie le journal vers un flux choisi par l'utilisateur ; renvoie le nombre de lignes. */
    fun export(
        context: Context,
        out: OutputStream,
    ): Int {
        if (!isAvailable()) return 0
        val target = file(context)
        if (!target.exists()) return 0
        out.use { sink -> target.inputStream().use { it.copyTo(sink) } }
        return target.readLines().size
    }

    fun clear(context: Context) {
        if (!isAvailable()) return
        runCatching { file(context).delete() }
    }
}

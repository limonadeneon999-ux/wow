package com.orbit.pedometer.walk

import java.io.File

/**
 * Supprime les brouillons de marche abandonnés (application tuée pendant une
 * marche, fichier resté sur disque). Un brouillon récent est conservé : il peut
 * encore être récupéré par la reprise au démarrage.
 */
object OrphanDrafts {
    const val MAX_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000

    fun purge(
        filesDir: File,
        nowMillis: Long,
        maxAgeMillis: Long = MAX_AGE_MILLIS,
    ): Int {
        val files = filesDir.listFiles() ?: return 0
        var deleted = 0
        files.filter { it.name.startsWith("walk-draft") }.forEach { file ->
            val age = nowMillis - file.lastModified()
            if (age > maxAgeMillis && file.delete()) deleted++
        }
        return deleted
    }
}

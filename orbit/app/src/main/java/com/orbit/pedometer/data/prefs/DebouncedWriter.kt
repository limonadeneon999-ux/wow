package com.orbit.pedometer.data.prefs

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Regroupe les écritures rapprochées (curseur de foulée, objectif) en une seule
 * écriture disque. La dernière valeur gagne toujours : rien n'est perdu, seul
 * l'accès disque est espacé.
 */
class DebouncedWriter<T>(
    private val scope: CoroutineScope,
    private val windowMillis: Long = 400L,
    private val write: suspend (T) -> Unit,
) {
    private var pending: T? = null
    private var job: Job? = null
    private var writes = 0

    /** Nombre d'écritures réellement effectuées (utile aux tests). */
    val writeCount: Int get() = writes

    fun submit(value: T) {
        pending = value
        job?.cancel()
        job =
            scope.launch {
                delay(windowMillis)
                val valueToWrite = pending ?: return@launch
                pending = null
                write(valueToWrite)
                writes++
            }
    }

    /** Écrit immédiatement la valeur en attente (départ de l'écran). */
    suspend fun flush() {
        job?.cancel()
        val valueToWrite = pending ?: return
        pending = null
        write(valueToWrite)
        writes++
    }
}

package com.orbit.pedometer.core

import kotlinx.coroutines.CancellationException

/**
 * Exécute un bloc de service sans laisser une erreur de base de données tuer
 * l'application. Une annulation de coroutine n'est pas une erreur : elle est
 * relayée telle quelle.
 */
object ServiceSafety {
    suspend fun run(
        tag: String,
        what: String,
        block: suspend () -> Unit,
    ): Boolean =
        try {
            block()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            OrbitLog.e(tag, "Échec : $what", error)
            false
        }
}

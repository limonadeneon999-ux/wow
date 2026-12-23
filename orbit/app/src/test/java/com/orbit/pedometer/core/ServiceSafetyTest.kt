package com.orbit.pedometer.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Une erreur de base de données pendant une vérification de minuit ne doit pas
 * faire planter l'application : le bloc est exécuté, l'échec est journalisé, le
 * service continue.
 */
class ServiceSafetyTest {
    @Test
    fun `un bloc qui reussit renvoie vrai`() {
        var executed = false
        val result = runBlocking { ServiceSafety.run("Test", "bloc") { executed = true } }
        assertTrue(result)
        assertTrue(executed)
    }

    @Test
    fun `un bloc qui echoue ne propage pas l exception`() {
        val result =
            runBlocking {
                ServiceSafety.run("Test", "écriture impossible") {
                    throw IllegalStateException("disque plein")
                }
            }
        assertFalse(result)
    }

    @Test
    fun `une annulation reste une annulation`() {
        try {
            runBlocking {
                ServiceSafety.run("Test", "annulé") {
                    throw CancellationException("arrêt du service")
                }
            }
            fail("l'annulation doit être relayée")
        } catch (expected: CancellationException) {
            // Comportement attendu : une annulation n'est pas une erreur.
        }
    }
}

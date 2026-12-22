package com.orbit.pedometer.data.export

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EncryptedBackupTest {
    private val password = "motdepasse-orbit".toCharArray()
    private val payload =
        """{"format":"orbit-1","days":[{"date":"2026-12-22","steps":8400}]}"""
            .toByteArray(Charsets.UTF_8)

    @Test
    fun `une sauvegarde chiffree se relit avec le bon mot de passe`() {
        val blob = EncryptedBackup.encrypt(payload, password)
        assertTrue(EncryptedBackup.isEncrypted(blob))
        assertArrayEquals(payload, EncryptedBackup.decrypt(blob, password))
    }

    @Test
    fun `le contenu en clair n apparait jamais dans le fichier`() {
        val blob = EncryptedBackup.encrypt(payload, password)
        val asText = blob.toString(Charsets.UTF_8)
        assertFalse(asText.contains("8400"))
        assertFalse(asText.contains("days"))
    }

    @Test
    fun `deux chiffrements du meme contenu different`() {
        val first = EncryptedBackup.encrypt(payload, password)
        val second = EncryptedBackup.encrypt(payload, password)
        assertNotEquals(first.toList(), second.toList())
    }

    @Test
    fun `un mauvais mot de passe est refuse clairement`() {
        val blob = EncryptedBackup.encrypt(payload, password)
        val error =
            assertThrows(BackupCryptoException::class.java) {
                EncryptedBackup.decrypt(blob, "mauvais-mot-de-passe".toCharArray())
            }
        assertTrue(error.message!!.contains("incorrect") || error.message!!.contains("altérée"))
    }

    @Test
    fun `un fichier altere est refuse`() {
        val blob = EncryptedBackup.encrypt(payload, password)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 0x01).toByte()
        assertThrows(BackupCryptoException::class.java) { EncryptedBackup.decrypt(blob, password) }
    }

    @Test
    fun `un fichier ordinaire n est pas pris pour une sauvegarde`() {
        assertFalse(EncryptedBackup.isEncrypted("""{"format":"orbit-1"}""".toByteArray()))
        val error =
            assertThrows(BackupCryptoException::class.java) {
                EncryptedBackup.decrypt("bonjour".toByteArray(), password)
            }
        assertTrue(error.message!!.contains("chiffrée"))
    }

    @Test
    fun `un mot de passe trop court est refuse a l ecriture`() {
        assertThrows(BackupCryptoException::class.java) {
            EncryptedBackup.encrypt(payload, "court".toCharArray())
        }
    }

    @Test
    fun `le nom de fichier indique la date et l extension`() {
        val name = EncryptedBackup.fileName(LocalDate.of(2026, 12, 22))
        assertEqualsName(name)
    }

    private fun assertEqualsName(name: String) {
        assertTrue(name.startsWith("orbit-sauvegarde-2026-12-22"))
        assertTrue(name.endsWith(".orbitenc"))
    }
}

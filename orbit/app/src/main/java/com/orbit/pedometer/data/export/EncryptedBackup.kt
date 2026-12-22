package com.orbit.pedometer.data.export

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Mot de passe refusé ou fichier altéré : jamais confondu avec un fichier vide. */
class BackupCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Sauvegarde locale chiffrée, sans service ni clé stockée.
 *
 * Format binaire : magie « ORBITENC », version, itérations PBKDF2, sel 16 o,
 * IV 12 o, puis chiffré AES-256-GCM (étiquette d'authentification incluse).
 * Le mot de passe n'est jamais conservé : sans lui, le fichier est illisible.
 */
object EncryptedBackup {
    const val EXTENSION = "orbitenc"
    const val DEFAULT_ITERATIONS = 150_000

    private val MAGIC = "ORBITENC".toByteArray(Charsets.US_ASCII)
    private const val VERSION = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val MIN_PASSWORD = 8
    private val random = SecureRandom()

    fun isEncrypted(blob: ByteArray): Boolean = blob.size > MAGIC.size + 8 && MAGIC.indices.all { blob[it] == MAGIC[it] }

    fun encrypt(
        plain: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
    ): ByteArray {
        if (password.size < MIN_PASSWORD) {
            throw BackupCryptoException("Le mot de passe doit contenir au moins $MIN_PASSWORD caractères.")
        }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveKey(password, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        val header = MAGIC + intBytes(VERSION) + intBytes(iterations) + salt + iv
        return header + encrypted
    }

    fun decrypt(
        blob: ByteArray,
        password: CharArray,
    ): ByteArray {
        if (!isEncrypted(blob)) {
            throw BackupCryptoException("Ce fichier n'est pas une sauvegarde ORBIT chiffrée.")
        }
        var offset = MAGIC.size
        val version = readInt(blob, offset)
        offset += 4
        if (version != VERSION) throw BackupCryptoException("Version de sauvegarde inconnue : $version")
        val iterations = readInt(blob, offset)
        offset += 4
        if (iterations < 10_000 || iterations > 2_000_000) {
            throw BackupCryptoException("Paramètres de chiffrement invalides.")
        }
        if (blob.size <= offset + SALT_BYTES + IV_BYTES) {
            throw BackupCryptoException("Sauvegarde incomplète.")
        }
        val salt = blob.copyOfRange(offset, offset + SALT_BYTES)
        offset += SALT_BYTES
        val iv = blob.copyOfRange(offset, offset + IV_BYTES)
        offset += IV_BYTES
        val payload = blob.copyOfRange(offset, blob.size)
        val key = deriveKey(password, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return try {
            cipher.doFinal(payload)
        } catch (e: AEADBadTagException) {
            throw BackupCryptoException("Mot de passe incorrect ou sauvegarde altérée.", e)
        }
    }

    fun fileName(date: java.time.LocalDate): String = "orbit-sauvegarde-$date.$EXTENSION"

    private fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    private fun intBytes(value: Int): ByteArray =
        byteArrayOf(
            (value ushr 24).toByte(),
            (value ushr 16).toByte(),
            (value ushr 8).toByte(),
            value.toByte(),
        )

    private fun readInt(
        blob: ByteArray,
        offset: Int,
    ): Int =
        ((blob[offset].toInt() and 0xFF) shl 24) or
            ((blob[offset + 1].toInt() and 0xFF) shl 16) or
            ((blob[offset + 2].toInt() and 0xFF) shl 8) or
            (blob[offset + 3].toInt() and 0xFF)
}

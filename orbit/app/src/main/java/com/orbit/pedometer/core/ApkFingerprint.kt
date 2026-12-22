package com.orbit.pedometer.core

import java.io.File
import java.security.MessageDigest

/** Empreinte SHA-256 d'un fichier, calculée par blocs (APK de plusieurs Mo). */
object ApkFingerprint {
    fun sha256(file: File): String? {
        if (!file.isFile || file.length() == 0L) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered(64 * 1024).use { stream ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }.getOrNull()
    }

    fun short(
        fingerprint: String?,
        groups: Int = 4,
    ): String? {
        if (fingerprint == null || fingerprint.length < groups * 4) return null
        return (0 until groups).joinToString(" ") { index ->
            fingerprint.substring(index * 4, index * 4 + 4)
        }.uppercase()
    }
}

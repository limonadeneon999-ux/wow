package com.orbit.pedometer.domain

/**
 * Occupation réelle du stockage local : nombre de journées enregistrées et
 * taille des fichiers mesurée sur le disque (aucune estimation).
 */
data class StorageInfo(
    val days: Int,
    val databaseBytes: Long,
    val draftBytes: Long,
) {
    val totalBytes: Long get() = databaseBytes + draftBytes

    companion object {
        val EMPTY = StorageInfo(days = 0, databaseBytes = 0L, draftBytes = 0L)
    }
}

/** Taille lisible en français : octets, Ko, Mo, avec une décimale au-delà de 1 Ko. */
fun formatFileSize(bytes: Long): String =
    when {
        bytes < 1_024L -> "$bytes o"
        bytes < 1_048_576L -> "${Fr.decimal(bytes / 1_024.0)} Ko"
        else -> "${Fr.decimal(bytes / 1_048_576.0)} Mo"
    }

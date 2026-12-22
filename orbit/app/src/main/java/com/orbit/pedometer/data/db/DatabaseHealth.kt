package com.orbit.pedometer.data.db

/**
 * Contrôle d'intégrité de la base au démarrage.
 *
 * `PRAGMA quick_check` est volontairement utilisé : il détecte les corruptions
 * structurelles (index, pages) en un temps négligeable, alors que
 * `integrity_check` complet lit toute la base et retarderait le démarrage.
 */
object DatabaseHealth {
    enum class Result { OK, CORRUPT, UNKNOWN }

    fun check(db: OrbitDatabase): Result =
        runCatching {
            db.openHelper.readableDatabase.query("PRAGMA quick_check").use { cursor ->
                if (!cursor.moveToFirst()) return@use Result.UNKNOWN
                val answer = cursor.getString(0)
                if (answer.equals("ok", ignoreCase = true)) Result.OK else Result.CORRUPT
            }
        }.getOrDefault(Result.UNKNOWN)
}

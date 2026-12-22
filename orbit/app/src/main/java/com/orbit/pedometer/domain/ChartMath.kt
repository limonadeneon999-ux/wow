package com.orbit.pedometer.domain

/**
 * Calculs purs partagés par les graphiques : moyenne mobile, index du record et
 * position de la ligne d'objectif. Aucune dépendance Compose, donc testable.
 */
object ChartMath {
    /**
     * Moyenne mobile centrée sur [window] points. Les extrémités utilisent la
     * fenêtre disponible plutôt que de perdre des points. Renvoie une liste de
     * même longueur que [values].
     */
    fun movingAverage(
        values: List<Long>,
        window: Int,
    ): List<Double> {
        if (values.isEmpty()) return emptyList()
        val size = window.coerceIn(1, values.size)
        val half = size / 2
        return values.indices.map { index ->
            val from = (index - half).coerceAtLeast(0)
            val to = (index + half).coerceAtMost(values.lastIndex)
            var sum = 0.0
            for (i in from..to) sum += values[i]
            sum / (to - from + 1)
        }
    }

    /** Index du premier maximum, ou `null` si toutes les valeurs sont nulles. */
    fun recordIndex(values: List<Long>): Int? {
        var bestIndex: Int? = null
        var best = 0L
        values.forEachIndexed { index, value ->
            if (value > best) {
                best = value
                bestIndex = index
            }
        }
        return bestIndex
    }

    /**
     * Fraction verticale (0..1) de la ligne d'objectif dans un graphique dont
     * l'échelle est [maxValue]. `null` si le graphique est vide ou sans échelle.
     */
    fun goalFraction(
        goal: Int,
        maxValue: Long,
    ): Float? {
        if (goal <= 0 || maxValue <= 0L) return null
        return (goal.toDouble() / maxValue.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /** Échelle commune : maximum observé, relevé au moins jusqu'à l'objectif. */
    fun axisMax(
        values: List<Long>,
        goal: Int,
    ): Long {
        val max = values.maxOrNull() ?: 0L
        return maxOf(max, goal.toLong(), 1L)
    }
}

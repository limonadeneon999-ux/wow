package com.orbit.pedometer.domain

/** Version sémantique minimale : comparaison numérique, pas alphabétique. */
data class SemanticVersion(val major: Int, val minor: Int, val patch: Int) :
    Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        fun parse(raw: String?): SemanticVersion? {
            val parts = raw?.trim()?.split('.') ?: return null
            if (parts.size < 2) return null
            val numbers = parts.map { it.toIntOrNull() ?: return null }
            return SemanticVersion(numbers[0], numbers[1], numbers.getOrElse(2) { 0 })
        }
    }
}

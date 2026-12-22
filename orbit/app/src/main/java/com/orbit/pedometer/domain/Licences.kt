package com.orbit.pedometer.domain

/**
 * Licences des composants embarqués et attribution des données de carte.
 * L'attribution OpenStreetMap est une obligation de la licence ODbL : elle est
 * affichée dans l'application et reprise ici pour être testable.
 */
data class Licence(
    val name: String,
    val terms: String,
    val note: String? = null,
)

object Licences {
    const val OSM_ATTRIBUTION = "© les contributeurs OpenStreetMap — données ODbL 1.0"

    val all: List<Licence> =
        listOf(
            Licence(
                name = "Kotlin, AndroidX, Jetpack Compose, Material 3",
                terms = "Apache License 2.0",
            ),
            Licence(
                name = "Room, DataStore, Lifecycle, Navigation",
                terms = "Apache License 2.0",
            ),
            Licence(
                name = "MapLibre Native (fond de carte des marches)",
                terms = "BSD 2-Clause",
            ),
            Licence(
                name = "Données cartographiques OpenStreetMap",
                terms = "Open Database License (ODbL) 1.0",
                note = OSM_ATTRIBUTION,
            ),
            Licence(
                name = "Polices d'écriture",
                terms = "Polices système d'Android — aucune police tierce embarquée",
            ),
        )

    /** Aucun composant de mesure d'audience ou de publicité n'est embarqué. */
    val trackingFree: Boolean = true
}

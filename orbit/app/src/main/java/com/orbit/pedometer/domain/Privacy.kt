package com.orbit.pedometer.domain

data class InfoSection(val title: String, val body: String)

/**
 * Politique de confidentialité rédigée pour l'application : elle décrit ce que
 * ORBIT fait réellement, sans promesse marketing.
 */
object Privacy {
    /**
     * Import et export se font uniquement vers le fichier choisi par
     * l'utilisateur : aucun envoi vers un serveur, aucun compte.
     */
    const val VERSION = "1.11.0"

    val sections: List<InfoSection> =
        listOf(
            InfoSection(
                title = "Aucun compte, aucun serveur",
                body =
                    "ORBIT fonctionne entièrement hors ligne. Aucune inscription, " +
                        "aucun identifiant, aucun serveur ORBIT ne reçoit vos données.",
            ),
            InfoSection(
                title = "Données conservées sur votre téléphone",
                body =
                    "Le nombre de pas par journée, l'objectif quotidien, la longueur de " +
                        "foulée, vos préférences et vos réussites sont enregistrés dans une base " +
                        "locale (Room) et dans les préférences Android (DataStore).",
            ),
            InfoSection(
                title = "Aucune publicité, aucun suivi",
                body =
                    "L'application n'embarque ni régie publicitaire, ni outil de mesure " +
                        "d'audience, ni identifiant publicitaire. Aucune donnée n'est vendue " +
                        "ni transmise à un tiers.",
            ),
            InfoSection(
                title = "Import et export de fichiers",
                body =
                    "L'export CSV, JSON ou GPX écrit uniquement dans le fichier que vous " +
                        "choisissez. L'import lit uniquement le fichier que vous sélectionnez. " +
                        "Aucun de ces fichiers n'est envoyé à ORBIT ni à un tiers, et ORBIT ne " +
                        "conserve aucune copie ailleurs sur l'appareil.",
            ),
            InfoSection(
                title = "Permissions demandées",
                body =
                    "La reconnaissance d'activité (ACTIVITY_RECOGNITION) sert uniquement " +
                        "à lire le capteur de pas. Les notifications servent au suivi en " +
                        "arrière-plan et au résumé du soir. La localisation n'est jamais " +
                        "demandée pour le comptage : elle n'est utilisée que si vous lancez " +
                        "vous-même une marche avec tracé, et reste sur l'appareil.",
            ),
            InfoSection(
                title = "Cartes et données cartographiques",
                body =
                    "Le fond de carte des marches provient d'OpenStreetMap (© les " +
                        "contributeurs OpenStreetMap, licence ODbL). Les tuiles sont " +
                        "téléchargées uniquement lorsque vous affichez une marche avec tracé.",
            ),
            InfoSection(
                title = "Export et suppression",
                body =
                    "Vous pouvez exporter vos journées en CSV vers le dossier de votre " +
                        "choix, et supprimer l'ensemble des données depuis les paramètres. La " +
                        "suppression est immédiate et définitive : aucune copie distante " +
                        "n'existe.",
            ),
            InfoSection(
                title = "Conservation",
                body =
                    "L'historique est conservé jusqu'à ce que vous le supprimiez. Une " +
                        "purge automatique optionnelle peut être activée dans les paramètres " +
                        "(nombre d'années à conserver).",
            ),
        )
}

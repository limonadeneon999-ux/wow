package com.orbit.pedometer.domain

data class ChangelogEntry(
    val version: String,
    val date: String,
    val items: List<String>,
)

/** Journal des versions, embarqué dans l'application (aucun accès réseau). */
object Changelog {
    val entries: List<ChangelogEntry> =
        listOf(
            ChangelogEntry(
                version = "1.12.0",
                date = "2026-12-23",
                items =
                    listOf(
                        "Batterie : écran éteint, le capteur regroupe les événements et ne réveille le " +
                            "processeur que toutes les dix secondes au lieu de chaque pas.",
                        "Batterie : la notification de suivi passe à une mise à jour par minute écran éteint, " +
                            "et le widget n'est plus redessiné tant que l'écran est éteint.",
                        "Fiabilité : si Android refuse l'enregistrement du capteur, ORBIT réessaie avec un " +
                            "délai croissant au lieu de rester vivant sans compter.",
                        "Fiabilité : une erreur de base de données ne peut plus arrêter le suivi ni faire " +
                            "planter l'application.",
                        "Outil : tools/battery-report.sh mesure la consommation réelle sur l'appareil.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.7",
                date = "2026-12-23",
                items =
                    listOf(
                        "Aucun changement de comportement : cette version renforce les preuves.",
                        "Présence réelle des capteurs et état réel des permissions couverts par des tests " +
                            "(capteur absent, détecteur seul, localisation refusée, notifications refusées).",
                        "Couverture mesurée : 81,6 % des lignes, 77,1 % des classes.",
                        "Protocole de validation matérielle Pixel 8 documenté pas à pas (docs/VALIDATION-PIXEL8.md).",
                        "702 tests automatisés.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.6",
                date = "2026-12-23",
                items =
                    listOf(
                        "Un ajustement de l'heure par le réseau ne peut plus gonfler le compteur : " +
                            "seule une valeur qui recule indique une remise à zéro du capteur.",
                        "Un téléphone allumé depuis des semaines garde un comptage exact : " +
                            "un compteur cumulé élevé n'est plus pris pour un redémarrage.",
                        "Une journée ne peut plus dépasser le plafond humain de 200 000 pas, même si le capteur s'emballe.",
                        "Le dernier lot de pas est écrit à l'arrêt du service : plus de pas perdus quand Android l'arrête.",
                        "La tuile « Réglages rapides » et les paramètres suspendent réellement " +
                            "le capteur, sans passer par l'application.",
                        "Les accès réseau (tuiles de carte, état de la connexion) sont " +
                            "déclarés dans le manifeste de l'application.",
                        "Une pause temporaire reprend à l'heure prévue : la vérification " +
                            "quotidienne est replanifiée au moment de la reprise.",
                        "696 tests automatisés, dont six scénarios de capteur hostiles.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.5",
                date = "2026-12-23",
                items =
                    listOf(
                        "Le suivi ne vérifie plus la date toutes les quinze minutes : deux vérifications par jour seulement.",
                        "Les pas sont écrits en un seul lot toutes les cinq secondes, au lieu d'une écriture par lecture.",
                        "La notification de suivi se met à jour toutes les quinze secondes au lieu de toutes les trois secondes.",
                        "En production, le capteur de détection de pas n'est plus écouté : il ne servait qu'en debug.",
                        "Le journal de capteur (debug) n'écrit plus une ligne par pas.",
                        "687 tests automatisés, dont le regroupement des écritures et le calcul de minuit.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.4",
                date = "2026-12-23",
                items =
                    listOf(
                        "Le mode marche a maintenant son onglet dans la barre du bas : un seul geste pour l'ouvrir.",
                        "Une pastille verte signale l'onglet Marche pendant une marche en cours.",
                        "L'accueil affiche une bannière « Marche en cours » qui mène directement au suivi.",
                        "Nouvelle icône de marche dessinée au trait, dans le style du reste du jeu d'icônes.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.3",
                date = "2026-12-23",
                items =
                    listOf(
                        "Le service de suivi est testé pour de vrai : lecture du capteur, doublons, pause, objectif, arrêt.",
                        "La reprise après redémarrage du téléphone est testée par une vraie diffusion système.",
                        "Le service de marche est testé : GPS, pause, arrêt, sauvegarde après interruption.",
                        "Correction : une pause juste après le départ pouvait rallumer le GPS.",
                        "661 tests automatisés ; suivi 64 %, marche 89 % des lignes couvertes.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.2",
                date = "2026-12-23",
                items =
                    listOf(
                        "Demande de permission clarifiée : reconnaissance d'activité puis notifications, selon la version d'Android.",
                        "Une branche de code inatteignable supprimée du démarrage du suivi.",
                        "Cinq tests sur l'ordre des demandes de permission.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.1",
                date = "2026-12-22",
                items =
                    listOf(
                        "Anneau d'accueil nettoyé : piste fine, halo resserré, plus de pastille grise.",
                        "Boutons − et + dessinés à graisse identique, pastilles d'objectif en pilules.",
                        "Carte « Hier » : pourcentage factuel au lieu d'un verdict négatif.",
                        "Raccourcis d'historique en pastilles de largeur naturelle, sous un libellé.",
                        "Badge « Débloquée » sur les succès, sans confusion avec l'objectif du jour.",
                        "Six tests de non-régression sur ces finitions.",
                    ),
            ),
            ChangelogEntry(
                version = "1.11.0",
                date = "2026-12-22",
                items =
                    listOf(
                        "Accueil lisible à 200 % de police : en-tête empilé, tuiles pleine largeur.",
                        "Raccourcis d'historique sur une seule ligne, libellés raccourcis.",
                        "Captures de référence des sept écrans, régénérées par les tests.",
                        "Style Kotlin unique (ktlint) et couverture mesurée à chaque compilation.",
                        "Contrôle des licences et des vulnérabilités connues à chaque poussée.",
                        "Historique des versions généré depuis les commits réels.",
                    ),
            ),
            ChangelogEntry(
                version = "1.10.0",
                date = "2026-12-22",
                items =
                    listOf(
                        "Marche automatique : démarrage sur cadence réelle, pause et reprise seules.",
                        "Mode économie pendant une marche longue, avec alerte optionnelle.",
                        "Marches : nom personnalisé, cadence moyenne et mini-carte du tracé.",
                        "Sauvegarde chiffrée (AES-GCM + PBKDF2) exportable et réimportable.",
                        "Étiquettes de journée : travail, vacances, maladie, repos, déplacement.",
                        "Zoom sur la semaine et comparaison honnête de deux journées.",
                        "Palier des 10 000 pas, réussites réparties par mois.",
                        "Contrôle croisé compteur/détecteur et journal de capteur en debug.",
                        "Bannière de mise à jour et escalade quand une permission est refusée.",
                        "TalkBack : descriptions sur tous les graphiques, dont l'anneau et le calendrier.",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.10",
                date = "2026-12-22",
                items =
                    listOf(
                        "Import d'une sauvegarde CSV ou JSON, avec lignes ignorées comptées.",
                        "Export JSON et export GPX des tracés réellement enregistrés.",
                        "Plafond de l'historique et rétention désormais réglables à l'écran.",
                        "Entretien de la base : intégrité, purge et compactage en un geste.",
                        "Objectif du jour conservé même quand le capteur envoie de nouveaux pas.",
                        "Curseur de longueur de foulée : écritures regroupées, disque épargné.",
                        "Lecture de capteur aberrante traitée en remise à zéro, jamais additionnée.",
                        "Tests : migrations Room 1→4, kill du service, Import/Export, paysage.",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.9",
                date = "2026-12-22",
                items =
                    listOf(
                        "Mode focus plein écran, accessible depuis l'accueil.",
                        "Notification : suspendre une heure et ouvrir les statistiques.",
                        "Heure du bilan du soir réglable ; aucun rappel si l'objectif est atteint.",
                        "Widget : série de jours, thème clair ou sombre, actions directes.",
                        "Widget rafraîchi dès le changement de jour, sans attendre un pas.",
                        "Paramètres : capteur réellement utilisé, affiché sans jargon.",
                        "Profil de démarrage (baseline profile) empaqueté dans l'APK.",
                        "Release minifiée avec R8, APK et AAB signés, CI GitHub Actions.",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.8",
                date = "2026-12-22",
                items =
                    listOf(
                        "Politique de confidentialité consultable hors ligne.",
                        "Journal des versions intégré à l'application.",
                        "Accueil : fraîcheur de la dernière mesure et durée de la pause.",
                        "Paramètres : espace utilisé, empreinte de l'APK installé.",
                        "Avertissement lorsque Android bloque les notifications.",
                        "Historique paginé et import groupé en une seule transaction.",
                        "Moyenne mobile et annotation du record sur les graphiques.",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.7",
                date = "2026-12-22",
                items =
                    listOf(
                        "Rattrapage inter-journées volumineux désormais signalé comme estimé.",
                        "Totaux d'historique calculés en O(log n) sur les longues périodes.",
                        "Carte « Licences et sources » avec attribution OpenStreetMap.",
                        "Réinitialisation des préférences sans effacer les pas.",
                        "Mode strict activé en debug pour détecter les accès disque du fil principal.",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.6",
                date = "2026-12-21",
                items =
                    listOf(
                        "Écran de bienvenue au premier lancement.",
                        "Garde-fous des préférences vérifiés (bornes, thème inconnu).",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.5",
                date = "2026-12-20",
                items =
                    listOf(
                        "Filtre de période 7 / 30 / 90 jours sur les graphiques.",
                        "Réussites réinitialisables depuis les paramètres.",
                        "Résumé de diagnostic copiable, sans donnée personnelle.",
                    ),
            ),
            ChangelogEntry(
                version = "1.9.0",
                date = "2026-12-18",
                items =
                    listOf(
                        "Raccourcis, tuile des réglages rapides et couleurs du système.",
                        "Thème Material You optionnel sans perdre l'identité ORBIT.",
                    ),
            ),
        )

    fun latest(): ChangelogEntry = entries.first()
}

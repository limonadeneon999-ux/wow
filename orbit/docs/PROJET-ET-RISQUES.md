# Projet ORBIT : périmètre, jalons et risques

## Épopée

ORBIT est un podomètre Android natif (Kotlin, Compose, Material 3) qui compte
les pas réels, conserve un historique local et présente une interface premium
en français canadien. Aucun compte, aucune publicité, aucun traqueur.

## Jalons

| Jalon | Contenu | État |
| --- | --- | --- |
| J1 | moteur de comptage, persistance Room, écran d'accueil | livré |
| J2 | statistiques, historique, objectifs, thème | livré |
| J3 | marches GPS, carte, widget, notifications | livré |
| J4 | focus, résumé du soir, profil de démarrage, release R8 | livré |
| J5 | imports/exports, étiquettes, entretien, diagnostics | livré |
| J6 | traductions en/es, tests de migration complets | en cours |

## Risques suivis

| Risque | Impact | Réduction |
| --- | --- | --- |
| arrêt du service par le système | pas manquants | service `sensor`, reprise au boot, message honnête |
| capteur absent | pas de mesure | détection explicite, aucune valeur inventée |
| migration Room cassée | perte d'historique | tests de migration 1→4 sur base réelle |
| consommation batterie | utilisateur désinstalle | capteur matériel uniquement, écritures groupées, aucune alarme |
| fuite de données | confiance | stockage local, aucun réseau hors tuiles de carte demandées |
| confusion testé / non testé | promesse fausse | chaque preuve nomme son environnement (JVM, émulateur, appareil) |

## Critères d'acceptation d'une version

1. `./gradlew :app:testDebugUnitTest` sans échec.
2. APK debug installable + empreinte SHA-256 publiée.
3. Registre d'améliorations à jour avec preuves vérifiables.
4. Aucun nouvel usage de permission non justifié.

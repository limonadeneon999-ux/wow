# ORBIT 1.9.10 — rapport de livraison

## Ce qui change réellement

| Domaine | Avant | Maintenant |
|---|---|---|
| Comptage | l'objectif du jour pouvait être écrasé par une lecture de capteur | l'objectif est préservé, seul le nombre de pas est mis à jour |
| Capteur | détection du compteur et du détecteur séparée | un seul arbitrage (`SensorSupport.arbitration`) alimente l'application |
| Valeurs aberrantes | additionnées puis plafonnées | au-delà de 2 × 200 000, remise à zéro marquée « estimée » |
| Paramètres | rétention déclarée mais absente de l'écran | deux réglages réels : rétention et plafond de journées |
| Foulée | une écriture DataStore par pixel du curseur | écritures regroupées (350 ms, dernière valeur gagnante) |
| Données | export seulement | export CSV / JSON / GPX et import CSV / JSON, par période |
| Entretien | aucune action | intégrité, purge, compactage pilotés par `MaintenancePolicy` |

## Vérifications exécutées

- `./gradlew :app:testDebugUnitTest --rerun` : **524 tests, 72 classes, 0 échec, 0 ignoré**.
- `./gradlew :app:lintDebug` : **BUILD SUCCESSFUL**, aucune erreur.
- APK debug : `dist/ORBIT-Pedometer-debug.apk`, 38 800 800 octets,
  SHA-256 `01d15ebc589fa7e9e5d1bfb4b0dc43570bf114d8f2c15bd29ebe1e9279221f36`.
- APK release (R8) : `dist/ORBIT-Pedometer-release.apk`, 28 389 873 octets,
  SHA-256 `298486725f839ec8b13f7507d7c1ec5aeed6784483a46f08112c883930d436b1`.
- `tools/verify-apk.sh` sur les deux APK : archive lisible, signature vérifiée par
  `apksigner` (**schéma v2 : true**).
- `aapt2 dump badging` : `versionCode 21`, `versionName 1.9.10-debug`,
  `targetSdkVersion 35`, permissions inchangées (aucune permission ajoutée).

## Ce qui a été retiré

Des modules écrits puis jamais branchés (mini-carte de tracé, détection
automatique de marche, échantillonnage GPS, garde de permissions en boucle,
journal de capteur, mode démonstration, bannière de version, comparaison de
journées) ont été supprimés avec leurs tests : aucun GPS n'existe dans ORBIT,
et du code non branché n'est pas une fonctionnalité. Ils restent listés comme
planifiés dans le registre.

## Limites assumées

- Aucun appareil physique n'est branché sur cet environnement : rien ici ne
  remplace un essai sur Pixel 8. Les tests sont JVM/Robolectric + analyse
  statique, et les procédures de test matériel restent dans
  `docs/TEST-MATERIEL.md`.
- Le capteur n'est pas émulable de façon fiable : la logique de comptage est
  testée sur des séries de lectures, pas sur des pas réels.
- L'import accepte le format produit par ORBIT ; un CSV étranger peut être
  partiellement ignoré, et le nombre de lignes ignorées est affiché.

## Méthode

Chaque correctif listé ci-dessus est né d'un test rouge écrit d'abord
(`RecoveryAndEdgeCaseTest`, `ImportExportTest`, `CampaignDomainTest`,
`SettingsWiringTest`, `StepCounterEngineTest`). Aucun chiffre de ce rapport
n'est estimé : les valeurs viennent des commandes citées.

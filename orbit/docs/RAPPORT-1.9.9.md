# ORBIT 1.9.9 — rapport de fournée

Date : 22 décembre 2026. Branche : `feature/orbit-v1.1-map-reliability`.

Ce rapport ne décrit que du travail **compilé et testé**. Les mesures citées
proviennent de commandes réellement exécutées dans cet environnement.

## Ce qui a été ajouté

- **Mode focus** plein écran, ouvert depuis l'accueil, avec anneau, chiffres
  essentiels et sortie explicite.
- **Notification** : action « suspendre 1 h » (reprise automatique via
  `PauseWindow`) et action « statistiques » qui ouvre directement le bon onglet.
- **Bilan du soir** : heure réglable (défaut 20 h), jamais envoyé si l'objectif
  est atteint ou si les notifications sont coupées.
- **Widget** : série de jours, thème clair/sombre/automatique aligné sur le
  réglage de l'application, objectif touché = réglages, série touchée = pause,
  rafraîchissement forcé au changement de jour.
- **Paramètres** : ligne « Capteur utilisé » qui nomme le capteur réel
  (compteur ou détecteur) sans jargon.
- **Livraison** : profil de démarrage empaqueté, release R8, APK et AAB signés,
  CI GitHub Actions, script `tools/build-apk.sh`, manifeste d'empreintes.

## Preuves mesurées

| Vérification | Commande | Résultat |
|---|---|---|
| Tests unitaires | `./gradlew :app:testDebugUnitTest --rerun` | **468 tests, 0 échec, 0 ignoré** (62 classes) |
| Lint | `./gradlew :app:lintDebug` | `0 errors, 136 warnings` |
| Budget de performance | `PerformanceBudgetTest` | 10 000 lectures = **27 ms** ; 100 statistiques sur 365 jours < 1 s |
| Profil de démarrage | `unzip -l …release.apk \| grep baseline` | `assets/dexopt/baseline.prof` (4 801 octets) |
| Minification | `./gradlew :app:assembleRelease` | `:app:minifyReleaseWithR8`, APK **28 371 717** octets |
| Signature | `apksigner verify --print-certs` | `CN=ORBIT`, SHA-256 `6f04fadf89171a58e790a8b1a8d2c9f6b26be122ac8b71966f4b9b155e7760bd` |
| Bundle | `./gradlew :app:bundleRelease` | AAB **13 482 624** octets |
| APK debug | `tools/build-apk.sh debug` | **38 656 122** octets, SHA-256 `0e9487fc…cd5de81d` |

## Limites assumées, dites clairement

- **Aucun test sur un Pixel 8 physique** dans cet environnement : ni appareil
  branché, ni émulateur démarré. Les tests sont JVM (Robolectric) et couvrent la
  logique, le rendu Compose et le widget, pas le capteur matériel.
- La CI GitHub Actions est **écrite mais pas exécutée ici** : elle tournera à la
  première poussée.
- Les pas effectués entre un redémarrage du téléphone et la première lecture du
  capteur restent non récupérables : c'est une limite du matériel, documentée
  dans `TECHNIQUE.md`.
- Le widget se rafraîchit au plus toutes les 30 minutes en veille, sauf
  changement de jour, qui force une mise à jour immédiate.

## Fichiers touchés

`ui/screens/FocusScreen.kt`, `ui/screens/HomeScreen.kt`,
`ui/screens/SettingsScreen.kt`, `ui/OrbitViewModel.kt`, `ui/navigation/OrbitNavigation.kt`,
`MainActivity.kt`, `sensor/StepTrackingService.kt`, `sensor/TrackingNotifications.kt`,
`domain/SummaryPolicy.kt`, `domain/PauseWindow.kt`, `data/prefs/SettingsRepository.kt`,
`widget/OrbitWidgetProvider.kt`, `res/drawable/widget_background_light.xml`,
`app/src/main/baseline-prof.txt`, `app/build.gradle.kts`, `tools/build-apk.sh`,
`.github/workflows/orbit-android-ci.yml` (racine du dépôt).

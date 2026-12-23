# ORBIT 1.11.2 — rapport de livraison

Date : 23 décembre 2026 · Version 1.11.2 (versionCode 25) · Branche
`feature/orbit-v1.1-map-reliability`

Cette version ne change rien à l'apparence ni au moteur de pas. Elle corrige
deux défauts de qualité trouvés par audit et rend vérifiables les affirmations
sur l'APK livré.

## 1. Défauts corrigés

### 1.1 Branche inatteignable dans la demande de permission

`MainActivity.requestTracking` contenait :

```kotlin
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {        // API 29
    trackingLauncher.launch(ACTIVITY_RECOGNITION)
} else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {  // API 33
    notificationLauncher.launch(POST_NOTIFICATIONS)
}
```

La seconde condition est incluse dans la première : sur Android 13 et plus,
ce chemin ne pouvait jamais s'exécuter. La demande de notification se faisait
en réalité dans le rappel du lanceur de suivi, ce qui fonctionnait, mais le
code laissait croire à un second chemin qui n'existait pas.

Correction : la décision est sortie dans
`ActivityRecognitionPermission.firstRequest(sdkInt)` et
`followUp(sdkInt, activityGranted)`. `MainActivity` ne fait plus que lancer ce
qu'on lui indique, et les deux fonctions sont testées.

### 1.2 Test instable sur le dispatcher principal

`OrbitViewModelTest` échouait par intermittence avec
`IllegalStateException: Dispatchers.Main is used concurrently with setting it`
dans `tearDown`. Mesure avant correction : 1 échec sur 3 exécutions complètes
de la classe.

Cause : `ViewModelStore.clear()` annule `viewModelScope` sans attendre les
enfants partis sur `Dispatchers.IO`. Quand un de ces enfants se termine après
`resetMain()`, il touche un dispatcher déjà retiré.

Correction : le test garde la liste des ViewModel créés et, avant `resetMain()`,
annule et attend (`cancelAndJoin`, plafond de 5 s) le `Job` de chaque
`viewModelScope`. Mesure après correction : 10 exécutions consécutives, 0 échec.

## 2. Tests

| Mesure | Valeur |
|---|---|
| Tests unitaires | **637**, 0 échec, 0 ignoré, 90 classes |
| Nouveaux tests | 5 (`ActivityRecognitionPermissionTest`) |
| ktlint (`main` + `test`) | 0 violation |
| Lint Android | 0 erreur, 146 avertissements, 1 information |
| Couverture | 77,7 % lignes, 71,5 % instructions, 51,5 % branches |

Commandes :

```bash
./gradlew :app:testDebugUnitTest --rerun :app:ktlintCheck :app:lintDebug
./gradlew :app:jacocoDebugCoverage
```

Les seuils bloquants (72 % lignes, 67 % instructions) restent respectés.

## 3. Vérification de l'APK livré

Sortie réelle de `aapt2 dump badging` sur `dist/ORBIT-Pedometer-debug.apk` :

```
package: name='com.orbit.pedometer.debug' versionCode='25' versionName='1.11.2-debug'
sdkVersion:'26'
targetSdkVersion:'35'
application-label:'ORBIT'
application-label-fr-CA:'ORBIT'
application-icon-640:'res/mipmap-anydpi-v26/ic_launcher.xml'
launchable-activity: name='com.orbit.pedometer.MainActivity' label='ORBIT'
```

L'icône adaptative est bien celle du lanceur (`mipmap-anydpi-v26`), le libellé
français canadien est présent, l'activité de lancement est `MainActivity`.

### Permissions déclarées et justification

| Permission | Pourquoi |
|---|---|
| `ACTIVITY_RECOGNITION` | Accès au capteur de pas (obligatoire depuis Android 10) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH` | Service de suivi `foregroundServiceType="health"` |
| `POST_NOTIFICATIONS` | Notification du service, visible depuis Android 13 |
| `RECEIVE_BOOT_COMPLETED` | Reprise du suivi après redémarrage |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Tuiles de carte du mode marche, optionnel |
| `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE_LOCATION` | Tracé GPS du mode marche, optionnel |

Aucune permission n'est demandée au lancement. `ACTIVITY_RECOGNITION` est
demandée au premier démarrage du suivi, `POST_NOTIFICATIONS` juste après, et la
localisation seulement quand l'utilisateur lance une marche
(`MainActivity.startWalk`). Le podomètre seul fonctionne sans localisation et
sans réseau.

Services déclarés dans le manifeste fusionné :

```
StepTrackingService  foregroundServiceType=0x00000100 (health)   stopWithTask=false
WalkSessionService   foregroundServiceType=0x00000108 (location|health)  stopWithTask=false
```

`stopWithTask="false"` : le comptage survit au balayage de l'application hors
des récents. `uses-feature android.hardware.sensor.stepcounter` est déclaré
`required="false"` : l'application s'installe sur un téléphone sans capteur de
pas et affiche alors l'explication prévue.

### Artefacts

| Fichier | Taille | SHA-256 |
|---|---|---|
| `ORBIT-Pedometer-debug.apk` | 38 792 298 o | `9b833542647b51eb2ef504cefa0f5d02ec6fc001f4d563b500439243e086ea0f` |
| `ORBIT-Pedometer-release.apk` | 28 425 653 o | `ba01ce3157650c8244e8fd838945d4f44ae73eaa964cde47c87b70a9efa71334` |
| `ORBIT-Pedometer-release.aab` | 13 612 969 o | `80a1129c821df20fc4a155c17926b901db1f5aaa4ab0f8f25a4ed89212261a31` |

`tools/verify-apk.sh` sur le debug : `Verifies`, schéma v2 `true`, v1 et v3
`false` — suffisant pour `minSdk 26`.

Contrôle supplémentaire : les chaînes `firstRequest` et `followUp` sont
présentes dans `classes3.dex` et `classes6.dex` de l'APK, ce qui prouve que le
correctif est bien dans le binaire livré et pas seulement dans les sources.

## 4. Limites, inchangées

- Aucun Pixel 8 physique ni émulateur dans cet environnement : les 637 tests
  tournent sous Robolectric (API 34). Le capteur matériel n'est pas exercé.
- La consommation sur 6 h, la fluidité mesurée par `gfxinfo` et les scénarios
  matériels de `docs/TEST-MATERIEL.md` restent à exécuter sur appareil.
- Les tuiles de carte exigent un réseau ; le mode radar fonctionne hors ligne.

## 5. Reproduction

```bash
source "$HOME/orbit-env.sh"
cd orbit
./gradlew :app:testDebugUnitTest :app:ktlintCheck :app:lintDebug
bash tools/build-apk.sh debug
bash tools/build-apk.sh release
bash tools/verify-apk.sh
```

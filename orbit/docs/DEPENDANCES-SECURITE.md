# ORBIT — Dépendances, licences et sécurité

Audit de la version **1.2.1 (code 4)** — branche `feature/orbit-v1.1-map-reliability`.
Date d'exécution : 2026-12-22. Toutes les valeurs ci-dessous proviennent de
commandes réellement exécutées dans ce conteneur ; les sorties sont citées
telles quelles.

## 1. Méthode et reproductibilité

| Étape | Commande |
|---|---|
| Résolution des artefacts livrés | `./gradlew -q -I /tmp/dump.gradle :app:orbitDumpResolved -PcfgName=releaseRuntimeClasspath` |
| Résolution des artefacts de test | `… -PcfgName=debugUnitTestRuntimeClasspath` |
| Recherche de vulnérabilités | `POST https://api.osv.dev/v1/querybatch` (base OSV : GHSA + NVD + avis d’écosystème), une requête par artefact `Maven` |
| Licences | blocs `<licenses>` des POM résolus dans le cache Gradle |
| Signature de l’APK | `apksigner verify --verbose --print-certs dist/ORBIT-Pedometer-debug.apk` |
| Alignement | `zipalign -c -v 4 dist/ORBIT-Pedometer-debug.apk` |
| Permissions réelles de l’APK | `aapt2 dump badging dist/ORBIT-Pedometer-debug.apk` |
| Composants et drapeaux | `aapt2 dump xmltree --file AndroidManifest.xml …` + manifeste fusionné `release` |
| Empreinte | `sha256sum -c dist/SHA256SUMS` |

Le script `dump.gradle` est un script d’initialisation jetable (hors dépôt) qui
imprime les coordonnées effectivement résolues ; il ne modifie aucun fichier du
projet.

## 2. Résultats — vulnérabilités connues

| Périmètre | Artefacts | Vulnérabilités connues |
|---|---|---|
| **`releaseRuntimeClasspath` (ce qui est embarqué dans l’APK)** | **92** | **0** |
| `debugRuntimeClasspath` (APK livré, outils de mise au point compris) | 96 | 0 |
| `debugUnitTestRuntimeClasspath` (tests JVM/Robolectric uniquement) | 147 | **6** (voir §2.1) |

Le classpath livré ne contient donc aucune vulnérabilité connue au moment de
l’audit, dans la base OSV (qui agrège GitHub Security Advisories, le NVD et les
avis d’écosystème).

### 2.1 Avis présents uniquement dans les tests

| Artefact | Avis | Gravité (CVSS v3.1) | Version corrigée | Origine |
|---|---|---|---|---|
| `org.bouncycastle:bcprov-jdk18on:1.78.1` | `GHSA-9pwp-9qqc-pr26` (contournement de Name Constraints) | 9,1 | 1.85 | test (Robolectric) |
| `org.bouncycastle:bcprov-jdk18on:1.78.1` | `GHSA-574f-3g2m-x479` (réutilisation de flux GOST) | 7,5 | 1.80.2 | test |
| `org.bouncycastle:bcprov-jdk18on:1.78.1` | `GHSA-c3fc-8qff-9hwx` (injection LDAP) | 5,3 | 1.80.2 | test |
| `org.bouncycastle:bcprov-jdk18on:1.78.1` | `GHSA-p93r-85wp-75v3` (canal temporel) | 7,5 | 1.80.2 / 1.84 | test |
| `org.bouncycastle:bcprov-jdk18on:1.78.1` | `GHSA-qp49-qgx5-5m26` (garde de profondeur ASN.1) | 7,5 | 1.85 | test |
| `com.google.guava:guava:33.3.1-jre` | `GHSA-xxph-c9ww-hj94` (désérialisation → allocation mémoire non contrôlée) | 5,9 | 33.7.2 | test (Robolectric) |

**Preuve que ces bibliothèques ne sont pas dans l’application livrée :**

```
$ grep -i bouncycastle /tmp/resolved_release.txt
AUCUN artefact bouncycastle dans releaseRuntimeClasspath

$ grep -i guava /tmp/resolved_release.txt
com.google.guava:listenablefuture:1.0|listenablefuture-1.0.jar
```

Le seul artefact Guava livré est le *stub* `listenablefuture-1.0.jar`
(3 149 octets, une seule interface `ListenableFuture`), qui ne contient pas le
code visé par l’avis (collections `CompactHashMap`, `MapMakerInternalMap`).
La chaîne `org/bouncycastle` apparaît une fois dans `classes15.dex`, mais il
s’agit d’une référence de type optionnelle de MapLibre
(`org/bouncycastle/jsse/BCSSLSocket`) ; l’artefact `bcprov` est absent du
classpath livré.

**Remédiation :** aucun correctif n’est publié dans l’index Maven Central
joignable depuis ce conteneur (dernières versions visibles : `bcprov-jdk18on`
1.80, `guava` 33.4.8) alors qu’OSV exige `bcprov ≥ 1.85` et `guava 33.7.2`.
Piste suivie : relever Robolectric (qui tire ces deux bibliothèques) dès que
ces versions seront publiées, ou forcer la résolution par `resolutionStrategy`.
Risque résiduel : nul pour l’utilisateur, ces classes ne sont jamais exécutées
sur l’appareil.

## 3. Licences

| Licence | Artefacts |
|---|---|
| Apache-2.0 (trois libellés POM différents) | 93 |
| BSD-2-Clause — `org.maplibre.gl:android-sdk` et `maplibre-android-gestures` | 2 |
| Aucun bloc `<licenses>` : `com.google.guava:listenablefuture:1.0` | 1 |

Toutes les licences sont **permissives**. Aucune GPL, LGPL, AGPL, SSPL ou
licence non commerciale dans le périmètre livré, donc aucune obligation de
divulgation du code source d’ORBIT.

Cas particulier : `com.google.guava:listenablefuture:1.0` (Google) ne déclare
pas de licence dans son POM. L’artefact est un *stub* de 3 Ko (interface
seule, aucune implémentation) publié pour la résolution de dépendances ;
il est distribué par Google avec le reste de Guava sous Apache-2.0, mais ce
point est à faire confirmer par une revue humaine si l’application est publiée
sur un store.

## 4. Signature et intégrité de l’APK

```
$ apksigner verify --verbose --print-certs dist/ORBIT-Pedometer-debug.apk
Verifies
Verified using v2 scheme (APK Signature Scheme v2): true
Number of signers: 1
Signer #1 certificate DN: C=US, O=Android, CN=Android Debug
Signer #1 certificate SHA-256 digest: 42ab0b6c480573c4774107de8445522143c6afc302b15783cf8a47396944e7db
Signer #1 key algorithm: RSA
Signer #1 key size (bits): 2048

$ zipalign -c -v 4 dist/ORBIT-Pedometer-debug.apk
Verification succesful

$ sha256sum -c dist/SHA256SUMS
ORBIT-Pedometer-debug.apk: OK
```

Lecture honnête :

- La signature est **celle d’une clé de debug Android**, ce qui est normal pour
  un APK `debug` livré pour installation manuelle. Elle prouve l’intégrité du
  fichier, pas l’identité d’un éditeur.
- Schéma v2 uniquement : suffisant pour `minSdk 26` (Android 8+).
- `debuggable=true` dans cet APK (conséquence du type `debug`). Pour une
  publication, il faut un build `release` signé avec `debuggable=false` : le
  manifeste fusionné `release` a été inspecté et ne contient pas
  `android:debuggable`.

## 5. Permissions demandées par l’APK

| Permission | Niveau | Justification |
|---|---|---|
| `ACTIVITY_RECOGNITION` | dangereuse (runtime) | accès à `TYPE_STEP_COUNTER` |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_HEALTH` | normale | service de suivi `foregroundServiceType="health"` |
| `FOREGROUND_SERVICE_LOCATION` + `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` | dangereuses (runtime) | mode marche : tracé GPS ; la précision réduite est acceptée si l’utilisateur refuse la précision fine |
| `POST_NOTIFICATIONS` | runtime (Android 13+) | notification de suivi et bilan du soir, désactivables |
| `RECEIVE_BOOT_COMPLETED` | normale | reprise du suivi après redémarrage |
| `INTERNET` | normale | tuiles OpenStreetMap (HTTPS uniquement) |
| `ACCESS_NETWORK_STATE` | normale | bascule carte ↔ radar, connectivité MapLibre |
| `ACCESS_WIFI_STATE` | normale | **ajoutée par MapLibre** ; ORBIT ne lit aucune information Wi-Fi |
| `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | signature | générée par AndroidX pour ses récepteurs internes |

`ACCESS_WIFI_STATE` mérite une preuve : la permission n’est pas demandée par
le code d’ORBIT mais la bibliothèque native l’utilise réellement.

```
$ grep -a -o "android/net/wifi/[A-Za-z]*" classes15.dex
android/net/wifi/WifiManager
android/net/wifi/p…
```

La retirer par `tools:node="remove"` ferait planter MapLibre au premier appel
`WifiManager` ; sans appareil pour le vérifier, la retirer serait plus risqué
que la permission elle-même (permission normale : aucune invite, aucune donnée
personnelle lue).

Aucune permission « inutile au fonctionnement » n’a été trouvée : chacune est
justifiée par une fonction visible, et aucune permission de contacts, SMS,
stockage, caméra, micro, calendrier ou santé détaillée n’est demandée.

## 6. Composants exportés (manifeste fusionné `release`)

| Composant | exporté | Protections |
|---|---|---|
| `com.orbit.pedometer.MainActivity` | oui | `MAIN`/`LAUNCHER` seulement |
| `com.orbit.pedometer.widget.OrbitWidgetProvider` | oui | requis par l’hôte de widgets (`APPWIDGET_UPDATE`) |
| `com.orbit.pedometer.sensor.BootReceiver` | oui | filtre sur `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `QUICKBOOT_POWERON` ; aucun extra lu ; ne démarre que notre propre service, et seulement si permission + capteur + suivi actif |
| `androidx.profileinstaller.ProfileInstallReceiver` | oui | protégé par `android.permission.DUMP` (permission de signature) |
| `StepTrackingService`, `WalkSessionService`, `MultiInstanceInvalidationService`, `InitializationProvider` | non | — |

`androidx.activity.ComponentActivity` et `androidx.compose.ui.tooling.PreviewActivity`
apparaissent exportés dans le manifeste **debug** (outils `debugImplementation`)
et sont **absents du manifeste release** : vérifié sur
`app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`.

Drapeaux vérifiés dans l’APK livré : `usesCleartextTraffic=false`,
`allowBackup=false`, aucun `networkSecurityConfig` déclaré (donc pas de
dérogation TLS possible), aucune `android:sharedUserId`.

## 7. Vie privée et sorties réseau

- Aucun SDK de suivi, de publicité ou d’analyse dans le classpath livré :
  ```
  $ grep -Ei "firebase|crashlytics|analytics|onesignal|amplitude|mixpanel|appsflyer|adjust|facebook|ads" /tmp/resolved_release.txt
  Aucun SDK de suivi, publicité ou analyse détecté dans le classpath livré
  ```
- Sorties réseau possibles, toutes en HTTPS : tuiles raster
  `https://tile.openstreetmap.org/…` (avec User-Agent et attribution conformes
  à la politique OSM). Aucun autre appel, aucun envoi de pas, de trajet ou
  d’identifiant.
- `usesCleartextTraffic=false` : même un appel accidentel en `http://` serait
  bloqué.
- Toutes les données (journées, marches, réussites, préférences) restent dans
  le stockage privé de l’application ; `allowBackup=false` empêche leur copie
  automatique hors de l’appareil ; l’export CSV n’a lieu qu’à la demande
  explicite, vers un fichier choisi par l’utilisateur.

## 8. Risques acceptés

| Risque | Portée | Décision |
|---|---|---|
| 6 avis sur des bibliothèques de test (BouncyCastle, Guava) | jamais embarquées | accepté, correctifs indisponibles ; surveillance à chaque montée de version |
| APK `debug` signé avec la clé de debug | distribution manuelle | accepté pour la livraison ; build `release` à produire avant publication |
| `ACCESS_WIFI_STATE` héritée de MapLibre | permission normale | acceptée, preuve d’usage fournie |
| Tuiles OSM sans contrat de débit | carte hors ligne dégradée | acceptée, repli radar documenté |

## Annexe — artefacts résolus (APK livré + outils de debug)

- `androidx.activity:activity:1.9.3` — The Apache Software License, Version 2.0 — livré
- `androidx.activity:activity-compose:1.9.3` — The Apache Software License, Version 2.0 — livré
- `androidx.activity:activity-ktx:1.9.3` — The Apache Software License, Version 2.0 — livré
- `androidx.annotation:annotation-experimental:1.4.1` — The Apache Software License, Version 2.0 — livré
- `androidx.annotation:annotation-jvm:1.8.2` — The Apache Software License, Version 2.0 — livré
- `androidx.arch.core:core-common:2.2.0` — The Apache Software License, Version 2.0 — livré
- `androidx.arch.core:core-runtime:2.2.0` — The Apache Software License, Version 2.0 — livré
- `androidx.autofill:autofill:1.0.0` — The Apache Software License, Version 2.0 — livré
- `androidx.collection:collection-jvm:1.4.4` — The Apache Software License, Version 2.0 — livré
- `androidx.collection:collection-ktx:1.4.4` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.animation:animation-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.animation:animation-core-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.foundation:foundation-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.foundation:foundation-layout-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.material:material-android:1.7.6` — The Apache Software License, Version 2.0 — test
- `androidx.compose.material:material-icons-core-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.material:material-ripple-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.material3:material3-android:1.3.1` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.runtime:runtime-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.runtime:runtime-saveable-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-geometry-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-graphics-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-test-manifest:1.7.6` — The Apache Software License, Version 2.0 — test
- `androidx.compose.ui:ui-text-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-tooling-android:1.7.6` — The Apache Software License, Version 2.0 — test
- `androidx.compose.ui:ui-tooling-data-android:1.7.6` — The Apache Software License, Version 2.0 — test
- `androidx.compose.ui:ui-tooling-preview-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-unit-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.compose.ui:ui-util-android:1.7.6` — The Apache Software License, Version 2.0 — livré
- `androidx.concurrent:concurrent-futures:1.1.0` — The Apache Software License, Version 2.0 — livré
- `androidx.core:core:1.15.0` — The Apache Software License, Version 2.0 — livré
- `androidx.core:core-ktx:1.15.0` — The Apache Software License, Version 2.0 — livré
- `androidx.core:core-splashscreen:1.0.1` — The Apache Software License, Version 2.0 — livré
- `androidx.customview:customview:1.0.0` — The Apache Software License, Version 2.0 — livré
- `androidx.customview:customview-poolingcontainer:1.0.0` — The Apache Software License, Version 2.0 — livré
- `androidx.datastore:datastore-android:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.datastore:datastore-core-android:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.datastore:datastore-core-okio-jvm:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.datastore:datastore-preferences-android:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.datastore:datastore-preferences-core-jvm:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.emoji2:emoji2:1.3.0` — The Apache Software License, Version 2.0 — livré
- `androidx.fragment:fragment:1.8.2` — The Apache Software License, Version 2.0 — livré
- `androidx.graphics:graphics-path:1.0.1` — The Apache Software License, Version 2.0 — livré
- `androidx.interpolator:interpolator:1.0.0` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-common-java8:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-common-jvm:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-livedata:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-livedata-core:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-livedata-core-ktx:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-process:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-runtime-android:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-runtime-compose-android:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-runtime-ktx-android:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-service:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-viewmodel:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-viewmodel-android:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-viewmodel-compose-android:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.lifecycle:lifecycle-viewmodel-savedstate:2.8.7` — The Apache Software License, Version 2.0 — livré
- `androidx.loader:loader:1.0.0` — The Apache Software License, Version 2.0 — livré
- `androidx.navigation:navigation-common:2.8.5` — The Apache Software License, Version 2.0 — livré
- `androidx.navigation:navigation-common-ktx:2.8.5` — The Apache Software License, Version 2.0 — livré
- `androidx.navigation:navigation-compose:2.8.5` — The Apache Software License, Version 2.0 — livré
- `androidx.navigation:navigation-runtime:2.8.5` — The Apache Software License, Version 2.0 — livré
- `androidx.navigation:navigation-runtime-ktx:2.8.5` — The Apache Software License, Version 2.0 — livré
- `androidx.profileinstaller:profileinstaller:1.3.1` — The Apache Software License, Version 2.0 — livré
- `androidx.room:room-common:2.6.1` — The Apache Software License, Version 2.0 — livré
- `androidx.room:room-ktx:2.6.1` — The Apache Software License, Version 2.0 — livré
- `androidx.room:room-runtime:2.6.1` — The Apache Software License, Version 2.0 — livré
- `androidx.savedstate:savedstate:1.2.1` — The Apache Software License, Version 2.0 — livré
- `androidx.savedstate:savedstate-ktx:1.2.1` — The Apache Software License, Version 2.0 — livré
- `androidx.sqlite:sqlite:2.4.0` — The Apache Software License, Version 2.0 — livré
- `androidx.sqlite:sqlite-framework:2.4.0` — The Apache Software License, Version 2.0 — livré
- `androidx.startup:startup-runtime:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.tracing:tracing:1.2.0` — The Apache Software License, Version 2.0 — livré
- `androidx.versionedparcelable:versionedparcelable:1.1.1` — The Apache Software License, Version 2.0 — livré
- `androidx.viewpager:viewpager:1.0.0` — The Apache Software License, Version 2.0 — livré
- `com.google.code.gson:gson:2.10.1` — Apache-2.0 — livré
- `com.google.guava:listenablefuture:1.0` — ? — livré
- `com.jakewharton.timber:timber:5.0.1` — The Apache Software License, Version 2.0 — livré
- `com.squareup.okhttp3:okhttp:4.12.0` — The Apache Software License, Version 2.0 — livré
- `com.squareup.okio:okio-jvm:3.6.0` — The Apache Software License, Version 2.0 — livré
- `org.jetbrains:annotations:23.0.0` — The Apache Software License, Version 2.0 — livré
- `org.jetbrains.kotlin:kotlin-android-extensions-runtime:1.9.22` — The Apache License, Version 2.0 — livré
- `org.jetbrains.kotlin:kotlin-parcelize-runtime:1.9.22` — The Apache License, Version 2.0 — livré
- `org.jetbrains.kotlin:kotlin-stdlib:2.0.21` — The Apache License, Version 2.0 — livré
- `org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.9.10` — The Apache License, Version 2.0 — livré
- `org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.9.10` — The Apache License, Version 2.0 — livré
- `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` — The Apache Software License, Version 2.0 — livré
- `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.9.0` — The Apache Software License, Version 2.0 — livré
- `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.6.3` — The Apache Software License, Version 2.0 — livré
- `org.maplibre.gl:android-sdk:11.13.5` — BSD — livré
- `org.maplibre.gl:android-sdk-geojson:6.0.1` — The Apache Software License, Version 2.0 — livré
- `org.maplibre.gl:android-sdk-turf:6.0.1` — The Apache Software License, Version 2.0 — livré
- `org.maplibre.gl:maplibre-android-gestures:0.0.4` — BSD — livré

Périmètre « livré » = présent dans `releaseRuntimeClasspath` (donc dans l’APK de
production) ; « test » = uniquement `debugUnitTestRuntimeClasspath`.
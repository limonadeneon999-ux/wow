# Journal de mission — ORBIT V1.1 « The Night Shift »

Branche : `feature/orbit-v1.1-map-reliability` (depuis `feature/pixel8-pedometer`).
Environnement : conteneur Linux, **pas de KVM**, donc **aucun émulateur** et
**aucun téléphone connecté**. Tout ce qui est écrit ici a réellement été
exécuté ; rien n'est simulé.

## Phase 0 — Inspection (réel)

- Dépôt `limonadeneon999-ux/wow`, HEAD `e1d887f` sur
  `feature/pixel8-pedometer`, aucune modification locale non commitée.
- `main` intacte (`578431f`), jamais touchée.
- Réseau sortant disponible : Maven Central, tuiles OSM (HTTP 200).
- Aucun `/dev/kvm` → décision : tests JVM/Robolectric, audit d'arbre de
  sémantique, pas de capture GPU (déjà constaté à la mission précédente).
- SDK 35, AGP 8.7.3, Kotlin 2.0.21, Gradle 8.11.1.

## Phase 1 — Carte géographique réelle (réalisé)

Dépendance ajoutée : `org.maplibre.gl:android-sdk:11.13.5` (BSD-2, sans clé),
`okhttp:4.12.0` (transitif, utilisé pour le User-Agent).

Fichiers créés :
- `ui/map/OsmMapStyle.kt` : style raster OSM, HTTPS, attribution obligatoire,
  réglages d'assombrissement pour le thème sombre.
- `ui/map/OrbitWalkMap.kt` : `MapView` MapLibre dans Compose, cycle de vie
  complet, source GeoJSON pour le tracé, halos et marqueurs (couches ligne et
  cercle), caméra suiveuse avec throttle 2,5 s, détection du geste utilisateur.
- `ui/map/NetworkStatus.kt` : détection réseau pour basculer en radar.
- `OrbitApplication` : `MapLibre.getInstance` + intercepteur OkHttp posant
  `User-Agent: ORBIT-Pedometer/1.1 (...)`.

Conformité politique OSM :
- HTTPS uniquement, aucun préchargement, aucune fonction hors ligne,
  attribution « © OpenStreetMap contributors » affichée en permanence ;
- User-Agent applicatif explicite ;
- aucune clé d'API, aucun compte, aucun envoi du parcours.

Le radar ORBIT existant est conservé : bascule Carte / Radar pendant la
marche et dans les paramètres.

## Phase 2 — Mode marche V2 (réalisé)

Moteur (`WalkSessionTracker`) :
- rejet des sauts GPS impliquant plus de 8 m/s, avec réancrage sans distance
  inventée (compteur `resyncs`) ;
- rejet des points de précision > 35 m et des points trop proches ;
- temps en mouvement réel, vitesse maximale, précision GPS exposée ;
- vitesse instantanée lissée, remise à zéro après 8 s sans point.

Données : Room v3 (`movingMillis`, `maxSpeedMps`) avec migration 2 → 3
vérifiée ; tracé horodaté (`lat,lng,temps`) rétrocompatible avec l'ancien
format.

Interface :
- tableau de bord : durée, temps en mouvement, distance, pas, vitesse
  actuelle, vitesse moyenne, vitesse max, allure moyenne ;
- pastille GPS avec précision réelle, état « recherche du signal » ;
- bascule Carte / Radar, bouton recentrer, attribution ;
- confirmation avant de terminer ;
- écran de résumé après la marche (carte + métriques) ;
- écran de détail d'une marche passée avec fractions kilométriques calculées
  sur les horodatages réels.

Fiabilité :
- GPS coupé pendant les pauses (batterie) ;
- notification de marche limitée à une mise à jour toutes les 5 s ;
- brouillon de marche écrit sur disque (tracé en ajout, totaux toutes les
  5 s) et **récupéré au démarrage** si le processus a été tué.

## Phase 3 — Records, widget, bilan du soir (réalisé)

- `WalkStats` : marches totales, distance totale, plus longue marche,
  meilleure vitesse moyenne (référence exigeant ≥ 10 min et ≥ 300 m).
- `HistoryStats` : comparaison avec la **semaine précédente** (pas de
  pourcentage inventé si la semaine précédente est vide).
- Carte « Records de marche » dans Statistiques, comparaison hebdomadaire
  sur l'accueil.
- Widget d'écran d'accueil 4 × 2 : pas, objectif, jauge, distance, appui
  pour ouvrir l'application.
- Bilan du soir : un seul message par jour après 20 h, canal dédié,
  mémorisé dans DataStore (aucun doublon après redémarrage).
- Durcissement : `usesCleartextTraffic="false"`.

## Phase 4 — Tests (réel)

`gradle :app:testDebugUnitTest` : **146 tests, 0 échec**.

Nouveaux tests :
- `WalkGpsQualityTest` (8) : saut aberrant, resynchronisation, doublon,
  précision insuffisante, perte de signal, plafond de vitesse, temps en
  mouvement, cohérence des totaux ;
- `WalkSplitsTest` (5) : fractions réelles, absence d'horodatage, tracé court,
  allure nulle, encodage rétrocompatible ;
- `OsmMapStyleTest` (8) : attribution, HTTPS, absence de clé, conformité,
  substitution d'URL, styles clair/sombre, zoom maximal, User-Agent ;
- `WalkStatsTest` / `WeeklyComparisonTest` (10) : records de marche,
  références minimales, comparaison hebdomadaire, fenêtres de dates ;
- `WalkScreenTest` (+1) : rendu du résumé de marche avec les valeurs réelles.

## Phase 5 — APK (réel)

`gradle :app:assembleDebug` → BUILD SUCCESSFUL.

- Fichier : `dist/ORBIT-Pedometer-debug.apk`
- Version : 1.1.0 (code 2), `minSdk` 26, `targetSdk` 35
- Taille : 37 Mo, ABIs `arm64-v8a` + `x86_64`, `libmaplibre.so` présent
- Signature : clé de debug Android (`apksigner verify` : OK)
- SHA-256 : `bca81323cd44ee86917a213cb7f2f826e60fffc74b94865ea2fb79275536142d`
- Permissions : ACTIVITY_RECOGNITION, localisation, services de premier plan
  (health/location), notifications, boot, INTERNET et ACCESS_NETWORK_STATE
  (tuiles), `usesCleartextTraffic=false`.

## Limites honnêtes

- Aucun test sur appareil physique ni émulateur : le rendu réel de la carte,
  la consommation GPS et le comportement écran éteint restent à valider sur
  un Pixel 8.
- Les tuiles OSM nécessitent un réseau ; hors ligne, ORBIT bascule sur le
  radar et le dit.
- Si OpenStreetMap limite le débit (politique d'usage), la carte peut
  afficher des tuiles manquantes ; l'application reste fonctionnelle.

---

# Journal — V1.2 « durcissement » (même branche)

Passe de fiabilité et d’accessibilité, sans nouvelle fonctionnalité visible.
Tout ce qui suit a été exécuté dans ce conteneur ; les sorties sont réelles.

## Phase A — Défauts trouvés et corrigés

| Défaut réel | Correctif | Test qui le prouve |
|---|---|---|
| Temps en mouvement crédité deux fois (GPS + pas) → total > durée de la marche | un seul repère `lastCreditAt`, `creditMovement()` | `WalkSessionTrackerTest` (17) |
| Pas effectués pendant une pause rattrapés à la reprise | `lastRawSteps` avancé pendant la pause | `WalkSessionTrackerTest` |
| Après redémarrage, pas cumulés présentés comme exacts | `approximate = true` → interface affiche « estimé » | `StepCounterEngineTest` (19) |
| Brouillon de marche écrit en place (fichier corrompu possible) | `.tmp` + renommage atomique, `begin()` propre, `clear()` complet | `WalkDraftStoreTest` (7) |
| Lecture disque du brouillon sur le fil principal | `withContext(Dispatchers.IO)` | `OrbitViewModelTest` (7) |
| Lectures de capteur identiques ouvrant une transaction Room | dernière valeur mémorisée, remise à zéro à la reprise | revue de code + service |
| Règle du bilan du soir non testable (dans le service) | extraite dans `SummaryPolicy` | `SummaryPolicyTest` (5) |
| Migration Room 1→3 / 2→3 cassée (`movingMillis` → `movingMs`) | SQL corrigé + test sur le schéma réel | `MigrationTest` (2) |
| Widget rafraîchi toutes les 15 s | plafonné à 1×/min | `OrbitWidgetProviderTest` (5) |
| Récupération d'un brouillon non idempotente : un arrêt entre l'écriture en base et l'effacement du brouillon créait une marche en double au démarrage suivant | `WalkRepository.saveRecovered()` supprime puis réinsère dans une transaction | `WalkRepositoryTest` (6) |
| Test `une marche interrompue est recuperee au demarrage` instable : il supposait l'événement déjà reçu | attente déterministe de l'événement et de l'effacement du brouillon (`CompletableDeferred` + sondage borné) ; 4 exécutions consécutives vertes | `OrbitViewModelTest` (7) |

## Phase B — Accessibilité (mesurée puis corrigée)

L’audit `UiAuditTest` vérifie maintenant, sur 7 écrans × 2 thèmes : débordement
horizontal, zones tactiles ≥ 48 dp, actions annoncées à TalkBack.

Défauts trouvés par cet audit, tous corrigés :

- `IconButton` Material 3 : zone cliquable réelle de **40 dp** → remplacé par
  `OrbitIconButton` (48 dp) pour le retour des paramètres et les flèches de mois ;
- cellules du calendrier : 40 dp → zone tactile sur toute la colonne (48,4 dp) ;
- puces d’objectif : 24 × 27 dp → 56 × 48 dp ;
- sélecteur Carte/Radar : 30 × 32 dp → 64 × 48 dp ;
- **les deux interrupteurs étaient annoncés « interrupteur » sans libellé** →
  ligne entière `toggleable` (`Role.Switch`), libellé et état annoncés ensemble.

Résultat du rapport `app/build/reports/ui-audit.txt` : 14 passes, **0
débordement**, **0 zone tactile visible sous 48 dp**, **0 action sans libellé**.

## Phase C — Tests (réel)

```
$ ./gradlew :app:testDebugUnitTest
179 tests, 23 classes, 0 échec, 0 ignoré   (146 avant cette passe)
```

La suite a été relancée avec `--rerun` (exécution forcée, aucun résultat mis en
cache), et le test de récupération a été rejoué 4 fois de suite pour vérifier
qu'il n'est pas instable.

```
```

## Phase D — Sécurité et dépendances (réel)

Voir le détail complet dans `docs/DEPENDANCES-SECURITE.md`.

- Résolution des artefacts : 92 dans `releaseRuntimeClasspath`, 96 dans le
  classpath debug, 147 dans le classpath de test.
- Recherche OSV (`api.osv.dev`, base GHSA + NVD) : **0 vulnérabilité connue
  dans le périmètre livré**. 6 avis existent uniquement dans les bibliothèques
  de test (BouncyCastle 1.78.1, Guava 33.3.1-jre, tirées par Robolectric) :
  aucun de ces artefacts n’est dans l’APK (vérifié par `grep` sur les
  coordonnées résolues et par inspection des `classes*.dex`).
- Licences : 93 Apache-2.0, 2 BSD-2-Clause (MapLibre), 1 artefact sans clause
  (`listenablefuture` stub de 3 Ko). Aucune licence copyleft.
- Permissions : 11 + la permission de signature générée par AndroidX. Chacune
  est justifiée par une fonction visible ; `ACCESS_WIFI_STATE` vient de
  MapLibre (référence `WifiManager` prouvée dans `classes15.dex`) et reste une
  permission normale.
- Composants exportés du manifeste release : `MainActivity`, le widget et
  `BootReceiver` (filtre d’actions, aucun extra lu) ; `ProfileInstallReceiver`
  est protégé par `android.permission.DUMP`. Les activités d’outillage
  (`PreviewActivity`, `ComponentActivity`) n’existent que dans le manifeste
  debug.
- `usesCleartextTraffic=false`, `allowBackup=false`, aucun SDK de suivi ou de
  publicité dans le classpath livré.

## Phase E — APK (réel)

```
$ ./gradlew :app:assembleDebug            → BUILD SUCCESSFUL
$ apksigner verify --verbose --print-certs dist/ORBIT-Pedometer-debug.apk
Verifies ; v2 : true ; 1 signataire
CN=Android Debug, SHA-256 42ab0b6c480573c4774107de8445522143c6afc302b15783cf8a47396944e7db
$ zipalign -c -v 4 dist/ORBIT-Pedometer-debug.apk   → Verification succesful
$ sha256sum -c dist/SHA256SUMS                      → ORBIT-Pedometer-debug.apk: OK
```

- Version : **1.2.1 (code 4)**, `minSdk` 26, `targetSdk` 35
- Taille : 38 443 036 octets, ABIs `arm64-v8a` + `x86_64`
- SHA-256 : `70660479be29b90b9f3dff4c2909e2a57dc332ecf46db875933dfffbc5542dea`

## Limites (inchangées)

- Aucun appareil physique ni émulateur (pas de `/dev/kvm`) : le comptage
  écran éteint, le GPS réel, le rendu des tuiles et la batterie restent à
  valider sur un Pixel 8 standard.
- L’APK livré est un build `debug` : signature de debug, `debuggable=true`.

---

# Journal — V1.3 « Aurore »

Passe de lecture de la journée : salutation, série, constance, jalons, résumé
mensuel. Aucune dépendance ni permission ajoutée.

## Livré (22 améliorations, détaillées dans `docs/AMELIORATIONS-V1.3.md`)

- `domain/Insights.kt` : salutation horaire, tendance bornée, niveaux de
  constance, grille de 12 semaines, résumé mensuel.
- `OrbitUiState.hour` + `refreshedAt()` + minuteur d'une minute : heure locale
  vivante et bascule de jour à minuit sans aucune lecture disque.
- Accueil : salutation + date, pastille « Série de N jours » (glyphe flamme),
  carte Constance (grille + légende + état vide), barre vers le prochain jalon.
- Historique : bandeau total / moyenne / objectifs du mois affiché.
- Accessibilité : descriptions TalkBack du graphique hebdomadaire et de la
  carte de constance ; vibration légère au changement d'onglet.
- Audit d'interface étendu à police 1,3× et 2,0×.

## Résultats réels

```
./gradlew :app:testDebugUnitTest --rerun
202 tests, 26 classes, 0 échec, 0 ignoré        (179 avant cette passe)

build/reports/ui-audit.txt
16 passes, 0 débordement, 0 zone tactile < 48 dp, 0 action muette
```

## Version

- **1.3.0 (code 5)**, `minSdk` 26, `targetSdk` 35.
- APK : `dist/ORBIT-Pedometer-debug.apk`, 38 460 528 octets, ABIs
  `arm64-v8a` + `x86_64`.
- SHA-256 : `a3836dd1ecd3eabbb6c3dceb69ef4473f000faacd15651eb8649cceb7607d187`
- `apksigner verify` → OK (schéma v2, clé de debug) ; `zipalign -c 4` → OK ;
  `sha256sum -c dist/SHA256SUMS` → OK.

---

# Journal — V1.4 « Profil »

Suite de la campagne de 300 améliorations (registre : `docs/AMELIORATIONS-REGISTRE.md`).

## Livré (améliorations 23 à 40)

- Domaine : médiane robuste (`medianSteps`), profil de la semaine
  (`weekdayProfile` + `WeekdayStat`), pas restants (`remainingToGoal`),
  pourcentage non plafonné (`goalPercent`), pourcentage signé typographique
  (`Fr.signedPercent`), nom de jour (`Fr.weekdayName`).
- Statistiques : carte « Journée type » (médiane réelle + 7 barres, aujourd'hui
  en cyan, jours sans mesure en tiret) avec description TalkBack.
- Accueil : « Encore N pas » + tendance « vs hier » sous le cercle, ou pastille
  « Objectif atteint » en turquoise avec coche.
- Historique : ligne « Meilleur jour du mois » avec la date.
- Réussites : pastille « Presque » à partir de 80 %, description vocale par carte.
- Réglages : « Rétablir 0,72 m » quand la foulée a été modifiée.
- TalkBack : titres d'écran en `heading()` (accueil, statistiques, historique,
  réussites, paramètres).
- Tests : 6 tests domaine/formateurs + 6 tests d'interface supplémentaires.

## Résultats réels

```
./gradlew :app:testDebugUnitTest --rerun
214 tests, 26 classes, 0 échec, 0 ignoré        (202 avant)

build/reports/ui-audit.txt
16 passes, 0 débordement, 0 zone tactile < 48 dp, 0 action muette
```

## Version

- **1.4.0 (code 6)**, `minSdk` 26, `targetSdk` 35.
- APK : `dist/ORBIT-Pedometer-debug.apk`, 38 477 696 octets.
- SHA-256 : `53ed973ae2e258077d450751b9ca6b2575b73c09e8e464e124467f1a60309c00`
- `apksigner verify` OK (v2), `zipalign -c 4` OK, `sha256sum -c` OK.

---

# Journal — V1.5 « Mesure »

Améliorations 41 à 63 du registre.

## Livré

- Domaine : `Insights.topDays`, `activeDays`/`regularityPercent`,
  `monthOverMonth`, `daysSinceFirst`, `dailySummaryText` ; `Fr.compactNumber`.
- Statistiques : cartes « Régularité 30 j » (avec ancienneté du suivi),
  « vs mois précédent » et « Vos meilleures journées » (top 5 réel).
- Accueil : carte « Résumé du jour » avec partage Android et copie presse-papiers,
  pastille d'objectif annoncée par TalkBack (live region).
- Réussites : tri « Proches d'abord », compteur « X presque débloquées ».
- Historique : raccourcis de période, badge « Record personnel ».
- Constance : apparition en fondu, coupée si les animations sont réduites.
- Accessibilité mesurée : trois couleurs corrigées après calcul WCAG
  (texte atténué sombre 4,24 → 5,28 sur surface, alerte claire 3,91 → 5,64,
  turquoise clair 4,54 → 4,84) et cible tactile minimale de 48 dp sur
  `OrbitButton` — défaut réel révélé par l'audit.

## Résultats réels

```
./gradlew :app:testDebugUnitTest --rerun
246 tests, 27 classes, 0 échec, 0 ignoré        (214 avant)

build/reports/ui-audit.txt
32 passes, 0 débordement, 0 zone tactile < 48 dp, 0 action muette
PaletteContrastTest : 4 tests, seuils AA respectés sur 3 fonds × 2 thèmes
```

## Version

- **1.5.0 (code 7)**.
- APK : `dist/ORBIT-Pedometer-debug.apk`, 38 495 364 octets.
- SHA-256 : `dca3620c95809a25cdaa9c3067299e52c5b0951234a3d3923f343ace31753413`
- `apksigner verify` OK (v2), `zipalign -c 4` OK, `sha256sum -c` OK.

---

# Journal — V1.6 « Repères »

Améliorations 64 à 71 du registre.

- `Insights.weekSummary` : phrase de synthèse sur sept jours, construite sur les
  seules journées mesurées, avec accords au pluriel corrects.
- `Insights.bestWeekRange` : meilleure semaine glissante et ses bornes réelles.
- `Insights.mostActiveWeekday` : jour de semaine au meilleur moyenne mesurée.
- `Insights.monthProjection` : projection du mois uniquement après sept journées
  mesurées (sinon null, donc rien à l'écran).
- `Insights.stepVariability` : écart-type d'échantillon, arrondi au plus proche.
- `Insights.goalBands` : répartition en quatre tranches d'objectif.
- Interface : carte « Cette semaine » et carte « Repères » (semaine record, jour
  le plus actif, projection, variabilité).

```
./gradlew :app:testDebugUnitTest --rerun
252 tests, 27 classes, 0 échec, 0 ignoré        (246 avant)
ui-audit.txt : 32 passes, 0 défaut
```

Version **1.6.0 (code 8)** ; APK 38 495 988 octets ; SHA-256
`e83948cf1bb480996d212c4406a28281038031c8adc424589632938ef823d365` ;
signature v2 et alignement vérifiés.

---

# Journal — V1.7 « Lisibilité »

Améliorations 72 à 81 du registre.

- Objectif hebdomadaire : `UserSettings.weeklyGoal` (3 500 → 420 000, pas de
  3 500), `sanitizeWeeklyGoal`, persistance DataStore, réglage pas-à-pas.
- `Insights.weeklyProgress` (depuis le lundi, aujourd'hui inclus) et
  `weeklyPercent` (non plafonné) ; carte « Objectif de la semaine ».
- Carte « Répartition des journées » : quatre tranches, barres proportionnelles
  au maximum observé, alimentées par `Insights.goalBands`.
- Contraste élevé : `HighContrastDarkOrbitPalette` / `HighContrastLightOrbitPalette`,
  texte ≥ 7:1 sur `background`, `surface` et `surfaceHigh`, accents ≥ 4,5:1 ;
  `OrbitTheme(highContrast = …)` et réglage dans les paramètres.
- `SectionHeader` : `contentDescription` en casse normale pour TalkBack.
- `CsvExporter.suggestedName(LocalDateTime)` horodaté et testé.

```
./gradlew :app:testDebugUnitTest --rerun
262 tests, 28 classes, 0 échec, 0 ignoré        (252 avant)
ui-audit.txt : 34 passes (dont contraste élevé clair/sombre), 0 défaut
PaletteContrastTest : 6 tests
```

Version **1.7.0 (code 9)** ; APK 38 513 760 octets ; SHA-256
`1410c5922481707bd6274903f728467dc5584efadcf0e3d17aa64ee1baef5899` ;
signature v2 et alignement vérifiés.

---

# Journal — V1.8 « Repères du mois »

Améliorations 82 à 87 du registre.

- `Insights.newRecordsIn(days, month)` : parcours chronologique, une égalité ne
  crée pas de record, journées à zéro ignorées.
- Repères : « Records battus ce mois » et « Depuis le début » (total cumulé).
- Historique : bouton « Aujourd'hui » contextuel.
- `Fr.dayMessage` : bande 150–199 % avec message neutre.
- Paramètres : FAQ de cinq questions dépliables (réponse affichée à l'appui).

```
./gradlew :app:testDebugUnitTest --rerun
267 tests, 28 classes, 0 échec, 0 ignoré        (262 avant)
ui-audit.txt : 34 passes, 0 défaut
```

Version **1.8.0 (code 10)** ; APK 38 531 884 octets ; SHA-256
`c24ef957d804edf4824769702f02e90d12d00b7dbd128c703d9a3082c1552157` ;
signature v2 et alignement vérifiés.


## V1.9 « Raccourcis et preuves » — 22 décembre 2026

- Livraison de 28 améliorations supplémentaires (registre : 115 / 300).
- `OrbitShortcuts` : trois raccourcis d'application construits à l'exécution
  (Statistiques, Historique, Suspendre/Reprendre), signalés à
  `ShortcutManagerCompat.reportShortcutUsed`.
- `PauseTileService` : tuile de réglages rapides, permission
  `BIND_QUICK_SETTINGS_TILE` vérifiée par test et dans l'APK (`aapt2 dump xmltree`).
- Matériau You optionnel : accents système, fonds ORBIT inchangés.
- Neuf analyses : écarts par jour, moyenne mobile 7 j, tendance 7 j, médiane 7 j,
  meilleur mois, meilleur trimestre, comparaison annuelle, jour le plus calme,
  fréquence d'atteinte sur 30 jours.
- Tests : **292 / 32 classes, 0 échec, 0 ignoré** ; `lintDebug` : 0 erreur.
- Mesures JVM : 10 000 journées agrégées en 32 ms ; 5 000 insertions groupées en 363 ms.
- APK : 38 648 206 octets, SHA-256
  `8ca575aecc23c24150afbc0b29627037979062035ace0d79f59eea0edefc4320`,
  `zipalign -c 4` OK, `apksigner verify` v2 OK.
- Limite inchangée : aucun appareil Pixel 8 connecté, donc pas de mesure batterie
  ni de test matériel ; tout est vérifié par tests JVM/Robolectric et inspection de l'APK.

### Complément 1.9.1

- Réduction des animations : réglage interne `reduceMotion` + respect strict du
  réglage système (`resolveReduceMotion` ne fait qu'ajouter une réduction) ;
  l'anneau passe en rendu statique au lieu de ses deux animations infinies.
- Anneau : `stateDescription` explicite (« Objectif atteint » ou « N % de l'objectif »),
  vérifié par trois tests de sémantique, y compris en mode animations réduites.
- Reclassements honnêtes : audit des zones tactiles (34 passes, 0 cible < 48 dp),
  horloge en recul, capteur remis à zéro, valeur de capteur qui recule, base de dix ans.
- Registre : **123 / 300** livrées, 177 planifiées, doublons retirés du plan.
- Tests : **297 / 33 classes**, 0 échec. Délai de 12 tests du ViewModel porté à 15 s
  (échec intermittent de 5 s sous charge de la suite complète, jamais seul).
- APK 1.9.1 : 38 550 648 octets, SHA-256 `6ce8f3be95f1e05e53fdb03ddac1e7a6a9c1c607c4033c09dc6160ecfd466568`.

### Complément 1.9.2

- `CsvExporter.build` : contenu CSV extrait en fonction pure (BOM, en-tête, colonnes),
  testé sans `ContentResolver` ; l'export réel utilise la même fonction.
- Deux tests ajoutés : export vide (en-tête seul) et export partiel (colonne `estimation` = oui).
- Un test d'interface vérifie que l'annotation « Certaines heures ont été estimées » apparaît
  réellement sur l'accueil pour une journée estimée.
- Suite complète : **300 tests / 33 classes, 0 échec**.
- APK 1.9.2 : 38 550 644 octets, SHA-256 `77f46f245968022254d12ce00f82772a284e229fd95636ab64721bd26ba568e4`.

### V1.9.3 — accessibilité mesurée, stockage et rétention (150/300)

- `OrbitRing` : `liveRegion` poli + `traversalIndex` 1 ; l'en-tête de l'accueil
  prend l'index 0. Test d'ordre de lecture ajouté.
- `AreaChart` : description TalkBack calculée sur les valeurs réelles (min, max,
  objectif) ou message explicite quand aucune journée n'est mesurée.
- `EmptyState` : illustration marquée décorative (`clearAndSetSemantics`).
- `OrbitLog` : journal unique, muet hors debug ; 16 appels `Log.` remplacés.
- `StaticAuditTest` (4 tests) : aucune alarme, aucun verrou de réveil, aucun
  journal brut, aucune localisation en arrière-plan.
- Domaine : `daysBelowGoalStreak`, `bestGoalStreak`, `recordsByMonth` + 3 tests.
- `StorageInfo` : occupation réelle (base + brouillons) affichée dans les
  paramètres, vérifiée par test.
- `WalkDraftStore.cleanupOrphans` : brouillon valide conservé, fichiers
  illisibles et `.tmp` supprimés (3 tests).
- Rétention configurable : `deleteBefore` (DAO), purge immédiate au changement,
  purge au démarrage, 2 tests de dépôt.
- Docs : installation Pixel 8, dépannage, test matériel + protocole de foulée,
  checklist de livraison, architecture Mermaid, contribution, script
  `tools/build-apk.sh` et manifeste de version.
- Registre : 25 doublons (éléments à la fois « livrés » et « planifiés ») retirés ;
  total maintenu à 300.
- Suite : **320 tests / 36 classes, 0 échec** ; lint 0 erreur, 133 avertissements.
- APK 1.9.3 : 38 552 076 octets, SHA-256 `41ae50f2f8d3f310a633894a9b428875640cf7b23ba5803f868090baa6c0db52`.

### V1.9.4 — recherche de date, export des marches, doublon retiré (154/300)

- `DateSearch` : ISO, canadien-français, compact ; refuse futur, antérieur à
  1970 et dates impossibles (6 tests). Champ + bouton « Aller » dans l'historique,
  erreur explicite si la saisie est invalide (test Compose).
- `CsvExporter.buildWalks` : second CSV (début, fin, pas, distance, durées,
  vitesses, GPS) + second lanceur SAF et entrée dans les paramètres (2 tests).
- `OrbitTextField` : composant de saisie cohérent avec l'identité, focus cyan,
  description d'accessibilité.
- Doublon détecté et retiré : le partage du résumé existait déjà
  (`Insights.dailySummaryText` + boutons Partager/Copier) ; mon ajout a été
  supprimé plutôt que dupliqué. Le test existant `InsightsUiTest` repasse vert.
- Registre : 4 éléments planifiés retirés (1 livré, 3 fusionnés avec leurs
  voisins) ; planification renumérotée 155 à 300.
- Suite : **329 tests / 37 classes, 0 échec** ; lint 0 erreur, 135 avertissements.
- APK 1.9.4 : 38 569 024 octets, SHA-256 `510cb517bcb80e7df3e2ff768fd79da549e0ac5db620595e4c62fd328f0d8e8c`.

### V1.9.5 — filtre de période, réussites réinitialisables, diagnostic (157/300)

- `OrbitSegmented` : sélecteur segmenté accessible (rôle bouton radio) ; utilisé
  pour filtrer les deux graphiques des statistiques sur 7, 30 ou 90 jours.
- `AchievementsRepository.clear()` + action dans les paramètres : les réussites
  se redébloquent à partir des données réelles, les journées restent intactes
  (3 tests sur base Room en mémoire).
- `Diagnostics.summary` : résumé copiable (version, API, modèle, capteur,
  permission, journées suivies) sans aucune donnée personnelle (3 tests).
- Registre : 157/300 livrées ; 143 planifiées (2 items livrés retirés, 1 fusion
  d'items d'export), renumérotation 158 à 300.
- Suite : **336 tests / 39 classes, 0 échec** ; lint 0 erreur, 135 avertissements.
- APK 1.9.5 : 38 586 052 octets, SHA-256 `1f7795034d0e9a9e1d3adc2a0f8ceecc44efad478852f15c7cb03458589dcd2b`.

### V1.9.6 — écran de bienvenue et garde-fous des préférences (159/300)

- `WelcomeScreen` : trois promesses vérifiables (capteur matériel, hors ligne,
  contrôle utilisateur), fond ORBIT, bouton « Commencer ». Affiché une seule
  fois : `onboardingSeen` persisté dans DataStore.
- `OrbitUiState.showWelcome` : piloté par les préférences réelles, jamais par un
  drapeau en mémoire ; testé de bout en bout dans `OrbitViewModelTest`.
- `SettingsRepositoryTest` (5 tests) : bornes objectif (500–60 000), foulée
  (0,40–1,20 m), rétention validée, thème relu, valeur inconnue → mode sombre.
- Lint : une erreur `StringFormatInvalid` détectée (« 100 % ») et corrigée en
  « Hors ligne à 100 % » ; lint repassé à 0 erreur.
- Registre : 159/300 livrées, 141 planifiées (renumérotées 160–300).
- Suite : **343 tests / 40 classes, 0 échec** ; lint 0 erreur, 135 avertissements.
- APK 1.9.6 : 38 676 694 octets, SHA-256 `9b18af5f0cde2659a037a3ee548cdc98e54ab4a33f823d761d6ce470f8fea4b5`.


## 22 décembre 2026 — lot 1.9.10

- Objectif du jour préservé lors des lectures de capteur (test rouge d'abord).
- Arbitrage capteur unique (`SensorSupport.arbitration`) branché sur l'état.
- Lectures impossibles traitées en remise à zéro plutôt qu'additionnées.
- Rétention et plafond d'historique réellement réglables dans Paramètres.
- Curseur de foulée : écritures regroupées via `DebouncedWriter`.
- Import CSV/JSON, export JSON/GPX, entretien de la base piloté par politique.
- Suite : 524 tests / 72 classes / 0 échec ; lint sans erreur.
- Modules jamais branchés retirés (mini-carte, auto-marche, GPS, journal,
  mode démo) : aucun code mort livré. Partage de la journée et rappel après
  trois jours sans données désormais branchés.
- APK debug + release + AAB reconstruits, `apksigner` v2 vérifié,
  empreintes dans `dist/SHA256SUMS`.

## 22 décembre 2026 — lot 1.10.0 « Marche et fiabilité »

- Marche automatique sur cadence réelle, pause/reprise seules, mode économie et
  alerte de marche longue.
- Marches : renommage, cadence, fractions kilométriques, mini-carte dans l'historique.
- Sauvegarde chiffrée (AES-GCM + PBKDF2) exportable et réimportable via SAF.
- Étiquettes de journée, zoom semaine, comparaison de deux journées, palier 10 000,
  réussites par mois, bannière de mise à jour.
- Fiabilité : contrôle croisé compteur/détecteur, journal de capteur en debug,
  escalade quand une permission est refusée en boucle, anneau mémorisé.
- Tests ajoutés : `RuntimeResilienceTest` (3), `ReleaseHygieneTest` (3),
  `RingMemoTest` (2), `FontScaleAuditTest` (5), `DayLabelCodecTest` (4) ;
  `NewFeaturesUiTest` corrigé (défilement avant assertion, en-têtes en majuscules).
- Suite complète : 580 tests, 82 classes, 0 échec.
- Sélecteur de langue retiré : aucune traduction en/es livrée, l'application reste
  entièrement en français canadien (169, 170 et 181 écartées avec justification).
- Livraison : `dist/ORBIT-Pedometer-debug.apk` (38 880 016 octets,
  SHA-256 `5cbad55191a879fa56470a6f977a5c499d5e1a903592693b428e6f6506f8ce4c`).

# Project memory — wow (workspace/project/wow)

## Durable facts — ORBIT (podomètre Android)

- Projet : `orbit/` (Kotlin + Compose + Room + DataStore), dépôt
  `github.com/limonadeneon999-ux/wow`, branche de travail
  **`feature/pixel8-pedometer`** ; V1.1 sur
  **`feature/orbit-v1.1-map-reliability`** (ne jamais pousser sur `main`).
- Environnement : pas de KVM → **aucun émulateur**. Build :
  `source ~/orbit-env.sh && gradle :app:assembleDebug` (Gradle système 8.x,
  SDK 35 à `~/android-sdk`). `orbit/local.properties` non versionné.
- Tests : `source ~/orbit-env.sh && ./gradlew :app:testDebugUnitTest --rerun`
  → **524 tests JVM/Robolectric (72 classes)**, 0 échec (état 2026-12-22, v1.9.10).
  Le wrapper Gradle 8.11.1 est généré mais téléchargerait une distribution.
- Pièges du sandbox :
  - `captureToImage()` (Compose) échoue sous Robolectric ici (timeout
    `forceRedraw`) et `decorView.draw(Canvas)` ne rend pas Compose → pas de
    captures d'écran ; utiliser l'inspection de l'arbre de sémantique
    (`UiAuditTest`, rapport `app/build/reports/ui-audit.txt`).
  - Un seul `setContent` par test Compose (sinon exception).
  - `gradle` doit être lancé en arrière-plan + `sleep` : la sortie dépasse le
    timeout de l'outil terminal.
- Décisions clés : `TYPE_STEP_COUNTER` (pas le détecteur), moteur pur
  testable, service de premier plan `health`, mode marche avec service
  `location` séparé, tracé GPS dessiné au Canvas (aucune tuile réseau),
  Room v2 avec migration explicite, `contentWindowInsets = safeDrawing`.
- Livrables : `dist/ORBIT-Pedometer-debug.apk` + `dist/SHA256SUMS`
  (format vérifiable `sha256sum -c`, sans commentaire sur la ligne de hash),
  `orbit/README.md`, `orbit/docs/TECHNIQUE.md`, skills dans `.skills/`.
- Honnêteté : aucun test matériel Pixel 8 réel n'a été effectué.

## État courant (2026-12-22)

- Version **1.9.10** (versionCode 21) ; registre `orbit/docs/AMELIORATIONS-REGISTRE.md`
  = **244 / 300** livrées (56 planifiées). Ne jamais cocher une ligne sans test ou
  mesure citée ; le script de vérif. d'unicité des numéros est décrit dans le log
  du 2026-12-22 (livrées et planifiées ne doivent jamais partager un numéro).
- Lint `:app:lintDebug` : 0 erreur, 137 avertissements.
- Empreintes v1.9.10 : debug `01d15ebc…21f36` (38 800 800 o), release `29848672…36b1`
  (28 389 873 o), AAB `ced5ef99…8f87`. `tools/verify-apk.sh` : schéma v2 OK
  (v1 absent = normal, minSdk 26) — ne pas exiger v1.
- Règle apprise : ne livrer aucun module non branché. Les uns après les autres
  (`AutoWalk`, `WalkMiniMap`, `GpsSampling`, `SensorJournal`, `PermissionGuard`,
  `DemoMode`, `VersionBanner`, `WeekWindow`, `DayComparison`) avaient des tests
  verts mais zéro appel en production → supprimés. Vérifier avec
  `grep -rn "\bSymbole\b" app/src/main/java | grep -v "/Symbole.kt"` avant commit.
- Release : `:app:assembleRelease` (R8) + `:app:bundleRelease`, signature lue dans
  `orbit/keystore.properties` (ignoré par Git ; clé dans `/tmp/orbit-release.jks`
  ici). Baseline profile dans `orbit/app/src/main/baseline-prof.txt`.
- Script de livraison : `orbit/tools/build-apk.sh [debug|release]` → APK + SHA-256
  + `dist/MANIFESTE-<variante>.md`. CI : `.github/workflows/orbit-android-ci.yml`
  (racine du dépôt, `working-directory: orbit`), écrite mais pas exécutée ici.
- Raccourcis d'application construits **à l'exécution** (`ui/shortcuts/OrbitShortcuts`) :
  un `shortcuts.xml` statique casse avec le suffixe `.debug`. `reportShortcutUsed` est appelé.
- Tuile QS `sensor/PauseTileService` (permission vérifiée par test + `aapt2 dump xmltree`).
- `reduceMotion` : `resolveReduceMotion(system, app)` = OR (le système gagne toujours).
- Pièges tests : `DaySteps` = `domain.model`, `date: LocalDate`, `activeMillis: Long` ;
  sémantique Compose via `onAllNodes(..., useUnmergedTree = true)` ; `performScrollTo()`
  avant `performClick()` ; pas de Mockito → extraire une fonction pure ;
  `OrbitViewModelTest` : délais portés à 15 s (faux échec sous charge de la suite).

## ORBIT facts worth keeping
- `SettingsScreen` parameters are positional-required: adding one means updating every test call site (InsightsUiTest, UiAuditTest, UiScreensTest).
- `SectionHeader` renders `title.uppercase()`; `Fr.longDate` capitalizes; default stride = `Distance.DEFAULT_STRIDE_METERS` (0.75).
- `StepCounterEngine.rollover` zeroes `lastEventEpochMillis`; cross-day catch-up is now flagged via `crossDayGapMinSteps` (500) + `lastEventBeforeRollover`.
- Never overwrite an existing test file blindly — `RingSemanticsTest` already existed with 4 tests.
- `tools/build-apk.sh` writes to repo-root `dist/` (not `orbit/dist/`).

## ORBIT (workspace/project/wow/orbit) — état 1.11.0

- Projet : `/workspace/project/wow/orbit` (Kotlin/Compose), artefacts dans `../dist/`.
- Env : `source $HOME/orbit-env.sh` (JDK 21, `ANDROID_HOME=$HOME/android-sdk`), keystore
  release `/tmp/orbit-release.jks` référencé par `orbit/keystore.properties` (hors Git).
- Vérification complète : `./gradlew :app:testDebugUnitTest :app:ktlintCheck :app:lintDebug
  :app:assembleDebug :app:jacocoDebugCoverage` (≈2 min). 590 tests / 85 classes.
- CI `orbit-android-ci.yml` : NE PAS réintroduire `android-actions/setup-android@v3`
  (paquet `tools` supprimé → échec). Acceptation des licences du SDK préinstallé suffit.
- Outils maison : `tools/check-licenses.py` (+`docs/licenses/tiers.json`), `tools/osv-scan.py`,
  `tools/release-notes.sh` (+`.py`), `tools/screenshots.py`, `tools/build-apk.sh`,
  `tools/verify-apk.sh`.
- Bump de version = 3 endroits : `app/build.gradle.kts`, `Privacy.VERSION`, 1re entrée
  de `Changelog` (sinon `PrivacyTest`/`ChangelogTest` échouent).
- Aucun appareil ni émulateur : tout ce qui touche au capteur, à la batterie ou à la
  fluidité reste « à vérifier sur Pixel 8 » (`docs/TEST-MATERIEL.md`).
- Branche de travail : `feature/orbit-v1.1-map-reliability`, jamais `main`.

- ORBIT (dans ce dépôt) : app Android Kotlin/Compose à `orbit/`. Livraison = bump
  `app/build.gradle.kts` (versionCode/Name) + `Changelog.kt` + `Privacy.VERSION` +
  `docs/RAPPORT-<v>.md` + `docs/AMELIORATIONS-REGISTRE.md` + `tools/build-apk.sh`
  debug|release + `dist/MANIFESTE-VERSION.json`/`SHA256SUMS` + captures via
  `ScreenshotTest` puis `tools/screenshots.py`. Version courante : 1.11.1 (24),
  632 tests. Branche de travail `feature/orbit-v1.1-map-reliability`, jamais `main`.

## Working notes
- Voir `.openhands/memory/2026-12-22.md`.

## V1.1 — carte réelle et fiabilité marche (branche `feature/orbit-v1.1-map-reliability`)

- Carte : `org.maplibre.gl:android-sdk:11.13.5` (BSD-2, aucune clé) + tuiles
  raster OSM HTTPS. Style construit en Kotlin (`ui/map/OsmMapStyle.kt`) —
  MapLibre ne sait pas parser un style « raster-only » sans `version: 8` et
  sources typées ; attribution + User-Agent obligatoires (politique OSM).
- `MapLibre.getInstance()` + intercepteur OkHttp User-Agent dans
  `OrbitApplication` (sinon tuiles refusées / crash à l'inflation).
- Room v3 : `walk_sessions.movingMillis`, `maxSpeedMps`, migration 2→3
  (ALTER TABLE, valeurs par défaut 0). Tracé `lat,lng,temps` rétrocompatible.
- Rejet des sauts GPS > 8 m/s avec réancrage (aucune distance inventée) :
  c'était le principal générateur de kilomètres fantômes.
- `WalkDraftStore` : tracé ajouté ligne par ligne dans `filesDir`, totaux
  toutes les 5 s, récupéré par `OrbitViewModel.recoverDraft()`. Effacer le
  brouillon **après** l'enregistrement réussi, jamais avant.
- Widget : `res/layout/widget_orbit.xml` + `OrbitWidgetProvider` (RemoteViews,
  `goAsync`), rafraîchi par `StepTrackingService`.
- `usesCleartextTraffic="false"` ; MapLibre ajoute INTERNET et
  ACCESS_NETWORK_STATE au manifeste fusionné.
- APK : `dist/ORBIT-Pedometer-debug.apk` (1.9.2, code 13 ; 38,5 Mo, arm64 +
  x86_64, SHA-256 `bca81323…`), signature debug vérifiée par `apksigner`.
- Toujours aucun test physique/émulateur : le rendu MapLibre n'a pas été
  observé. Ne jamais prétendre le contraire.

## V1.2 — durcissement fiabilité + accessibilité (même branche)

- Temps en mouvement : un seul repère `lastCreditAt` (`creditMovement`) —
  GPS et pas décrivent les mêmes secondes. Pas pendant une pause → avancer
  `lastRawSteps` sans créditer.
- Redémarrage téléphone : `rawDelta` = valeur cumulée **et** `approximate=true`.
- `WalkDraftStore` atomique (`.tmp` + rename), `begin()` efface les anciens
  totaux, `clear()` supprime le `.tmp` ; `recoverDraft()` sur `Dispatchers.IO`.
- `SummaryPolicy` (domain) extrait du service : bilan du soir testable.
  Widget limité à 1 rafraîchissement/min (`elapsedRealtime`).
- Accessibilité (corrigée, pas seulement mesurée) : M3 `IconButton` = 40 dp
  cliquable → `OrbitIconButton` 48 dp ; calendrier `.clickable` avant
  `.padding(3.dp)` ; puces 48 dp ; ligne `toggleable(Role.Switch)` +
  `Switch(onCheckedChange = null)` pour que TalkBack annonce le libellé.
- `UiAuditTest` vérifie désormais zones ≥ 48 dp et actions libellées
  (ignorer les nœuds hors viewport : bornes clippées à 0).
- Pièges de test à retenir : `runTest` = temps virtuel (⇒ `runBlocking` avec
  Room/DataStore réels) ; `Fr.number` utilise une espace insécable ;
  `ShadowSensor.newInstance(type)` ; `SemanticsActions.OnClick`.
- APK courant 1.9.2 (code 13) : `sha256 77f46f245968022254d12ce00f82772a284e229fd95636ab64721bd26ba568e4`.
- Campagne « 300 améliorations » : registre suivi dans `orbit/docs/AMELIORATIONS-REGISTRE.md`
  (300 lignes : 71 livrées, 229 planifiées + réserve hors décompte). Livrer ~15-20/tour, cocher
  seulement avec preuve, puis bump version + APK + push.
- V1.3 « Aurore » : `domain/Insights.kt` (greeting/level/constancy/monthSummary),
  `OrbitUiState.hour` + `refreshedAt()` (extension pure, testée) + `minuteTicks`;
  UI : `StreakPill`, `ConstancyGrid`, `ThinProgress`, `Glyph.FLAME`.
  V1.4 « Profil » : medianSteps, weekdayProfile, remainingToGoal, goalPercent,
  Fr.signedPercent/weekdayName, WeekdayProfileChart, heading() sur les titres.
  V1.5 « Mesure » : régularité 30 j, top 5, mois précédent, résumé partageable,
  contraste WCAG corrigé (PaletteContrastTest), OrbitButton 48 dp min.
  V1.6 « Repères » : weekSummary, bestWeekRange, mostActiveWeekday,
  monthProjection, stepVariability, goalBands.
  Suite : 252 tests / 27 classes ; audit UI 32 passes (7 écrans, 1,3×/2×, 2 thèmes).
- Piège Compose test : `setContent` ne peut être appelé qu'une fois par test
  (IllegalStateException) → découper en plusieurs tests.
- Audit sécurité reproductible (voir `orbit/docs/DEPENDANCES-SECURITE.md`) :
  OSV `POST /v1/querybatch` avec `{"package":{"name":"g:a","ecosystem":"Maven"}}`
  sur les coordonnées résolues (script d'init Gradle `-I` + tâche maison) ;
  licences lues dans les POM du cache Gradle ; `apksigner verify --print-certs`,
  `zipalign -c 4`, `aapt2 dump badging|xmltree` pour les permissions réelles.
- Résultat : 0 vuln sur `releaseRuntimeClasspath` (92 art.) ; 6 avis seulement
  dans les deps de test (bcprov 1.78.1, guava 33.3.1-jre via Robolectric —
  correctifs non publiés dans l'index Maven joignable).
- `--rerun` (Gradle 8) force la réexécution d'une tâche : indispensable avant
  de déclarer une suite verte (sinon UP-TO-DATE, rien ne s'exécute).

## ORBIT (Android pedometer) — /workspace/project/wow/orbit

- Stack: Kotlin + Compose + Material 3 + Room + DataStore; minSdk 26 / targetSdk 35; Pixel 8 standard.
- Build: `source $HOME/orbit-env.sh && ./gradlew :app:testDebugUnitTest` (suite 619 tests, 87 classes, all green), `:app:lintDebug` (0 errors / 144 warnings), `bash tools/build-apk.sh`.
- Env is wiped between sessions: recreate `~/orbit-env.sh` and install JDK 21 + SDK 35 (exact commands in `orbit/docs/EXPLOITATION.md`). Signing keys live outside the repo and are lost on reset → release build fails at signing until a new keystore is provided.
- Coverage 1.11.0: 77,7 % lines / 71,4 % instr (626 tests / 88 classes); JaCoCo gates 72/67/65/68 (line/instr/method/class). Retention purge runs in `OrbitViewModel.init` → seed old days after VM creation in tests.
- APK output goes to **repo-root** `../dist/` (`/workspace/project/wow/dist/ORBIT-Pedometer-debug.apk`) + MANIFESTE-VERSION.json + SHA256SUMS — not `orbit/dist`.
- Improvement registry: `orbit/docs/AMELIORATIONS-REGISTRE.md`; target 300 = delivered rows + planned items (planned renumbered on every batch; keep arithmetic exact).
- Feature-duplication traps found: HomeScreen already shares the daily summary (`Insights.dailySummaryText` + Partager/Copier) and HistoryScreen already has quick shortcuts (semaine/mois/année) and month total — check before adding "new" features.
- Room/DAO tests: in-memory `Room.inMemoryDatabaseBuilder(context, OrbitDatabase::class.java).allowMainThreadQueries()`; DataStore tests: `PreferenceDataStoreFactory.create(scope, produceFile = { File(tempFolder.newFolder(), "x.preferences_pb") })`.
- Compose UI tests: Robolectric `@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")`; use `mainClock.autoAdvance = false` + `advanceTimeBy(1500)` for animated screens.
- strings.xml: escape `'` as `\'`; avoid bare `%` in strings (lint StringFormatInvalid) → use `&#160;%`.
- Robolectric downloads `android-all` AT TEST TIME → CI fails with `MavenArtifactFetcher IOException` when Maven Central 429s. Fixed: `robolectricSdk34`/`robolectricSdk35` configurations + `prepareRobolectricDeps` + `robolectric.offline=true`; mirror `maven-central.storage-download.googleapis.com` for group org.robolectric. One configuration per module version (Gradle keeps only the highest).
- Flaky ViewModel tests: `viewModelScope` outliving a test races `Dispatchers.resetMain()` → build VMs through a `ViewModelStore` and `clear()` before reset; and never seed data before the VM's `init` retention purge finishes.
- Debug APK is byte-reproducible across builds (same SHA); release is not (R8/signing).

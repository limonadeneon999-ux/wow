# Checklist de livraison

Cocher uniquement avec la sortie de commande correspondante.

## Compilation

- [x] `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL
- [x] `./gradlew :app:assembleRelease` → BUILD SUCCESSFUL (R8, clé locale)
- [x] `./gradlew :app:bundleRelease` → AAB produit
- [x] `zipalign -c 4 app-debug.apk` → OK
- [x] `apksigner verify app-debug.apk` → schéma v2 valide
- [x] `sha256sum -c dist/SHA256SUMS` → OK

## Tests

- [x] `./gradlew :app:testDebugUnitTest` → 687 tests, 0 échec, 0 ignoré
- [x] Audits statiques (`StaticAuditTest`) : aucune alarme, aucun verrou, journal muet
- [x] Audit d'interface 411 × 914 dp, polices 1,3× et 2,0×, deux thèmes

## Qualité

- [x] `./gradlew :app:ktlintCheck` → 0 violation
- [x] `./gradlew :app:jacocoDebugCoverage` → 77,7 % lignes, 71,4 % instructions (seuils 72 % / 67 %)
- [x] `python3 tools/check-licenses.py` → 127 modules, 0 licence inconnue
- [x] `python3 tools/osv-scan.py` → 127 modules, 0 vulnérabilité connue
- [x] `./gradlew :app:lintDebug` → 0 erreur (144 avertissements non bloquants)
- [x] Aucune permission inutilisée (voir `TECHNIQUE.md`)
- [x] Aucune donnée fictive en production (`StaticAuditTest`, `DemoMode` supprimé)

## Documentation

- [x] README en français
- [x] `TECHNIQUE.md` (architecture, comptage, données)
- [x] `INSTALLATION-PIXEL8.md`
- [x] `DEPANNAGE.md`
- [x] `TEST-MATERIEL.md` (avec section « état réel »)
- [x] `AMELIORATIONS-REGISTRE.md` (chaque ligne prouvée)

## Non vérifiable ici (à faire sur appareil)

- [ ] Tests matériels B/C/D/E de `TEST-MATERIEL.md`
- [ ] Consommation batterie mesurée sur 6 h
- [ ] Fluidité mesurée (`gfxinfo`)

Ces trois points restent ouverts et sont déclarés comme tels.

## Revue 1.11.0 — 22 décembre 2026

Commandes exécutées et sorties citées dans `docs/RAPPORT-1.11.0.md` :

- `testDebugUnitTest` : 626 tests / 88 classes / 0 échec.
- `ktlintCheck` : 0 violation. `lintDebug` : 0 erreur, 144 avertissements.
- `jacocoDebugCoverage` : 77,7 % lignes, 71,4 % instructions, 51,3 % branches.
- `check-licenses.py` : 127 modules, 123 Apache-2.0, 4 BSD-2-Clause.
- `osv-scan.py` : 127 modules, aucune vulnérabilité connue.
- `build-apk.sh debug` et `release`, `bundleRelease` : BUILD SUCCESSFUL.
- `verify-apk.sh` sur les deux APK : archive valide, signature v2.
- `zipalign -c 4` : OK pour debug et release. `sha256sum -c dist/SHA256SUMS` : 3 OK.
- Captures : 7 écrans régénérés (`docs/captures/`).

Restent ouverts, car ils exigent un appareil : tests matériels A–F de
`TEST-MATERIEL.md`, batterie sur 24 h, macrobenchmark de démarrage, fluidité.

Signé : revue effectuée sur les artefacts de `dist/` le 22 décembre 2026
(version 1.11.0, versionCode 23).

## Revue 1.11.1 — 22 décembre 2026

Commandes exécutées et sorties citées dans `docs/RAPPORT-1.11.1.md` :

- `tools/build-apk.sh debug` : 632 tests / 0 échec, APK 38 792 298 octets.
- `tools/build-apk.sh release` + `:app:bundleRelease` : BUILD SUCCESSFUL, R8 actif.
- `:app:ktlintMainSourceSetCheck :app:ktlintTestSourceSetCheck` : 0 violation.
- `:app:jacocoDebugCoverage` : lignes 77,7 %, instructions 71,6 %, seuils respectés.
- `tools/verify-apk.sh` sur les deux APK : signature v2 vérifiée.
- `tools/screenshots.py` : 7 captures régénérées.

Périmètre : rendu et formulation seulement (anneau, boutons, cartes, badges).
Aucune modification du moteur de pas, de Room ou des préférences.

## Revue 1.11.2 — 23 décembre 2026

- [x] `:app:testDebugUnitTest --rerun` : 637 tests, 0 échec (90 classes).
- [x] `:app:ktlintCheck` : 0 violation.
- [x] `:app:lintDebug` : 0 erreur.
- [x] `:app:jacocoDebugCoverage` : 77,7 % lignes, 71,5 % instructions.
- [x] `OrbitViewModelTest` relancé 10 fois : plus d'échec intermittent.
- [x] APK debug et release reconstruits, signature v2 vérifiée.
- [x] Permissions et services relus dans le manifeste fusionné de l'APK.

## Revue 1.11.5 — 23 décembre 2026 (batterie)

- [x] `:app:testDebugUnitTest` : 687 tests, 0 échec, 96 classes.
- [x] `:app:ktlintCheck` : aucune violation (main + test).
- [x] `:app:lintDebug` : 0 erreur, 147 avertissements.
- [x] `:app:assembleDebug`, `:app:assembleRelease`, `:app:bundleRelease` : BUILD SUCCESSFUL.
- [x] Aucun `AlarmManager` ajouté : `StaticAuditTest` et `CampaignStaticAuditTest` restent verts.
- [x] Regroupement des écritures prouvé par `ReadingCoalescerTest` et par deux tests de service.
- [ ] Consommation réelle mesurée sur un Pixel 8 : impossible ici, protocole dans `docs/RAPPORT-1.11.5.md`.

## Revue 1.11.3 — 23 décembre 2026

- [x] `StepTrackingServiceTest` : 11 tests, service réel, capteur simulé par Robolectric.
- [x] `BootReceiverTest` : 6 tests, diffusions `BOOT_COMPLETED` et `MY_PACKAGE_REPLACED` réelles.
- [x] Deux suites relancées 5 fois : 0 échec.
- [x] `:app:testDebugUnitTest --rerun` : 661 tests, 0 échec, 93 classes.
- [x] `:app:ktlintCheck` : 0 violation. `:app:lintDebug` : 0 erreur.
- [x] Couverture : 80,6 % lignes, 73,2 % instructions.
- [x] `WalkSessionServiceTest` : 7 tests, GPS livré par le système, pas réels, sauvegarde après interruption.
- [x] Défaut corrigé : pause immédiate après le départ ne rallume plus le GPS (test dédié).

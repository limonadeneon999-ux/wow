# Checklist de livraison

Cocher uniquement avec la sortie de commande correspondante.

## Compilation

- [x] `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL
- [x] `zipalign -c 4 app-debug.apk` → OK
- [x] `apksigner verify app-debug.apk` → schéma v2 valide
- [x] `sha256sum -c dist/SHA256SUMS` → OK

## Tests

- [x] `./gradlew :app:testDebugUnitTest --rerun` → 0 échec, 0 ignoré
- [x] Audits statiques (`StaticAuditTest`) : aucune alarme, aucun verrou, journal muet
- [x] Audit d'interface 411 × 914 dp, polices 1,3× et 2,0×, deux thèmes

## Qualité

- [x] `./gradlew :app:lintDebug` → 0 erreur
- [x] Aucune permission inutilisée (voir `TECHNIQUE.md`)
- [x] Aucune donnée fictive en production (aucun jeu de démonstration compilé)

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

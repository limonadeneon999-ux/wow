# Rapport de livraison — ORBIT 1.11.0 (versionCode 23)

Date : 22 décembre 2026. Branche : `feature/orbit-v1.1-map-reliability`.
Environnement : conteneur Linux, JDK 21, SDK Android, **aucun appareil
physique ni émulateur**. Toutes les affirmations ci-dessous proviennent d'une
commande exécutée dans cet environnement ; rien n'est extrapolé.

## 1. Ce qui change dans cette version

| Domaine | Changement | Preuve |
|---|---|---|
| Lisibilité 200 % | En-tête de l'accueil empilé (date, message, titre) et tuiles statistiques pleine largeur quand la police dépasse 150 % | `03-accueil-police-200.webp`, `HomeResponsiveTest` (2 tests) |
| Historique | Raccourcis « Semaine / Mois / Année » sur une seule ligne au lieu de deux | `HistoryLayoutTest` (alignement + hauteur < 60 dp) |
| Hygiène | `DemoMode` (code mort, jamais utilisé) supprimé ; audit statique interdit toute donnée de démonstration | `StaticAuditTest` |
| Exactitude | Liste de licences de l'app corrigée : « WorkManager » retiré, il n'est pas embarqué | `docs/LICENCES.md`, `Licences.kt` |
| Outillage | ktlint, couverture JaCoCo, licences, OSV, captures automatiques, notes de version Git | job CI `build` + job `securite` |

## 2. Résultats mesurés

| Vérification | Commande | Résultat |
|---|---|---|
| Tests unitaires | `./gradlew :app:testDebugUnitTest` | **619 tests, 87 classes, 0 échec, 0 ignoré** |
| Style Kotlin | `./gradlew :app:ktlintCheck` | 0 violation (`main` et `test`) |
| Lint Android | `./gradlew :app:lintDebug` | **0 erreur**, 144 avertissements (captures, icônes, traductions) |
| Couverture | `./gradlew :app:jacocoDebugCoverage` | lignes **77,1 %** (8 539/11 078), instructions **71,3 %** (74 816/104 900), branches 52,0 % |
| Seuils bloquants | même tâche | ligne ≥ 72 %, instruction ≥ 67 %, méthode ≥ 65 %, classe ≥ 68 % — respectés |
| Licences | `python3 tools/check-licenses.py` | 127 modules : 123 Apache-2.0, 4 BSD-2-Clause, 0 inconnu |
| Vulnérabilités | `python3 tools/osv-scan.py` | 127 modules interrogés, **aucune vulnérabilité connue** |
| APK debug | `tools/build-apk.sh debug` | BUILD SUCCESSFUL, APK copié dans `dist/` |
| APK/AAB release | `tools/build-apk.sh release`, `:app:bundleRelease` | BUILD SUCCESSFUL, R8 actif |
| Empreintes | `sha256sum`, `dist/SHA256SUMS` | voir `dist/MANIFESTE-VERSION.json` |

## 3. Captures de référence

Sept écrans rendus hors appareil (`ScreenshotTest`, Robolectric, qualificateurs
`w411dp-h914dp-xxhdpi`) : accueil sombre, accueil clair, accueil à 200 %,
statistiques, historique, réussites, paramètres. Elles sont versionnées dans
`docs/captures/` et décrites dans `docs/CAPTURES.md`.

Ce qu'elles prouvent : la mise en page, les contrastes, l'absence de texte
tronqué à 200 %. Ce qu'elles ne prouvent pas : le rendu d'un Pixel 8 physique,
les animations en mouvement, le comportement du capteur.

## 4. Ce qui n'a pas été vérifié, et pourquoi

| Point | Raison | Où le vérifier |
|---|---|---|
| Comptage réel des pas | Aucun capteur `TYPE_STEP_COUNTER` dans cet environnement | `docs/TEST-MATERIEL.md` §A |
| Écran éteint, service au premier plan | Nécessite un appareil | §A |
| Redémarrage téléphone, changement de minuit | Nécessite un appareil | §B |
| Batterie sur 24 h | `dumpsys batterystats` sur usage réel | §D |
| Démarrage (macrobenchmark) | Appareil instrumenté requis | §C |
| Fluidité (`gfxinfo`) | Appareil requis | §F |

Ces six points sont marqués « à faire sur appareil » dans la checklist ; ils ne
sont ni contournés ni simulés.

## 5. Risques connus

- **Passage à 200 %** : les tuiles empilées allongent l'écran ; le défilement
  reste nécessaire, ce qui est le comportement attendu avec une police double.
- **Anneau à 200 %** : le libellé « sur N pas » reste dans le cercle mais
  s'approche du trait à droite ; il est lisible et non tronqué, mais c'est la
  zone la plus tendue de l'interface.
- **Lint** : 144 avertissements non bloquants, majoritairement des icônes
  vectorielles non utilisées dans toutes les densités et des traductions
  manquantes hors français.

## 6. Note de reprise (environnement reconstruit)

L'environnement de compilation a été réinitialisé entre deux sessions : le JDK,
le SDK Android et les clés locales de signature ont disparu, seuls les fichiers
du dépôt ont survécu.

- **Toolchain reconstruite** : OpenJDK 21, `cmdline-tools`, plateforme 35,
  build-tools 35.0.0, Gradle 8.11.1. Les commandes exactes sont dans
  `docs/EXPLOITATION.md`.
- **Vérification rejouée** avec cette toolchain : 619 tests, 0 échec, lint sans
  erreur, seuils de couverture relevés et respectés.
- **Artefacts `dist/`** : ils ont été produits à partir des sources de
  production inchangées depuis le commit `9526cbc` (aucun fichier de
  `app/src/main` modifié depuis). Ils ont été revérifiés ici : `sha256sum -c`
  OK, `zipalign -c 4` OK, signature `apksigner` valide, `aapt2` annonce
  bien `versionCode 23` / `1.11.0`.
- **Clés de signature** : la clé release et la clé debug vivaient hors du
  dépôt (`/tmp/orbit-release.jks`, `~/.android/debug.keystore`) et ne sont pas
  récupérables. Les APK livrés restent installables et à jour vis-à-vis des
  sources, mais une reconstruction générerait de nouvelles clés : une mise à
  jour par-dessus une installation existante exigerait alors une
  désinstallation préalable. C'est une limite de l'environnement, pas de
  l'application.

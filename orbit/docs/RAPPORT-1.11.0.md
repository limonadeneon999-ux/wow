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
| Tests unitaires | `./gradlew :app:testDebugUnitTest` | **626 tests, 88 classes, 0 échec, 0 ignoré** |
| Style Kotlin | `./gradlew :app:ktlintCheck` | 0 violation (`main` et `test`) |
| Lint Android | `./gradlew :app:lintDebug` | **0 erreur**, 144 avertissements (captures, icônes, traductions) |
| Couverture | `./gradlew :app:jacocoDebugCoverage` | lignes **77,7 %** (8 605/11 078), instructions **71,4 %** (74 936/104 900), branches 51,3 % |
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
- **Artefacts `dist/`** : reconstruits le 2026-12-23 à partir du commit `a7f95bc`
  (HEAD de la branche), puis revérifiés : `sha256sum -c` OK, `zipalign -c 4`
  OK sur les deux APK, `apksigner` valide, `aapt2` annonce `versionCode 23` /
  `1.11.0`, `minSdkVersion 26`.
  - debug — 39 076 879 octets — `cb44613230b102250e28fd4368a6bb84f9507f236cbdfe4ab0ee5daaab460962`
  - release — 28 425 425 octets — `a9b730a5655f682f8cefa5374d4bad01d5ff1b1c981ff850657bd84fbce48ad8`
  - aab — 13 611 862 octets — `c26cae834b06139d2779217008f133aadb2cb11b6107df70b515c03a14006715`
  - Reproducibilité observée : deux compilations successives du même commit
    donnent un **debug APK identique octet pour octet** (même SHA-256,
    `cb446132…`), alors que la variante release diffère d'une compilation à
    l'autre (R8 et signature) — d'où l'empreinte de référence ci-dessus.
- **Clés de signature** : les clés d'origine (release et debug) vivaient hors
  du dépôt et ont été perdues avec le conteneur. Les artefacts du 2026-12-23
  sont donc signés avec de nouvelles clés locales :
  - release `CN=ORBIT`, empreinte SHA-256 `9F:7A:3A:D7:31:B9:87:D4:0F:F7:EF:FE:A9:C7:07:01:E7:A5:50:33:9B:78:20:B8:55:B7:60:DD:AB:B2:BD:4A` ;
  - debug, empreinte SHA-256 `869bbe8f44fbc0ffb2e51bd7f152de1a92db859fa1ab95595cbee0ebd9cc8cee`.
  Conséquence concrète : si une version antérieure est déjà installée, il faut
  la désinstaller avant d'installer ces APK (signatures différentes). C'est une
  limite de l'environnement, pas de l'application.

## 7. Correctif du 23 décembre

Deux textes français visibles étaient écrits en dur dans Kotlin au lieu
d'être lus depuis `res/values/strings.xml` : le corps de la notification
« Objectif atteint » et le libellé « pas par jour » de l'écran de réglages.
Ils sont désormais des ressources (`goal_reached_text`, `settings_steps_per_day`).

Couverture ajoutée : 7 tests Robolectric sur les notifications utilisateur
(bilan du soir avec pourcentage plafonné à 999 %, objectif nul, rappel de
données manquantes, annonce d'objectif atteint, refus de notification
respecté, importance des trois canaux). Suite : **626 tests / 88 classes**.

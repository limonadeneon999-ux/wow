# Rapport de livraison — ORBIT 1.11.1 (versionCode 24)

Date : 22 décembre 2026. Branche : `feature/orbit-v1.1-map-reliability`.
Environnement : conteneur Linux, JDK 21, SDK Android, **aucun appareil
physique ni émulateur**. Chaque chiffre ci-dessous provient d'une commande
exécutée dans cet environnement ; les rendus visuels proviennent de
`ScreenshotTest` (Compose + Robolectric), pas d'un Pixel 8.

## 1. Objet de la version

Version de finition visuelle. Aucune règle de comptage, de persistance ou de
capteur n'a été modifiée : le moteur de pas, Room et les préférences sont
identiques à 1.11.0. Les changements portent sur le rendu et la formulation.

| Défaut constaté sur les captures 1.11.0 | Cause | Correction |
|---|---|---|
| Pastille grise flottante sur la portion non parcourue de l'anneau | La piste avait l'épaisseur de la progression et des capuchons ronds | Piste à `stroke × 0,42`, capuchon droit, opacité 0,55 |
| Bande sombre collée à la tête de l'arc | Halo de progression en capuchon rond, 6° plus long que l'arc | Halo en capuchon droit, tronqué de 6°, largeur `stroke × 1,95`, alpha 0,18 |
| Voile gris tournant autour de l'anneau | Reflet blanc en rotation sur toute l'épaisseur | Reflet supprimé ; les deux satellites animés suffisent au mouvement |
| Bouton « − » plus fin que le bouton « + » | Glyphes `Icons.Filled.Add` / `Remove` de graisses différentes | Les deux glyphes sont dessinés au `Canvas` (barre de 2 dp, bouts ronds) |
| Curseur de l'objectif en losange anguleux | Curseur Material par défaut | Curseur remplacé par une pastille ronde cyan de 16 dp |
| Pastilles d'objectif étirées et centrées | Rangée `fillMaxWidth` + poids égaux | Rangée en largeur naturelle, pastilles de 40 dp de haut |
| « Objectif non atteint » comme sous-titre de la carte « Hier » | Verdict négatif | « 72 % de l'objectif » (nouvelle chaîne `percent_of_goal`) |
| Raccourcis d'historique en trois blocs pleine largeur | Poids égaux sur toute la largeur | Pastilles de largeur naturelle sous un libellé « Raccourcis » |
| Badge « Objectif atteint » sur un succès débloqué | Réemploi d'une chaîne sans rapport | « Débloquée » (`achievement_unlocked`) |
| En-tête d'accueil tronqué à 200 % de police | Date complète avec l'année, une seule ligne autorisée | `Fr.weekdayDate` (« Mardi 22 décembre »), deux lignes en mode empilé, ellipse en mode une ligne |

## 2. Résultats mesurés

| Vérification | Commande | Résultat |
|---|---|---|
| Tests unitaires | `tools/build-apk.sh debug` (exécute `:app:testDebugUnitTest`) | **632 tests, 0 échec, 0 ignoré** (626 en 1.11.0, +6) |
| Nouveaux tests | `./gradlew :app:testDebugUnitTest --tests "*PolishUiTest*"` | 6 tests verts |
| Style Kotlin | `./gradlew :app:ktlintMainSourceSetCheck :app:ktlintTestSourceSetCheck` | 0 violation |
| Couverture | `./gradlew :app:jacocoDebugCoverage` | lignes **77,7 %** (8 632/11 107), instructions **71,6 %** (75 321/105 143), branches 52,2 % |
| APK debug | `tools/build-apk.sh debug` | 38 792 298 octets, `10e4d734…c1099` |
| APK release | `tools/build-apk.sh release` | 28 425 653 octets, `cc8e3988…d358` |
| AAB release | `./gradlew :app:bundleRelease` | 13 613 762 octets, `93d89859…2471` |
| Installabilité | `tools/verify-apk.sh` sur les deux APK | archive valide, `classes.dex` présent, signature v2 vérifiée |
| Captures | `ScreenshotTest` + `tools/screenshots.py` | 7 captures régénérées dans `docs/captures/` |

## 3. Nouveaux tests

`app/src/test/java/com/orbit/pedometer/ui/PolishUiTest.kt` (Robolectric,
qualificateurs Pixel 8 `w411dp-h914dp-xxhdpi`) :

1. Le bouton « − » est désactivé à l'objectif minimal.
2. Le bouton « + » est désactivé à l'objectif maximal.
3. Une pastille d'objectif applique sa valeur (12 500 → `onSetGoal`).
4. La carte « Hier » affiche « 72 % de l'objectif » quand l'objectif n'est pas atteint.
5. La carte « Hier » affiche « Objectif atteint » et aucun pourcentage au-delà de l'objectif.
6. Un succès débloqué porte le badge « Débloquée » et non « Objectif atteint ».

## 4. Limites assumées

- **Aucun test sur appareil réel.** Les 632 tests tournent sur JVM (Robolectric).
  Le capteur `TYPE_STEP_COUNTER` n'est pas exercé physiquement ici ; la logique
  du compteur est couverte par des tests sur valeurs simulées
  (`StepCounterEngineTest`, `RecoveryAndEdgeCaseTest`).
- **Les captures ne sont pas des captures d'écran d'un Pixel 8.** Elles sont
  rendues hors appareil à la largeur logique du Pixel 8 standard
  (411 × 914 dp) par `ScreenshotTest` ; elles prouvent la mise en page, pas le
  rendu d'un écran OLED réel.
- **Les animations ne sont pas mesurées en images par seconde.** Le conteneur
  n'a pas de GPU ; aucune affirmation de fluidité n'est faite au-delà du fait
  que les animations sont pilotées par `Animatable`/`animateFloatAsState` et
  qu'aucun travail n'est fait par image hors dessin.
- Les libellés « Semaine / Mois / Année » sont plus courts que les précédents ;
  à 200 % de police ils restent sur une ligne (`HistoryLayoutTest`), mais le
  sens « cette semaine » est porté par le libellé « Raccourcis » au-dessus.

## 5. Fichiers touchés

```
app/src/main/java/com/orbit/pedometer/domain/Changelog.kt      journal embarqué
app/src/main/java/com/orbit/pedometer/domain/Formatters.kt     Fr.weekdayDate
app/src/main/java/com/orbit/pedometer/domain/Privacy.kt        version affichée
app/src/main/java/com/orbit/pedometer/ui/components/Common.kt  bord de carte non sélectionnée
app/src/main/java/com/orbit/pedometer/ui/components/OrbitRing.kt
app/src/main/java/com/orbit/pedometer/ui/screens/AchievementsScreen.kt
app/src/main/java/com/orbit/pedometer/ui/screens/HistoryScreen.kt
app/src/main/java/com/orbit/pedometer/ui/screens/HomeScreen.kt
app/src/main/java/com/orbit/pedometer/ui/screens/SettingsScreen.kt
app/src/main/java/com/orbit/pedometer/ui/screens/StatsScreen.kt
app/src/main/res/values/strings.xml
app/src/test/java/com/orbit/pedometer/ui/PolishUiTest.kt        nouveau
```

## 6. Installation

```bash
sha256sum dist/ORBIT-Pedometer-debug.apk     # doit afficher 10e4d7342…
adb install -r dist/ORBIT-Pedometer-debug.apk
```

Le paquet debug est `com.orbit.pedometer.debug` : il cohabite avec une version
release installée. Procédure détaillée : `docs/INSTALLATION-PIXEL8.md`.

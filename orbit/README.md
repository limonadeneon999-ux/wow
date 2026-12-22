# ORBIT — podomètre premium pour Google Pixel 8

ORBIT compte vos pas réels avec le capteur matériel Android, conserve votre
historique localement et propose un mode marche avec chrono, tracé GPS,
vitesse moyenne et vitesse instantanée.

Application native Kotlin + Jetpack Compose + Material 3, **hors ligne**,
**sans compte**, **sans publicité** et **sans aucun pistage**.

---

## 1. Ce que fait l'application

| Domaine | Détail |
|---|---|
| Comptage des pas | `Sensor.TYPE_STEP_COUNTER` (capteur matériel à faible consommation). Le total cumulé est converti en pas du jour, avec détection de redémarrage, de remise à zéro du capteur et de changement de journée. |
| Objectif quotidien | Personnalisable (500 à 60 000 pas), progression en temps réel, animation et onde lumineuse au franchissement. |
| Statistiques | Aujourd'hui, hier, semaine, moyenne, meilleure journée, meilleure semaine, séries, objectifs atteints, graphique 7 jours, constellation 12 semaines. |
| Historique | Calendrier mensuel réel : intensité selon les pas, point vert quand l'objectif est atteint, détail de chaque journée. |
| Réussites | 12 réussites calculées uniquement à partir des données mesurées. |
| Mode marche | Session avec chrono, distance, pas, vitesse moyenne, vitesse actuelle, allure et tracé GPS dessiné hors ligne. Marches enregistrées localement. |
| Paramètres | Objectif, thème (sombre / clair / automatique), notifications, longueur de foulée, export CSV, suppression des données, informations. |
| Langue | Français canadien, interface entièrement traduite. |

---

## 2. Identité visuelle

- Fond sombre bleu nuit avec nébuleuses qui dérivent, arcs orbitaux et
  poussière d'étoiles en parallaxe.
- Palette cyan électrique, violet lumineux et turquoise, blanc pour la
  lisibilité.
- Anneau de progression monumental : dégradé animé, graduations vivantes,
  satellites en orbite, halo à la pointe de l'arc, onde de choc aux paliers.
- Cartes « verre » avec liseré dégradé, ombre douce et micro-rebond à l'appui.
- Compteur à chiffres roulants (odomètre) à chaque pas détecté.
- Barre de navigation flottante avec pilule lumineuse qui glisse d'un onglet
  à l'autre.
- Transitions d'écran en fondu croisé + léger glissement vertical.
- Mode clair complet, contrastes vérifiés (WCAG AA sur les textes).
- Cibles tactiles de 48 dp, descriptions TalkBack, et respect du réglage
  Android « supprimer les animations ».

Toutes les animations sont peintes par Compose pendant que l'écran est allumé :
aucune animation ne réveille le processeur en arrière-plan.

---

## 3. Architecture

```
app/src/main/java/com/orbit/pedometer/
├── MainActivity.kt              hôte Compose, permissions, navigation
├── OrbitApplication.kt          conteneur d'injection
├── core/                        horloge, conteneur de dépendances
├── domain/                      modèles purs, moteur de pas, statistiques,
│   └── walk/                    moteur de marche, projection du tracé
├── data/                        Room (pas, état, réussites, marches),
│   ├── db/                      DataStore (préférences), export CSV
│   ├── prefs/
│   └── export/
├── sensor/                      capteur, service de premier plan, notifications
├── location/                    vérification de la permission de localisation
├── walk/                        service de marche, état partagé, notifications
└── ui/                          thème, composants, écrans, ViewModel
```

- **MVVM** : `OrbitViewModel` expose un `OrbitUiState` unique construit par
  `combine(...)` à partir de Room, DataStore et des permissions.
- **Coroutines + StateFlow** partout, aucun callback bloquant dans l'UI.
- **Moteur pur** : `StepCounterEngine` et `WalkSessionTracker` ne dépendent
  d'aucune API Android, ce qui les rend testables intégralement sur JVM.
- **Aucune dépendance superflue** : Compose, Room, DataStore, Navigation,
  core-splashscreen. Pas de réseau, pas de carte, pas de publicité.

---

## 4. Compiler

Prérequis : JDK 17, Android SDK 35, Gradle 8.11+.

```bash
cd orbit
echo "sdk.dir=$HOME/android-sdk" > local.properties
gradle :app:assembleDebug
# APK : app/build/outputs/apk/debug/app-debug.apk
```

Tests :

```bash
gradle :app:testDebugUnitTest          # 114 tests JVM / Robolectric
```

L'APK livré se trouve dans `../dist/ORBIT-Pedometer-debug.apk`
(empreinte SHA-256 dans `../dist/SHA256SUMS`).

---

## 5. Tests

114 tests automatisés, tous verts :

| Suite | Tests | Ce qui est vérifié |
|---|---|---|
| `StepCounterEngineTest` | 16 | première lecture, valeurs identiques, valeurs croissantes, remise à zéro du capteur, redémarrage, changement de journée, interruption, valeurs invalides, saut aberrant, temps actif, horloge inversée |
| `WalkSessionTrackerTest` | 14 | pas de session, pause, GPS filtré, distance de repli, vitesses, tracé en boucle |
| `WalkMathTest` | 10 | haversine, formatage, encodage/décodage du tracé, projection et échelle |
| `HistoryStatsTest` | 10 | agrégats, séries, objectifs, séries de jours |
| `AchievementsTest` | 6 | déblocage, progression, jalons |
| `DistanceTest` / `FormattersTest` | 10 | estimations et formatage fr-CA |
| `StepsRepositoryTest` | 11 | persistance Room, reprise après mort du processus, minuit, suppression, export CSV |
| `WalkRepositoryTest` | 5 | enregistrement des marches, tri, limite, suppression |
| `TrackingStatusResolverTest` | 4 | permissions refusées, capteur absent, pause |
| `UiScreensTest` / `WalkScreenTest` | 14 | rendu des écrans, valeurs affichées, actions remontées |
| `UiAuditTest` | 14 | rendu au format Pixel 8 (410 × 913 dp), aucun débordement horizontal, zones tactiles ≥ 40 dp |

L'audit d'interface écrit un rapport dans `app/build/reports/ui-audit.txt`.

---

## 6. Limites assumées (honnêteté)

- **Aucun test sur appareil physique ni émulateur** : le sandbox n'a pas de
  `/dev/kvm`. Le comptage, le GPS et le service de premier plan sont validés
  par tests unitaires et par inspection de l'arbre de rendu, pas par une
  marche réelle sur un Pixel 8.
- **Capteur absent** : l'application affiche une explication claire, elle
  n'invente jamais de pas.
- **Captures d'écran** : impossibles sans rendu GPU dans ce sandbox.
- **Tracé GPS** : dessiné hors ligne (aucune tuile téléchargée). Ce n'est pas
  une carte routière : c'est le tracé réel du parcours, nord en haut, avec
  échelle métrique.
- **Processus tué pendant une marche** : la marche en cours est enregistrée à
  l'arrêt du service ; une mort brutale du processus peut perdre la session.
- **Distance** : estimation à partir de la longueur de foulée (ou du GPS
  pendant une marche). Ce n'est pas une mesure médicale.

---

## 7. Confidentialité

- Aucune connexion réseau, aucun compte, aucune publicité, aucun analytique.
- Les données restent dans la base locale de l'application.
- La localisation n'est demandée qu'au démarrage d'une marche, et n'est
  jamais utilisée en dehors de celle-ci.
- `allowBackup="false"` : rien n'est envoyé vers une sauvegarde cloud.
- Export CSV uniquement à la demande, vers le fichier choisi par
  l'utilisateur.

---

## 8. Version

- Version : 1.0.0 (code 1)
- `minSdk` 26 · `targetSdk` 35 · `compileSdk` 35
- Cible principale : Google Pixel 8 standard (1080 × 2400, 420 dpi)

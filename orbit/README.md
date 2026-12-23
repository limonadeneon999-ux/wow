# ORBIT — podomètre premium pour Google Pixel 8

[![ORBIT Android CI](https://github.com/limonadeneon999-ux/wow/actions/workflows/orbit-android-ci.yml/badge.svg?branch=feature%2Forbit-v1.1-map-reliability)](https://github.com/limonadeneon999-ux/wow/actions/workflows/orbit-android-ci.yml)
[![Version](https://img.shields.io/badge/version-1.12.0-22d3ee)](docs/HISTORIQUE-VERSIONS.md)
[![Tests](https://img.shields.io/badge/tests-716%20verts-10b981)](docs/RAPPORT-1.12.0.md)
[![Android](https://img.shields.io/badge/Android-8.0%20%E2%86%92%2015-7c3aed)](docs/TECHNIQUE.md)
[![Licence](https://img.shields.io/badge/licence-MIT-9aa7bd)](LICENSE)
[![Hors ligne](https://img.shields.io/badge/hors%20ligne-aucun%20compte-0f172a)](docs/PRIVACY.md)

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
| Mode marche | Session avec chrono, temps en mouvement, distance, pas, vitesse moyenne, actuelle et maximale, allure, précision GPS et **carte OpenStreetMap réelle** (MapLibre). Bascule Carte / Radar, résumé de fin, détail des marches passées avec fractions kilométriques. |
| Carte | Tuiles OpenStreetMap via MapLibre : HTTPS, attribution permanente, User-Agent applicatif, aucune clé d'API, aucun préchargement. Hors ligne, ORBIT bascule automatiquement sur le radar local. |
| Widget | Widget d'écran d'accueil : pas du jour, objectif, jauge et distance estimée, mis à jour par le service de suivi. |
| Bilan du soir | Un seul message par jour après 20 h, si le suivi est actif et que des pas ont été mesurés. |
| Paramètres | Objectif, thème (sombre / clair / automatique), fond de marche (carte ou radar), notifications, marche automatique, alerte de marche longue, longueur de foulée, export CSV/JSON/GPX, sauvegarde chiffrée et restauration, journal de capteur (debug), suppression des données, informations. |
| Langue | Français canadien, interface entièrement traduite. |

---

## 1 bis. Nouveautés de la V1.10 « Marche et fiabilité »

- **Marche automatique** : démarrage après 45 s de cadence réelle (≥ 90 pas/min), pause seule après 40 s d'arrêt, reprise sur cadence soutenue. Désactivée par défaut.
- **Mode économie** pendant une marche longue : GPS moins fréquent, alerte optionnelle « marche très longue » une seule fois.
- **Mode marche** : onglet dédié dans la barre du bas, pastille verte pendant une marche, bannière « Marche en cours » sur l'accueil ; nom personnalisé, cadence moyenne (pas/min), fractions kilométriques et mini-carte statique du tracé dans l'historique.
- **Sauvegarde chiffrée** (AES-GCM 256, clé dérivée PBKDF2, 120 000 itérations) exportable et réimportable ; le mot de passe n'est jamais conservé.
- **Étiquettes de journée** : travail, vacances, maladie, repos, déplacement — stockées localement.
- **Historique** : zoom sur la semaine, comparaison honnête de deux journées (aucun écart affiché sans base de comparaison).
- **Réussites** : palier des 10 000 pas avec animation dédiée, répartition des réussites débloquées par mois.
- **Fiabilité du capteur** : contrôle croisé compteur / détecteur (`SensorReconciliation`), journal de capteur exportable **en debug uniquement**.
- **Interface** : bannière de mise à jour fermable, escalade vers les réglages Android quand la permission est refusée en boucle, TalkBack sur l'anneau, la semaine et le calendrier.
- **Batterie** : écritures de pas regroupées (une par 5 s), deux vérifications de date par jour, un seul capteur écouté en production, aucun réveil programmé.
- **Tests** : 687 tests unitaires et d'interface, 96 classes, 0 échec.

Limites assumées : l'interface reste uniquement en français canadien (aucune traduction
en ou es n'est livrée) ; aucun test n'a été exécuté sur un Pixel 8 physique dans cet
environnement.

---

## 1 bis. Nouveautés de la V1.3 « Aurore »

- **Salutation horaire** en haut de l'accueil (« Bonjour », « Bon après-midi », « Bonsoir », « Bonne nuit ») avec la date complète.
- **Pastille de série** : le nombre de jours consécutifs mesurés apparaît dès deux jours.
- **Carte Constance** : douze semaines de pas en un coup d'œil, une case par jour, échelle à cinq niveaux, légende et état vide explicite.
- **Barre de jalon** : progression animée vers le prochain seuil de pas (2 500, 5 000, 7 500…).
- **Historique** : bandeau du mois affiché (total, moyenne, objectifs atteints / jours mesurés).
- **Vibration légère** au changement d'onglet, jamais ailleurs sans raison.
- **TalkBack** : le graphique hebdomadaire et la carte de constance s'annoncent avec un résumé chiffré.
- **Horloge vivante** : l'heure affichée et la bascule de journée à minuit se mettent à jour chaque minute, même sans nouveau pas.

## 1 octies. Nouveautés de la V1.9 « Raccourcis et preuves »

- **Raccourcis d'application** (appui long sur l'icône) : Statistiques, Historique et « Suspendre ou reprendre le suivi ».
- **Tuile de réglages rapides** : suspend ou reprend le suivi depuis le volet Android, sans ouvrir l'application.
- **Couleurs du système (Matériau You)** en option : seuls les accents changent, les fonds et textes ORBIT restent mesurés à l'identique.
- **Écart à votre moyenne** par jour de la semaine, **médiane sur 7 jours** et **tendance 7 jours**, calculés uniquement sur les journées mesurées.
- **Repères de période** : meilleur mois, meilleur trimestre (années jamais fusionnées), comparaison avec le même mois l'an dernier, jour le plus calme, fréquence d'atteinte de l'objectif sur 30 jours.
- **Preuves de robustesse** ajoutées : intégrité SQLite, index de la date prouvé par `EXPLAIN QUERY PLAN`, 29 février, changement d'heure, semaine à cheval sur deux mois, bornes de foulée, préférences corrompues, anneau à 0 et 1 000 000 de pas, 10 000 journées agrégées en 32 ms.

## 1 septies. Nouveautés de la V1.8 « Repères du mois »

- **Records battus ce mois** : comptés chronologiquement (`Insights.newRecordsIn`), affichés dans les repères.
- **Depuis le début** : total cumulé réel, en nombre compact.
- **Historique** : bouton « Aujourd'hui » qui n'apparaît que si la vue n'est pas déjà sur le jour courant.
- **Message neutre** au-delà de 150 % de l'objectif, sans félicitation excessive.
- **FAQ** de cinq questions dépliables dans les paramètres (pas, distance, confidentialité, sauvegarde).

## 1 sexies. Nouveautés de la V1.7 « Lisibilité »

- **Objectif de la semaine** réglable (3 500 à 420 000 pas) avec carte de progression calculée depuis le lundi.
- **Répartition des journées** en quatre tranches d'objectif (barres proportionnelles aux journées réelles).
- **Mode contraste élevé** : deux palettes dédiées mesurées à 7:1 ou plus sur les trois fonds ; réglage dans les paramètres, appliqué à tout le thème.
- **En-têtes de section** annoncés en casse normale par TalkBack (le visuel reste en majuscules).
- **Export** : nom de fichier horodaté, sans caractère interdit.

## 1 quinquies. Nouveautés de la V1.6 « Repères »

- **Cette semaine** : une phrase de synthèse sur vos sept derniers jours (jours mesurés, total, moyenne, meilleure journée), rien de calculé sur du vide.
- **Repères** : meilleure semaine glissante avec ses dates, jour de la semaine le plus actif, projection du mois (seulement après sept journées mesurées), variabilité (± pas).
- Six nouvelles analyses testées : `weekSummary`, `bestWeekRange`, `mostActiveWeekday`, `monthProjection`, `stepVariability`, `goalBands`.

## 1 quater. Nouveautés de la V1.5 « Mesure »

- **Régularité 30 jours** : nombre de jours actifs sur 30, barre de progression et ancienneté du suivi.
- **Vos meilleures journées** : top 5 calculé sur vos données, valeurs compactes (12,4 k).
- **vs mois précédent** : écart signé, affiché seulement si le mois précédent contient des mesures.
- **Résumé du jour** : carte avec « Partager » (feuille Android) et « Copier » (presse-papiers), texte construit uniquement avec vos chiffres réels.
- **Réussites** : tri « Proches d'abord » et compteur « X presque débloquées ».
- **Historique** : raccourcis « Cette semaine / Ce mois / Cette année » et badge « Record personnel ».
- **Contraste corrigé et mesuré** : texte atténué sombre 4,24 → 5,28, alerte claire 3,91 → 5,64, turquoise clair 4,54 → 4,84 ; 4 tests WCAG sur les deux thèmes.
- **Cible tactile** : tous les boutons ont désormais 48 dp minimum (défaut trouvé par l'audit).
- **Audit d'interface** : 32 passes (tous les écrans, polices 1,3× et 2×, thèmes clair et sombre).

## 1 ter. Nouveautés de la V1.4 « Profil »

- **Journée type** : médiane réelle de vos journées mesurées, plus un graphique du profil de la semaine (moyenne par jour, aujourd'hui en cyan, jours sans mesure en tiret).
- **Sous le cercle** : « Encore N pas » avec la tendance « vs hier » (masquée si hier est vide), puis une pastille « Objectif atteint » en turquoise.
- **Historique** : ligne « Meilleur jour du mois » avec la date.
- **Réussites** : pastille « Presque » dès 80 % du chemin, et une description vocale par carte pour TalkBack.
- **Réglages** : bouton « Rétablir 0,72 m » dès que la foulée a été modifiée.
- **TalkBack** : les titres d'écran sont de vrais titres (navigation par titres).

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
./gradlew :app:assembleDebug
# APK : app/build/outputs/apk/debug/app-debug.apk
```

Tests :

```bash
./gradlew :app:testDebugUnitTest --rerun   # 687 tests JVM / Robolectric
```

L'APK livré se trouve dans `../dist/ORBIT-Pedometer-debug.apk`
(empreinte SHA-256 dans `../dist/SHA256SUMS`).

```bash
sha256sum -c ../dist/SHA256SUMS     # depuis orbit/ si l'APK est à côté
```

---

## 5. Tests

687 tests automatisés (96 classes), tous verts. Le tableau ci-dessous détaille les principales suites :

| Suite | Tests | Ce qui est vérifié |
|---|---|---|
| `StepCounterEngineTest` | 22 | première lecture, valeurs identiques, valeurs croissantes, remise à zéro du capteur, redémarrage, changement de journée, interruption, valeurs invalides, saut aberrant, temps actif, horloge inversée |
| `WalkSessionTrackerTest` | 17 | pas de session, pause (les pas de la pause sont ignorés), GPS filtré, distance de repli, vitesses, temps en mouvement sans double compte, tracé en boucle |
| `WalkDraftStoreTest` | 10 | écriture atomique, relecture, nettoyage, brouillon corrompu, début de session propre |
| `WalkGpsQualityTest` | 8 | saut GPS aberrant, resynchronisation, doublon, précision insuffisante, perte de signal, plafond de vitesse, temps en mouvement |
| `WalkSplitsTest` | 5 | fractions kilométriques réelles, absence d'horodatage, allure, encodage rétrocompatible |
| `WalkStatsTest` / `WeeklyComparisonTest` | 10 | records de marche, références minimales, comparaison semaine précédente |
| `OsmMapStyleTest` | 8 | attribution, HTTPS, absence de clé, conformité, URL de tuile, thèmes, zoom |
| `WalkMathTest` | 10 | haversine, formatage, encodage/décodage du tracé, projection et échelle |
| `HistoryStatsTest` | 10 | agrégats, séries, objectifs, séries de jours |
| `AchievementsTest` | 6 | déblocage, progression, jalons |
| `RobustnessTest` | 7 | 29 février, changement d'heure, semaine à cheval, bornes de foulée, préférences corrompues, anneau 0 / 1 M, 10 000 journées (32 ms) |
| `StepTrackingServiceTest` | 11 | service réel : première lecture, doublons, pause, objectif une seule fois, arrêt, pause depuis la notification, objectif relu au redémarrage, refus sans permission ou sans capteur |
| `BootReceiverTest` | 6 | diffusion `BOOT_COMPLETED` et `MY_PACKAGE_REPLACED` réelles : reprise du suivi, respect de la pause, de la permission et de l'absence de capteur |
| `WalkSessionServiceTest` | 7 | service de marche réel : GPS demandé, point livré par le système, pause qui coupe le GPS, arrêt qui enregistre les pas, sauvegarde après destruction, marche déjà en pause |
| `SchemaIntegrityTest` | 4 | `integrity_check`, index unique de la date, `EXPLAIN QUERY PLAN`, réouverture, 5 000 lignes groupées (363 ms) |
| `OrbitShortcutsTest` | 4 | trois raccourcis vers l'activité réelle, extras stricts, tuile déclarée et protégée |
| `ThemeResolutionTest` | 3 | palettes clair/sombre/contraste, accents dynamiques sans toucher aux fonds |
| `DistanceTest` / `FormattersTest` | 14 | estimations et formatage fr-CA |
| `StepsRepositoryTest` | 13 | persistance Room, reprise après mort du processus, minuit, suppression, export CSV |
| `WalkRepositoryTest` | 6 | enregistrement des marches, tri, limite, suppression, récupération idempotente (pas de doublon) |
| `MigrationTest` | 4 | schéma Room 1→3 et 2→3 (colonnes renommées comprises) |
| `OrbitViewModelTest` | 12 | état assemblé, objectif atteint annoncé une fois, objectif borné, brouillon de marche récupéré, statuts permission/capteur |
| `SummaryPolicyTest` | 10 | bilan du soir : heure, pas nuls, notifications coupées, un seul par jour |
| `OrbitWidgetProviderTest` | 14 | widget gonflé pour de vrai : pas, objectif, progression plafonnée, clic, distance |
| `TrackingStatusResolverTest` | 4 | permissions refusées, capteur absent, pause |
| `UiScreensTest` / `WalkScreenTest` | 23 | rendu des écrans, valeurs affichées, actions remontées |
| `InsightsTest` | 40 | salutation horaire, tendance bornée, niveaux de constance, grille de 12 semaines, jours à venir exclus, résumé mensuel |
| `UiStateRefreshTest` | 3 | heure locale exposée, passage d'heure, bascule de journée à minuit |
| `InsightsUiTest` | 27 | salutation affichée (matin/soir), pastille de série (≥ 2 jours), résumé de constance annoncé, bandeau mensuel de l'historique |
| `UiAuditTest` | 39 | rendu au format Pixel 8 (410 × 913 dp) : aucun débordement, zones tactiles ≥ 48 dp, aucune action muette pour TalkBack, sur 7 écrans en clair et en sombre + accueil à police 1,3× et 2,0× |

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
- **Carte** : les tuiles OpenStreetMap nécessitent un réseau. Hors ligne (ou
  si OpenStreetMap limite le débit), ORBIT bascule sur le radar local et le
  signale ; le tracé reste exact.
- **Carte non validée à l'écran** : le rendu MapLibre (tuiles, caméra, gestes)
  n'a pas pu être observé dans ce sandbox sans GPU. Le code compile, la
  conformité du style est testée, mais un essai sur Pixel 8 reste nécessaire.
- **Processus tué pendant une marche** : un brouillon (tracé + totaux) est
  écrit en continu et la marche est reconstituée au démarrage suivant. Seules
  les dernières secondes peuvent manquer.
- **Distance** : estimation à partir de la longueur de foulée (ou du GPS
  pendant une marche). Ce n'est pas une mesure médicale.

---

## 7. Confidentialité

- Aucun compte, aucune publicité, aucun analytique, aucun pistage.
- **Seul accès réseau : les tuiles de la carte.** Pendant une marche avec le
  fond « Carte », ORBIT demande à OpenStreetMap uniquement les tuiles
  visibles, avec un User-Agent identifiant l'application. Votre zone
  approximative est donc révélée au fournisseur de tuiles ; le parcours, les
  pas et l'historique, eux, ne quittent jamais le téléphone. Le mode « Radar »
  n'effectue aucune requête.
- Les données restent dans la base locale de l'application.
- La localisation n'est demandée qu'au démarrage d'une marche, et n'est
  jamais utilisée en dehors de celle-ci.
- `allowBackup="false"` : rien n'est envoyé vers une sauvegarde cloud.
- Export CSV uniquement à la demande, vers le fichier choisi par
  l'utilisateur.

## 7 bis. Dépendances, licences et sécurité

L'audit complet, avec les commandes et les sorties, est dans
[`docs/DEPENDANCES-SECURITE.md`](docs/DEPENDANCES-SECURITE.md).

- **Vulnérabilités connues dans l'APK : 0.** Les 92 artefacts réellement
  embarqués (`releaseRuntimeClasspath`) ont été interrogés dans la base OSV
  (GitHub Security Advisories + NVD).
- 6 avis existent dans des bibliothèques **de test seulement**
  (BouncyCastle 1.78.1 et Guava 33.3.1-jre, tirées par Robolectric) : aucun
  de ces artefacts n'est dans l'APK, ce qui est vérifié par inspection des
  `classes*.dex`.
- **Licences** : 93 Apache-2.0, 2 BSD-2-Clause (MapLibre), 1 *stub* Google
  sans clause. Aucune licence copyleft.
- **Permissions** : 11 permissions (plus une permission de signature générée
  par AndroidX), chacune justifiée par une fonction
  visible (capteur, mode marche, notifications, redémarrage, tuiles). Aucune
  permission de contacts, stockage, caméra, micro ou calendrier.
- **Signature de l'APK** : `apksigner verify` → OK, schéma v2, une clé
  (clé de debug Android pour ce build `debug`) ; `zipalign` → OK ;
  `sha256sum -c dist/SHA256SUMS` → OK.

---

## 8. Version

- Version : 1.12.0 (code 31) — batterie et fiabilité : regroupement matériel du capteur écran éteint, notification et widget au repos, reprise si le capteur est refusé, aucune erreur de données ne peut arrêter le suivi. 716 tests, 0 échec
- `minSdk` 26 · `targetSdk` 35 · `compileSdk` 35
- Cible principale : Google Pixel 8 standard (1080 × 2400, 420 dpi)

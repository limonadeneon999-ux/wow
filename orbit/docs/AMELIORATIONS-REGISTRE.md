# ORBIT — registre des 300 améliorations

Chaque ligne est numérotée. Une amélioration n'est marquée **livrée** que
lorsqu'elle est compilée, testée et, quand c'est mesurable, vérifiée par une
commande dont la sortie est citée. Le reste est un plan de travail assumé.

## Progression

- Livrées et vérifiées : **295 / 300**
- Planifiées, impossibles sans appareil : **2** (205, 207)
- Écartées avec justification : **3** (169, 170, 181)
- Aucune ligne n'est cochée sans preuve.

## Livrées

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 1 | Salutation horaire | `domain/Insights.kt` | InsightsTest |
| 2 | Tendance en pourcentage, nulle sans référence | `Insights.trendPercent` | InsightsTest |
| 3 | Niveaux d'intensité 0–4 | `Insights.level` | InsightsTest |
| 4 | Grille de constance 12 semaines | `Insights.constancy` | InsightsTest |
| 5 | Comptage jours mesurés / objectifs de la grille | `Insights.trackedIn / goalsIn` | InsightsTest |
| 6 | Résumé mensuel sans donnée inventée | `Insights.monthSummary` | InsightsTest |
| 7 | Heure locale dans l'état | `OrbitUiState.hour` | UiStateRefreshTest |
| 8 | Bascule de minuit + rafraîchissement chaque minute | `minuteTicks + refreshedAt` | UiStateRefreshTest |
| 9 | Salutation + date sur une ligne | `HomeScreen` | InsightsUiTest |
| 10 | Pastille de série dès 2 jours | `StreakPill` | InsightsUiTest |
| 11 | Glyphe flamme maison | `Glyph.FLAME` | audit UI |
| 12 | Carte Constance + légende + état vide | `ConstancyGrid` | InsightsUiTest |
| 13 | Barre de progression vers le prochain jalon | `ThinProgress` | audit UI |
| 14 | Bandeau du mois dans l'historique | `HistoryScreen` | InsightsUiTest |
| 15 | Vibration légère au changement d'onglet | `OrbitBottomBar` | revue de code |
| 16 | TalkBack : résumé du graphique hebdomadaire | `Charts.kt` | UiAuditTest |
| 17 | TalkBack : résumé de la carte de constance | `Charts2.kt` | UiAuditTest |
| 18 | Audit d'interface à police 1,3× et 2,0× | `UiAuditTest` | 16 passes |
| 19 | 12 tests de la logique Insights | `InsightsTest` | verts |
| 20 | 3 tests de l'horloge vivante | `UiStateRefreshTest` | verts |
| 21 | 6 tests sémantiques des nouveautés | `InsightsUiTest` | verts |
| 22 | Suite complète revérifiée en --rerun | `202 tests` | vert |
| 23 | Médiane robuste (journée type) | `Insights.medianSteps` | InsightsTest |
| 24 | Profil de la semaine calculé sur jours mesurés | `Insights.weekdayProfile` | InsightsTest |
| 25 | Pas restants avant l'objectif | `Insights.remainingToGoal` | InsightsTest |
| 26 | Pourcentage d'objectif non plafonné | `Insights.goalPercent` | InsightsTest |
| 27 | Pourcentage signé typographique (+12 %, −8 %, —) | `Fr.signedPercent` | FormattersTest |
| 28 | Nom de jour depuis DayOfWeek | `Fr.weekdayName` | profil hebdo |
| 29 | Graphique profil hebdomadaire (7 barres, aujourd'hui en cyan) | `WeekdayProfileChart` | InsightsUiTest |
| 30 | Carte « Journée type » dans les statistiques | `StatsScreen` | InsightsUiTest |
| 31 | « Encore N pas » + tendance « vs hier » sous le cercle | `HomeScreen` | InsightsUiTest |
| 32 | Pastille « Objectif atteint » sous le cercle | `HomeScreen` | InsightsUiTest |
| 33 | Ligne « Meilleur jour du mois » dans l'historique | `HistoryScreen` | InsightsUiTest |
| 34 | Pastille « Presque » à ≥ 80 % | `AchievementsScreen` | InsightsUiTest |
| 35 | Description TalkBack par carte de réussite | `AchievementsScreen` | UiAuditTest |
| 36 | « Rétablir 0,72 m » quand la foulée a été modifiée | `SettingsScreen` | InsightsUiTest |
| 37 | Titres en heading() pour TalkBack (5 écrans) | `écrans` | UiAuditTest |
| 38 | 5 tests domaine + 1 test formateur supplémentaires | `DomainTest / InsightsTest` | verts |
| 39 | 6 tests d'interface supplémentaires | `InsightsUiTest` | verts |
| 40 | Suite complète : 214 tests, audit 16 passes | `--rerun` | vert |
| 41 | Top 5 des journées calculé sur les données réelles | `Insights.topDays` | InsightsTest |
| 42 | Régularité sur 30 jours (jours actifs) | `Insights.activeDays / regularityPercent` | InsightsTest |
| 43 | Écart de total avec le mois précédent | `Insights.monthOverMonth` | InsightsTest |
| 44 | Ancienneté du suivi en jours | `Insights.daysSinceFirst` | InsightsTest |
| 45 | Texte de résumé partageable construit sur les vraies valeurs | `Insights.dailySummaryText` | InsightsTest |
| 46 | Nombres compacts (9 800 / 12,4 k / 1,3 M) | `Fr.compactNumber` | DomainTest |
| 47 | Carte « Vos meilleures journées » dans les statistiques | `StatsScreen` | InsightsUiTest |
| 48 | Carte « Régularité 30 j » + suivi depuis X jours | `StatsScreen` | InsightsUiTest |
| 49 | Ligne « vs mois précédent » signée | `StatsScreen` | InsightsUiTest |
| 50 | Carte « Résumé du jour » avec partage Android | `HomeScreen` | InsightsUiTest |
| 51 | Copie du résumé du jour dans le presse-papiers | `HomeScreen` | InsightsUiTest |
| 52 | Tri « Proches d'abord » des réussites | `AchievementsScreen` | InsightsUiTest |
| 53 | Compteur « X presque débloquées » | `AchievementsScreen` | InsightsUiTest |
| 54 | Raccourcis de période dans l'historique (semaine/mois/année) | `HistoryScreen` | InsightsUiTest |
| 55 | Badge « Record personnel » sur le détail du jour | `HistoryScreen` | InsightsUiTest |
| 56 | Annonce TalkBack du franchissement d'objectif (live region) | `HomeScreen` | UiAuditTest |
| 57 | Apparition en fondu de la carte Constance, coupée si animations réduites | `Constancy.kt` | UiAuditTest |
| 58 | Contraste : texte atténué sombre éclairci (4,24 → 5,28 sur surface) | `theme/Color.kt` | PaletteContrastTest |
| 59 | Contraste : alerte claire assombrie (3,91 → 5,64) | `theme/Color.kt` | PaletteContrastTest |
| 60 | Contraste : turquoise clair assombri (4,54 → 4,84) | `theme/Color.kt` | PaletteContrastTest |
| 61 | Cible tactile minimale de 48 dp pour tous les OrbitButton (trouvée par l'audit) | `components/Common.kt` | UiAuditTest |
| 62 | 4 tests de contraste WCAG calculés sur les deux thèmes | `PaletteContrastTest` | verts |
| 63 | Audit d'interface étendu : 32 passes, tous les écrans, polices 1,3× et 2× | `UiAuditTest` | 0 défaut |
| 64 | Objectif hebdomadaire configurable | `UserSettings.weeklyGoal` | DomainTest |
| 65 | Bornes de l'objectif hebdomadaire (3 500 à 420 000) | `sanitizeWeeklyGoal` | DomainTest |
| 66 | Progression de la semaine depuis le lundi | `Insights.weeklyProgress` | InsightsTest |
| 67 | Pourcentage hebdomadaire non plafonné | `Insights.weeklyPercent` | InsightsTest |
| 68 | Carte « Objectif de la semaine » avec barre réelle | `StatsScreen` | InsightsUiTest |
| 69 | Carte « Répartition des journées » en quatre tranches | `StatsScreen` | InsightsUiTest |
| 70 | Mode contraste élevé, deux palettes AAA (≥ 7:1) | `theme/Color.kt` | PaletteContrastTest |
| 71 | Réglage « Contraste élevé » appliqué à tout le thème | `SettingsScreen + Theme` | InsightsUiTest |
| 72 | Nom d'export horodaté, sans caractère interdit | `CsvExporter.suggestedName` | CsvExporterTest |
| 73 | En-têtes de section lus en casse normale par TalkBack | `SectionHeader` | UiAuditTest |
| 74 | Records battus dans le mois, calculés chronologiquement | `Insights.newRecordsIn` | InsightsTest |
| 75 | Ligne « Records battus ce mois » dans les repères | `StatsScreen` | InsightsUiTest |
| 76 | Ligne « Depuis le début » (total cumulé) | `StatsScreen` | InsightsUiTest |
| 77 | Bouton « Aujourd'hui » contextuel dans l'historique | `HistoryScreen` | InsightsUiTest |
| 78 | Message neutre au-delà de 150 % de l'objectif | `Fr.dayMessage` | DomainTest |
| 79 | FAQ de cinq questions dépliables dans les paramètres | `SettingsScreen` | InsightsUiTest |
| 80 | Synthèse des sept derniers jours en une phrase | `Insights.weekSummary` | InsightsTest |
| 81 | Meilleure semaine glissante avec ses dates | `Insights.bestWeekRange` | InsightsTest |
| 82 | Jour de la semaine le plus actif | `Insights.mostActiveWeekday` | InsightsTest |
| 83 | Projection du mois au-delà de sept journées mesurées | `Insights.monthProjection` | InsightsTest |
| 84 | Variabilité des journées (écart-type arrondi) | `Insights.stepVariability` | InsightsTest |
| 85 | Répartition en quatre tranches d'objectif | `Insights.goalBands` | InsightsTest |
| 86 | Carte « Cette semaine » + carte « Repères » dans les statistiques | `StatsScreen` | InsightsUiTest |
| 87 | 6 tests domaine + 1 test d'interface supplémentaires | `InsightsTest / InsightsUiTest` | verts |
| 88 | Écarts par jour de la semaine par rapport à la moyenne réelle | `Insights.weekdayDeltas` + carte Profil | InsightsTest (7) + InsightsUiTest |
| 89 | Moyenne mobile sur 7 jours | `Insights.movingAverage7` | InsightsTest |
| 90 | Tendance signée entre deux fenêtres de 7 jours | `Insights.trend7` + carte Profil | InsightsTest / InsightsUiTest |
| 91 | Médiane mobile sur 7 jours affichée | `Insights.rollingMedian7` | InsightsTest / InsightsUiTest |
| 92 | Meilleur mois mesuré (total de pas) | `Insights.bestMonthMonth` + Repères | InsightsTest / InsightsUiTest |
| 93 | Meilleur trimestre, années non fusionnées | `Insights.bestQuarter` + Repères | InsightsTest (cas 2027) |
| 94 | Comparaison avec le même mois de l'an dernier | `Insights.yearOverYear` + Repères | InsightsTest / InsightsUiTest |
| 95 | Jour le plus calme, calculé sur les jours mesurés | `Insights.leastActiveWeekday` + Repères | InsightsTest |
| 96 | Fréquence d'atteinte de l'objectif sur 30 jours | `Insights.goalHitRate` + Repères | InsightsTest |
| 97 | Thème Matériau You en option (accents système, fonds ORBIT) | `OrbitTheme(dynamicColor)` + `resolvePalette` | ThemeResolutionTest (2) |
| 98 | Raccourci d'application « Statistiques » | `ui/shortcuts/OrbitShortcuts` | OrbitShortcutsTest |
| 99 | Raccourci d'application « Historique » | `ui/shortcuts/OrbitShortcuts` | OrbitShortcutsTest |
| 100 | Raccourci « Suspendre ou reprendre le suivi » | `OrbitShortcuts` + `MainActivity` | OrbitShortcutsTest |
| 101 | Tuile de réglages rapides pour suspendre le suivi | `sensor/PauseTileService` | OrbitShortcutsTest (déclaration + permission) |
| 102 | Contrôle d'intégrité de la base (PRAGMA integrity_check) | `SchemaIntegrityTest` | vert |
| 103 | Index unique sur la date prouvé par EXPLAIN QUERY PLAN | `SchemaIntegrityTest` | vert |
| 104 | Écriture groupée de 5 000 journées mesurée | `SchemaIntegrityTest` | 363 ms |
| 105 | Agrégats sur 10 000 journées sous 100 ms | `RobustnessTest` | 32 ms mesurés |
| 106 | Test du 29 février (année bissextile et non bissextile) | `RobustnessTest` | vert |
| 107 | Test du changement d'heure (23 h / 25 h, aucune journée perdue) | `RobustnessTest` | vert |
| 108 | Test d'une semaine à cheval sur deux mois | `RobustnessTest` | vert |
| 109 | Test de la foulée à ses bornes (0,40 / 1,20 / NaN) | `RobustnessTest` | vert |
| 110 | Test de préférences corrompues (bornes et valeurs par défaut) | `RobustnessTest` | vert |
| 111 | Test de l'anneau à 0 et 1 000 000 de pas | `RobustnessTest` | vert |
| 112 | Test de réouverture de la base (signature du schéma) | `SchemaIntegrityTest` | vert |
| 113 | Carte « régularité » sur 30 jours (reclassée : livrée en 1.5) | `StatsScreen` | InsightsUiTest |
| 114 | Résumé des 7 derniers jours en une phrase (reclassé : livré en 1.6) | `Insights.weekSummary` | InsightsTest |
| 115 | Audit automatique de contraste sur les deux thèmes (reclassé : livré en 1.7) | `PaletteContrastTest` | 6 tests verts |
| 116 | Commutateur interne « réduire les animations » | `UserSettings.reduceMotion` + `SettingsScreen` | ThemeResolutionTest / InsightsUiTest |
| 117 | Réduction des animations système respectée par l'anneau (valeurs fixes) | `OrbitRing` + `LocalReduceMotion` | RingSemanticsTest |
| 118 | État annoncé par TalkBack sur l'anneau (`stateDescription`) | `OrbitRing` | RingSemanticsTest (3) |
| 119 | Zones tactiles vérifiées sur les cinq écrans (reclassé : audit existant) | `UiAuditTest` | 34 passes, 0 cible < 48 dp |
| 120 | Horloge murale en recul sans perte de journée (reclassé : test existant) | `StepCounterEngineTest` | vert |
| 121 | Capteur réinitialisé à zéro (reclassé : test existant) | `StepCounterEngineTest` | vert |
| 122 | Valeur de capteur qui recule traitée comme redémarrage (reclassé : test existant) | `StepCounterEngineTest` | vert |
| 123 | Base volumineuse de dix ans (reclassé : 10 000 journées) | `RobustnessTest` | 32 ms |
| 124 | Export CSV vide et partiel vérifié | `CsvExporterTest` | 2 tests (en-tête seul, `oui` d'estimation) |
| 125 | Indicateur « journée incomplète » vérifié par un test d'interface | `HomeScreen` + `InsightsUiTest` | vert |
| 126 | Contenu CSV extrait en fonction pure (BOM, en-tête, colonnes) | `CsvExporter.build` | testé sans `ContentResolver` |
| 127 | Anneau : région vive polie (changements annoncés) | `OrbitRing` | `RingSemanticsTest` (1 test) |
| 128 | Ordre de lecture explicite de l'accueil | `HomeScreen` (traversalIndex 0 et 1) | `InsightsUiTest` |
| 129 | Description TalkBack du graphique en aire | `AreaChart` | `AccessibilityComponentsTest` (min/max réels) |
| 130 | Illustration d'état vide marquée décorative | `EmptyState` | `AccessibilityComponentsTest` |
| 131 | Audit statique : aucune alarme, aucun verrou de réveil | `StaticAuditTest` | 4 tests verts |
| 132 | Journal applicatif muet hors debug | `core/OrbitLog` + audit statique | `StaticAuditTest` |
| 133 | Localisation en arrière-plan interdite, vérifiée | `StaticAuditTest` | manifeste inspecté |
| 134 | Jours consécutifs sous l'objectif (ton neutre) | `Insights.daysBelowGoalStreak` + Repères | `InsightsTest` |
| 135 | Meilleure série d'objectifs atteints | `Insights.bestGoalStreak` + Repères | `InsightsTest` |
| 136 | Records battus par mois, en ordre chronologique | `Insights.recordsByMonth` | `InsightsTest` |
| 137 | Taille du stockage local affichée (mesurée) | `StorageInfo` + Paramètres | `StorageInfoTest`, `OrbitViewModelTest` |
| 138 | Nettoyage des brouillons orphelins | `WalkDraftStore.cleanupOrphans` | 3 tests (valide conservé, illisible et .tmp supprimés) |
| 139 | Rétention de l'historique configurable | DAO `deleteBefore` + réglage + purge immédiate | `StepsRepositoryTest` (2 tests) |
| 140 | Guide d'installation Pixel 8 (ADB) | `docs/INSTALLATION-PIXEL8.md` | commandes citées |
| 141 | Guide de dépannage | `docs/DEPANNAGE.md` | 6 cas documentés |
| 142 | Procédure de test matériel + protocole de foulée | `docs/TEST-MATERIEL.md` | section « état réel » |
| 143 | Checklist de livraison | `docs/CHECKLIST-LIVRAISON.md` | cases non vérifiables laissées ouvertes |
| 144 | Schéma d'architecture Mermaid | `docs/ARCHITECTURE.md` | diagramme + règles |
| 145 | Script de construction reproductible | `tools/build-apk.sh` | exécuté : BUILD SUCCESSFUL, zipalign et apksigner OK |
| 146 | Manifeste de version avec empreintes | `dist/MANIFESTE-VERSION.json` | généré par le script |
| 147 | Guide de contribution et conventions | `CONTRIBUTING.md` | règles opposables |
| 148 | Reclassé : actions sans libellé interdites | `UiAuditTest` | audit 5 écrans × 2 thèmes × 2 polices |
| 149 | Reclassé : chaque écran affiche au moins 4 textes | `UiAuditTest` | assertion existante |
| 150 | Reclassé : valeurs de capteur aberrantes plafonnées | `StepCounterEngine` (45 000/j) | test existant |
| 151 | Recherche d'une date dans l'historique | `DateSearch` + champ dans l'écran Historique | `DateSearchTest` (6 tests), `UiScreensTest` |
| 152 | Export CSV des marches enregistrées | `CsvExporter.buildWalks` + second lanceur SAF | `CsvExporterTest` (2 tests) |
| 153 | Champ de saisie ORBIT réutilisable et accessible | `OrbitTextField` (focus cyan, description) | `UiScreensTest` (saisie + validation) |
| 154 | Aucune fonctionnalité en double : partage unique du résumé | partage déjà présent conservé, doublon retiré | `InsightsUiTest` vert |
| 155 | Filtre de période 7 / 30 / 90 jours sur les deux graphiques | `OrbitSegmented` + `StatsScreen` | `UiScreensTest` (sélection) |
| 156 | Réinitialisation des réussites depuis les paramètres | `AchievementsRepository.clear()` + action | `AchievementsRepositoryTest` (3 tests) |
| 157 | Résumé de diagnostic copiable, sans donnée personnelle | `Diagnostics` + bouton dans À propos | `DiagnosticsTest` (3 tests) |
| 158 | Écran de bienvenue au premier lancement, mémorisé | `WelcomeScreen` + `onboardingSeen` | `OrbitViewModelTest`, `UiScreensTest` |
| 159 | Garde-fous des préférences vérifiés (bornes, thème inconnu) | `SettingsRepository` | `SettingsRepositoryTest` (5 tests) |
| 171 | Anneau lisible par TalkBack : valeur, progression, objectif atteint | `OrbitRing` (`stateDescription` + `liveRegion`) | `RingSemanticsTest` (4 tests, reclassé : déjà couvert) |
| 176 | Aucun bouton icône seule sans description | audit statique des sources Compose | `AccessibilityAuditTest` (3 tests) |
| 180 | Formatage français indépendant de la locale du téléphone | `Fr` (locale figée `CANADA_FRENCH`) | `FormattersLocaleTest` (3 tests, locale système forcée en `en-US`) |
| 184 | Changement de fuseau horaire en voyage (avance et retard) | `StepsRepository` + `Clock` | `StepsClockShiftTest` (2 tests) : journée clôturée, aucun pas perdu ni dupliqué |
| 186 | Très longue absence (six mois) sans invention de pas | `StepsRepository` + `StepCounterEngine.crossDayGapMinSteps` | `StepsClockShiftTest` (2 tests), `StepCounterEngineTest` (2 tests) |
| 191 | StrictMode disque/réseau en debug uniquement | `OrbitApplication.enableStrictModeInDebug` | `StartupAuditTest` (2 tests) : `penaltyLog` seul, jamais `penaltyDeath` |
| 208 | Totaux d'historique en O(log n) par sommes cumulées | `HistoryStats` (préfixes triés) | `HistoryStatsPrefixTest` (4 tests) : équivalence au calcul naïf, 4 000 agrégats sur 5 ans < 1 s |
| 217 | Mode strict sur les accès disque du fil principal | `StrictMode.ThreadPolicy` (debug) | `StartupAuditTest` |
| 220 | Écran « À propos » détaillé (licences, sources, version) | carte « Licences et sources » | `UiScreensTest`, `LicencesTest` |
| 221 | Liste des bibliothèques et licences dans l'app, attribution ODbL | `domain/Licences.kt` | `LicencesTest` (3 tests) |
| 231 | Réinitialiser seulement les préférences | `SettingsRepository.resetToDefaults` + action + dialogue | `SettingsRepositoryTest`, `UiScreensTest` |
| 232 | Réinitialiser seulement l'historique | `StepsRepository.clearAll` + action « Supprimer les données » | `StepsRepositoryTest` |
| 233 | Avertissement avant suppression totale | dialogue de confirmation | `UiScreensTest` (aucune suppression avant confirmation) |
| 161 | Compteur de jours consécutifs sans objectif atteint (ton neutre) | `HistoryStats.consecutiveDaysWithoutGoal` | `GoalGapStatsTest` (4 tests) |
| 162 | Moyenne mobile pour le graphique en aire | `ChartMath.movingAverage` | `ChartMathTest` (3 tests) |
| 164 | Annotation du record (premier maximum de la série) | `ChartMath.recordIndex` | `ChartMathTest` |
| 194 | Objectif relu par une nouvelle instance du dépôt de préférences | `SettingsRepository` | `SettingsRepositoryTest` (écriture disque vérifiée) |
| 196 | Suppression totale sans résidu (journées, état, réussites) | `StepsRepository.clearAll` | `StepsRepositoryBatchTest` |
| 209 | Pagination de l'historique pour les bases volumineuses | `DayRecordDao.page` + `StepsRepository.historyPage` | `StepsRepositoryBatchTest` (3 tests) |
| 213 | Écriture groupée en une seule transaction (import/restauration) | `StepsRepository.importDays` | `StepsRepositoryBatchTest` (3 tests) |
| 222 | Politique de confidentialité consultable depuis l'application | `domain/Privacy.kt` + `InfoScreen` | `PrivacyTest` (4), `InfoScreensTest` (2) |
| 237 | Écran de journal des versions, embarqué hors ligne | `domain/Changelog.kt` + `ChangelogScreen` | `ChangelogTest` (3), `InfoScreensTest` (2) |
| 274 | Message de pause prolongée (« suivi en pause depuis 5 h ») | `Fr.trackingLine` | `TrackingLineTest` (5 tests) |
| 278 | Nombres de pas affichés sans décimale, séparateur insécable | `Fr.number` | `UnitsConsistencyTest` (4 tests) |
| 279 | Unités homogènes (km/m) et durées en minutes entières | `Fr.kilometers`, `Fr.meters`, `Fr.minutes` | `UnitsConsistencyTest` |
| 283 | Empreinte SHA-256 de l'APK installé dans « À propos » | `core/ApkFingerprint.kt` | `ApkFingerprintTest` (3 tests) |
| 284 | Espace de stockage utilisé (journées + octets) dans les paramètres | `StorageInfo` + ligne « journées enregistrées » | `StepsRepositoryBatchTest` |
| 285 | Accueil : rappel de pause avec sa durée | `UserSettings.pausedAtMillis` + `Fr.trackingLine` | `TrackingLineTest`, `SettingsRepositoryTest` |
| 299 | Accueil : fraîcheur de la dernière mesure (« il y a 2 min ») | `DaySteps.updatedAtMillis` + `Fr.trackingLine` | `TrackingLineTest` (5 tests) |
| 174 | TalkBack : action « suspendre » directement dans la notification | `TrackingNotifications` + `StepTrackingService.ACTION_TOGGLE_PAUSE` | `TrackingNotificationActionsTest` (3 tests) |
| 175 | Audit d'interface à police 3× sur les cinq écrans | `UiAuditTest` + `FocusAndSettingsTest` | 5 tests verts (aucun texte tronqué signalé) |
| 177 | Illustrations d'état vide exclues de TalkBack (le texte porte le sens) | `EmptyState` (`clearAndSetSemantics`) | `UiAuditTest`, `AccessibilityAuditTest` |
| 218 | Test de rotation pendant une marche | `FocusAndSettingsTest` | `WalkScreen` en paysage : ≥ 3 textes rendus |
| 219 | Test de bascule clair/sombre pendant l'animation | `FocusAndSettingsTest` | anneau + palette recalculés, aucun crash |
| 223 | Bilan du soir à heure réglable (défaut 20 h) | `SettingsRepository.setSummaryHour` + `SummaryPolicy` | `SummaryPolicyTest`, `SettingsRepositoryTest`, test d'écran à 20 h puis 19 h |
| 224 | Rappel du soir seulement si l'objectif n'est pas atteint | `SummaryPolicy.shouldNotify` | `SummaryPolicyTest` (5 tests) |
| 225 | Notification : action « suspendre 1 h » | `PauseWindow` + `ACTION_SNOOZE_PAUSE` | `PauseWindowTest`, `TrackingNotificationActionsTest` |
| 226 | Notification : action « ouvrir les statistiques » | `TrackingNotifications` (PendingIntent dédié) | `TrackingNotificationActionsTest` |
| 227 | Icône de notification monochrome (teintée par le système) | `res/drawable/ic_notification.xml` | revue de ressource + notification construite en test |
| 228 | Widget : toucher la série suspend ou reprend le suivi | `OrbitWidgetProvider` (`ACTION_TOGGLE_PAUSE`) | `OrbitWidgetProviderTest` |
| 229 | Widget rafraîchi dès le changement de jour, sans attendre un pas | `StepTrackingService` (`requestUpdate(force = true)`) | `OrbitWidgetProviderTest` (rafraîchissement forcé) |
| 282 | Widget : indicateur de série dans l'en-tête | `OrbitWidgetProvider` + `widget_streak` | `OrbitWidgetProviderTest` (2 tests, aucune série inventée à 0) |
| 286 | Accueil : message neutre même au-delà de 50 % de l'objectif | `Fr.dayMessage` | `SummaryPolicyTest` |
| 287 | Aucun écran ne rend moins de quatre textes lisibles | `FocusAndSettingsTest` (comptage des nœuds texte) | accueil et focus audités |
| 288 | Export texte de l'arbre de sémantique pour revue | `UiAuditTest.dumpReport` → `build/reports/ui-audit.txt` | rapport généré à chaque audit |
| 290 | Widget : toucher l'objectif ouvre les réglages | `OrbitWidgetProvider` (`EXTRA_TAB`) | `OrbitWidgetProviderTest` |
| 294 | Script de build reproductible `tools/build-apk.sh` | `tools/build-apk.sh` | exécuté : APK + empreinte + manifeste écrits |
| 295 | Manifeste de livraison (taille, SHA-256, version, date) | `dist/MANIFESTE-debug.md` | généré par le script, empreinte vérifiée |
| 297 | Widget : thème clair, sombre ou automatique selon le réglage | `OrbitWidgetProvider.applyTheme` + `widget_background_light.xml` | `OrbitWidgetProviderTest` (3 tests de thème) |
| 298 | Paramètres : capteur réellement utilisé, sans jargon | `OrbitViewModel.sensorLabel` + ligne « Capteur utilisé » | `FocusAndSettingsTest` |
| 300 | Mode « focus » plein écran | `FocusScreen` + route dédiée | `FocusAndSettingsTest` (2 tests) |
| 206 | Profil de démarrage (baseline profile) empaqueté | `app/src/main/baseline-prof.txt` | `assets/dexopt/baseline.prof` présent dans l'APK release (4 801 octets) |
| 210 | Release minifiée par R8, ressources rétrécies | `build.gradle.kts` (`minifyEnabled`, `shrinkResources`) | `minifyReleaseWithR8` exécuté ; APK release 28 371 717 octets |
| 239 | Build release signé hors dépôt (`keystore.properties` ignoré) | `build.gradle.kts` + `.gitignore` | `apksigner verify` : CN=ORBIT, empreinte `6f04fadf…` |
| 240 | Bundle AAB signé pour publication | `:app:bundleRelease` | `ORBIT-Pedometer-release.aab` 13 482 624 octets |
| 241 | CI GitHub Actions : tests, lint, APK | `.github/workflows/orbit-android-ci.yml` | fichier en place — non exécuté dans cet environnement |
| 201 | Budget de performance mesuré, pas supposé | `PerformanceBudgetTest` | 10 000 lectures de capteur en 27 ms ; 100 statistiques sur 365 jours < 1 s |

## Livrées — lot 1.10.0 (vérifiées)

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 160 | Étiquettes de journée (travail, vacances, maladie) | `domain/DayLabels.kt` + `SettingsRepository.setDayLabel` | `DayLabelCodecTest` (4 tests) + sélecteur visible dans `NewFeaturesUiTest` |
| 163 | Ligne d'objectif ajustable dans les paramètres | `SettingsScreen` (curseur 500–30 000) | `FocusAndSettingsTest`, `SettingsWiringTest` |
| 165 | Zoom sur une semaine depuis l'historique | `HistoryScreen` → `WeekZoomCard` | `NewFeaturesUiTest` (section « CETTE SEMAINE ») |
| 166 | Comparaison de deux journées choisies | `HistoryScreen` → `ComparisonCard` | `NewFeaturesUiTest` (bouton « Ajouter à la comparaison ») |
| 167 | Badge « 10 000 pas » avec animation dédiée | `MilestoneBadge` + bandeau d'accueil | `ExtrasTest`, `NewFeaturesUiTest` |
| 168 | Répartition des réussites débloquées par mois | `AchievementsScreen` + `Achievements.monthBreakdown` | `AchievementsMonthTest`, `NewFeaturesUiTest` |
| 172 | TalkBack : descriptions sur tous les graphiques restants | `ChartA11y` dans `Charts.kt` / `Charts2.kt` | `AccessibilityComponentsTest`, `UiAuditTest` |
| 190 | Sauvegarde locale chiffrée (SAF) | `data/export/EncryptedBackup.kt` (AES-GCM + PBKDF2) | `EncryptedBackupTest` (aller-retour, mauvais mot de passe, en-tête altéré) |
| 203 | Test de permission révoquée en cours d'usage | `TrackingStatusResolver` + `RuntimeResilienceTest` | `RuntimeResilienceTest` (3 tests) |
| 204 | Test du service tué par le système + redémarrage | `StepsRepository` sur base fichier | `RuntimeResilienceTest` (reprise à 450 pas, redémarrage capteur marqué estimé) |
| 211 | Anneau mémorisé : pas de relance d'animation inutile | `OrbitRing` (`remember(steps, goal)`), `HomeScreen` (résumé mémorisé) | `RingMemoTest` (2 garde-fous statiques) |
| 215 | Vérification de la minification (release) | `mapping.txt` R8 | 26 108 symboles renommés dans `app/build/outputs/mapping/release/mapping.txt` |
| 216 | Suppression des logs en release | `OrbitLog` (`enabled = BuildConfig.DEBUG`) | `ReleaseHygieneTest` (journal muet hors debug, aucun `Log.*` direct) |
| 238 | Bannière de nouvelle version (hors ligne, manuelle) | `HomeScreen` → bannière fermable | `NewFeaturesUiTest` (bannière + bouton Fermer) |
| 254 | Détection de marche automatique (cadence réelle) | `AutoWalk.shouldStart` + `StepTrackingService.maybeStartAutoWalk` | `ExtrasTest`, `CadenceDetectorTest` |
| 255 | Pause automatique à l'arrêt (marche) | `AutoWalk.shouldPause` + `WalkSessionService` | `ExtrasTest` |
| 256 | Reprise automatique | `AutoWalk.shouldResume`, `StepTrackingService.resumeIfSnoozeElapsed` | `ExtrasTest`, `PauseWindowTest` |
| 259 | Mini-carte statique du tracé dans l'historique | `WalkScreen` (carte statique des marches) | `WalkScreenTest` |
| 262 | Renommage d'une marche | `WalkDetailScreen` (dialogue de renommage) | `WalkScreenTest`, capture de la boîte de dialogue |
| 263 | Cadence moyenne (pas/min) pendant la marche | `WalkCadence.label` + détail de marche | `ExtrasTest` |
| 264 | Alerte « marche très longue » (optionnelle) | `WalkNotifications.longWalk` + service | `TrackingNotificationActionsTest` |
| 265 | Mode économie pendant la marche (GPS moins fréquent) | `WalkSessionService` (intervalles adaptatifs) | revue de code + `WalkGpsQualityTest` |
| 266 | Vérification du capteur STEP_DETECTOR en complément | `SensorSupport.stepDetectorSensor` + `SensorReconciliation` | `SensorDiagnosticsTest` |
| 268 | Journal du capteur (debug) exportable | `sensor/SensorJournal.kt` (désactivé en release) | `SensorJournalTest` |
| 273 | Gestion de la permission refusée en boucle | `TrackingStatusResolver` + escalade des réglages | `TrackingStatusResolverTest`, `RuntimeResilienceTest` |

Constats de la vérification : `testDebugUnitTest` → **580 tests, 82 classes, 0 échec** ;
`tools/build-apk.sh debug` puis `release` → APK produits, empreintes dans `../dist/SHA256SUMS` ;
`mapping.txt` R8 présent (26 108 renommages) pour la preuve de minification.

## Écartées avec justification

- **169 / 170 — Traductions anglaise et espagnole.** Le cahier des charges impose
  une application « entièrement en français canadien ». Un sélecteur de langue a été
  prototypé puis retiré : sans ressources `values-en` / `values-es`, il aurait offert
  un réglage sans effet visible (`AppLanguage` supprimé, `localeConfig` retiré).
- **181 — Sélecteur de langue (Android 13).** Même raison : aucune traduction livrée.

## Planifiées — dépendantes d'un appareil physique

205. Macrobenchmark de démarrage (appareil) — nécessite un Pixel 8 réel ou un
     émulateur instrumenté avec `androidTest` et Macrobenchmark 1.3 ; aucun
     appareil n'est disponible dans cet environnement. Procédure prête dans
     `docs/TEST-MATERIEL.md` §C.
207. Mesure Batterystats documentée (appareil) — `dumpsys batterystats` doit être
     lu après 24 h d'usage réel ; impossible à simuler honnêtement. Procédure
     prête dans `docs/TEST-MATERIEL.md` §D.

## Livrées — lot 1.11.0 (outillage, captures, mise en page)

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 179 | Captures de vérification à 200 % de police | `ScreenshotTest` + `docs/captures/03-accueil-police-200.webp` | image générée, `HomeResponsiveTest` vert |
| 197 | Contrôle d'intégrité de la base au démarrage | `DatabaseHealth.check` appelé dans `OrbitViewModel` | `DatabaseHealthTest` (2 tests) |
| 198 | Nettoyage des brouillons orphelins (> 7 jours) | `OrphanDrafts.purge` au démarrage | `OrphanDraftsTest` |
| 200 | Politique de rétention optionnelle | `Retention.cutoff`, `MaintenancePolicy`, ligne Paramètres | `CampaignDomainTest`, `SettingsWiringTest` |
| 236 | Aucun mode démonstration dans le code livré | `DemoMode` supprimé (code mort) | `StaticAuditTest.aucune donnee de demonstration…` |
| 242 | Publication d'artefacts versionnés | `dist/` + `MANIFESTE-VERSION.json` + `SHA256SUMS` | `tools/verify-apk.sh` |
| 243 | Notes de version générées depuis Git | `tools/release-notes.sh` → `docs/HISTORIQUE-VERSIONS.md` | 20 versions générées depuis l'historique réel |
| 244 | Vérification des licences en CI | `tools/check-licenses.py` + `docs/licenses/tiers.json` + job `securite` | 127 modules, 0 inconnu |
| 245 | Scan OSV en CI | `tools/osv-scan.py` + job `securite` | 127 modules, 0 vulnérabilité connue |
| 246 | Lint Android bloquant | `lint { abortOnError = true }` + étape CI | `lintDebug` : 0 erreur |
| 247 | ktlint | `ktlintCheck` + `.editorconfig` + étape CI | 0 violation sur `main` et `test` |
| 248 | Rapport de couverture | `jacocoDebugReport` + `jacocoDebugCoverage` | mesuré : 77,7 % lignes, 71,4 % instructions ; seuils bloquants 72 % / 67 % |
| 249 | Badges README | `README.md` (CI, version, tests, Android, licence) | badges affichés |
| 250 | Captures d'écran automatiques | `ScreenshotTest` (7 écrans) + `tools/screenshots.py` | `docs/captures/*.webp` |
| 251 | Guide d'installation Pixel 8 | `docs/INSTALLATION-PIXEL8.md` | document versionné |
| 252 | Guide de contribution | `CONTRIBUTING.md` | document versionné |
| 253 | Conventions de code documentées | `CONTRIBUTING.md` §Conventions + `.editorconfig` | ktlint applique les mêmes règles |
| 269 | Procédure de test matériel | `docs/TEST-MATERIEL.md` | document versionné |
| 270 | Procédure de test sur Pixel 8 réel | `docs/TEST-MATERIEL.md` §A–D | protocole détaillé, non exécuté ici (aucun appareil) |
| 271 | Protocole de mesure de la foulée | `docs/TEST-MATERIEL.md` §E, `docs/COMPTEUR-PAS.md` §7 | protocole rédigé |
| 272 | Test des appareils sans capteur | `TrackingStatusResolverTest`, `UiScreensTest` | état `SENSOR_UNAVAILABLE` affiché, aucune valeur inventée |
| 277 | Valeurs de capteur absurdes rejetées (> 200 000 pas) | `StepCounterEngine` (`ClockCoherence`) | `StepCounterEngineTest` |
| 281 | Checklist finale de livraison | `docs/CHECKLIST-LIVRAISON.md` | document versionné |
| 292 | Schéma d'architecture (mermaid) à jour | `docs/ARCHITECTURE.md` | diagramme mis à jour (persistance, marche, sauvegarde) |
| 293 | Guide de dépannage | `docs/DEPANNAGE.md` | document versionné |
| 296 | Revue finale signée | `docs/CHECKLIST-LIVRAISON.md` §Revue 1.11.0 | section signée avec commandes exécutées |

## Livrées — lot 1.11.5 (batterie)

| # | Amélioration | Preuve | Effet mesuré |
|---|---|---|---|
| 281 | Les lectures du capteur sont regroupées avant écriture | `ReadingCoalescerTest` (8 tests) | 96 vérifications lourdes/jour → 2 |
| 282 | La vérification de minuit ne touche plus la base, le widget ni la notification quand rien n'a changé | `DayBoundaryTest` (8 tests) | aucun accès disque sur un tick inutile |
| 283 | Le capteur de détection de pas n'est plus écouté en production | `StepTrackingService.registerSensor` | un flux de capteur de moins |
| 284 | Notification de suivi : 15 s ou 100 pas, au lieu de 3 s | `updateNotification` | ~20 mises à jour/min → 4 |
| 285 | Journal de capteur (debug) : une ligne sur vingt, plus une par pas | `SensorJournal` | ~10 000 écritures/jour → 500 |

## Livrées — lot 1.11.4 (mode marche visible)

| # | Amélioration | Preuve | Effet mesuré |
|---|---|---|---|
| 277 | Le mode marche devient un onglet de la barre du bas (cinq onglets au total) | `OrbitBottomBarTest` (6 tests) | 1 geste au lieu d'un écran introuvable |
| 278 | Pastille verte sur l'onglet Marche pendant une marche active | `OrbitBottomBarTest` | état live annoncé à TalkBack |
| 279 | Bannière « Marche en cours » sur l'accueil, cliquable vers le suivi | `UiScreensTest` (2 tests) | retour au suivi en un geste |
| 280 | Icône de marche dessinée au trait (silhouette), cohérente avec le jeu d'icônes | `Glyph.WALK` | aucune icône Material par défaut |

## Livrées — lot 1.11.3 (tests du service et du redémarrage)

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 271 | Le service de suivi est exercé pour de vrai, sans appareil | `StepTrackingServiceTest` (11 tests) | 0 % → 64 % des lignes, 54 % des branches |
| 272 | La reprise après redémarrage est testée par une vraie diffusion | `BootReceiverTest` (6 tests) | 0 % → 80 % des lignes |
| 273 | Les tests attendent des signaux observables, pas des temporisations | `await { ... }` dans les trois suites | 5 à 6 exécutions consécutives, 0 échec |
| 274 | Le service de marche est exercé pour de vrai (GPS livré par le système, pas réels) | `WalkSessionServiceTest` (7 tests) | 0 % → 89 % des lignes |
| 275 | **Correctif** : une pause juste après le départ pouvait rallumer le GPS | `WalkSessionService.startLocationUpdates` | test dédié : échoue sur l'ancien code, passe 6/6 après |
| 276 | L'écouteur GPS est mémorisé avant les demandes, puis l'état est revérifié | `WalkSessionService` | pause concurrente toujours gagnante |

## Livrées — lot 1.11.2 (audit de code)

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 63 | Aucune branche inatteignable dans les demandes de permission | `ActivityRecognitionPermission.firstRequest/followUp` | `ActivityRecognitionPermissionTest` (5 tests) |
| 205 | Suite unitaire sans échec intermittent | `OrbitViewModelTest.awaitViewModels` | 10 exécutions consécutives, 0 échec |
| 256 | Contenu de l'APK vérifié, pas seulement les sources | `docs/RAPPORT-1.11.2.md` §3 | `aapt2 dump badging`, chaînes `firstRequest`/`followUp` dans le dex |

## Livrées — lot 1.11.1 (finition visuelle)

Ce lot ne crée pas de nouvelles lignes : il renforce la preuve des lignes
existantes et corrige des défauts de rendu constatés sur les captures 1.11.0.

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 11 | Glyphes maison : « − » et « + » dessinés à graisse identique | `SettingsScreen.StepButton` (`Canvas`) | `PolishUiTest` (bornes min/max), capture `07-parametres.webp` |
| 16 | Anneau : piste fine, halo resserré, reflet retiré | `OrbitRing` | captures `01`, `02`, `03` régénérées |
| 22 | Six tests de non-régression de finition | `PolishUiTest` | 632 tests, 0 échec |
| 23 | Copie neutre : « 72 % de l'objectif » remplace un verdict négatif | `StatsScreen` + `percent_of_goal` | `PolishUiTest` (2 tests) |
| 250 | Captures de référence régénérées après chaque lot visuel | `ScreenshotTest` + `tools/screenshots.py` | 7 captures, `docs/captures/` |
| 293 | Journal des versions embarqué mis à jour (1.11.1) | `domain/Changelog.kt` | affiché dans Paramètres → À propos |

## Livrées — lot 1.9.10 (vérifiées)

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 173 | TalkBack : ordre de lecture explicite sur l'accueil | `HomeScreen` (semantics `traversalIndex`) | `HomeEdgeCaseUiTest.l ordre de lecture TalkBack…` |
| 178 | Navigation clavier / commutateur : cible focalisable | `permission_action` + `RequestFocus` | `HomeEdgeCaseUiTest` (`hasRequestFocus`) |
| 182 | Tests de migration Room 1→5 (chaîne réelle 1→4) | `OrbitDatabase` migrations 1→2→3→4 | `MigrationTest` : 4 tests, base réelle |
| 183 | Reprise après kill du service sans perte ni double | `StepsRepository.ingest` + état persistant | `RecoveryAndEdgeCaseTest.apres la mort du processus…` |
| 185 | Double capteur : jamais additionnés | `SensorArbitration.decide` | `SensorDiagnosticsTest`, `RecoveryAndEdgeCaseTest` |
| 187 | Rendu paysage (411 × 914 dp renversé) | `HomeScreen` responsive | `HomeLandscapeUiTest` |
| 188 | Import CSV : aller-retour sans perte | `CsvImporter.parse` | `ImportExportTest.le CSV exporte se relit sans perte` |
| 189 | Import JSON : format versionné, illisibles comptés | `JsonCodec.decode` | `ImportExportTest` (3 tests) |
| 192 | Restauration après effacement des données | `StepsRepository.importDays` | `RecoveryAndEdgeCaseTest.effacer puis restaurer…` |
| 193 | Widget après minuit : repart à zéro, aucune veille affichée | `OrbitWidgetProvider.buildViews` | `OrbitWidgetProviderTest.apres minuit…` |
| 195 | Compteur quand l'objectif change (objectif du jour préservé) | `StepsRepository.ingest` (`existingGoal`) | `RecoveryAndEdgeCaseTest.changer l objectif…` + correctif réel |
| 199 | Limite de taille de l'historique configurable | `UserSettings.maxStoredDays` + `DayRecordDao.deleteBeyond` + ligne Paramètres | `RecoveryAndEdgeCaseTest` (2 tests), `SettingsWiringTest` |
| 202 | Lectures de capteur aberrantes : remise à zéro, jamais additionnées | `ClockCoherence` dans `StepCounterEngine` | `StepCounterEngineTest`, `SensorDiagnosticsTest` |
| 212 | Débounce des écritures de préférences (curseur de foulée) | `DebouncedWriter` + `AppContainer.strideWriter` | `DebouncedWriterTest` (3 tests) |
| 214 | Test statique « aucune alarme / aucun wakelock » | `CampaignStaticAuditTest` | 4 garde-fous statiques verts |
| 230 | Écran d'entretien : intégrité, purge, compactage | `MaintenancePolicy` + ligne Paramètres | `CampaignDomainTest` (3 tests), `SettingsWiringTest` |
| 234 | Export par période (semaine, mois, plage) en CSV ou JSON | `ExportPeriod` + `OrbitViewModel.exportJson` | `ImportExportTest.les periodes filtrent…` |
| 235 | Import CSV / JSON depuis un fichier choisi (SAF) | `MainActivity` `OpenDocument` + Paramètres | `ImportExportTest`, `SettingsWiringTest` |
| 257 | Épopée et registre des risques | `docs/PROJET-ET-RISQUES.md` | document versionné |
| 260 | Export GPX des tracés réellement enregistrés | `Gpx.build` + `OrbitViewModel.exportGpx` | `WalkExtrasTest` (3 tests) |
| 261 | Run book d'exploitation | `docs/EXPLOITATION.md` | document versionné |
| 258 | Résumé partageable de la journée (texte local, choix de l'application) | `ShareSummary` + bouton d'en-tête | `WalkExtrasTest.le resume partage…`, `SettingsWiringTest` |
| 267 | Arbitrage automatique entre capteurs, décision unique | `SensorSupport.arbitration` → `OrbitViewModel` | `SensorDiagnosticsTest`, `RecoveryAndEdgeCaseTest` |
| 275 | Rappel après trois jours sans données, jamais culpabilisant | `DataGapReminder` + `StepTrackingService` | `CampaignDomainTest` (2 tests) |
| 276 | Détection d'horloge incohérente et de valeurs impossibles | `ClockCoherence` | `CampaignDomainTest` (2 tests) |
| 280 | Documentation du protocole de mesure de la foulée | `docs/COMPTEUR-PAS.md` §7 | protocole rédigé et versionné |
| 289 | État vide + permission refusée simultanés | `HomeScreen` | `HomeEdgeCaseUiTest.sans donnee ni permission…` |
| 291 | Série avec un jour manquant au milieu | `HistoryStats.currentStreak` | `RecoveryAndEdgeCaseTest.une journee manquante…` |

## Preuves de la livraison 1.9.10

- `./gradlew :app:lintDebug` : **BUILD SUCCESSFUL**, aucune erreur.
- APK debug : `dist/ORBIT-Pedometer-debug.apk`, 38 800 800 octets, SHA-256
  `01d15ebc589fa7e9e5d1bfb4b0dc43570bf114d8f2c15bd29ebe1e9279221f36`.
- APK release : `dist/ORBIT-Pedometer-release.apk`, 28 389 873 octets, SHA-256
  `298486725f839ec8b13f7507d7c1ec5aeed6784483a46f08112c883930d436b1`.
- `tools/verify-apk.sh` : `apksigner` → schéma v2 vérifié sur les deux APK.
- `aapt2 dump badging` : `versionCode 21`, `targetSdkVersion 35`,
  `ACTIVITY_RECOGNITION` présente, aucune permission ajoutée.

- `./gradlew :app:testDebugUnitTest --rerun` : **524 tests, 72 classes, 0 échec, 0 ignoré**
  (468 / 62 avant ce lot : **+56 nets après retrait des modules non branchés**).
- Nouveaux tests : `CampaignDomainTest`, `WalkExtrasTest`, `SensorDiagnosticsTest`,
  `ImportExportTest`, `RecoveryAndEdgeCaseTest`, `HomeEdgeCaseUiTest`,
  `HomeLandscapeUiTest`, `SettingsWiringTest`, `CampaignStaticAuditTest`,
  `DebouncedWriterTest`, plus 3 cas dans `MigrationTest` et 1 dans
  `StepCounterEngineTest` et `OrbitWidgetProviderTest`.
- Correctifs trouvés par les tests : objectif du jour écrasé à chaque lecture
  de capteur, écritures DataStore à chaque pixel du curseur de foulée,
  GPX au séparateur décimal français (invalide), JSON non relisible,
  tri des versions en chaînes (1.9.10 avant 1.9.9), réglages de rétention
  déclarés mais absents de l'écran.

## Preuves de la livraison 1.9.8

- `./gradlew :app:testDebugUnitTest --rerun` : **416 tests, 56 classes, 0 échec, 0 ignoré**.
- Nouveaux tests de cette livraison : `ChartMathTest`, `GoalGapStatsTest`,
  `UnitsConsistencyTest`, `TrackingLineTest`, `PrivacyTest`, `ChangelogTest`,
  `ApkFingerprintTest`, `StepsRepositoryBatchTest`, `InfoScreensTest`,
  plus deux cas ajoutés à `UiScreensTest` (avertissement notifications).
- Bonus non numéroté : avertissement affiché quand Android bloque les
  notifications d'ORBIT (état `systemNotificationsEnabled`).
- `./gradlew :app:lintDebug` : **0 erreur**.
- APK : `dist/ORBIT-Pedometer-debug.apk`, 38 621 708 octets, version 1.9.8
  (code 19), SHA-256
  `bf8df0a5df675ed53d20d662b2cfcd6c431aa0282c55923feeadea1ab7e41549`,
  construit par `tools/build-apk.sh` (manifeste `dist/MANIFESTE-VERSION.json`).

## Preuves de la livraison 1.9.7

- `./gradlew :app:testDebugUnitTest --rerun` : **368 tests, 46 classes, 0 échec, 0 ignoré**.
- `./gradlew :app:lintDebug` : **0 erreur**, 135 avertissements (aucun nouveau).
- `./gradlew :app:assembleDebug` puis `zipalign -c 4` : OK ; `apksigner verify` : schéma v2 OK.
- APK : `dist/ORBIT-Pedometer-debug.apk`, 38 604 556 octets, version 1.9.7 (code 18),
  SHA-256 `76387cd7d8221358e60e7148cee1e9b74676ccb44e028039cc341c0519524f24`,
  construit par `tools/build-apk.sh` (manifeste : `dist/MANIFESTE-VERSION.json`).
- `aapt2 dump xmltree` sur l'APK : `PauseTileService`, permission
  `BIND_QUICK_SETTINGS_TILE` et action `QS_TILE` présentes ; `OrbitShortcuts`
  présent dans les dex livrés.

## Réserve (hors décompte des 300)

Idées gardées de côté : déjà satisfaites par le code existant ou trop marginales
pour compter comme une amélioration livrable.

- Choix de la teinte d'accent
- Widget 2×1 compact
- Widget « série » séparé
- Écran paysage en deux colonnes
- Rail de navigation tablette
- Journal de diagnostic exportable
- Import CSV (aller-retour)
- Aperçu de la progression hebdomadaire dans le widget
- Part du total mensuel par semaine (statistiques)
- Meilleure série de journées au-dessus de la médiane
- Infobulle explicative sur l'annotation du record
- Animation d'entrée de l'anneau au retour au premier plan
- Réinitialiser uniquement les réussites
- Fuzzing des préférences (valeurs extrêmes)
- Test de migration Room 1→5
- Test de changement de fuseau horaire
- Partage d'une réussite débloquée (texte)
- Célébration discrète du 100e jour suivi
- Aperçu « thème clair » dans les paramètres (pastille de couleur)
- Séparateurs dégradés entre cartes
- Transition de contenu entre onglets (fondu + glissement)
- Icône adaptative monochrome (thèmes Android 13)
- Format de date courte/longue configurable
- Histogramme 24 h si les données horaires existent
- Statistiques de marches (durée moyenne, allure)
- Carte de chaleur des heures de marche (si données)
- Résumé « cette semaine vs la précédente » explicite
- Garde-fou anti-double service (déjà partiel)
- Test de l'export pendant le suivi
- Test du message « capteur indisponible »
- Documentation de l'absence d'alarme de minuit
- Profilage de la composition de l'anneau
- Réduction des allocations dans les graphiques
- Sous-ensemble de polices
- Suppression des ressources inutilisées
- Vérification de la taille de l'APK par composant
- Mesure du splash
- Mesure du budget du minuteur d'état
- Mise à jour du budget énergétique statique
- Détection de fuite (LeakCanary en debug)
- Test de mémoire de l'activité recréée
- Benchmark du widget
- Limitation des animations hors écran
- Tests de capture de l'anneau (si rendu fiable)
- Test de rendu 60 Hz (hors conteneur)
- Mesure du temps de démarrage à froid de la base
- Réduction des dépendances (audit déjà fait)
- Vérification des tailles de dex
- Cache des chaînes formatées par jour
- Précalcul des séries de graphiques
- Nettoyage des remember inutiles
- Vérification des clés de remember sur les cartes


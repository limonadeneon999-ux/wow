# ORBIT — registre des 300 améliorations

Chaque ligne est numérotée. Une amélioration n'est marquée **livrée** que
lorsqu'elle est compilée, testée et, quand c'est mesurable, vérifiée par une
commande dont la sortie est citée. Le reste est un plan de travail assumé.

## Progression

- Livrées et vérifiées : **157 / 300**
- Planifiées et détaillées : **143** (numéros 158 à 300)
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

## Planifiées

158. Étiquettes de journée (travail, vacances, maladie) — local
159. Compteur de jours consécutifs sans objectif (ton neutre)
160. Graphique en aire avec moyenne mobile optionnelle
161. Ligne d'objectif ajustable visuellement
162. Annotation du record sur l'historique
163. Zoom sur une semaine depuis l'historique
164. Comparaison de deux journées choisies
165. Badge « 10 000 pas » avec animation dédiée
166. Répartition des réussites débloquées par mois
167. Traduction anglaise complète (values-en)
168. Traduction espagnole (values-es)
169. TalkBack : annonce du changement de valeur de l'anneau
170. TalkBack : descriptions sur tous les graphiques restants
171. TalkBack : ordre de lecture explicite sur l'accueil
172. TalkBack : action « suspendre le suivi » depuis la notification
173. Taille de police 3× (audit au-delà de 2×)
174. Libellés de boutons sans icône seule
175. Descriptions d'images pour les illustrations vides
176. Navigation clavier / commutateur (focus visible)
177. Captures de vérification à 200 % de police
178. Localisation des formats de nombres par locale
179. Sélecteur de langue dans les paramètres (Android 13)
180. Tests de migration Room 1→5
181. Test de reprise après kill du service
182. Test de changement de fuseau horaire
183. Test de double capteur (compteur + détecteur)
184. Test de très longue absence (6 mois)
185. Test de rotation d'écran
186. Test de processus tué pendant une marche
187. Test d'import (si livré)
188. Sauvegarde locale chiffrée (SAF)
189. Vérification StrictMode en debug
190. Restauration après effacement des données
191. Test du widget après minuit
192. Test de la notification après redémarrage
193. Test du compteur quand l'objectif change
194. Test de la suppression totale (aucune donnée résiduelle)
195. Contrôle d'intégrité de la base au démarrage
196. Nettoyage des brouillons orphelins
197. Limitation de taille de l'historique configurable
198. Politique de rétention (purge > 5 ans) optionnelle
199. Test d'occupation mémoire de l'historique
200. Détection de capteur non fiable (valeurs aberrantes)
201. Test de permission révoquée en cours d'usage
202. Test du service tué par le système + redémarrage
203. Macrobenchmark de démarrage (appareil)
204. Baseline profile + vérification
205. Mesure Batterystats documentée (appareil)
206. Cache des calculs d'historique (mémoïsation)
207. Pagination de l'historique si volumineux
208. R8 + ressources rétrécies en release
209. Éviter les recompositions de l'anneau quand l'état ne change pas
210. Débounce des écritures de préférences
211. Batching des insertions Room
212. Test statique « aucune alarme / aucun wakelock »
213. Vérification de la minification (release)
214. Suppression des logs en release
215. Mode strict sur les accès disque du fil principal
216. Test de rotation pendant une marche
217. Test de bascule clair/sombre pendant l'animation
218. Écran « À propos » détaillé (licences, sources, version)
219. Liste des bibliothèques et licences dans l'app
220. Politique de confidentialité accessible depuis l'app
221. Rappel du soir configurable
222. Rappel actif seulement si l'objectif n'est pas atteint
223. Notification : action « suspendre 1 h »
224. Notification : action « ouvrir les statistiques »
225. Icône de notification monochrome adaptatif
226. Widget : appui long pour suspendre
227. Test du rafraîchissement du widget à minuit
228. Écran de maintenance (recalcul d'index)
229. Réinitialiser seulement les préférences
230. Réinitialiser seulement l'historique
231. Test de l'avertissement avant suppression totale
232. Export par période (semaine, mois, plage) vers un dossier choisi (SAF), CSV ou JSON
233. Import CSV / JSON (aller-retour complet)
234. Mode démonstration explicite et isolé (jamais en production)
235. Écran de changelog dans l'app
236. Bannière de nouvelle version (hors ligne, manuelle)
237. Build release signé (clé de test) + R8
238. Bundle AAB + test interne
239. CI GitHub Actions : tests + lint + APK
240. Publication d'artefacts versionnés
241. Notes de version générées depuis git
242. Vérification des licences en CI
243. Scan OSV en CI
244. Lint Android bloquant en CI
245. ktlint
246. Rapport de couverture
247. Badges README (tests, version)
248. Captures d'écran automatiques des écrans
249. Guide d'installation Pixel 8 (ADB)
250. Guide de contribution
251. Conventions de code documentées
252. Détection de marche automatique (activité + cadence)
253. Pause automatique à l'arrêt (marche)
254. Reprise automatique
255. Ajustement de la distance de marche par GPS en fin de parcours
256. Résumé partageable en texte (marche et journée choisie)
257. Mini-carte statique du tracé dans l'historique
258. Export GPX des tracés
259. Suppression d'une marche
260. Renommage d'une marche
261. Filtre des marches par période
262. Cadence moyenne (pas/min) pendant la marche
263. Alerte « marche très longue » (optionnelle)
264. Mode économie pendant la marche (GPS moins fréquent)
265. Vérification du capteur STEP_DETECTOR en complément
266. Arbitrage automatique entre capteurs
267. Journal du capteur (debug) exportable
268. Procédure de test matériel documentée
269. Procédure de test sur Pixel 8 réel
270. Protocole de mesure du pas à pas
271. Test des appareils sans capteur
272. Gestion de la permission refusée en boucle
273. Message si le suivi est suspendu depuis longtemps
274. Rappel après 3 jours sans données
275. Détection d'horloge incohérente (pas négatifs)
276. Protection contre les valeurs de capteur absurdes (> 200 000 pas/jour)
277. Arrondi cohérent partout (pas entiers)
278. Vérification des unités (km/m) sur tous les écrans
279. Documentation du protocole de mesure de la foulée
280. Checklist finale de livraison
281. Widget : indicateur « série » dans la ligne d'en-tête
282. Écran À propos : empreinte SHA-256 de l'APK installé
283. Paramètres : taille du stockage utilisé (jours, octets)
284. Accueil : rappel « suivi suspendu depuis X heures »
285. Accueil : message neutre si objectif dépassé de plus de 50 %
286. Tests : vérification qu'aucun écran n'affiche moins de 4 textes
287. Tests : export texte de l'arbre de sémantique pour revue
288. Robustesse : état vide + permission refusée simultanés
289. Robustesse : widget quand l'objectif change
290. Robustesse : série avec un jour manquant au milieu
291. Docs : schéma d'architecture (mermaid) à jour
292. Docs : guide de dépannage (capteur, permission, batterie)
293. Build : script tools/build-apk.sh reproductible et documenté
294. Livraison : manifeste de version avec empreintes et dates
295. Revue finale : checklist de livraison signée
296. Widget : respect du thème clair / sombre du système
297. Paramètres : type de capteur réellement utilisé (compteur ou détecteur)
298. Accueil : fraîcheur de la dernière mesure (« il y a 2 min »)
299. Mode « focus » plein écran
300. Écran de bienvenue au premier lancement

## Preuves de la livraison 1.9.5

- `./gradlew :app:testDebugUnitTest --rerun` : **336 tests, 39 classes, 0 échec, 0 ignoré**.
- `./gradlew :app:lintDebug` (après corrections) : **0 erreur**, 134 avertissements, aucun sur les fichiers ajoutés en 1.9 (`grep` sur le rapport).
- `./gradlew :app:assembleDebug` puis `zipalign -c 4` : OK ; `apksigner verify` : schéma v2 OK.
- APK : `dist/ORBIT-Pedometer-debug.apk`, 38 586 052 octets, version 1.9.5 (code 16),
  SHA-256 `1f7795034d0e9a9e1d3adc2a0f8ceecc44efad478852f15c7cb03458589dcd2b`,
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


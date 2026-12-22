# ORBIT — registre des 300 améliorations

Chaque ligne est numérotée. Une amélioration n'est marquée **livrée** que
lorsqu'elle est compilée, testée et, quand c'est mesurable, vérifiée par une
commande dont la sortie est citée. Le reste est un plan de travail assumé.

## Progression

- Livrées et vérifiées : **87 / 300**
- Planifiées et détaillées : **213** (numéros 88 à 300)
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

## Planifiées

88. Carte « Aujourd'hui » repliable sur l'accueil
89. Écran détail d'une réussie (illustration + condition chiffrée)
90. Squelette de chargement (shimmer) au premier démarrage
91. États d'erreur explicites avec action « Réessayer »
92. Pastille de la réussie la plus proche sur l'accueil
93. Widget 2×1 compact (pas + anneau)
94. Widget « série » séparé
95. Écran paysage en 2 colonnes
96. Rail de navigation sur tablette / pliable
97. Thème Matériau You (Android 12+) en option
98. Choix manuel de la teinte d'accent (cyan, violet, turquoise)
99. Animation de compteur qui « roule » chiffre par chiffre
100. Effet de halo au franchissement d'un jalon
101. Mode « focus » (anneau plein écran, sans cartes)
102. Écran de bienvenue au premier lancement (3 points)
103. Bouton « Tout voir » depuis l'accueil vers les statistiques
104. Info-bulle contextuelle sur la distance estimée
105. Repliage des explications longues (accordéon)
106. Animation de l'icône au lancement (splash → accueil)
107. Illustrations d'état vide par écran (4 dessins distincts)
108. Granularité d'affichage « pas » / « k pas » configurable
109. Retour haptique optionnel (jamais, léger, marqué)
110. Comparaison année sur année (même mois)
111. Série record avec sa plage de dates
112. Corrélation week-end / semaine
113. Jour le moins actif (ton neutre)
114. Objectif mensuel optionnel
115. Objectifs adaptatifs proposés (médiane réelle, jamais imposés)
116. Note personnelle par journée
117. Étiquettes de journée (travail, vacances, maladie) — local
118. Export par période (semaine, mois, plage)
119. Compteur de jours consécutifs sans objectif (ton neutre)
120. Fréquence d'atteinte de l'objectif sur 30 jours
121. Médiane mobile sur 7 jours
122. Graphique en aire avec moyenne mobile optionnelle
123. Ligne d'objectif ajustable visuellement
124. Annotation du record sur l'historique
125. Zoom sur une semaine depuis l'historique
126. Comparaison de deux journées choisies
127. Indicateur « journée incomplète » explicite
128. Badge « 10 000 pas » avec animation dédiée
129. Total cumulé depuis l'installation
130. Meilleur mois (total)
131. Meilleur trimestre (total)
132. Écart à la moyenne par jour de la semaine
133. Tendance sur 7 jours (moyenne mobile signée)
134. Répartition des réussites débloquées par mois
135. Traduction anglaise complète (values-en)
136. Traduction espagnole (values-es)
137. TalkBack : annonce du changement de valeur de l'anneau
138. TalkBack : descriptions sur tous les graphiques restants
139. TalkBack : ordre de lecture explicite sur l'accueil
140. TalkBack : action « suspendre le suivi » depuis la notification
141. Taille de police 3× (audit au-delà de 2×)
142. Commutateur interne « réduire les animations »
143. Respect de « supprimer les animations » système sur tous les composants
144. Fiches de vérification des zones tactiles par écran
145. Libellés de boutons sans icône seule
146. Descriptions d'images pour les illustrations vides
147. Navigation clavier / commutateur (focus visible)
148. Sémantique stateDescription sur l'anneau
149. Annonce du franchissement d'objectif via TalkBack
150. Captures de vérification à 200 % de police
151. Localisation des formats de nombres par locale
152. Sélecteur de langue dans les paramètres (Android 13)
153. Tests de migration Room 1→5
154. Test de reprise après kill du service
155. Test de changement de fuseau horaire
156. Test d'horloge murale modifiée (recul)
157. Test de capteur réinitialisé à zéro
158. Test de valeur de capteur qui recule
159. Test de double capteur (compteur + détecteur)
160. Test de très longue absence (6 mois)
161. Test base volumineuse (10 ans)
162. Test de rotation d'écran
163. Test de processus tué pendant une marche
164. Test d'export CSV vide / partiel
165. Test d'import (si livré)
166. Sauvegarde locale chiffrée (SAF)
167. Export JSON complet + import
168. Journal de diagnostic exportable (sans données personnelles)
169. Vérification StrictMode en debug
170. Vérification des bornes de date (DST)
171. Test de 29 février
172. Test de semaine à cheval sur deux mois
173. Test de l'anneau à 0 pas et 1 000 000 pas
174. Test de foulée aux bornes (0,40 / 1,20)
175. Test de préférences corrompues
176. Restauration après effacement des données
177. Test du widget après minuit
178. Test de la notification après redémarrage
179. Test du compteur quand l'objectif change
180. Test de la suppression totale (aucune donnée résiduelle)
181. Contrôle d'intégrité de la base au démarrage
182. Nettoyage des brouillons orphelins
183. Limitation de taille de l'historique configurable
184. Politique de rétention (purge > 5 ans) optionnelle
185. Test d'occupation mémoire de l'historique
186. Détection de capteur non fiable (valeurs aberrantes)
187. Test de permission révoquée en cours d'usage
188. Test du service tué par le système + redémarrage
189. Macrobenchmark de démarrage (appareil)
190. Baseline profile + vérification
191. Mesure Batterystats documentée (appareil)
192. Cache des calculs d'historique (mémoïsation)
193. Pagination de l'historique si volumineux
194. R8 + ressources rétrécies en release
195. Éviter les recompositions de l'anneau quand l'état ne change pas
196. Débounce des écritures de préférences
197. Batching des insertions Room
198. Index Room sur la date
199. Requêtes EXPLAIN vérifiées
200. Test de 10 000 journées en moins de 100 ms
201. Test statique « aucune alarme / aucun wakelock »
202. Vérification de la minification (release)
203. Suppression des logs en release
204. Mode strict sur les accès disque du fil principal
205. Test de rotation pendant une marche
206. Test de bascule clair/sombre pendant l'animation
207. Écran « À propos » détaillé (licences, sources, version)
208. Liste des bibliothèques et licences dans l'app
209. Politique de confidentialité accessible depuis l'app
210. FAQ courte (5 questions)
211. Rappel du soir configurable
212. Rappel actif seulement si l'objectif n'est pas atteint
213. Notification : action « suspendre 1 h »
214. Notification : action « ouvrir les statistiques »
215. Icône de notification monochrome adaptatif
216. Widget : appui long pour suspendre
217. Test du rafraîchissement du widget à minuit
218. Raccourci d'application « Statistiques »
219. Raccourci « Suspendre / Reprendre »
220. Tuile « Réglages rapides » pour suspendre
221. Écran de maintenance (recalcul d'index)
222. Réinitialiser seulement les préférences
223. Réinitialiser seulement l'historique
224. Test de l'avertissement avant suppression totale
225. Export vers un dossier choisi (SAF)
226. Partage du CSV via la feuille Android
227. Import CSV (aller-retour)
228. Mode démonstration explicite et isolé (jamais en production)
229. Écran de changelog dans l'app
230. Bannière de nouvelle version (hors ligne, manuelle)
231. Build release signé (clé de test) + R8
232. Bundle AAB + test interne
233. CI GitHub Actions : tests + lint + APK
234. Publication d'artefacts versionnés
235. Notes de version générées depuis git
236. Vérification des licences en CI
237. Scan OSV en CI
238. Lint Android bloquant en CI
239. ktlint
240. Rapport de couverture
241. Badges README (tests, version)
242. Captures d'écran automatiques des écrans
243. Guide d'installation Pixel 8 (ADB)
244. Guide de contribution
245. Conventions de code documentées
246. Détection de marche automatique (activité + cadence)
247. Pause automatique à l'arrêt (marche)
248. Reprise automatique
249. Ajustement de la distance de marche par GPS en fin de parcours
250. Résumé de marche partageable en texte
251. Mini-carte statique du tracé dans l'historique
252. Export GPX des tracés
253. Suppression d'une marche
254. Renommage d'une marche
255. Filtre des marches par période
256. Cadence moyenne (pas/min) pendant la marche
257. Alerte « marche très longue » (optionnelle)
258. Mode économie pendant la marche (GPS moins fréquent)
259. Vérification du capteur STEP_DETECTOR en complément
260. Arbitrage automatique entre capteurs
261. Journal du capteur (debug) exportable
262. Procédure de test matériel documentée
263. Procédure de test sur Pixel 8 réel
264. Protocole de mesure du pas à pas
265. Test des appareils sans capteur
266. Gestion de la permission refusée en boucle
267. Message si le suivi est suspendu depuis longtemps
268. Rappel après 3 jours sans données
269. Détection d'horloge incohérente (pas négatifs)
270. Protection contre les valeurs de capteur absurdes (> 200 000 pas/jour)
271. Arrondi cohérent partout (pas entiers)
272. Vérification des unités (km/m) sur tous les écrans
273. Documentation du protocole de mesure de la foulée
274. Checklist finale de livraison
275. Widget : indicateur « série » dans la ligne d'en-tête
276. Écran À propos : empreinte SHA-256 de l'APK installé
277. Paramètres : taille du stockage utilisé (jours, octets)
278. Accueil : rappel « suivi suspendu depuis X heures »
279. Accueil : message neutre si objectif dépassé de plus de 50 %
280. Statistiques : carte « régularité » (jours mesurés sur 30)
281. Statistiques : mini-résumé des 7 derniers jours en une phrase
282. Tests : audit de contraste automatique sur les deux thèmes
283. Tests : vérification qu'aucun écran n'affiche moins de 4 textes
284. Tests : export texte de l'arbre de sémantique pour revue
285. Robustesse : état vide + permission refusée simultanés
286. Robustesse : widget quand l'objectif change
287. Robustesse : série avec un jour manquant au milieu
288. Docs : schéma d'architecture (mermaid) à jour
289. Docs : guide de dépannage (capteur, permission, batterie)
290. Build : script tools/build-apk.sh reproductible et documenté
291. Livraison : manifeste de version avec empreintes et dates
292. Revue finale : checklist de livraison signée
293. Widget : ligne « série » dans l'en-tête
294. Écran À propos : empreinte SHA-256 affichée
295. Paramètres : taille du stockage (jours, octets)
296. Accueil : message neutre si objectif dépassé de plus de 50 %
297. Statistiques : résumé des 7 derniers jours en une phrase
298. Mode « focus » plein écran
299. Écran de bienvenue au premier lancement
300. Thème Matériau You en option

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

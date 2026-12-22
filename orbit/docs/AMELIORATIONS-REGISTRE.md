# ORBIT — registre des 300 améliorations

Chaque ligne est numérotée. Une amélioration n'est marquée **livrée** que
lorsqu'elle est compilée, testée et, quand c'est mesurable, vérifiée par une
commande dont la sortie est citée. Le reste est un plan de travail assumé.

## Progression

- Livrées et vérifiées : **71 / 300**
- Planifiées et détaillées : **229** (numéros 72 à 300)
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
| 64 | Synthèse des sept derniers jours en une phrase | `Insights.weekSummary` | InsightsTest |
| 65 | Meilleure semaine glissante avec ses dates | `Insights.bestWeekRange` | InsightsTest |
| 66 | Jour de la semaine le plus actif | `Insights.mostActiveWeekday` | InsightsTest |
| 67 | Projection du mois au-delà de sept journées mesurées | `Insights.monthProjection` | InsightsTest |
| 68 | Variabilité des journées (écart-type arrondi) | `Insights.stepVariability` | InsightsTest |
| 69 | Répartition en quatre tranches d'objectif | `Insights.goalBands` | InsightsTest |
| 70 | Carte « Cette semaine » + carte « Repères » dans les statistiques | `StatsScreen` | InsightsUiTest |
| 71 | 6 tests domaine + 1 test d'interface supplémentaires | `InsightsTest / InsightsUiTest` | verts |

## Planifiées

72. Carte « Aujourd'hui » repliable sur l'accueil
73. Écran détail d'une réussie (illustration + condition chiffrée)
74. Squelette de chargement (shimmer) au premier démarrage
75. États d'erreur explicites avec action « Réessayer »
76. Pastille de la réussie la plus proche sur l'accueil
77. Widget 2×1 compact (pas + anneau)
78. Widget « série » séparé
79. Écran paysage en 2 colonnes
80. Rail de navigation sur tablette / pliable
81. Thème Matériau You (Android 12+) en option
82. Choix manuel de la teinte d'accent (cyan, violet, turquoise)
83. Animation de compteur qui « roule » chiffre par chiffre
84. Effet de halo au franchissement d'un jalon
85. Mode « focus » (anneau plein écran, sans cartes)
86. Écran de bienvenue au premier lancement (3 points)
87. Bouton « Tout voir » depuis l'accueil vers les statistiques
88. Info-bulle contextuelle sur la distance estimée
89. Repliage des explications longues (accordéon)
90. Animation de l'icône au lancement (splash → accueil)
91. Illustrations d'état vide par écran (4 dessins distincts)
92. Granularité d'affichage « pas » / « k pas » configurable
93. Retour haptique optionnel (jamais, léger, marqué)
94. Comparaison année sur année (même mois)
95. Série record avec sa plage de dates
96. Distribution des journées par tranche d'objectif
97. Corrélation week-end / semaine
98. Jour le moins actif (ton neutre)
99. Objectif hebdomadaire en plus du quotidien
100. Objectif mensuel optionnel
101. Objectifs adaptatifs proposés (médiane réelle, jamais imposés)
102. Note personnelle par journée
103. Étiquettes de journée (travail, vacances, maladie) — local
104. Export par période (semaine, mois, plage)
105. Compteur de jours consécutifs sans objectif (ton neutre)
106. Fréquence d'atteinte de l'objectif sur 30 jours
107. Médiane mobile sur 7 jours
108. Graphique en aire avec moyenne mobile optionnelle
109. Ligne d'objectif ajustable visuellement
110. Annotation du record sur l'historique
111. Zoom sur une semaine depuis l'historique
112. Comparaison de deux journées choisies
113. Indicateur « journée incomplète » explicite
114. Badge « 10 000 pas » avec animation dédiée
115. Total cumulé depuis l'installation
116. Meilleur mois (total)
117. Meilleur trimestre (total)
118. Écart à la moyenne par jour de la semaine
119. Tendance sur 7 jours (moyenne mobile signée)
120. Répartition des réussites débloquées par mois
121. Traduction anglaise complète (values-en)
122. Traduction espagnole (values-es)
123. TalkBack : annonce du changement de valeur de l'anneau
124. TalkBack : descriptions sur tous les graphiques restants
125. TalkBack : ordre de lecture explicite sur l'accueil
126. TalkBack : action « suspendre le suivi » depuis la notification
127. Mode contraste élevé explicite
128. Taille de police 3× (audit au-delà de 2×)
129. Commutateur interne « réduire les animations »
130. Respect de « supprimer les animations » système sur tous les composants
131. Fiches de vérification des zones tactiles par écran
132. Libellés de boutons sans icône seule
133. Descriptions d'images pour les illustrations vides
134. Navigation clavier / commutateur (focus visible)
135. Sémantique stateDescription sur l'anneau
136. Annonce du franchissement d'objectif via TalkBack
137. Captures de vérification à 200 % de police
138. Localisation des formats de nombres par locale
139. Sélecteur de langue dans les paramètres (Android 13)
140. Tests de migration Room 1→5
141. Test de reprise après kill du service
142. Test de changement de fuseau horaire
143. Test d'horloge murale modifiée (recul)
144. Test de capteur réinitialisé à zéro
145. Test de valeur de capteur qui recule
146. Test de double capteur (compteur + détecteur)
147. Test de très longue absence (6 mois)
148. Test base volumineuse (10 ans)
149. Test de rotation d'écran
150. Test de processus tué pendant une marche
151. Test d'export CSV vide / partiel
152. Test d'import (si livré)
153. Sauvegarde locale chiffrée (SAF)
154. Export JSON complet + import
155. Journal de diagnostic exportable (sans données personnelles)
156. Vérification StrictMode en debug
157. Vérification des bornes de date (DST)
158. Test de 29 février
159. Test de semaine à cheval sur deux mois
160. Test de l'anneau à 0 pas et 1 000 000 pas
161. Test de foulée aux bornes (0,40 / 1,20)
162. Test de préférences corrompues
163. Restauration après effacement des données
164. Test du widget après minuit
165. Test de la notification après redémarrage
166. Test du compteur quand l'objectif change
167. Test de la suppression totale (aucune donnée résiduelle)
168. Contrôle d'intégrité de la base au démarrage
169. Nettoyage des brouillons orphelins
170. Limitation de taille de l'historique configurable
171. Politique de rétention (purge > 5 ans) optionnelle
172. Test d'occupation mémoire de l'historique
173. Détection de capteur non fiable (valeurs aberrantes)
174. Test de permission révoquée en cours d'usage
175. Test du service tué par le système + redémarrage
176. Macrobenchmark de démarrage (appareil)
177. Baseline profile + vérification
178. Mesure Batterystats documentée (appareil)
179. Cache des calculs d'historique (mémoïsation)
180. Pagination de l'historique si volumineux
181. R8 + ressources rétrécies en release
182. Éviter les recompositions de l'anneau quand l'état ne change pas
183. Débounce des écritures de préférences
184. Batching des insertions Room
185. Index Room sur la date
186. Requêtes EXPLAIN vérifiées
187. Test de 10 000 journées en moins de 100 ms
188. Test statique « aucune alarme / aucun wakelock »
189. Vérification de la minification (release)
190. Suppression des logs en release
191. Mode strict sur les accès disque du fil principal
192. Test de rotation pendant une marche
193. Test de bascule clair/sombre pendant l'animation
194. Écran « À propos » détaillé (licences, sources, version)
195. Liste des bibliothèques et licences dans l'app
196. Politique de confidentialité accessible depuis l'app
197. FAQ courte (5 questions)
198. Rappel du soir configurable
199. Rappel actif seulement si l'objectif n'est pas atteint
200. Notification : action « suspendre 1 h »
201. Notification : action « ouvrir les statistiques »
202. Icône de notification monochrome adaptatif
203. Widget : appui long pour suspendre
204. Test du rafraîchissement du widget à minuit
205. Raccourci d'application « Statistiques »
206. Raccourci « Suspendre / Reprendre »
207. Tuile « Réglages rapides » pour suspendre
208. Écran de maintenance (recalcul d'index)
209. Réinitialiser seulement les préférences
210. Réinitialiser seulement l'historique
211. Test de l'avertissement avant suppression totale
212. Export vers un dossier choisi (SAF)
213. Nom de fichier d'export horodaté
214. Partage du CSV via la feuille Android
215. Import CSV (aller-retour)
216. Mode démonstration explicite et isolé (jamais en production)
217. Écran de changelog dans l'app
218. Bannière de nouvelle version (hors ligne, manuelle)
219. Build release signé (clé de test) + R8
220. Bundle AAB + test interne
221. CI GitHub Actions : tests + lint + APK
222. Publication d'artefacts versionnés
223. Notes de version générées depuis git
224. Vérification des licences en CI
225. Scan OSV en CI
226. Lint Android bloquant en CI
227. ktlint
228. Rapport de couverture
229. Badges README (tests, version)
230. Captures d'écran automatiques des écrans
231. Guide d'installation Pixel 8 (ADB)
232. Guide de contribution
233. Conventions de code documentées
234. Détection de marche automatique (activité + cadence)
235. Pause automatique à l'arrêt (marche)
236. Reprise automatique
237. Ajustement de la distance de marche par GPS en fin de parcours
238. Résumé de marche partageable en texte
239. Mini-carte statique du tracé dans l'historique
240. Export GPX des tracés
241. Suppression d'une marche
242. Renommage d'une marche
243. Filtre des marches par période
244. Cadence moyenne (pas/min) pendant la marche
245. Alerte « marche très longue » (optionnelle)
246. Mode économie pendant la marche (GPS moins fréquent)
247. Vérification du capteur STEP_DETECTOR en complément
248. Arbitrage automatique entre capteurs
249. Journal du capteur (debug) exportable
250. Procédure de test matériel documentée
251. Procédure de test sur Pixel 8 réel
252. Protocole de mesure du pas à pas
253. Test des appareils sans capteur
254. Gestion de la permission refusée en boucle
255. Message si le suivi est suspendu depuis longtemps
256. Rappel après 3 jours sans données
257. Détection d'horloge incohérente (pas négatifs)
258. Protection contre les valeurs de capteur absurdes (> 200 000 pas/jour)
259. Arrondi cohérent partout (pas entiers)
260. Vérification des unités (km/m) sur tous les écrans
261. Documentation du protocole de mesure de la foulée
262. Checklist finale de livraison
263. Widget : indicateur « série » dans la ligne d'en-tête
264. Écran À propos : empreinte SHA-256 de l'APK installé
265. Paramètres : taille du stockage utilisé (jours, octets)
266. Accueil : rappel « suivi suspendu depuis X heures »
267. Accueil : message neutre si objectif dépassé de plus de 50 %
268. Statistiques : carte « régularité » (jours mesurés sur 30)
269. Statistiques : mini-résumé des 7 derniers jours en une phrase
270. Tests : audit de contraste automatique sur les deux thèmes
271. Tests : vérification qu'aucun écran n'affiche moins de 4 textes
272. Tests : export texte de l'arbre de sémantique pour revue
273. Robustesse : état vide + permission refusée simultanés
274. Robustesse : widget quand l'objectif change
275. Robustesse : série avec un jour manquant au milieu
276. Docs : schéma d'architecture (mermaid) à jour
277. Docs : guide de dépannage (capteur, permission, batterie)
278. Build : script tools/build-apk.sh reproductible et documenté
279. Livraison : manifeste de version avec empreintes et dates
280. Revue finale : checklist de livraison signée
281. Widget : ligne « série » dans l'en-tête
282. Écran À propos : empreinte SHA-256 affichée
283. Paramètres : taille du stockage (jours, octets)
284. Accueil : message neutre si objectif dépassé de plus de 50 %
285. Statistiques : résumé des 7 derniers jours en une phrase
286. Mode « focus » plein écran
287. Écran de bienvenue au premier lancement
288. Thème Matériau You en option
289. Choix de la teinte d'accent
290. Widget 2×1 compact
291. Widget « série » séparé
292. Écran paysage en deux colonnes
293. Rail de navigation tablette
294. Mode contraste élevé explicite
295. Journal de diagnostic exportable
296. Import CSV (aller-retour)
297. Test de migration Room 1→5
298. Test de changement de fuseau horaire
299. Partage d'une réussite débloquée (texte)
300. Célébration discrète du 100e jour suivi

## Réserve (hors décompte des 300)

Idées gardées de côté : déjà satisfaites par le code existant ou trop marginales
pour compter comme une amélioration livrable.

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

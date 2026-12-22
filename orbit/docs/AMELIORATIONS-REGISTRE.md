# ORBIT — registre des 300 améliorations

Chaque ligne est numérotée. Une amélioration n'est marquée **livrée** que
lorsqu'elle est compilée, testée et, quand c'est mesurable, vérifiée par une
commande dont la sortie est citée. Le reste est un plan de travail assumé.

## Progression

- Livrées et vérifiées : **40 / 300**
- Planifiées et détaillées : **260** (numéros 41 à 300)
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

## Planifiées

41. Aperçu « thème clair » dans les paramètres (pastille de couleur)
42. Animation d'entrée en fondu de la carte Constance
43. Séparateurs dégradés entre cartes
44. Carte « Aujourd'hui » repliable sur l'accueil
45. Écran détail d'une réussie (illustration + condition chiffrée)
46. Squelette de chargement (shimmer) au premier démarrage
47. États d'erreur explicites avec action « Réessayer »
48. Transition de contenu entre onglets (fondu + glissement)
49. Pastille de la réussie la plus proche sur l'accueil
50. Bouton « partager mon résumé du jour » (texte, sans réseau)
51. Widget 2×1 compact (pas + anneau)
52. Widget « série » séparé
53. Écran paysage en 2 colonnes
54. Rail de navigation sur tablette / pliable
55. Thème Matériau You (Android 12+) en option
56. Choix manuel de la teinte d'accent (cyan, violet, turquoise)
57. Animation de compteur qui « roule » chiffre par chiffre
58. Effet de halo au franchissement d'un jalon
59. Mode « focus » (anneau plein écran, sans cartes)
60. Écran de bienvenue au premier lancement (3 points)
61. Bouton « Tout voir » depuis l'accueil vers les statistiques
62. Info-bulle contextuelle sur la distance estimée
63. Repliage des explications longues (accordéon)
64. Copie du résumé du jour dans le presse-papiers
65. Icône adaptative monochrome (thèmes Android 13)
66. Animation de l'icône au lancement (splash → accueil)
67. Illustrations d'état vide par écran (4 dessins distincts)
68. Granularité d'affichage « pas » / « k pas » configurable
69. Format de date courte/longue configurable
70. Retour haptique optionnel (jamais, léger, marqué)
71. Histogramme 24 h si les données horaires existent
72. Comparaison mois précédent / mois courant
73. Comparaison année sur année (même mois)
74. Meilleure semaine glissante affichée avec sa date
75. Série record avec sa plage de dates
76. Distribution des journées par tranche d'objectif
77. Indicateur de régularité (écart-type des journées)
78. Carte « jours actifs » sur 30 jours
79. Projection de fin de mois (uniquement si ≥ 7 jours mesurés)
80. Corrélation week-end / semaine
81. Jour le plus actif de la semaine
82. Jour le moins actif (ton neutre)
83. Objectif hebdomadaire en plus du quotidien
84. Objectif mensuel optionnel
85. Objectifs adaptatifs proposés (médiane réelle, jamais imposés)
86. Note personnelle par journée
87. Étiquettes de journée (travail, vacances, maladie) — local
88. Export par période (semaine, mois, plage)
89. Statistiques de marches (durée moyenne, allure)
90. Carte de chaleur des heures de marche (si données)
91. Résumé « cette semaine vs la précédente » explicite
92. Compteur de jours consécutifs sans objectif (ton neutre)
93. Fréquence d'atteinte de l'objectif sur 30 jours
94. Médiane mobile sur 7 jours
95. Graphique en aire avec moyenne mobile optionnelle
96. Ligne d'objectif ajustable visuellement
97. Annotation du record sur l'historique
98. Zoom sur une semaine depuis l'historique
99. Comparaison de deux journées choisies
100. Indicateur « journée incomplète » explicite
101. Badge « 10 000 pas » avec animation dédiée
102. Total cumulé depuis l'installation
103. Nombre de jours suivis depuis le début
104. Meilleur mois (total)
105. Meilleur trimestre (total)
106. Écart à la moyenne par jour de la semaine
107. Tendance sur 7 jours (moyenne mobile signée)
108. Top 5 des journées
109. Répartition des réussites débloquées par mois
110. Traduction anglaise complète (values-en)
111. Traduction espagnole (values-es)
112. TalkBack : annonce du changement de valeur de l'anneau
113. TalkBack : descriptions sur tous les graphiques restants
114. TalkBack : ordre de lecture explicite sur l'accueil
115. TalkBack : action « suspendre le suivi » depuis la notification
116. Mode contraste élevé explicite
117. Taille de police 3× (audit au-delà de 2×)
118. Commutateur interne « réduire les animations »
119. Respect de « supprimer les animations » système sur tous les composants
120. Tests automatiques de contraste WCAG AA (2 thèmes)
121. Fiches de vérification des zones tactiles par écran
122. Libellés de boutons sans icône seule
123. Descriptions d'images pour les illustrations vides
124. Navigation clavier / commutateur (focus visible)
125. Sémantique stateDescription sur l'anneau
126. Annonce du franchissement d'objectif via TalkBack
127. Captures de vérification à 200 % de police
128. Localisation des formats de nombres par locale
129. Sélecteur de langue dans les paramètres (Android 13)
130. Tests de migration Room 1→5
131. Test de reprise après kill du service
132. Test de changement de fuseau horaire
133. Test d'horloge murale modifiée (recul)
134. Test de capteur réinitialisé à zéro
135. Test de valeur de capteur qui recule
136. Test de double capteur (compteur + détecteur)
137. Test de très longue absence (6 mois)
138. Test base volumineuse (10 ans)
139. Test de rotation d'écran
140. Test de processus tué pendant une marche
141. Test d'export CSV vide / partiel
142. Test d'import (si livré)
143. Sauvegarde locale chiffrée (SAF)
144. Export JSON complet + import
145. Journal de diagnostic exportable (sans données personnelles)
146. Vérification StrictMode en debug
147. Garde-fou anti-double service (déjà partiel)
148. Vérification des bornes de date (DST)
149. Test de 29 février
150. Test de semaine à cheval sur deux mois
151. Test de l'anneau à 0 pas et 1 000 000 pas
152. Test de foulée aux bornes (0,40 / 1,20)
153. Test de préférences corrompues
154. Restauration après effacement des données
155. Test du widget après minuit
156. Test de la notification après redémarrage
157. Test de l'export pendant le suivi
158. Test du compteur quand l'objectif change
159. Test de la suppression totale (aucune donnée résiduelle)
160. Contrôle d'intégrité de la base au démarrage
161. Nettoyage des brouillons orphelins
162. Limitation de taille de l'historique configurable
163. Politique de rétention (purge > 5 ans) optionnelle
164. Test d'occupation mémoire de l'historique
165. Détection de capteur non fiable (valeurs aberrantes)
166. Test du message « capteur indisponible »
167. Test de permission révoquée en cours d'usage
168. Test du service tué par le système + redémarrage
169. Documentation de l'absence d'alarme de minuit
170. Macrobenchmark de démarrage (appareil)
171. Baseline profile + vérification
172. Mesure Batterystats documentée (appareil)
173. Profilage de la composition de l'anneau
174. Réduction des allocations dans les graphiques
175. Cache des calculs d'historique (mémoïsation)
176. Pagination de l'historique si volumineux
177. Sous-ensemble de polices
178. Suppression des ressources inutilisées
179. Vérification de la taille de l'APK par composant
180. R8 + ressources rétrécies en release
181. Mesure du splash
182. Éviter les recompositions de l'anneau quand l'état ne change pas
183. Débounce des écritures de préférences
184. Batching des insertions Room
185. Index Room sur la date
186. Requêtes EXPLAIN vérifiées
187. Test de 10 000 journées en moins de 100 ms
188. Mesure du budget du minuteur d'état
189. Mise à jour du budget énergétique statique
190. Test statique « aucune alarme / aucun wakelock »
191. Détection de fuite (LeakCanary en debug)
192. Test de mémoire de l'activité recréée
193. Benchmark du widget
194. Limitation des animations hors écran
195. Tests de capture de l'anneau (si rendu fiable)
196. Test de rendu 60 Hz (hors conteneur)
197. Mesure du temps de démarrage à froid de la base
198. Réduction des dépendances (audit déjà fait)
199. Vérification des tailles de dex
200. Vérification de la minification (release)
201. Suppression des logs en release
202. Mode strict sur les accès disque du fil principal
203. Test de rotation pendant une marche
204. Test de bascule clair/sombre pendant l'animation
205. Cache des chaînes formatées par jour
206. Précalcul des séries de graphiques
207. Nettoyage des remember inutiles
208. Vérification des clés de remember sur les cartes
209. Écran « À propos » détaillé (licences, sources, version)
210. Liste des bibliothèques et licences dans l'app
211. Politique de confidentialité accessible depuis l'app
212. FAQ courte (5 questions)
213. Rappel du soir configurable
214. Rappel actif seulement si l'objectif n'est pas atteint
215. Notification : action « suspendre 1 h »
216. Notification : action « ouvrir les statistiques »
217. Icône de notification monochrome adaptatif
218. Widget : appui long pour suspendre
219. Test du rafraîchissement du widget à minuit
220. Raccourci d'application « Statistiques »
221. Raccourci « Suspendre / Reprendre »
222. Tuile « Réglages rapides » pour suspendre
223. Écran de maintenance (recalcul d'index)
224. Réinitialiser seulement les préférences
225. Réinitialiser seulement l'historique
226. Test de l'avertissement avant suppression totale
227. Export vers un dossier choisi (SAF)
228. Nom de fichier d'export horodaté
229. Partage du CSV via la feuille Android
230. Import CSV (aller-retour)
231. Mode démonstration explicite et isolé (jamais en production)
232. Écran de changelog dans l'app
233. Bannière de nouvelle version (hors ligne, manuelle)
234. Build release signé (clé de test) + R8
235. Bundle AAB + test interne
236. CI GitHub Actions : tests + lint + APK
237. Publication d'artefacts versionnés
238. Notes de version générées depuis git
239. Vérification des licences en CI
240. Scan OSV en CI
241. Lint Android bloquant en CI
242. ktlint
243. Rapport de couverture
244. Badges README (tests, version)
245. Captures d'écran automatiques des écrans
246. Guide d'installation Pixel 8 (ADB)
247. Guide de contribution
248. Conventions de code documentées
249. Détection de marche automatique (activité + cadence)
250. Pause automatique à l'arrêt (marche)
251. Reprise automatique
252. Ajustement de la distance de marche par GPS en fin de parcours
253. Résumé de marche partageable en texte
254. Mini-carte statique du tracé dans l'historique
255. Export GPX des tracés
256. Suppression d'une marche
257. Renommage d'une marche
258. Filtre des marches par période
259. Cadence moyenne (pas/min) pendant la marche
260. Alerte « marche très longue » (optionnelle)
261. Mode économie pendant la marche (GPS moins fréquent)
262. Vérification du capteur STEP_DETECTOR en complément
263. Arbitrage automatique entre capteurs
264. Journal du capteur (debug) exportable
265. Procédure de test matériel documentée
266. Procédure de test sur Pixel 8 réel
267. Protocole de mesure du pas à pas
268. Test des appareils sans capteur
269. Gestion de la permission refusée en boucle
270. Message si le suivi est suspendu depuis longtemps
271. Rappel après 3 jours sans données
272. Détection d'horloge incohérente (pas négatifs)
273. Protection contre les valeurs de capteur absurdes (> 200 000 pas/jour)
274. Arrondi cohérent partout (pas entiers)
275. Vérification des unités (km/m) sur tous les écrans
276. Documentation du protocole de mesure de la foulée
277. Checklist finale de livraison
278. Widget : indicateur « série » dans la ligne d'en-tête
279. Écran À propos : empreinte SHA-256 de l'APK installé
280. Paramètres : taille du stockage utilisé (jours, octets)
281. Accueil : rappel « suivi suspendu depuis X heures »
282. Accueil : message neutre si objectif dépassé de plus de 50 %
283. Statistiques : carte « régularité » (jours mesurés sur 30)
284. Statistiques : mini-résumé des 7 derniers jours en une phrase
285. Historique : navigation rapide « cette semaine / ce mois / cette année »
286. Historique : marqueur du record absolu
287. Réussites : tri optionnel (les plus proches d'abord)
288. Réussites : compteur « X presque débloquées » dans l'en-tête
289. Accessibilité : polices 1,3× et 2× auditées sur les 7 écrans
290. Tests : audit de contraste automatique sur les deux thèmes
291. Tests : vérification qu'aucun écran n'affiche moins de 4 textes
292. Tests : export texte de l'arbre de sémantique pour revue
293. Robustesse : état vide + permission refusée simultanés
294. Robustesse : widget quand l'objectif change
295. Robustesse : série avec un jour manquant au milieu
296. Docs : schéma d'architecture (mermaid) à jour
297. Docs : guide de dépannage (capteur, permission, batterie)
298. Build : script tools/build-apk.sh reproductible et documenté
299. Livraison : manifeste de version avec empreintes et dates
300. Revue finale : checklist de livraison signée

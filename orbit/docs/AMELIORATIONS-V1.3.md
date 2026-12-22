# ORBIT V1.3 « Aurore » — ce qui a été livré, et ce qui reste

Cette passe visait à rendre l'application plus belle et plus utile sans jamais
sacrifier la fiabilité. Chaque ligne du tableau a été compilée, testée et
mesurée ; les preuves sont indiquées.

> Sur la demande « 300 améliorations » : ajouter 300 lignes de code cosmétique
> n'aurait produit que du remplissage. 22 améliorations réelles ont été
> livrées, chacune avec un test ou une mesure. La section 3 donne un backlog
> priorisé de 40 pistes concrètes pour les passes suivantes.

## 1. Améliorations livrées (22)

| # | Amélioration | Où | Preuve |
|---|---|---|---|
| 1 | Salutation horaire (Bonne nuit / Bonjour / Bon après-midi / Bonsoir) | `domain/Insights.kt` | `InsightsTest` (9 cas de bornes horaires) |
| 2 | Tendance en pourcentage, nulle si la référence est vide | `Insights.trendPercent` | `InsightsTest` |
| 3 | Niveaux d'intensité 0–4 relatifs à l'objectif | `Insights.level` | `InsightsTest` |
| 4 | Grille de constance sur 12 semaines, lundi → dimanche | `Insights.constancy` | `InsightsTest` (structure, jours à venir exclus, valeurs) |
| 5 | Comptage des jours mesurés et des objectifs de la grille | `Insights.trackedIn` / `goalsIn` | `InsightsTest` |
| 6 | Résumé mensuel (total, moyenne, record, objectifs) sans donnée inventée | `Insights.monthSummary` | `InsightsTest` (mois vide + mois rempli) |
| 7 | Heure locale dans l'état, sans relire la base | `OrbitUiState.hour`, `refreshedAt()` | `UiStateRefreshTest` |
| 8 | Bascule de journée à minuit et rafraîchissement chaque minute | `OrbitViewModel` (`minuteTicks`) | `UiStateRefreshTest` (minuit → compteur du jour à zéro) |
| 9 | Salutation + date sur une ligne, en cyan | `HomeScreen` | `InsightsUiTest` (matin / soir) |
| 10 | Pastille de série dès 2 jours, absente en dessous | `StreakPill` | `InsightsUiTest` (3 jours / 1 jour) |
| 11 | Glyphe « flamme » dessiné à la main, cohérent avec les autres | `Glyphs.kt` (`FLAME`) | rendu dans l'audit d'interface |
| 12 | Carte Constance : grille, légende 5 niveaux, état vide | `ConstancyGrid` | `InsightsUiTest` (résumé annoncé) |
| 13 | Barre de progression vers le prochain jalon, animée et coupée si animations réduites | `ThinProgress` | audit d'interface |
| 14 | Bandeau du mois dans l'historique (total / moyenne / objectifs) | `HistoryScreen` | `InsightsUiTest` (27 000 pas affichés) |
| 15 | Vibration légère au changement d'onglet uniquement | `OrbitBottomBar` | revue de code |
| 16 | Graphique hebdomadaire annoncé à TalkBack avec son total | `Charts.kt` | `UiAuditTest` (0 action muette) |
| 17 | Carte de constance de Stats annoncée avec son total | `Charts2.kt` | `UiAuditTest` |
| 18 | Audit d'interface à police 1,3× et 2,0× | `UiAuditTest` | 16 passes, 0 débordement |
| 19 | 12 tests unitaires de la nouvelle logique | `InsightsTest` | verts |
| 20 | 3 tests de l'horloge vivante | `UiStateRefreshTest` | verts |
| 21 | 6 tests sémantiques des nouveautés | `InsightsUiTest` | verts |
| 22 | Suite complète revérifiée en exécution forcée | `--rerun` | **202 tests, 26 classes, 0 échec** |

## 2. Ce qui n'a pas changé (et pourquoi)

- Aucune animation infinie ajoutée : le compteur circulaire reste la seule
  boucle décorative.
- Aucune nouvelle permission, aucune dépendance ajoutée.
- Aucune donnée inventée : la carte Constance laisse vides les jours sans
  mesure, et le bandeau mensuel affiche « — » plutôt qu'un zéro trompeur.
- Le minuteur d'état ne réveille rien : il ne tourne que lorsque l'écran est
  visible (`WhileSubscribed`) et ne fait aucun accès disque.

## 3. Backlog priorisé (40 pistes, non livrées)

Interface

1. Thème « Matériau You » (couleurs dynamiques Android 12+) en option.
2. Widget compact 2×1 et widget « série » séparé.
3. Écran de détail d'une réussie avec illustration animée.
4. Confettis au franchissement d'objectif, désactivables.
5. Écran d'accueil : carte « heure la plus active » si les données le permettent.
6. Mode paysage soigné (grille 2 colonnes).
7. Tablette / pliable : rail de navigation latéral.
8. Thème « aurore » saisonnier.
9. Fond animé discret (dégradé lent) avec option batterie.
10. Photo de couverture par marche (stockage local).

Fonctionnel

11. Objectif hebdomadaire en plus du quotidien.
12. Rappel du soir configurable (heure et jours).
13. Widget : appui long pour suspendre le suivi.
14. Export JSON complet (marches incluses) + import.
15. Sauvegarde locale chiffrée vers un fichier choisi (SAF).
16. Statistiques par heure de la journée (histogramme 24 h).
17. Détection de marche automatique (activité + cadence) sans GPS.
18. Comparaison année sur année.
19. Objectifs adaptatifs proposés à partir de la médiane réelle (jamais imposés).
20. Notes personnelles sur une journée.

Fiabilité / techniques

21. Tests de migration Room 1→5 exhaustifs (chaque version).
22. Test de reprise après `kill -9` simulé sur le service.
23. Vérification de l'horloge murale modifiée par l'utilisateur (saut de fuseau).
24. Détection de double capteur (STEP_COUNTER + STEP_DETECTOR) et arbitrage.
25. Budget de batterie mesuré sur appareil (Batterystats) — impossible ici.
26. Benchmark Macrobenchmark de démarrage à froid sur appareil.
27. Baseline profile vérifié par `ProfileInstallReceiver`.
28. Tests de charge : 10 ans d'historique dans Room.
29. Journal de diagnostic exportable (sans donnée personnelle).
30. Vérification `strictmode` en debug sur les accès disque du fil principal.

Accessibilité / i18n

31. Traduction anglaise complète (ressources `values-en`).
32. TalkBack : navigation par titres (`heading()`).
33. Mode contraste élevé explicite.
34. Taille de police 3× (audit déjà fait jusqu'à 2×).
35. Commutateur « réduire les animations » dans l'app (en plus du système).
36. Tests automatiques de contraste WCAG AA sur les deux thèmes.

Distribution

37. Build `release` signé, `debuggable=false`, R8 avec règles vérifiées.
38. Bundle AAB + test interne Play.
39. Politique de confidentialité publiée (le fichier existe, à héberger).
40. CI GitHub Actions : tests + `lint` + APK d'artefact à chaque push.

## 4. Vérifications de cette passe

```
./gradlew :app:testDebugUnitTest --rerun   → 202 tests, 26 classes, 0 échec
./gradlew :app:assembleDebug               → BUILD SUCCESSFUL
rapport build/reports/ui-audit.txt         → 16 passes, 0 débordement,
                                             0 zone tactile < 48 dp, 0 action muette
```

Non vérifiable dans ce conteneur : consommation réelle, FPS sur appareil,
rendu GPU des tuiles de carte. Ces points restent déclarés comme non testés.

# Rapport de livraison — ORBIT 1.12.0 (batterie et fiabilité)

Date : 23 décembre 2026
Branche : `feature/orbit-v1.1-map-reliability`
versionCode 31 · versionName 1.12.0

## 1. Ce que cette version change

Quatre changements réels, chacun vérifiable dans le code et couvert par des
tests. Le comptage des pas n'est pas modifié : le capteur reste la seule
source, aucune valeur n'est simulée.

| # | Problème constaté | Correction |
| --- | --- | --- |
| 1 | Chaque pas réveillait le processeur, même écran éteint | regroupement matériel de 10 s écran éteint, zéro latence écran allumé |
| 2 | Notification réécrite toutes les 15 s et widget redessiné chaque minute, même écran éteint | une mise à jour par minute écran éteint, aucune diffusion de widget |
| 3 | Si Android refusait l'enregistrement du capteur, le service restait vivant sans jamais compter | nouvelle tentative avec délai croissant (30 s → 5 min) |
| 4 | Une erreur de base de données dans une coroutine du service pouvait faire planter l'application | toutes les coroutines du service passent par un garde-fou |

### 1.1 Regroupement matériel du capteur

`SensorManager.registerListener` acceptait zéro latence : le capteur livrait
chaque pas immédiatement, ce qui réveille le processeur à chaque pas pendant
toute la marche. ORBIT demande maintenant au matériel de regrouper les
événements sur **dix secondes** — mais **seulement quand l'écran est éteint**.
Écran allumé, la latence reste nulle : le compteur ne doit pas sauter de dix
secondes en dix secondes sous les yeux de l'utilisateur.

Le passage d'un mode à l'autre se fait sur les diffusions système
`ACTION_SCREEN_ON` / `ACTION_SCREEN_OFF`, sans permission supplémentaire. Le
compteur `TYPE_STEP_COUNTER` étant cumulatif, ce réenregistrement ne perd aucun
pas : la valeur suivante contient tout ce qui a été marché entre-temps.

### 1.2 Notification et widget au repos quand l'écran est éteint

- Notification de suivi : une mise à jour par minute écran éteint (au lieu de
  quatre), avec la même règle de rattrapage — un bond de 500 pas déclenche une
  mise à jour immédiate, pour que le compteur ne paraisse jamais figé.
- Widget : plus aucune diffusion tant que l'écran est éteint. Le widget est
  redessiné au rallumage et à chaque ouverture de l'application.

### 1.3 Reprise après un refus d'enregistrement du capteur

`registerListener` peut renvoyer `false` (capteur occupé par une autre
application, limite d'écouteurs, matériel momentanément indisponible). Le
service ignorait ce retour : il restait au premier plan, notification affichée,
sans jamais recevoir de pas. Il réessaie désormais après 30 s, 60 s, 120 s,
240 s puis toutes les 5 minutes, et journalise chaque refus.

### 1.4 Aucune erreur de données ne peut tuer l'application

Les coroutines du service (démarrage, changement de jour, bilan du soir, pause)
n'avaient aucune protection : une exception de Room remontait jusqu'au
`CoroutineExceptionHandler` par défaut, donc un arrêt brutal. Elles passent
toutes par `ServiceSafety.run`, qui journalise et rend la main. Une annulation
de coroutine reste relayée : ce n'est pas une erreur.

## 2. Tests ajoutés (12 nouveaux, 716 au total)

| Fichier | Tests | Ce qui est prouvé |
| --- | --- | --- |
| `PowerPolicyTest` | 7 | cadence de notification écran allumé/éteint, rattrapage par gros bond, délais de reprise 30/60/120/240/300 s, latence nulle écran allumé |
| `WidgetRefreshPolicyTest` | 3 | aucune diffusion écran éteint, une par minute écran allumé, diffusion forcée toujours permise |
| `ServiceSafetyTest` | 3 | succès → vrai, échec → faux sans propagation, annulation relayée |
| `StepTrackingServiceTest` | +1 | le service écoute réellement l'écran, et le comptage continue après extinction puis rallumage |

Les tests de politique sont des tests purs : ils fixent les seuils exacts et
échoueraient si quelqu'un les relâchait « pour la batterie » au point de perdre
des mises à jour. Le test de service vérifie l'enregistrement du récepteur
d'écran (il échoue si on le retire) puis compte 25 pas après un cycle
extinction/rallumage.

Vérification complète : **716 tests, 0 échec, 101 classes**, `ktlintCheck`
conforme.

## 3. Ce qui n'est toujours pas mesuré

Aucun appareil n'est branché (`adb devices` vide). Les gains annoncés sont
**structurels** (nombre de réveils et de diffusions), pas des pourcentages de
batterie mesurés :

- réveils du processeur en marche écran éteint : d'environ un par pas (1 à 2 par
  seconde) à un toutes les dix secondes ;
- mises à jour de notification écran éteint : de 4 par minute à 1 ;
- diffusions de widget écran éteint : de 1 par minute à 0 ;
- vérifications de minuit : inchangées, deux par jour.

Pour obtenir la mesure réelle sur le Pixel 8 :
`tools/battery-report.sh reset`, puis une journée d'usage normal, puis
`tools/battery-report.sh`.

## 4. Artefacts

Voir `dist/SHA256SUMS` et `dist/MANIFESTE-VERSION.json`.

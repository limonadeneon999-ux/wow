# ORBIT 1.11.3 — rapport de livraison

Date : 23 décembre 2026 · Version 1.11.3 (versionCode 26) · Branche
`feature/orbit-v1.1-map-reliability`

Cette version ne change pas le comportement de l'application : elle teste
enfin, pour de vrai, le seul endroit qui écrit des pas en production, et la
reprise après un redémarrage du téléphone. Aucun code applicatif n'a été
modifié ; seuls les numéros de version, le journal et la documentation
changent.

## 1. Pourquoi ces tests

`StepTrackingService` portait 188 lignes et **0 % de couverture** : c'était la
plus grosse zone non vérifiée du projet, et justement celle qui décide du
nombre de pas affiché. `BootReceiver`, qui relance le suivi après un
redémarrage, n'était pas testé non plus.

Ces deux classes sont maintenant exercées avec de vrais composants :

- un `SensorManager` Robolectric qui enregistre réellement les écouteurs ;
- de vrais `SensorEvent` du compteur et du détecteur ;
- la vraie base Room et le vrai DataStore de l'application ;
- de vraies diffusions `BOOT_COMPLETED` et `MY_PACKAGE_REPLACED`, reçues par
  le récepteur déclaré dans le manifeste.

Aucun faux dépôt, aucune doublure de code applicatif, aucun `mock`.

## 2. Ce que les tests prouvent

`StepTrackingServiceTest` (11 tests) :

| Scénario | Vérification |
|---|---|
| Démarrage | notification de suivi attachée au premier plan, capteur enregistré |
| Première lecture | sert de référence, 0 pas ; les valeurs croissantes ajoutent le delta |
| Valeur répétée | trois lectures identiques n'ajoutent aucun pas |
| Suivi en pause | aucune lecture enregistrée, capteur désenregistré |
| Détecteur de pas | cinq événements du détecteur n'ajoutent jamais de pas |
| Objectif atteint | une notification, une seule fois par jour (vérifié en la supprimant puis en marchant encore) |
| Arrêt | `ACTION_STOP` retire le premier plan et arrête le service |
| Pause depuis la notification | la préférence bascule et le capteur est coupé |
| Redémarrage du service | l'objectif modifié entre-temps est relu (visible dans le texte de la notification) |
| Refus de démarrage | sans permission ou sans capteur, aucun service n'est lancé |
| Arrêt statique | `stop()` n'envoie une commande que si le suivi tourne |

`BootReceiverTest` (6 tests) :

| Scénario | Vérification |
|---|---|
| `BOOT_COMPLETED` | le service de suivi est relancé |
| `MY_PACKAGE_REPLACED` | le service de suivi est relancé |
| Suivi suspendu | aucun service lancé |
| Permission refusée | aucun service lancé |
| Sans capteur de pas | aucun service lancé |
| Diffusion sans rapport | ignorée |

Les tests négatifs observent une fenêtre de 600 ms en vérifiant à chaque tour
qu'aucun service n'est lancé : ils ne se contentent pas d'une absence
instantanée.

## 3. Mesures

| Mesure | Avant 1.11.3 | Après 1.11.3 |
|---|---|---|
| Tests unitaires | 637 | **654**, 0 échec, 0 ignoré, 92 classes |
| Couverture `StepTrackingService` | 0 % (0/188 lignes) | **64 %** (120/188 lignes), 54 % branches |
| Couverture `BootReceiver` | 0 % | **80 %** (8/10 lignes) |
| Couverture globale | 77,7 % lignes | **79,5 % lignes**, 72,6 % instructions, 52,7 % branches |
| ktlint | 0 violation | 0 violation |
| Lint Android | 0 erreur, 146 avertissements | 0 erreur, 147 avertissements (constante `POST_NOTIFICATIONS` signalée comme `InlinedApi`, comme les quatre cas équivalents déjà présents et gardés par `sdkInt`) |

Commandes :

```bash
./gradlew :app:testDebugUnitTest --rerun :app:ktlintCheck :app:lintDebug
./gradlew :app:jacocoDebugCoverage
```

Les deux nouvelles suites ont été relancées **5 fois de suite** pour vérifier
qu'elles ne dépendent pas du hasard : 5 réussites, 0 échec. Les tests
attendent des signaux observables (capteur enregistré, notification mise à
jour) au lieu de dormir un temps fixe.

## 4. Deux pièges rencontrés, et ce qu'ils apprennent

1. **Les objectifs sont arrondis.** `setDailyGoal(10)` enregistre 500, car les
   préférences imposent un minimum de 500 pas (`MIN_GOAL`). Le test d'objectif
   utilise donc 500 et franchit 600 pas.
2. **Room refuse le fil principal.** Robolectric exécute les tests sur le fil
   principal : toutes les lectures et écritures passent par
   `runBlocking(Dispatchers.IO)`.

## 5. Ce que ces tests ne prouvent pas

- Rien sur le matériel : aucun capteur physique, aucun Pixel 8, aucun
  émulateur Android n'existe dans cet environnement. Robolectric simule le
  `SensorManager`, il ne mesure ni la consommation, ni la précision réelle.
- Rien sur la fluidité : aucun `gfxinfo`, aucun Macrobenchmark.
- Rien sur le comportement du système lorsqu'il tue le processus : la reprise
  est testée au niveau du service et du récepteur, pas au niveau du
  gestionnaire de processus d'Android.

Ces limites restent listées dans `docs/TEST-MATERIEL.md` et
`docs/CHECKLIST-LIVRAISON.md`.

## 6. Artefacts

| Fichier | Taille | SHA-256 |
|---|---|---|
| `ORBIT-Pedometer-debug.apk` | voir `dist/MANIFESTE-VERSION.json` | voir `dist/SHA256SUMS` |
| `ORBIT-Pedometer-release.apk` | idem | idem |
| `ORBIT-Pedometer-release.aab` | idem | idem |

Les empreintes ne sont volontairement pas recopiées ici : elles sont écrites
par `tools/build-apk.sh` et vérifiables avec `sha256sum -c dist/SHA256SUMS`.

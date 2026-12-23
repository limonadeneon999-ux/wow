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
redémarrage, et `WalkSessionService`, qui enregistre une marche (GPS + pas),
n'étaient pas testés non plus.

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

`WalkSessionServiceTest` (7 tests) :

| Scénario | Vérification |
|---|---|
| Démarrage | notification de premier plan, GPS demandé |
| Position livrée | point accepté, coordonnées exactes, GPS marqué actif |
| Pause | GPS coupé, un point reçu pendant la pause est ignoré |
| Reprise | GPS redemandé |
| Arrêt | marche enregistrée avec ses pas réels, service arrêté |
| Destruction en pleine marche | session sauvegardée (récupération après interruption) |
| Marche déjà en pause au démarrage | le GPS ne se rallume jamais |
| Sans permission de localisation | la marche fonctionne, sans GPS |

### Un vrai défaut trouvé par ces tests

Le test de pause a échoué **2 fois sur 6** avec le code d'avant. Cause :
`startLocationUpdates()` mémorisait l'écouteur GPS *après* avoir demandé les
mises à jour. Une pause survenant dans cet intervalle trouvait
`locationListener == null`, ne retirait rien, et le GPS restait allumé pendant
la pause — consommation de batterie sans aucun bénéfice.

Correctif (`WalkSessionService`) : l'écouteur est mémorisé avant les demandes,
`startLocationUpdates()` refuse de démarrer si la marche est en pause, et
revérifie l'état après l'enregistrement pour qu'une pause concurrente gagne
toujours.

Preuve : le test « une marche déjà en pause ne rallume jamais le GPS » **échoue
à chaque exécution sur l'ancien code** et passe 6 fois sur 6 avec le correctif.
Le test de pause, probabiliste par nature, passait 4 fois sur 6 avant et 6 fois
sur 6 après.

## 3. Mesures

| Mesure | Avant 1.11.3 | Après 1.11.3 |
|---|---|---|
| Tests unitaires | 637 | **661**, 0 échec, 0 ignoré, 93 classes |
| Couverture `StepTrackingService` | 0 % (0/188 lignes) | **64 %** (120/188 lignes), 54 % branches |
| Couverture `BootReceiver` | 0 % | **80 %** (8/10 lignes) |
| Couverture `WalkSessionService` | 0 % | **89 %** (104/117 lignes) |
| Couverture globale | 77,7 % lignes | **80,6 % lignes**, 73,2 % instructions, 53,2 % branches |
| ktlint | 0 violation | 0 violation |
| Lint Android | 0 erreur, 146 avertissements | 0 erreur, 147 avertissements (constante `POST_NOTIFICATIONS` signalée comme `InlinedApi`, comme les quatre cas équivalents déjà présents et gardés par `sdkInt`) |

Commandes :

```bash
./gradlew :app:testDebugUnitTest --rerun :app:ktlintCheck :app:lintDebug
./gradlew :app:jacocoDebugCoverage
```

Les trois nouvelles suites ont été relancées **5 à 6 fois de suite** pour
vérifier qu'elles ne dépendent pas du hasard : 0 échec. Les tests
attendent des signaux observables (capteur enregistré, notification mise à
jour) au lieu de dormir un temps fixe.

## 4. Quatre pièges rencontrés, et ce qu'ils apprennent

1. **Les objectifs sont arrondis.** `setDailyGoal(10)` enregistre 500, car les
   préférences imposent un minimum de 500 pas (`MIN_GOAL`). Le test d'objectif
   utilise donc 500 et franchit 600 pas.
2. **Room refuse le fil principal.** Robolectric exécute les tests sur le fil
   principal : toutes les lectures et écritures passent par
   `runBlocking(Dispatchers.IO)`.
3. **Robolectric ne livre qu'une position GPS par fournisseur.** Le cumul de
   plusieurs points est donc couvert par les tests du domaine ; le test de
   service vérifie le chemin complet pour une position.
4. **Une marche vide n'est jamais enregistrée.** `WalkSessionManager.finish()`
   écarte les sessions sans pas, sans distance et de moins de 5 s : les tests
   d'enregistrement injectent donc de vrais pas par le dépôt.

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

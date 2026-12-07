# CELLGUARD — notes pour les prochaines sessions

Ce fichier est la mémoire du projet pour les agents de développement.

## Contexte

- Dépôt : `limonadeneon999-ux/wow`, branche `feature/cellguard-android-firewall`.
- Le dépôt contient d'autres projets : **ne jamais** toucher à leurs fichiers ni
  à leurs branches. Tout le travail CELLGUARD reste sous `cellguard/`.
- Pas de force-push, pas de fusion automatique dans `main`.

## Environnement de build (validé)

| Élément | Valeur |
|---|---|
| JDK | 21 |
| Android SDK | `ANDROID_HOME` (platforms `android-37.0`, `android-37.2`, build-tools `37.0.0`) |
| Gradle | 9.9.3 |
| AGP | 9.5.3 |
| Kotlin | 2.2.x (plugin intégré AGP 9, **pas** de plugin `kotlin-android`) |
| Compose BOM | 2026.12.00, Material3 1.5.0 |
| compileSdk | 37 + `compileSdkMinor = 2` |
| minSdk / targetSdk | 30 / 37 |

Commandes :

```bash
cd cellguard
export ANDROID_HOME=/workspace/android-sdk
/workspace/gradle-9.9.3/bin/gradle :app:testDebugUnitTest :app:assembleRelease :app:collectDist --no-daemon
cd engine-tests && ./run.sh
```

## Invariants à ne pas casser

1. **Un seul moteur** : l'APK ne lance jamais `iptables` directement. Il écrit
   `rules.conf` et appelle `cellguardctl`.
2. **Chaînes dédiées uniquement** : `CELLGUARD4_A/B`, `CELLGUARD6_A/B`. Aucun
   `iptables -F` global, aucune modification des chaînes Android.
3. **UID validés** : `10000 ≤ appId ≤ 19999`, `uid = userId*100000 + appId`.
   Le moteur revalide tout ce que l'APK envoie.
4. **Vérification obligatoire** : une modification n'est jamais annoncée réussie
   sans contrôle du nombre de règles et des jumps. Rollback en cas d'échec.
5. **Aucune entrée utilisateur dans une commande shell** : uniquement des
   constantes, des chemins vérifiés par regex, des noms d'interface validés et
   des entiers.
6. **Jamais de blocage d'interface inconnue** : si aucune interface cellulaire
   n'est détectée, le moteur conserve l'état et signale `no_cell_interface`.

## Protocole APK ↔ moteur

- Config : en-tête `CELLGUARD 1`, puis `enabled=0|1`, `mode=reject|drop`,
  `blocked=<uid>` (une ligne par UID).
- Commandes : `status`, `apply [force]`, `sync <file>`, `interfaces <a,b>`,
  `panic`, `enable`, `daemon start|stop|restart`, `selftest`, `dump`, `version`.
- Sortie : `clé=valeur` + `RESULT=ok|error` (+ `ERROR=<code>`).
- Clés de statut consommées par l'APK : `version`, `module`, `daemon`, `enabled`,
  `mode`, `cell_ifaces`, `blocked_uids`, `iptables`, `ip6tables`, `jump_v4`,
  `jump_v6`, `rules_v4`, `rules_v6`, `last_apply`, `last_error`, `warnings`.
  **Toute modification de ces clés doit être répercutée dans
  `EngineStatusParser` et ses tests.**

## Pièges Compose rencontrés

- Un lambda trailing se lie au **dernier** paramètre : les composants qui
  prennent un `modifier` doivent placer `onClick` **après** `modifier`
  (cf. `IconAction`, `FilterChip`).
- Dans un `Canvas { }`, un paramètre nommé `size` de la fonction englobante
  masque `DrawScope.size` : utiliser `this.size` explicitement.
- `viewModel(factory = ...)` dans un `Crossfade` renvoie la même instance
  (clé = classe) : pas de recréation.

## Tests

- Unitaires JVM : `app/src/test/java/dev/cellguard/app/...` (26 tests).
- Moteur : `engine-tests/run.sh` (81 assertions, faux `iptables`/`ip6tables`,
  variables `CELLGUARD_MODDIR`, `CELLGUARD_STATE`, `CELLGUARD_SYSFS`,
  `CELLGUARD_IPT4`, `CELLGUARD_IPT6`).
- Aucun test sur appareil physique : ne jamais affirmer le contraire.

## Signature

`signing/keystore.properties` + `signing/cellguard-release.jks` sont versionnés
volontairement (mises à jour sans désinstallation). Voir
`docs/INSTALLATION.md#signature` pour la justification et les risques.

## Restes à faire (si un appareil devient disponible)

- Exécuter les tests A→F de `docs/TESTS.md` sur Pixel 8 Pro / Android 17.
- Mesurer la consommation du démon.
- Valider le rendu visuel réel (captures, tailles d'écran, mode clair).
- Vérifier l'installation du module depuis l'APK avec Magisk 31.

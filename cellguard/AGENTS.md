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
5. **Transaction** : `cellguardctl sync` applique un candidat (`rules.pending`)
   et ne promeut `rules.conf` qu'après vérification noyau. DataStore n'est écrit
   par l'app qu'après vérification (`EngineCoordinator.mutate`). Le démon ne lit
   jamais un candidat.
6. **Trois états** : `ACTIVE` / `PENDING` / `ERROR` calculés par
   `ProtectionEvaluator` depuis le statut vérifié. `PENDING` n'est jamais
   affiché comme actif.
7. **Aucune entrée utilisateur dans une commande shell** : uniquement des
   constantes, des chemins vérifiés par regex, des noms d'interface validés et
   des entiers.
8. **Jamais de blocage d'interface inconnue** : si aucune interface cellulaire
   n'est détectée, le moteur conserve l'état et signale `no_cell_interface`.

## Protocole APK ↔ moteur

- Config : en-tête `CELLGUARD 1`, puis `enabled=0|1`, `mode=reject|drop`,
  `blocked=<uid>` (une ligne par UID).
- Commandes : `status`, `apply [force]`, `sync <file>`, `interfaces <a,b>`,
  `panic`, `enable`, `daemon start|stop|restart`, `selftest`, `dump`, `version`.
- Sortie : `clé=valeur` + `RESULT=ok|error` (+ `ERROR=<code>`).
- Clés de statut consommées par l'APK : `proto`, `version`, `module`, `daemon`,
  `enabled`, `mode`, `cell_ifaces`, `blocked_uids`, `iptables`, `ip6tables`,
  `jump_v4`, `jump_v6`, `rules_v4`, `rules_v6`, `pending`, `last_apply`,
  `last_error`, `warnings`, `rules_dump_4`, `rules_dump_6`, `snapshot`,
  `interfaces_source`.
  **Toute modification de ces clés doit être répercutée dans
  `EngineStatusParser` et ses tests.** Depuis la 1.0.8, `snapshot` et
  `interfaces_source` sont **obligatoires** (`REQUIRED_KEYS`) et énumérés
  (`stable|racy`, `app|sysfs|invalid`) : un module qui ne les émet pas est refusé
  en `PROTOCOL_INCOMPLETE`.

## Pièges Compose rencontrés

- Un lambda trailing se lie au **dernier** paramètre : les composants qui
  prennent un `modifier` doivent placer `onClick` **après** `modifier`
  (cf. `IconAction`, `FilterChip`).
- Dans un `Canvas { }`, un paramètre nommé `size` de la fonction englobante
  masque `DrawScope.size` : utiliser `this.size` explicitement.
- `viewModel(factory = ...)` dans un `Crossfade` renvoie la même instance
  (clé = classe) : pas de recréation.

## Tests

- Unitaires JVM : `app/src/test/java/dev/cellguard/app/...` (202 tests).
- Moteur : `engine-tests/run.sh` (422 assertions, 74 sections, faux
  `iptables`/`ip6tables` avec injection de panne `FAKE_FAIL="N:CHAIN,A:CHAIN,I:OUTPUT"`,
  variables `CELLGUARD_MODDIR`, `CELLGUARD_STATE`, `CELLGUARD_SYSFS`,
  `CELLGUARD_IPT4`, `CELLGUARD_IPT6`).
- Aucun test sur appareil physique : ne jamais affirmer le contraire.

## 1.0.10 — Une preuve appartient à une configuration précise (2026-12-07)

Audit D39–D45. Chaque défaut a été reproduit (moteur 1.0.9 via `CELLGUARD_SRC`,
ou logique 1.0.9 remise en place) avant correction.

- **D39 (génération de configuration).** `cellguardctl status` émet
  `config_gen=<n>-<somme>` et `blocked_set=<uid,…>` ; `dump` prend son relevé
  sous le verrou (`snapshot=stable|racy`) et porte la **même** `config_gen` en
  tête de section `--- config ---`. `EngineCoordinator` n'adopte que si la
  génération et l'ensemble exact d'UID concordent ; sinon `ADOPTION_INCOMPLETE`.
  `PROTOCOL_VERSION` reste **2** : les clés ajoutées sont optionnelles, un
  moteur 1.0.9 reste lisible.
- **D40 (`NetworkEventPipeline`).** Un collecteur dédié invalide **chaque**
  événement ; un `StateFlow` + `conflate()` alimente la vérification. Ne jamais
  remettre `conflate()` en amont de l'invalidation.
- **D41 (verrou réentrant).** `lock_acquire`/`lock_release` comptent la
  profondeur (`LOCK_DEPTH`) : un `restart` tient le verrou du début à la fin,
  `stop` le prend aussi et ne supprime le PID file que s'il nomme encore le
  processus arrêté.
- **D42 (propriété du verrou du démon).** `.daemon.lock` n'est honoré que si le
  détenteur est encore un `cellguardd` (`/proc/<pid>/cmdline`) ; un PID réutilisé
  ne bloque plus le moteur.
- **D43 (`RootShell`).** Chaque commande exporte `CELLGUARD_EXEC=<jeton>` ;
  annulation/délai ⇒ `killMarkedProcesses()` tue l'arbre via `/proc/*/environ`
  et prouve `ALIVE=0`, sinon `descendantsGone=false` ⇒ `not_stopped`. Une sortie
  normale ne tue rien (le démon lancé volontairement survit).
- **D44/D45 (installeur, urgence, désinstallation).** `FAILED_STEP=`,
  rollback prouvé, moteur défaillant conservé ; `action.sh` relit les deux
  familles après nettoyage ; `uninstall.sh` ne supprime l'état que si le noyau
  est prouvé propre.

Artefacts : `dist-qa/cellguard-1.0.10-qa.apk` (clé QA, **pas** la production),
`dist-qa/cellguard-module-1.0.10.zip`. `dist/` reste strictement officiel.

Tests : **242 JVM**, **422 assertions moteur**. Détail : `docs/TESTS.md` §6.9.

## 1.0.9 — Une preuve incomplète n'est pas une preuve (2026-12-07)

- `cellguardctl status` termine chaque famille par `E|f|n` (nombre
  d'enregistrements émis) ; l'application compare ce marqueur, les compteurs et
  le listing (`RuleVerifier.counters()` → `COUNTER_MISMATCH`).
- Une ligne que le parseur ne comprend pas devient `?|…` dans `unparsedRules`
  au lieu d'être ignorée ; un enregistrement après le marqueur de sa famille est
  refusé (`RULES_UNREADABLE`).
- `last_apply` : entier > 0 ou chaîne vide ; toute autre valeur est invalide et
  ne produit pas d'horodatage.
- `ProtectionEvaluator` exige `daemonRunning` + `snapshot=stable` + `complete`
  + `config_error` vide + compteurs cohérents avant `ACTIVE`.
- `RootShell` : attente par sondage annulable, lecture par thread démon (un
  petit-fils qui garde le tube ne bloque plus), `destroy`/`destroyForcibly`
  bornés en `NonCancellable`, plafond de sortie.
- `cellguard-install.sh` : liste blanche des entrées de premier niveau, refus
  des liens, `cellguardctl version` avant bascule, retour arrière automatique,
  `APPLY=`/`APPLY_ERROR=` rapportés.
- Fixtures de test : `StatusFacts.kt` dérive compteurs et marqueurs du listing ;
  un test ne peut plus décrire une réponse que le moteur ne sait pas produire.

Tests : **229 JVM**, **339 assertions moteur**. Détail : `docs/TESTS.md` §6.8.

## 1.0.8 — Une preuve ne survit pas à un changement de réseau (2026-12-07)

Audit D26–D28. Chaque défaut a été **reproduit** : la logique 1.0.7 est
réintroduite dans une copie de travail, les nouveaux tests doivent échouer, puis
le correctif est restauré et la suite repasse au vert.

- **D26 (EngineCoordinator).** `onNetworkChanged()` incrémente
  `networkGeneration` et rétrograde `ACTIVE`/`OFF` en `CHECKING` immédiatement ;
  `publish(evaluation, generation)` refuse `ACTIVE`/`OFF` si un événement réseau
  est survenu entre la capture et la publication. Le chemin réseau est
  désormais `refresh()` : `CHECKING` → synchronisation → **nouveau statut** →
  réévaluation. `syncInterfaces()` public supprimé (un seul chemin, pas de
  synchronisation sans réévaluation). Reproduction : 4 échecs.
- **D27 (ProtectionEvaluator.offWithoutModule).** `OFF` sans module exige
  `RuleVerifier.checkEmpty()` sur les deux familles (backend, lisibilité, `U|`,
  jumps directs **et** indirects `F|`, chaînes). Reproduction : 7 échecs.
- **D28 (EngineStatusParser).** `snapshot` et `interfaces_source` ajoutés à
  `REQUIRED_KEYS`, valeurs énumérées, `racySnapshot = snapshot != "stable"`.
  Reproduction : 6 échecs.

État : 202 tests JVM verts, 274 assertions moteur vertes, `lintRelease` 0 erreur.

**Blocage de publication (important).** La clé de signature (identité
`6e69a381…fd92be`) n'existe pas dans l'environnement de développement et n'est
pas versionnée. `assembleRelease` compile mais produit un APK **non signé** ;
`tools/build-all.sh` refuse de continuer. **Aucune release 1.0.8 n'a été
publiée** et il ne faut pas en publier une signée avec une autre clé. Le code
est sur la branche, prêt à être signé là où la clé se trouve
(`docs/SECURITY.md` §9).

## 1.0.7 — No unproven state claim survives (2026-12-07)

Goal: every state the app shows must rest on a reply it can fully interpret, and
every failure of the observation layer must be visible instead of silent.

App:
- `NetworkMonitor.observe()` no longer swallows a refused `registerNetworkCallback`:
  `NetInfo.subscriptionFailed` is emitted, registration is retried every 5 s, and
  `EngineCoordinator.onNetworkChanged` forces `ERROR`/`NETWORK_MONITOR_FAILED`
  until it recovers, then `CHECKING` until a full verification. Banner on the
  dashboard, row in diagnostics, re-verification when monitoring returns.
- `NetworkBackend`/`NetworkEvents` seam so the subscription logic is unit tested.
- `syncInterfacesLocked` always reads the list back from the engine (`usable()`
  = complete + unambiguous + compatible + stable + module installed); the last
  pushed list is informational only. The status returned by `setInterfaces` is
  verified. `EngineApi`/`RulesStore`/`JournalSink` interfaces for tests.
- `ProtectionEvaluator`: `interfaces_source=invalid` ⇒ `INTERFACE_SOURCE_INVALID`;
  module absent no longer proves `OFF` (`offWithoutModule` requires two readable
  families and zero CELLGUARD rules/chains/jumps); `invalidKeys` ⇒
  `PROTOCOL_VALUE_INVALID` checked before `complete`.
- `EngineStatusParser`: flags/counts must be exact (`0`/`1`, non-negative int);
  any repeated key is ambiguous; `result()` rejects repeated/missing/contradicted
  verdicts. `EngineRepository` rejects truncated `RootShell` replies, including
  `installOutcome` (truncated/timeout/non-zero ⇒ failure).
- Tests: 174 JVM (was 132). Each of the seven defects was reproduced by
  re-introducing the 1.0.6 logic and observing the new test fail.
- Engine unchanged: 274/274 harness assertions, protocol 2, `cellguardctl`
  `VERSION=1.0.7`.

## Signature (depuis 1.0.1)

**Aucune clé privée n'est versionnée.** La clé 1.0.0 (`signing/cellguard-release.jks`,
mot de passe `cellguard`) a été publiée par erreur et est **compromise** : elle ne
doit jamais resservir. Voir `docs/SECURITY.md`.

Le build lit `CELLGUARD_KEYSTORE`, `CELLGUARD_KEYSTORE_PASSWORD`,
`CELLGUARD_KEY_ALIAS`, `CELLGUARD_KEY_PASSWORD` (ou `signing/keystore.properties`,
ignoré par Git). `tools/build-all.sh` refuse de produire une release sans clé et
vérifie l'empreinte du certificat avec `apksigner`.

Certificat 1.0.1 :
`6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be`.

## Restes à faire (si un appareil devient disponible)

- Exécuter les tests A→F de `docs/TESTS.md` sur Pixel 8 Pro / Android 17.
- Mesurer la consommation du démon.
- Valider le rendu visuel réel (captures, tailles d'écran, mode clair).
- Vérifier l'installation du module depuis l'APK avec Magisk 31.## 1.0.4 — DELIVERED (2026-12-08)

- Commit `70e90e9` on `feature/cellguard-android-firewall`, tag/release
  `cellguard-v1.0.4` with 3 assets (APK, module zip, SHA256SUMS).
- APK `729b8fd2…` (versionCode 5), module `9f4ac514…`, cert `6e69a381…` unchanged.
- Kernel-level verification: `cellguardctl status` emits `R|`/`J|`/`U|` +
  `rules_dump_<fam>`; app compares expected vs installed rules field by field
  (`RuleVerifier`), `ProtectionState.CHECKING` at startup, promotion only after
  structural proof, rollback proof required.
- Tests: 107 JVM unit (RuleVerifierTest 24), 159 engine assertions (T4c, T25).
- Docs updated: ARCHITECTURE §2.3.2-2.3.4, TESTS §6.3, UTILISATION (VÉRIFICATION),
  LIMITES (app = structure, daemon = count).

## 1.0.6 — Proven double buffer, per-family recovery, honest protocol (2026-12-07)

Goal: no failure path may leave the cellular traffic unfiltered, and no reply the
app cannot interpret may become a state claim.

Engine (`magisk/bin/cellguardctl`):
- `apply_family` proves the **new** chain live *before* touching the old one; the
  old chain is flushed only after that proof, and a failure rebuilds the previous
  chain from its snapshot (T35). 1.0.5 flushed first and lost all blocking.
- `read_interfaces`: an app-provided list is authoritative even when empty; a
  file that exists but is unreadable is `invalid` ⇒ the apply is refused. sysfs
  is only used when no app list was ever written (T9).
- `parse_config` is the single strict parser (header, one `enabled`, one `mode`,
  validated `blocked=`, duplicate detection) with one error code per case (T38).
- `status` writes its snapshots to `mktemp` files, so concurrent queries cannot
  corrupt each other (T39); an unreadable family is `?`, never `0`.
- `lock_acquire` breaks a lock whose owner is dead or older than 5 s without PID,
  never a live owner (T40).
- `panic` cleans each family independently and reports `v4=`/`v6=` (T37);
  `selftest` reports per family (`v4`, `v6`, `v6-no-backend`) (T41).

App (`core/engine`, `core/model`, `data`):
- `EngineStatusParser`: duplicate keys and missing mandatory keys make the reply
  incomplete; `config_error`, `snapshot=racy`, `interfaces_source` are parsed.
- `PROTOCOL_UNSUPPORTED` for `proto > 2` (never guessed), `CONFIG_INVALID`,
  `SNAPSHOT_UNSTABLE` are refused by both the evaluator and the rule verifier.
- `EngineDumpParser.blockedUids()` returns `null` for a truncated or malformed
  dump; `EngineCoordinator` refuses adoption instead of wiping rules.
- `syncInterfacesLocked` compares with the engine's own `cell_ifaces`, not only
  with the app cache; `restartDaemon` requires `daemon=1` after the restart.
- `RootShell` caps output at 1 MiB (`truncated`) and its timeout covers the
  reader, not only `waitFor`.
- `NetworkMonitor` returns `null` when a network's capabilities cannot be read.

Tests: 132 JVM unit (ProtocolStrictnessTest 12), 274 engine assertions
(T35–T44 added; the 1.0.5 archive scores 246/274 with the same harness).
- Rollback is proven against the previous chain's **snapshot** (`restore_proof`),
  not against the candidate's UID list: a candidate with a different UID set no
  longer reports a false `ROLLBACK=failed`, and a chain damaged by a third party
  is rebuilt before the proof.

## 1.0.5 — Deep kernel integrity, fail-closed verification (2026-12-07)

Goal: displayed state == verified kernel reality, in every degraded case.

Engine (`magisk/bin/cellguardctl`, protocol v2):
- `status` now emits `proto=2`, `rules_dump_<fam>`, `chains=` list, `F|` foreign
  jumps, positioned `J|family|from|to|position|action|conditional`, strict `R|`
  grammar (extra condition / negation / wrong target ⇒ `U|` = unverifiable), and
  terminates with `END=ok`.
- `rules_intact()` replaced count checks with `family_proof()`: chain existence,
  single unconditional jump **at position 1**, exact rule set, other chain empty.
- `revert_family()` removes a half-built chain after a failed apply so the
  previous configuration stays exactly in place.
- `panic` verifies `chains` + `checkEmpty` before claiming `ok`; `selftest` uses a
  PID-unique chain and never deletes a pre-existing `CELLGUARD_TEST`.

App (`core/engine`, `core/model`):
- `EngineStatusParser` is a strict reader: unknown line ⇒ `unparsedRules` ⇒ the
  family is unverifiable; missing `proto`/`END` ⇒ `MODULE_OUTDATED` /
  `PROTOCOL_INCOMPLETE`.
- `ProtectionEvaluator` requires both backends, readable dumps, confirmed
  interface list, jump first, no foreign chain/jump, field-by-field rule match.
- `EngineCoordinator.reconcile()` = single verified apply path (query → adopt →
  sync interfaces → push → prove → persist → rollback on store failure).
- `NetworkMonitor.cellularInterfaces()` returns `null` on read failure (never an
  empty list), so nothing is pushed on a guess.

Tests: 117 JVM unit tests, 209 engine assertions (T25–T34 added).

## ENV NOTES

- No JDK by default in a fresh sandbox: `sudo apt-get update && sudo apt-get
  install -y openjdk-21-jdk-headless unzip`, then
  `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`, `ANDROID_HOME=/workspace/android-sdk`,
  gradle at `/workspace/gradle-9.9.3/bin/gradle`.
- Signing material: `/workspace/.cellguard-signing/keystore.properties`
  (`storeFile/storePassword/keyAlias/keyPassword`) exported as
  `CELLGUARD_KEYSTORE*` for `tools/build-all.sh`.
- Gradle commands hang the shell tool after printing exit code: run long builds
  with `nohup ... &` and poll the log.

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
5. **Transaction** : `cellguardctl sync` applique un candidat (`rules.pending`)
   et ne promeut `rules.conf` qu'après vérification noyau. DataStore n'est écrit
   par l'app qu'après vérification (`EngineCoordinator.mutate`). Le démon ne lit
   jamais un candidat.
6. **Trois états** : `ACTIVE` / `PENDING` / `ERROR` calculés par
   `ProtectionEvaluator` depuis le statut vérifié. `PENDING` n'est jamais
   affiché comme actif.
7. **Aucune entrée utilisateur dans une commande shell** : uniquement des
   constantes, des chemins vérifiés par regex, des noms d'interface validés et
   des entiers.
8. **Jamais de blocage d'interface inconnue** : si aucune interface cellulaire
   n'est détectée, le moteur conserve l'état et signale `no_cell_interface`.

## Protocole APK ↔ moteur

- Config : en-tête `CELLGUARD 1`, puis `enabled=0|1`, `mode=reject|drop`,
  `blocked=<uid>` (une ligne par UID).
- Commandes : `status`, `apply [force]`, `sync <file>`, `interfaces <a,b>`,
  `panic`, `enable`, `daemon start|stop|restart`, `selftest`, `dump`, `version`.
- Sortie : `clé=valeur` + `RESULT=ok|error` (+ `ERROR=<code>`).
- Clés de statut consommées par l'APK : `proto`, `version`, `module`, `daemon`,
  `enabled`, `mode`, `cell_ifaces`, `blocked_uids`, `iptables`, `ip6tables`,
  `jump_v4`, `jump_v6`, `rules_v4`, `rules_v6`, `pending`, `last_apply`,
  `last_error`, `warnings`, `rules_dump_4`, `rules_dump_6`, `snapshot`,
  `interfaces_source`.
  **Toute modification de ces clés doit être répercutée dans
  `EngineStatusParser` et ses tests.** Depuis la 1.0.8, `snapshot` et
  `interfaces_source` sont **obligatoires** (`REQUIRED_KEYS`) et énumérés
  (`stable|racy`, `app|sysfs|invalid`) : un module qui ne les émet pas est refusé
  en `PROTOCOL_INCOMPLETE`.

## Pièges Compose rencontrés

- Un lambda trailing se lie au **dernier** paramètre : les composants qui
  prennent un `modifier` doivent placer `onClick` **après** `modifier`
  (cf. `IconAction`, `FilterChip`).
- Dans un `Canvas { }`, un paramètre nommé `size` de la fonction englobante
  masque `DrawScope.size` : utiliser `this.size` explicitement.
- `viewModel(factory = ...)` dans un `Crossfade` renvoie la même instance
  (clé = classe) : pas de recréation.

## Tests

- Unitaires JVM : `app/src/test/java/dev/cellguard/app/...` (202 tests).
- Moteur : `engine-tests/run.sh` (422 assertions, 74 sections, faux
  `iptables`/`ip6tables` avec injection de panne `FAKE_FAIL="N:CHAIN,A:CHAIN,I:OUTPUT"`,
  variables `CELLGUARD_MODDIR`, `CELLGUARD_STATE`, `CELLGUARD_SYSFS`,
  `CELLGUARD_IPT4`, `CELLGUARD_IPT6`).
- Aucun test sur appareil physique : ne jamais affirmer le contraire.

## Signature (depuis 1.0.1)

**Aucune clé privée n'est versionnée.** La clé 1.0.0 (`signing/cellguard-release.jks`,
mot de passe `cellguard`) a été publiée par erreur et est **compromise** : elle ne
doit jamais resservir. Voir `docs/SECURITY.md`.

Le build lit `CELLGUARD_KEYSTORE`, `CELLGUARD_KEYSTORE_PASSWORD`,
`CELLGUARD_KEY_ALIAS`, `CELLGUARD_KEY_PASSWORD` (ou `signing/keystore.properties`,
ignoré par Git). `tools/build-all.sh` refuse de produire une release sans clé et
vérifie l'empreinte du certificat avec `apksigner`.

Certificat 1.0.1 :
`6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be`.

## Restes à faire (si un appareil devient disponible)

- Exécuter les tests A→F de `docs/TESTS.md` sur Pixel 8 Pro / Android 17.
- Mesurer la consommation du démon.
- Valider le rendu visuel réel (captures, tailles d'écran, mode clair).
- Vérifier l'installation du module depuis l'APK avec Magisk 31.

## 1.0.16 (correctifs 4) — le PID doit être canonique

- **Le piège du temporaire.** `valid_pid()` calculait `rest` (zéros retirés)
  mais les appelants utilisaient la valeur d'origine : `000123` passait, puis
  `$PROC/000123` n'existait pas → `dead` → fichier effacé, second démon. Règle
  actuelle : format canonique strict (`[1-9]` + 0..6 chiffres, ≤ 4194304),
  **aucune réécriture**. Ne jamais « normaliser » un PID : refuser.
- **T115** monte un faux `/proc` avec **123** vivant et prouve que `000123`
  n'est jamais lu comme une disparition ; mutation `ctl-leading-zero-pid-valid`
  (ancienne règle) → `dead` + fichier effacé. 888 assertions au total.
- **Mutations à garder synchronisées** : `ctl-zero-pid-valid` et
  `ctl-leading-zero-pid-valid` ancrent le bloc `case` de `valid_pid()`. Toute
  modification de ce bloc doit mettre à jour les deux ancres, sinon le harnais
  signale un échec (c'est arrivé ici : 3 rouges après le changement de règle).
- **Ne jamais lancer `daemon stop` sur un faux arbre `/proc` avec un PID
  canonique** : le `kill` viserait un vrai processus de l'hôte. Les refus
  (malformé) sont sûrs, l'arrêt d'un PID synthétique ne l'est pas.

## 1.0.16 (correctifs 3) — zéro n'est pas un PID

- **`valid_pid()`** (`cellguardctl`, juste avant `proc_starttime`) : entier
  strictement positif, au plus dix chiffres, zéros de tête retirés. Appelée par
  `pid_state` (`bad_pid`), `daemon_state` (`pid_malformed`) et `cmd_daemon stop`
  (`pid_unverifiable`/`pid_malformed`). Ne jamais réintroduire un
  `case ''|*[!0-9]*` seul : `0` passe ce filtre.
- **T114** (44 vérifications) + mutation `ctl-zero-pid-valid` (remet
  `rest=${1}`). Harnais : 844 assertions, 0 échec.
- **`ReliabilityTest` / descendants d'une commande expirée** : sur un hôte
  chargé, le balayage de six secondes peut rendre une sortie vide → `UNKNOWN`.
  Le test vérifie la survie à chaque tour et ne retente que l'aveu de preuve,
  une fois. Ne pas relâcher la vérification de survie : elle est la garantie.
- **Piège d'environnement** : ne jamais exporter le dossier du faux `grep` de
  `RootViewShell` dans le `PATH` de la session. Un `grep` filtrant `-O` sur des
  arguments `-n motif fichier` répond n'importe quoi — les recherches `grep`
  deviennent silencieusement fausses (constaté : 0 résultat sur un fichier qui
  contenait le motif).

## 1.0.16 (correctifs 2) — deux écarts de l'audit de `cdeaad0`

- **C6 — un fichier PID existant est une preuve.** `daemon_state` répond
  `unknown` + `pid_empty` pour un fichier présent dont la première ligne est
  vide (zéro octet ou une ligne vide : même fait). Seul un fichier **absent**
  vaut `dead`. `cmd_daemon stop` teste `[ -e ]` puis `[ -r ]` avant de lire : un
  fichier vide ou illisible donne `pid_unverifiable` + `REASON=pid_empty` /
  `pidfile_unreadable`, sans `rm`, sans fichier `stop`, et le contenu est
  conservé. `daemon start` refuse déjà sur `unknown`.
- **C7 — plus aucune exception de propriétaire.** `scan_marked` ne consulte plus
  `-O` : toute erreur `grep` sur un fichier encore présent donne `unk=1`, donc
  `UNKNOWN`. Le variable `foreign` a disparu, et la règle `rc>1` n'est tolérée
  que si **toutes** les erreurs étaient sur des fichiers disparus. Le loop
  d'arbre (`stat` illisible) suit la même règle : `[ -e "$d" ]` remplace
  `[ -O "$d" ]`.
- **Conséquence sur le harnais JVM.** Un harnais non root reçoit `EACCES` sur
  les environnements des autres utilisateurs : avec la nouvelle règle, chaque
  `exec` répondrait `UNKNOWN`. `RootViewShell` (fichier de test) place sur
  `PATH` un `grep` qui ne voit que les environnements de l'utilisateur du
  harnais — ce que root voit sur un appareil. `shell()` des tests l'utilise, et
  `runScript` préfixe `PATH` sauf si le test impose le sien (faux `grep`).
- **Mutations.** `engine-tests/mutate.py` gagne `ctl-empty-pid-dead` et
  `ctl-stop-erases-empty`. Côté Kotlin, la mutation se fait **dans le test** :
  `the ownership exception is what turned a blind sweep into stopped` réécrit le
  script généré (3 remplacements) et vérifie que le même `grep` donne `STOPPED`.
- **Piège de test.** `fileOwnedByAnotherUser()` cherche un
  `/proc/<pid>/environ` réel qui existe et dont l'uid diffère du nôtre (`-O`
  faux) ; à défaut, il `chown` un fichier temporaire quand le harnais est root.
  Un fichier à nous ne prouve rien : avec `-O`, un fichier à nous était déjà
  `unk`.
- **Mesures.** Harnais 800 assertions / 0 échec (T113) ; JVM 297 tests / 0
  échec ; `lintRelease` 0 erreur ; ShellCheck `-S warning` propre sur tous les
  scripts. Aucun APK publié, aucun tag, aucune Release.

## 1.0.16 (correctifs) — la table des processus est lue, pas supposée

Trois défauts de la 1.0.16 publiée, corrigés sans nouvelle release.

- **C6 — `/proc` vérifiable.** `cellguardctl` lit la table par une seule variable
  `PROC=${CELLGUARD_PROC:-/proc}` (comme `cellguard-install.sh` le faisait déjà),
  et `proc_root_ok()` exige une racine **lisible et traversable**. Sans elle,
  `pid_state` répond `unknown` + `proc_unavailable` : un `/proc` absent ne rend
  plus tous les PID « absents », ce qui effaçait un fichier PID et lançait un
  second démon. Un PID présent mais non traversable, un `stat` ou un `cmdline`
  illisible donnent aussi `unknown`, jamais `dead`. `status` publie
  `daemon_reason=` avec l'état `unknown`.
- **C7 — erreurs du balayage.** `scan_marked` : une erreur de `grep` sur un
  fichier **encore présent** est une preuve manquante (`unk=1`) même si le
  fichier est lisible — c'est le cas SELinux/hidepid que la 1.0.16 excusait avec
  `-O && !-r`. Portée : seuls les fichiers d'un processus **du même
  utilisateur** comptent (seule population pouvant porter le marqueur) ; un
  fichier disparu est une course (`gone=1`), un fichier étranger n'aveugle pas.
  `rc>1` n'est toléré que si **toutes** les erreurs étaient étrangères ou
  disparues. `marker_of` rend 0 (marqueur) / 1 (pas de marqueur) / 2 (illisible) :
  sur 2, rien n'est signalé et le verdict n'est pas `STOPPED`. `alive_state`
  vérifie `$proc/self/stat` : une table illisible n'est pas une table vide.
- **Version.** `VERSION` de `cellguardctl` passe de 1.0.15 à 1.0.16 ; T112
  compare `cellguardctl version`, `status` et `module.prop`.
- **`Process.pid()` (lint `NewApi`).** L'appel exige l'API 37.2 alors que
  `minSdk` est 30 : sur un appareil plus ancien, `NoSuchMethodError`. Remplacé
  par `pidOf()`, qui appelle la méthode par réflexion et retombe sur le champ
  `pid` de libcore ; `-1` (donc identité inconnue, balayage conservateur) si les
  deux échouent.
- **T88 adapté.** Avec une table simulée, un moteur qui honore `CELLGUARD_PROC`
  ne peut pas prouver le démon qu'il vient de lancer : les deux cas « dead » de
  T88 tournent donc sur la vraie table. Le cas « PID réutilisé » vit en T111 §7.
- **Mesures.** Harnais 748 assertions / 0 échec (les deux vérifications
  conditionnelles de la course T109 ne s'exécutent que si un démon survit) ;
  JVM 293 tests / 0 échec ; `lintRelease` 0 erreur ; ShellCheck `-S warning`
  sans avertissement sur les scripts livrés et le harnais.

## 1.0.16 — ce qui n'a pas été prouvé n'est pas un succès

Trois silences corrigés, chacun couvert par un test qui échoue sur le code d'avant.

- **État du démon.** `pid_state` et `daemon_state` publient des globales
  `PID_STATE` / `DAEMON_STATE` (en plus de leur sortie) : **un `$(fonction)` est
  un sous-shell**, et la raison (`PID_REASON`, `DAEMON_REASON`) y était perdue,
  d'où `REASON=identity_unreadable` au lieu de `pid_malformed`. Toute lecture
  d'état qui doit laisser une raison doit être appelée sans substitution.
  `daemon=1` n'est plus qu'un raccourci de `daemon_state=alive` ; `unknown` donne
  l'avertissement `daemon_unknown`, `daemon start` refuse (`daemon_unverifiable`)
  et `daemon stop` refuse (`pid_unverifiable`) sans effacer le fichier PID.
- **Libération du verrou.** `lock_release` en échec laisse le verrou en place,
  écrit `last_error=lock_release_failed:<raison>` et le publie dans `status` ;
  la commande suivante reprend le verrou d'un propriétaire mort (auto-réparation).
- **Balayage (`RootShell.kt`).** `stat_of` rend 1 = absent, 2 = présent mais
  illisible ; l'identité se décide dans l'ordre absent → `gone`, illisible →
  `?`+`unknown`, identité jamais lue → `?`, sinon comparaison. `read` sort en 1
  à EOF **même quand il a lu la ligne** : ne pas s'en servir comme test d'échec
  (le test JVM écrivait des `stat` sans retour à la ligne). `CELLGUARD_PROC`
  permet de pointer le balayage sur un arbre simulé : il ne signale alors
  **rien**, et `RootShellCleanupTest` le prouve avec un `sleep` hôte.
- **Harnais.** `FAKE_IPT_HOOK` (exécuté à chaque listing) permet d'agir pendant
  que le moteur tient le verrou, sans course. `to_save` produit la forme
  `iptables-save` ; un override de dump doit être en **forme save** (`*filter`
  d'abord), sinon la grammaire du dump répond `save_before_table`.
- **Pièges de test.** `ps aux | grep -c cellguardd` compte les **zombies** : pour
  compter les moteurs vivants, utiliser `count_daemons`. Un mutant doit retirer
  **une seule** défense : `mutate.py proof-no-grammar` puis `proof-no-reader`.
- **Mesures.** Harnais 715 assertions / 0 échec ; JVM 286 tests / 0 échec.

## 1.0.15 — le balayage après commande coûte un grep, pas un fork par PID

Le prix de C7 (un code de sortie 0 n'excuse plus un survivant) est un balayage
de `/proc` **après chaque commande root**. La 1.0.14 en lançait un `grep` par
processus : ≈ 400 ms sur 335 processus, davantage sur un téléphone. Même preuve,
coût divisé par dix.

- `marked_list()` fait **un** `grep -la` sur `/proc/[0-9]*/environ` et rend la
  liste des porteurs du marqueur ; cette liste sert à compter **et** à tuer.
- `alive()` lit `/proc/<pid>/stat` par redirection : plus de substitution de
  commande (deux forks par PID).
- La boucle de kill s'arrête dès qu'aucun porteur n'est vivant (un zombie est
  mort) ; un enfant forké entre le grep et le kill est vu à la passe suivante.
- Mesure : `an ordinary command is still accounted for` ≈ 0,11 s (spawn inclus)
  contre ≈ 0,5 s avant. Verdicts inchangés : `RootShellCleanupTest` 15/15.
- **Piège** : un processus gardé volontairement (`keepBackground`) hérite des
  tubes de la commande ; un test qui le laisse vivre 30 s bloque la lecture
  jusqu'à sa mort. Le tuer dans le test, ou ne pas garder ses tubes.

## 1.0.14 — les trois restes de l'audit 1.0.13, reproduits par mutation

L'audit de la 1.0.13 laissait C2, C6 et C7 partiellement ouverts. Chaque défaut
est reproduit par un **mutant** dans `engine-tests/run.sh` (le code d'avant est
réinjecté, le test doit échouer dessus), puis corrigé. Aucune fonction validée
n'a été refaite.

- **C2 — une table partielle n'est pas une table propre.** `cellguard-proof.sh`
  lit le code de sortie de `iptables -S` **avant** son texte, compte les
  enregistrements **par famille** (champ par champ, marqueur `E|fam|n`) et rend
  un verdict par famille : `clean`, `dirty` ou `unverified`. Un listing vide,
  tronqué ou en échec est `unverified` même avec un statut 0. Seuls les résidus
  CELLGUARD salissent une famille : une règle d'Android, de netd ou d'un VPN
  n'entre pas dans le compte.
- **C6 — libération du verrou sous le mutex.** `cellguardd` prend le mutex
  partagé pour libérer son verrou, et seulement si le fichier porte encore son
  identité (PID + starttime) : un propriétaire sortant ne peut plus effacer le
  verrou d'une instance plus récente. `takeover_stale` identifie le fichier
  **après** l'avoir déplacé (rename d'abord, un seul gagnant).
- **C7 — l'identité est lue au lancement, pas au nettoyage.** `RootShell` lit
  `/proc/<pid>/stat` juste après `start()` et transporte cette valeur jusqu'au
  balayage : relire la date de démarrage au moment du nettoyage comparait
  l'identité du **nouveau** propriétaire du PID. Une identité illisible n'est
  jamais comparée (`start=` vide ⇒ le script ne gèle pas la racine, verdict
  `UNKNOWN`). Le script distingue `IDENTITY=1` (nôtre, gelée), `0` (PID
  réutilisé : ni gel ni kill), `gone` (finie d'elle-même : le balayage par
  marqueur fait la preuve) et `?` (jamais lue : aucune preuve).
- **C7 — un code de sortie 0 n'excuse plus un survivant.** `exec(command,
  keepBackground = false)` : seul un appelant qui l'annonce **avant**
  l'exécution peut conserver un processus (`daemon restart`, installeur). Une
  commande qui échoue (statut ≠ 0, expiration, annulation) possède tout son
  arbre, même si son shell est sorti en 0 entre-temps.
- **Pièges rencontrés** (à ne pas réintroduire) :
  - Un processus arrêté est **zombie** (`/proc/<pid>/stat` = `Z`) jusqu'au
    reap : `kill -0` réussit encore. Un test qui attend un arrêt doit attendre
    la **réponse du moteur** (`daemon=0`), pas la disparition du PID.
  - `touch stop` (fichier vide) n'est plus une demande d'arrêt : une demande
    nomme une instance. Les anciens tests T10/T34 ont été mis à jour.
  - Un `sleep` dans un test est une fenêtre d'observation, pas une
    synchronisation : pour un arrêt, la preuve est l'état publié par le moteur.
- **État des tests** : `engine-tests/run.sh` → **652 assertions / 108 sections
  vertes** ;
  `:app:testDebugUnitTest` → **280 tests verts**.

## 1.0.13 — exclusion mutuelle réelle, retour arrière prouvé dans les deux familles

Corrections ciblées d'un audit indépendant (C1, C2, C6, C7). Pas de refonte.

- **C7 — `su -c` joint ses arguments (Magisk 31.0).** `native/src/core/su/su.cpp`
  concatène tout ce qui suit `-c` en **une** commande : `su -c script cleanup 42`
  exécute `script cleanup 42` comme une seule ligne, donc `$1` du script est
  vide. Conséquence : le balayage d'arbre portait sur un arbre inexistant et
  annonçait « 0 vivant » — un succès mensonger. `RootShell` passe désormais une
  **chaîne unique**, avec un jeton aléatoire par exécution (`CELLGUARD_EXEC`) et
  deux mécanismes (arbre PPID gelé + porteurs du marqueur). Test :
  `MagiskSuInvocationTest` reproduit la jointure d'arguments.
- **C2 — la preuve honore le code de sortie de `iptables -S`.** Un listing en
  échec n'est plus « zéro règle » : `cellguard-proof.sh` teste le code de retour,
  compte les enregistrements **par famille** avec un analyseur de champs
  (`R|C|J|F|U` + marqueur `E|fam|n`), et refuse tout flux malformé
  (`record_malformed_v*`). Le marqueur de l'autre famille n'est ni compté ni
  imputé (piège corrigé en cours d'audit : il faisait échouer chaque famille).
- **C1 — un retour arrière prouve les deux familles.** `validate_engine` prenait
  `strict=0` pour un ancien moteur et sautait alors la vérification des familles :
  un moteur restauré sans IPv6 était déclaré `ROLLBACK=ok`. Le drapeau ne
  concerne plus que le **format** de la réponse (`proto`), les deux familles sont
  exigées dans tous les cas, et l'échec publie `ROLLBACK_VERIFY_STEP` +
  `ROLLBACK_VERIFY_ERROR` (ex. `backends` / `v6_backend_missing`).
- **C6 — la reprise d'un verrou mort est sous mutex.** `magisk/bin/cellguard-mutex.sh`
  fournit `cg_mutex_acquire/release` : `flock` sur `$STATE/.mutex`, **éprouvé
  avant usage** (un second verrou sur le même fichier doit échouer ; un binaire
  qui accepte tout est refusé). Sans mutex prouvé, aucune reprise n'est tentée
  (`ERROR=busy`, récupération manuelle) — une récupération bloquée mais honnête
  plutôt qu'un verrou supprimé sous une instance vivante. Le mutex n'est tenu que
  pendant la décision (le tenir pendant l'attente empêchait le démon de prendre
  son propre verrou). Le fichier d'arrêt porte l'identité visée (`pid` +
  starttime) : `daemon start` ne l'efface plus avant d'être propriétaire, et un
  démon ignore un arrêt qui ne le nomme pas.
- **Pièges rencontrés** (à ne pas réintroduire) :
  - `exec 9>>"$f" 2>/dev/null` redirige **définitivement** stderr du shell ;
    tester l'écriture avec `: >>"$f" 2>/dev/null` avant l'`exec`.
  - `SRC` est résolu **une fois** au démarrage du harnais : un test qui veut
    l'installeur mutant doit poser `SRC=...` dans le sous-shell, pas
    `CELLGUARD_SRC=...`.
  - Un test de concurrence ne peut pas prouver « B n'obtient pas le verrou »
    par le code de sortie (B peut légitimement réussir après A) : il doit
    vérifier l'invariant (`flock -n` échoue pendant la section critique, aucun
    `lock takeover refused` dans le journal, aucun `.lock.lost.*`).
- **État des tests** : `engine-tests/run.sh` → **587 assertions / 106 sections
  vertes** ; `:app:testDebugUnitTest` → **265 tests verts**.

## 1.0.12 — une preuve perdue reste perdue, une commande annulée n'a plus d'enfants

- **Preuve réseau (D57)** : `NetworkEventPipeline` expose `onInvalidationFailed`
  et `onVerificationFailed`. Une invalidation ratée ne transmet **pas**
  l'événement au vérificateur ; `EngineCoordinator.onNetworkProofLost()` pose
  `proofLost`, incrémente `networkGeneration` et publie
  `ERROR`/`NETWORK_INVALIDATION_FAILED`. `publish()` refuse toute publication
  tant que `proofLost` est vrai (une vérification en vol ne peut pas republier
  `ACTIVE`) ; `beginCheck()` repart d'une tentative neuve. Une
  `CancellationException` n'est propagée que si le collecteur est réellement
  annulé (`currentCoroutineContext().isActive`).
- **Descendants (D59)** : `/proc/<pid>/environ` est l'environnement reçu à
  `exec` — un sous-shell `fork`é n'y porte **jamais** `CELLGUARD_EXEC`. La
  propreté repose donc sur deux mécanismes : l'arbre PPID de `/proc/<pid>/stat`
  (résolu après `kill -STOP` du processus racine, sinon les enfants sont
  réattachés au PID 1) **et** le marqueur (descendants `exec`és). Ordre imposé :
  geler → résoudre l'arbre → `kill -9` arbre + marqueur → recompter
  (`ALIVE=<n>`, cinq tentatives à 100 ms). Verdicts `STOPPED` / `STILL_ALIVE` /
  `NOT_STOPPED` / `UNKNOWN` → codes `descendants_*` côté application ; seul
  `STOPPED` autorise à lire la sortie. Une sortie **propre** est exemptée (le
  démon lancé volontairement n'est pas un orphelin).
- **Installeur** : `daemon_state` rend `alive|dead|unknown` (un `/proc`
  illisible n'est pas un processus mort : `old_daemon_unknown`,
  `stop_new_unknown`) ; étapes `backends` (nomme la famille avant toute
  écriture ; réponse devant être complète, `END=ok`) et `selftest`
  (`owner_match_v*`/`oif_match_v*` ⇒ `v4_backend_unusable`) ; `failed_verr`
  conserve la cause du nouveau moteur à travers le retour arrière
  (`VERIFY_ERROR=`).
- **Preuve** : `cellguard-proof.sh` refuse clé manquante, clé dupliquée, ligne
  inconnue, marqueur absent, relevé instable ; une famille illisible est
  `absent`, jamais `clean`.
- **Verrou (D58)** : reprise et relâchement passent par `rename(2)` puis
  identification du fichier déplacé — un ancien propriétaire ne supprime jamais
  un verrou qui a changé de main.
- **État des tests** : `engine-tests/run.sh` → **531 assertions / 93 sections
  vertes** ; `:app:testDebugUnitTest` → **255 tests verts**.
- **Piège du harnais** : ne pas éditer `engine-tests/run.sh` pendant qu'il
  tourne (bash lit le script au fil de l'exécution : erreur de syntaxe
  fantôme). Les sections T76/T78 ne doivent pas coder la version en dur.

## 1.0.11 — verrou, preuve, transaction

- **Verrou** : fichier `$STATE/.lock` = `pid` + heure de démarrage (`/proc/<pid>/stat`
  champ 22), posé par `link(2)` sur un fichier temporaire. Un répertoire n'est
  jamais une destination de `link(2)` (il serait copié *dedans*) : `lock_try()`
  et `claim_lock()` refusent explicitement une destination qui est un répertoire,
  et un verrou de répertoire 1.0.10 n'est jamais écrasé, seulement lu.
  `daemon stop` compare l'heure de démarrage avant de tuer (`ERROR=pid_reused`).
- **Preuve** : `magisk/bin/cellguard-proof.sh` est le seul juge du nettoyage.
  Il ne dépend ni de `cellguardctl` ni de la logique qui a posé les règles :
  il relit `iptables -S`/`ip6tables -S` et rend `clean|dirty|unverified` par
  famille. `action.sh` et `uninstall.sh` le consomment ; ils ne concluent plus
  eux-mêmes. Il doit être présent dans le ZIP (T81).
- **Installeur** : validation de la configuration *avant* la permutation
  (`config_invalid`, `ROLLBACK=not_needed`), sonde de vie du démon indépendante
  (`/proc`), annulation classée (`restart_old_failed`, `verify_old_failed`),
  `.old` orphelin déplacé dans `$STATE/rescue/` (`RESCUED_backup=`).
- **Harnais** : `reset_env` copie tout `magisk/bin/` (fixture = vraie installation),
  `kill_stray_daemons` n'arrête que les démons dont `CELLGUARD_STATE` correspond
  (un démon résiduel recréait `$STATE` et faussait T63), `fakebin/unzip` est un
  shim python qui restaure les modes et ignore les entrées de répertoire.
- **Build** : JDK 21 (`/usr/lib/jvm/java-21-openjdk-amd64`) + Gradle
  `/workspace/gradle-9.9.3/bin/gradle` ; `tools/build-all.sh` signe et publie
  `dist/` seulement si l'identité est `6e69a381…fd92be`. Le keystore de release
  vit hors du dépôt (`/workspace/.cellguard-signing/`), jamais versionné.
- **État des tests** : `engine-tests/run.sh` → 467 assertions / 81 sections vertes ;
  `:app:testDebugUnitTest` → 242 tests verts.

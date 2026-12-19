# CELLGUARD

**Pare-feu cellulaire par application pour Android rooté (Magisk).**

CELLGUARD permet de choisir, application par application, lesquelles ont le droit
d'utiliser les **données mobiles**. Une application bloquée perd tout accès
Internet par le réseau cellulaire (4G/5G), mais **conserve son accès Wi-Fi**.
Les autres applications ne sont jamais affectées et le téléphone garde son accès
réseau normal.

> **Dépôt** : <https://github.com/limonadeneon999-ux/wow>
> **Branche** : [`feature/cellguard-android-firewall`](https://github.com/limonadeneon999-ux/wow/tree/feature/cellguard-android-firewall)
> **Release** : [`cellguard-v1.0.16`](https://github.com/limonadeneon999-ux/wow/releases/tag/cellguard-v1.0.16)
> **Candidat d'audit** : 1.0.17 (`versionCode` 18) — **non publié**, build QA
> dans `dist-qa/`, jamais dans `dist/`.
> **Version du code** : 1.0.17 (`versionCode` 18) — candidat, signé avec une clé
> QA jetable ; la 1.0.16 publiée reste l'artefact de production (identité
> officielle `6e69a381…fd92be`).

Téléchargements (version 1.0.16) :

- APK : <https://github.com/limonadeneon999-ux/wow/releases/download/cellguard-v1.0.16/cellguard-1.0.16.apk>
- Module Magisk : <https://github.com/limonadeneon999-ux/wow/releases/download/cellguard-v1.0.16/cellguard-module.zip>

Les mêmes fichiers sont versionnés dans [`dist/`](dist) avec leurs empreintes
([`dist/SHA256SUMS`](dist/SHA256SUMS)).

> ⚠️ **Sécurité — la clé de signature de la 1.0.0 est compromise** (elle était
> versionnée dans ce dépôt public). La 1.0.1 est signée avec une **nouvelle
> identité** et **ne peut pas remplacer la 1.0.0 en place** : il faut désinstaller
> puis réinstaller, sans perdre les règles (le moteur les conserve). Les versions
> 1.0.1 à 1.0.16 partagent cette identité : elles se mettent à jour normalement.
> Procédure et vérification : [docs/SECURITY.md](docs/SECURITY.md).

### Artefacts 1.0.16 (dans `dist/`)

| Fichier | Nature | Remarque |
|---|---|---|
| `cellguard-1.0.16.apk` | APK **release** (R8), clé de release (`CN=CELLGUARD`, `6e69a381…fd92be`) | Met à jour en place la 1.0.15. |
| `cellguard-module.zip` | Module Magisk (`version=1.0.16`, `versionCode 17`) | Identique à `assets/cellguard-module.zip` dans l'APK (vérifié par `tools/build-all.sh`). |
| `dist-qa/cellguard-1.0.17-qa.apk` | APK **QA** (R8), clé QA jetable | Candidat d'audit 1.0.17 ; ne remplace pas la 1.0.16 en place. |
| `dist-qa/cellguard-module-1.0.17.zip` | Module Magisk (`version=1.0.17`, `versionCode 18`) | Candidat d'audit ; même contenu que l'asset embarqué dans l'APK QA. |
| `SHA256SUMS` | Empreintes SHA-256 | `sha256sum -c SHA256SUMS`. |

Les artefacts 1.0.10 de `dist-qa/` restent dans l'historique : signés avec une clé
QA jetable, jamais publiés, à ne pas installer par-dessus une version officielle.

### Nouveautés 1.0.17 — un candidat ne remplace jamais une preuve par une supposition

L'audit approfondi de la 1.0.16 a fermé les chemins où le moteur ou l'app
pouvaient **accepter** un état sans l'avoir prouvé. Aucun changement de
comportement visible pour un utilisateur dont le téléphone est en état normal :
les corrections portent sur les cas limites (pas d'interface cellulaire, chaîne
illisible, configuration absente, liste d'interfaces invalide, retour arrière
sans configuration validée).

**Moteur (`magisk/bin/cellguardctl`, `cellguard-proof.sh`)**

- **Une configuration candidate est validée par le même analyseur que celle du
  démarrage.** `validate_config_file()` délègue à `parse_config` : un candidat ne
  peut plus être accepté par une règle plus laxiste que celle appliquée au boot.
- **Un retour arrière sans configuration validée prouve le nettoyage.** Si
  `rules.conf` est absent ou illisible, `restore_validated()` retire les règles
  et vérifie qu'il ne reste **aucune** chaîne, règle ou saut CELLGUARD ; un résidu
  visible donne `ROLLBACK=failed`, jamais un succès de complaisance.
- **Un instantané illisible n'est jamais une chaîne vide.** `chain_snapshot()`
  distingue « absente » (`2`) de « vide » (`0`) ; un `apply` qui ne peut pas lire
  l'état précédent s'arrête (`snapshot_failed`) au lieu de reconstruire depuis un
  fichier vide.
- **`remove_family()` retire les sauts de n'importe quelle chaîne**, borne sa
  boucle et traite un échec de `-F` comme un état sale, pas comme un nettoyage.
- **Pas d'interface, pas de règle — mais seulement s'il y a des UID à poser.**
  Une configuration active sans UID (ou une désactivation) retire maintenant les
  règles héritées même sans interface ; une configuration avec UID reste
  `PENDING` et sera appliquée au retour de l'interface.
- **Le démon ne remplace pas un pair vivant.** `daemon start` refuse
  (`heartbeat_missing`) quand un PID vivant n'a pas de battement lisible, au lieu
  d'effacer son fichier et d'en démarrer un second ; un PID mort est consulté
  auprès du démon vivant avant d'être effacé.
- **`panic` distingue le noyau de la configuration.** Un noyau propre dont le
  fichier `enabled=0` n'a pas pu être écrit renvoie `config_write_failed`, pas
  `cleanup_not_verified` ; une configuration absente est recréée en `enabled=0`.
- **Un saut étranger est sale, pas illisible.** Les enregistrements `F|` sont lus
  et comptés : une chaîne CELLGUARD atteinte par un saut qu'elle ne possède pas
  donne `dirty` (`residue_v4`), jamais `unverified`.

**Application (`app/src/main/java/dev/cellguard/app`)**

- **`ApplyVerifier.deferred()` exige l'identité de la configuration** (activée,
  mode, nombre exact d'UID) en plus d'une réponse complète, stable et sans
  interface : un candidat rejeté ou un mode différent n'est plus lu comme
  « en attente ». `verify()` exige les règles attendues ; une configuration
  acceptée sans interface cellulaire est `PENDING`, jamais `ACTIVE`.
- **Une liste d'interfaces invalide est refusée, pas rétrécie.** L'app envoie la
  liste entière ou rien ; le moteur refuse `bad_interface` et l'état observé est
  conservé quand la poussée échoue.
- **Un backend absent est un défaut visible** (`IPV4_BACKEND_MISSING`,
  `IPV6_BACKEND_MISSING`) ; une liste d'applications vide n'est jamais appliquée
  (`APPS_UNREADABLE`).
- **Le nettoyage `RootShell` n'accepte que l'identité lue au lancement** (PID +
  date de démarrage) ; un état `/proc` illisible est `?`, jamais « mort » ;
  `NetworkMonitor` renvoie `null` quand la liste des interfaces est illisible.

**Preuves**

- Harnais moteur : **916 assertions**, 0 échec (`engine-tests/run.sh`).
- Tests JVM : **308 tests**, 0 échec (`:app:testDebugUnitTest`).
- Les corrections sont couvertes par des tests de régression ; le harnais
  réintroduit les mutants des règles de preuve et de cycle de vie (détail dans
  [docs/TESTS.md](docs/TESTS.md)).

### Nouveautés 1.0.16 — ce qui n'a pas été prouvé n'est pas un succès

Trois silences restaient possibles : un démon déclaré vivant sur la foi d'un
fichier illisible, un verrou libéré « avec succès » alors que la libération avait
échoué, et un balayage de processus qui ne distinguait pas « le processus est
mort » de « je n'ai pas pu le lire ».

- **État du démon** : `status` publie `daemon_state` (`alive`, `dead`, `unknown`)
  et `daemon=1` n'est plus qu'un raccourci de `alive`. Un fichier PID malformé,
  un fichier réduit au PID, ou un battement de cœur illisible donnent `unknown`
  et l'avertissement `daemon_unknown` ; `daemon start` refuse alors
  (`daemon_unverifiable`) au lieu de démarrer un second moteur, et `daemon stop`
  refuse de même (`pid_unverifiable`, `REASON=pid_malformed` / `starttime_missing`)
  au lieu d'écrire une demande d'arrêt qui pourrait viser un autre processus.
- **Libération du verrou** : un échec n'est plus silencieux. Le verrou est
  **conservé** (jamais effacé à l'aveugle), la raison est écrite dans
  `last_error` (`lock_release_failed:no_mutex`) et la commande suivante reprend
  le verrou d'un propriétaire mort : la fuite est visible, jamais perdue.
- **Balayage après commande** : `stat_of` distingue désormais « absent » (`gone`)
  de « présent mais illisible » (`?`), un dernier enregistrement sans retour à la
  ligne n'est plus pris pour une absence, et une racine morte sans identité lue
  est `gone` — la preuve est alors le balayage par marqueur, qui n'a besoin
  d'aucune identité.

Harnais : **709 assertions** (T110 ajouté), `RootShellCleanupTest` : **21 tests**
(dont un arbre `/proc` simulé et la preuve qu'un balayage ne signale jamais un
processus hôte).

### Nouveautés 1.0.15 — le balayage coûte un `grep`, pas un processus par PID

La 1.0.14 balayait la table des processus **après chaque commande root** (le prix
de C7 : un code de sortie 0 n'excuse plus un survivant). Ce balayage lançait un
`grep` par processus — environ 400 ms sur 335 processus, et davantage sur un
téléphone qui en compte le double. La 1.0.15 ne change pas ce que le balayage
prouve, seulement son coût :

- **Un seul `grep`** sur `/proc/[0-9]*/environ` remplace une boucle de `grep` ;
  la liste des porteurs du marqueur est calculée une fois par passe et réutilisée
  pour compter et tuer.
- **`alive()` lit `/proc/<pid>/stat` en place** au lieu de passer par une
  substitution de commande, qui forkait deux fois par PID.
- **La boucle s'arrête dès qu'aucun porteur n'est vivant** (un zombie est mort) :
  plus d'attente inutile de cinq passes.

Mesure sur 335 processus : **≈ 400 ms → ≈ 40 ms** par commande. Les verdicts, les
identités et les mutants de la 1.0.14 sont inchangés (`RootShellCleanupTest`, 15
tests ; harnais 652 assertions).

### Nouveautés 1.0.14 — trois défauts résiduels, chacun reproduit par mutation

L'audit de la 1.0.13 a laissé trois points ouverts. Chacun est corrigé ici, et
chaque test qui le couvre **échoue sur le code d'avant** (mutant réintroduit dans
le harnais, détail dans [docs/TESTS.md](docs/TESTS.md) §6.13).

1. **C2 — une table partielle pouvait être dite `clean`.** Un `iptables -S` qui
   sort en 0 mais n'énumère qu'une partie de ses chaînes n'est pas une preuve :
   `bin/cellguard-proof.sh` lit désormais le code de sortie **avant** le texte,
   compte les enregistrements **par famille** (champ par champ, marqueur
   `E|fam|n`) et rend un verdict par famille — `clean`, `dirty` ou `unverified`.
   Une réponse partielle, vide ou illisible est `unverified`, jamais `clean` ;
   seuls les résidus CELLGUARD salissent une famille, pas les règles d'Android,
   de netd ou d'un VPN.
2. **C6 — la libération du verrou n'était pas sous le mutex partagé.** Un
   propriétaire sortant pouvait effacer un verrou qu'une instance plus récente
   venait de reprendre. `bin/cellguardd` libère maintenant son verrou **sous le
   mutex**, et seulement s'il porte encore son identité (PID + date de démarrage).
   Un fichier d'arrêt nomme lui aussi l'instance visée.
3. **C7 — une identité lue trop tard, et un code de sortie qui excusait tout.**
   La date de démarrage du processus était relue au moment du nettoyage : si le
   PID avait été réutilisé entre-temps, c'était l'identité du **nouveau**
   propriétaire qui était comparée. `RootShell` lit l'identité **une fois, au
   lancement**, et la transporte inchangée ; une identité illisible n'est jamais
   comparée (aucun gel, verdict `UNKNOWN`) ; et un code de sortie 0 n'excuse plus
   un processus survivant : le processus d'arrière-plan doit être autorisé
   **avant** l'exécution (`keepBackground`), ce que seuls le démarrage du démon et
   l'installeur font. Une commande qui échoue ne conserve jamais rien.

Tests : **652 assertions** (108 scénarios) vertes, **280 tests unitaires** JVM verts.

### Nouveautés 1.0.13 — une reprise de verrou a une exclusion mutuelle, un retour arrière doit tout prouver

Quatre défauts identifiés par un audit indépendant, chacun **reproduit par un
test rouge** avant correction (détail dans [docs/TESTS.md](docs/TESTS.md) §6.12) :

1. **C7 — `su -c` rejoint ses arguments en une seule chaîne (Magisk 31.0).**
   `su -c <script> cellguard-cleanup <pid>` n'exécutait pas le script avec un
   argument : Magisk concatène tout ce qui suit `-c` en **une** commande, donc
   `$1` était vide et le balayage portait sur un arbre inexistant — un
   « 0 vivant » mensonger. Le nettoyage passe maintenant par **une seule chaîne
   de commande**, un jeton aléatoire par exécution (`CELLGUARD_EXEC`) et deux
   mécanismes de balayage (arbre gelé + marqueur d'environnement). Un test
   (`MagiskSuInvocationTest`) simule la jointure d'arguments de Magisk.
2. **C2 — une preuve qui ignore le code de sortie de `iptables -S`.** Une liste
   tronquée pouvait être lue comme « aucune règle » et donc comme un noyau propre.
   `bin/cellguard-proof.sh` vérifie désormais le code de retour de chaque listing,
   compte les enregistrements **par famille** avec un analyseur de champs
   explicite (`R`/`C`/`J`/`F`/`U` + marqueur `E|fam|n`), et refuse tout flux
   malformé (`record_malformed_v4` / `record_malformed_v6`).
3. **C1 — un retour arrière qui ne prouve qu'une famille.** L'installeur validait
   l'ancien moteur avec les règles de la 1.0.12 : un moteur restauré sans IPv6
   pouvait être déclaré `ROLLBACK=ok`. Les deux familles sont maintenant exigées
   **dans tous les cas** (le drapeau `proto` ne concerne plus que le format de la
   réponse), et l'échec publie la famille et la cause
   (`ROLLBACK_VERIFY_ERROR=v6_backend_missing`, `ROLLBACK_VERIFY_STEP=backends`).
4. **C6 — la reprise d'un verrou mort sans exclusion mutuelle.** Lire l'identité,
   la juger morte puis la déplacer est une séquence : deux instances pouvaient
   lire le même verrou mort et la plus lente déplacer celui que la plus rapide
   venait de poser. Toutes les décisions de reprise passent désormais par un
   **mutex noyau** (`flock`, éprouvé avant usage : un second verrou doit échouer),
   et sans mutex prouvé **aucune reprise** n'est tentée (`ERROR=busy`, récupération
   manuelle). Un fichier d'arrêt nomme l'instance visée : un démarrage ne peut plus
   effacer l'arrêt du démon en cours.

Tests : **587 assertions** (106 scénarios) vertes, **265 tests unitaires** JVM verts.

### Nouveautés 1.0.12 — une preuve perdue reste perdue, une commande annulée n'a plus d'enfants

Sept défauts, chacun reproduit par un test rouge avant correction (D53 à D59,
détail dans [docs/TESTS.md](docs/TESTS.md) §6.11) :

1. **D53 — « mort » et « invérifiable » confondus.** `daemon_state` répond
   désormais `alive` / `dead` / `unknown`. Un PID dont `/proc/<pid>/cmdline` ou
   `/proc/<pid>/stat` est illisible n'est **pas** un processus mort : l'installeur
   refuse d'écraser un moteur dont le démon ne peut pas être inspecté
   (`old_daemon_unknown`), et la restauration s'arrête (`stop_new_unknown`)
   plutôt que de lancer un second démon sur la même table.
2. **D54 — succès annoncé sans backend utilisable.** Deux étapes de vérification
   ont été ajoutées à l'installeur : `backends` (une famille sans backend est
   nommée `v4_backend_missing` / `v6_backend_missing` **avant** toute écriture) et
   `selftest` (un binaire présent n'est pas un backend qui marche : le moteur
   prouve qu'il sait créer une chaîne, filtrer par UID et par interface de sortie,
   puis tout retirer — `v4_backend_unusable` sinon). Un statut tronqué n'est plus
   lu comme « pas de backend » : la réponse doit être complète (`END=ok`).
3. **D55 — cause d'échec perdue dans le retour arrière.** La restauration de
   l'ancien moteur réécrivait `VERR` ; la cause de l'échec du **nouveau** moteur
   est maintenant conservée et publiée (`VERIFY_ERROR=`, `FAILED_STEP=`).
4. **D56 — preuve lue avec indulgence.** `bin/cellguard-proof.sh` refuse
   désormais toute réponse ambiguë : clé obligatoire manquante, clé dupliquée,
   ligne inconnue, marqueur de fin absent, relevé non stable. Une famille
   illisible est `absent`, jamais `clean`.
5. **D57 — preuve survivant à un changement de réseau non traité.** Si
   l'invalidation d'un événement réseau échoue, la preuve précédente décrit un
   autre réseau : elle est **détruite** (`proofLost`), la génération est
   incrémentée, l'état passe en `ERROR` (`NETWORK_INVALIDATION_FAILED`), et
   l'événement n'est **pas** vérifié — une vérification déjà en vol ne peut plus
   republier `ACTIVE`.
6. **D58 — verrou repris puis supprimé par l'ancien propriétaire.** La reprise
   d'un verrou mort passe par `rename(2)` (un seul gagnant) puis identifie le
   fichier déplacé : un verrou qui a changé de main entre-temps est remis en
   place, jamais supprimé.
7. **D59 — descendants d'une commande annulée.** `/proc/<pid>/environ` ne montre
   que l'environnement reçu à `exec` : un sous-shell **issu d'un fork** n'y porte
   jamais le marqueur, et survivait à l'annulation. L'arbre est maintenant résolu
   par les liens parent/enfant (`/proc/<pid>/stat`), la commande est **gelée**
   (`SIGSTOP`) avant le balayage, puis l'arbre et les porteurs du marqueur sont
   tués et recomptés (`ALIVE=0`). Verdict explicite : `STOPPED`, `STILL_ALIVE`,
   `NOT_STOPPED`, `UNKNOWN` — jamais un succès par défaut.

Tests : **531 assertions** (93 scénarios) vertes, **255 tests unitaires** JVM verts.

### Nouveautés 1.0.11 — un verrou qui a une identité, une preuve qui a un auteur

Sept défauts, chacun reproduit par un test rouge avant correction :

1. **Verrou nommant son propriétaire.** 1.0.10 verrouillait avec un *répertoire* ;
   `link(2)` copie un fichier *dans* un répertoire cible, donc une revendication
   pouvait réussir à l'intérieur d'un verrou existant. Le verrou est désormais un
   fichier `pid` + heure de démarrage (`/proc/<pid>/stat`), posé par `link(2)` :
   atomique, jamais visible sans son propriétaire, jamais cassé sur une supposition.
   Un PID recyclé n'est pas une identité : l'heure de démarrage doit correspondre
   aussi. `daemon stop` refuse de tuer un PID réutilisé (`ERROR=pid_reused`).
2. **Un second démon ne démarre jamais sur un démon vivant** (T74), et un verrou
   de répertoire 1.0.10 n'empêche plus le moteur de démarrer (T73).
3. **Preuve indépendante** : `bin/cellguard-proof.sh` relit le noyau et répond
   `clean` / `dirty` / `unverified` **par famille**. `action.sh` et `uninstall.sh`
   ne décident plus rien eux-mêmes (T61–T65).
4. **Installeur transactionnel** : liste blanche d'entrées (aucun lien symbolique),
   SHA-256, validation de la configuration **avant** toute permutation
   (`config_invalid`), sonde `/proc` indépendante pour le démon, annulation classée
   par étape (`restart_old_failed`, `verify_old_failed`, …), et sauvegarde d'un
   `.old` orphelin dans `$STATE/rescue/` au lieu de le détruire (T52–T60, T75–T80).
5. **Désinstalleur honnête** : il refuse de supprimer l'état tant que le démon ne
   peut pas être arrêté ou que la preuve n'est pas `clean` dans les deux familles
   (T63, T64, T79).
6. **Bouton d'urgence** : un seul `RESULT=`, `PANIC_RESULT=`, et un succès
   seulement si les deux familles sont prouvées propres (T61, T62).
7. **Outils de test** : shim `unzip` (le vrai chemin d'extraction est exercé),
   arrêt des démons résiduels entre sections, fixture de module complète.

Tests : **467 assertions** (81 scénarios) vertes, **242 tests unitaires** JVM verts.

### Nouveautés 1.0.10 — une preuve appartient à une configuration précise

Audit D39 à D45, chacun **reproduit** (test rouge avec la logique 1.0.9
réintroduite) avant correction :

1. **D39 — dump d'une autre génération** : le statut et le `dump` sont deux
   commandes distinctes. Le moteur publie maintenant une empreinte de
   configuration (`config_gen`) dans les deux, et le `dump` est pris sous le
   verrou (`snapshot=stable|racy`). L'application n'adopte une configuration
   orpheline que si le `dump` porte **la même génération** que le statut, avec
   **exactement** les mêmes UID : à effectif égal mais UID différents, rien n'est
   adopté.
2. **D40 — événements réseau conflés avant invalidation** : chaque événement
   invalide désormais la preuve **immédiatement** (collecteur dédié), et seule la
   vérification est confinée à la dernière valeur. Une rafale Wi-Fi → 4G → Wi-Fi
   pendant une commande root ne perd plus l'état intermédiaire.
3. **D41 — cycle de vie du démon non sérialisé** : `daemon stop` et `daemon restart`
   prennent le verrou du moteur ; un `restart` le tient du début à la fin. Un
   `apply` en cours n'est plus tué par un arrêt concurrent, et un arrêt ne
   supprime plus le fichier PID d'une instance plus récente.
4. **D42 — verrou du démon fondé sur un PID réutilisé** : `.daemon.lock` est
   honoré seulement si le processus détenteur est **encore** un `cellguardd`
   (ligne de commande vérifiée). Un verrou laissé par un démon tué ne bloque
   plus le moteur indéfiniment.
5. **D43 — commande annulée, descendants vivants** : chaque commande porte un
   marqueur hérité par ses enfants ; une annulation ou un délai tue **tout
   l'arbre** puis **prouve** qu'il est éteint. Sinon le résultat vaut
   `not_stopped`, jamais un succès. Une sortie normale conserve le processus
   d'arrière-plan lancé volontairement (le démon).
6. **D44 — installeur qui annonçait un succès partiel** : il valide chaque étape
   (démon, statut, application réelle), nomme l'étape en échec (`FAILED_STEP=`),
   restaure l'ancien moteur et **conserve** le moteur défaillant pour diagnostic.
7. **D45 — bouton d'urgence et désinstallation** : `action.sh` ne proclame le
   succès qu'après relecture indépendante des deux familles ; `uninstall.sh`
   n'efface l'état que si le noyau est prouvé propre.

Détail des défauts, reproductions et tests : `docs/TESTS.md` §6.9.

### Nouveautés 1.0.8 — une preuve ne survit pas à un changement de réseau

Audit D26 à D28, chacun **reproduit** (test rouge avec la logique 1.0.7
réintroduite) avant correction :

1. **D26 — événement réseau** : un changement de réseau rétrograde immédiatement
   `ACTIVE`/`OFF` en `CHECKING`, incrémente une génération de preuve, puis
   relance une vérification complète (synchronisation, **nouveau statut moteur**,
   réévaluation). Une réponse obtenue avant l'événement ne peut plus être publiée
   comme `ACTIVE`. Le chemin réseau unique est `refresh()` ; `syncInterfaces()`
   public a été supprimé.
2. **D27 — preuve `OFF`** : le module absent n'est plus une preuve. `OFF` exige
   `RuleVerifier.checkEmpty()` sur les deux familles : backend joignable, listing
   lisible, aucune règle non analysée, aucun jump CELLGUARD direct ou indirect,
   aucune chaîne résiduelle.
3. **D28 — protocole** : `snapshot` et `interfaces_source` deviennent
   obligatoires ; seules `stable|racy` et `app|sysfs|invalid` sont acceptées ;
   un `snapshot` absent ou inconnu n'est jamais « stable ».

Conséquence : un module antérieur à la 1.0.6 est refusé (`PROTOCOL_INCOMPLETE`)
au lieu d'être interprété.

### Nouveautés 1.0.7 — vérité d'état renforcée

Audit des sept défauts d'honnêteté restants, chacun **reproduit** (test rouge avec
la logique 1.0.6 réintroduite) avant correction :

1. **Surveillance réseau** : un refus d'enregistrement du `NetworkCallback` était
   avalé ; l'application pouvait afficher un réseau périmé indéfiniment. Désormais
   signalé, retenté toutes les 5 s, et l'état passe en `ERROR` tant que la
   surveillance est interrompue (bannière + ligne de diagnostic).
2. **Liste d'interfaces** : la synchronisation se fiait à la dernière liste
   poussée par l'application. Elle est maintenant **toujours** relue du moteur, et
   le statut renvoyé par la commande est vérifié.
3. **`interfaces_source=invalid`** : le moteur refuse d'appliquer sur une liste
   illisible ; l'application ne peut plus annoncer `ACTIVE` dans ce cas.
4. **Module absent** : `OFF` exige désormais une preuve indépendante (deux
   familles lisibles, aucune règle/chaîne/jump CELLGUARD) au lieu de conclure
   « module absent donc rien n'est appliqué ».
5. **Valeurs hors protocole** (`enabled=2`, `rules_v4=?`, `mode=none`) : plus
   jamais lues comme `false`/`0` ; `PROTOCOL_VALUE_INVALID`.
6. **Réponses ambiguës** : toute clé répétée est un doublon ; `RESULT=ok` répété,
   absent ou contredit par `ERROR` n'est jamais un succès.
7. **Installation du module** : sortie tronquée ou expirée ⇒ échec, jamais un
   succès partiel.

---

## 1. État du projet — à lire avant tout

Ce dépôt contient une application complète, compilable et installable :

| Élément | État |
|---|---|
| Application Android (Kotlin / Jetpack Compose / Material 3) | Compilée ; APK release **1.0.12** signé avec la clé de release (identité officielle `6e69a381…fd92be`) |
| Moteur de filtrage root (iptables / ip6tables) | Écrit, testé par harnais automatisé |
| Module Magisk (installation, démarrage, désinstallation, action d'urgence) | Complet, ZIP produit |
| Tests unitaires JVM | 255 tests, tous verts |
| Tests du moteur (harnais shell avec faux iptables) | 531 assertions, toutes vertes (93 scénarios : pannes IPv4/IPv6/bascule/écriture injectées, liste canonique des règles, jump déplacé, règle conditionnelle, chaîne étrangère, `-S` illisible, `panic` vérifié, dérive à effectif constant, mise à jour transactionnelle, bouton d'urgence, désinstallation, verrous) |
| Tests sur appareil physique (Pixel 8 Pro / Android 17) | **Non réalisés** — aucun appareil accessible dans l'environnement de développement |

Aucune des affirmations ci-dessous ne prétend avoir été validée sur un téléphone
réel. Les sections [Tests](docs/TESTS.md) et [Limites](docs/LIMITES.md) détaillent
précisément ce qui a été vérifié et ce qui reste à valider sur matériel.

---

## 2. Fonctionnalités

### Contrôle par application
- Liste complète des applications installées : icône, nom, package, UID,
  application système ou utilisateur, UID partagé.
- Interrupteur individuel directement dans la liste, sans ouvrir de page de détails.
- Recherche instantanée (nom ou package), filtres (toutes / bloquées / autorisées),
  portée (utilisateur / système), tris (nom, bloquées d'abord, autorisées d'abord).
- Sélection multiple (appui long), actions groupées avec confirmation,
  « tout autoriser » / « tout bloquer ».
- Annulation immédiate de la dernière modification depuis le bandeau de confirmation.
- Vérification **structurelle** des règles : UID, interface, cible, code ICMP et
  ordre sont comparés champ par champ à ce que le moteur doit avoir écrit, dans
  les deux familles. Un compteur juste ne suffit jamais.
- État `VÉRIFICATION` au démarrage : rien n'est annoncé avant la première
  lecture complète du noyau.
- Protection des composants critiques (téléphonie, System UI, réseau, IMS,
  CELLGUARD lui-même) : impossibles à bloquer par accident.

### Moteur réseau
- Filtrage au niveau noyau via des chaînes iptables/ip6tables **dédiées** :
  `CELLGUARD4_A`, `CELLGUARD4_B`, `CELLGUARD6_A`, `CELLGUARD6_B`.
- Correspondance `-m owner --uid-owner <uid>` **et** interface de sortie
  cellulaire (`-o <iface>`) : le Wi-Fi n'est jamais concerné.
- IPv4 **et** IPv6.
- Bascule atomique entre deux chaînes (double buffer) : aucun trou de filtrage
  pendant une mise à jour de règles.
- Détection dynamique des interfaces cellulaires (ConnectivityManager côté app,
  `/sys/class/net` côté moteur), prise en charge LTE/5G, double SIM, eSIM,
  changement d'interface, mode avion.
- Mode de blocage au choix : rejet immédiat (`REJECT`) ou silencieux (`DROP`).
- Ne supprime jamais les règles d'Android, de netd ou d'un autre module ;
  n'utilise aucun `-F` global ; ne touche pas à SELinux.

### Persistance
- Module Magisk : `post-fs-data.sh` + `service.sh` restaurent les règles à chaque
  démarrage, après attente du démarrage complet et de la radio.
- Démon `cellguardd` : ré-applique les règles sur changement d'interface et
  répare automatiquement les règles si un autre composant les altère.
- L'APK reste fonctionnel fermé : les règles vivent dans le noyau, pas dans le processus.
- Surveillance des installations/désinstallations/mises à jour d'applications :
  les UID sont recalculés et les règles resynchronisées.

### Interface
- Tableau de bord : état réel de la protection, anneau de progression, compteurs
  autorisées/bloquées/total, réseau courant (technologie, interface, IPv4/IPv6,
  opérateur), état du moteur, dernière synchronisation.
- Journal d'activité horodaté (succès/échec, ancienne et nouvelle autorisation),
  filtrable, exportable.
- Écran de diagnostic : root, module, démon, iptables, ip6tables, jump, nombre de
  règles, interfaces, erreurs, avertissements, dump brut, export de rapport.
- Réglages : thème système/clair/sombre, couleurs dynamiques, mode de blocage,
  protection système, affichage des composants système, confirmation des actions
  groupées, redémarrage du démon, auto-test, arrêt d'urgence.
- Design premium : palette turquoise / cyan / violet, typographies Space Grotesk
  et Inter, animations discrètes, mode clair et sombre.

### Sécurité et récupération
- Toutes les commandes root sont des **modèles constants** ; aucune entrée
  utilisateur n'est concaténée dans une commande shell.
- Validation stricte des UID (10000–19999 par utilisateur) et des noms d'interface.
- Vérification après application : une règle n'est jamais annoncée active sans
  contrôle du nombre de règles et des jumps réellement présents.
- Rollback : si l'application échoue, l'état enregistré est rétabli et une erreur
  explicite est affichée.
- Arrêt d'urgence à trois niveaux : bouton dans l'app, bouton d'action Magisk,
  `uninstall.sh` du module.

---

## 3. Architecture en une page

```
┌──────────────────────────── APK CELLGUARD ────────────────────────────┐
│  Compose UI ─ ViewModels ─ EngineCoordinator                          │
│      │                       │                                        │
│      │                       ├─ EngineRepository ── su ──┐            │
│      ├─ RulesRepository (DataStore)                      │            │
│      ├─ SettingsRepository (DataStore)                   │            │
│      ├─ JournalRepository (JSONL)                        │            │
│      ├─ AppRepository (PackageManager, UID)              │            │
│      └─ NetworkMonitor (ConnectivityManager)             │            │
└──────────────────────────────────────────────────────────┼────────────┘
                                                           │
┌────────────────────── MODULE MAGISK (root) ──────────────▼────────────┐
│  /data/adb/modules/cellguard/bin/cellguardctl                        │
│      • valide la configuration   • construit CELLGUARD4/6_A|B        │
│      • bascule le jump OUTPUT    • vérifie, journalise, panique      │
│  /data/adb/modules/cellguard/bin/cellguardd                          │
│      • ré-applique sur changement d'interface, répare, heartbeat     │
│  /data/adb/cellguard/{rules.conf,interfaces.conf,applied.sig,...}     │
└──────────────────────────────────────────────────────────────────────┘
```

Décision d'architecture : **APK + module Magisk**, avec **un seul moteur**.
L'APK ne manipule jamais iptables directement ; il décrit un état désiré
(`rules.conf`) et délègue l'application, la vérification et la persistance au
moteur root. Il n'y a donc pas deux moteurs concurrents.

Détails complets : [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## 4. Prérequis

- Google Pixel 8 Pro (référence) ou autre appareil ARM64 rooté.
- Android 12 (API 31) minimum ; **cible Android 17 (API 37)**.
- Magisk 26+ (référence : Magisk 31.0), bootloader déverrouillé.
- `iptables` et `ip6tables` présents (noyau Android standard).
- Pour compiler : JDK 21, Android SDK platform 37 / build-tools 37, Gradle 9.

---

## 5. Installation

### Méthode A — depuis l'application (recommandée)

1. Installer `dist/cellguard-1.0.7.apk`.
2. Ouvrir CELLGUARD, accorder l'accès superutilisateur à la demande Magisk.
3. Sur l'accueil, appuyer sur **Installer maintenant** (carte « Installer le moteur »).
   L'APK extrait son module embarqué, vérifie son empreinte SHA-256, l'installe
   dans `/data/adb/modules/cellguard`, démarre le démon et applique les règles.
4. Vérifier dans **Réglages → Diagnostic** que le module, le démon et les règles
   sont opérationnels.

### Méthode B — module via Magisk

1. Installer `dist/cellguard-1.0.7.apk` (interface).
2. Dans Magisk : **Modules → Installer depuis un fichier** →
   `dist/cellguard-module.zip`, puis redémarrer.
3. Ouvrir l'application : l'accueil doit afficher « Moteur opérationnel ».

Guide détaillé (dont désinstallation et mise à jour) :
[docs/INSTALLATION.md](docs/INSTALLATION.md).

---

## 6. Utilisation

1. **Applications** : activer/désactiver l'interrupteur d'une application.
   Vert = données mobiles autorisées, rouge = bloquées.
2. L'accueil affiche en temps réel le nombre d'applications autorisées, bloquées
   et le total, ainsi que l'état **vérifié** du moteur, avec trois états réels :
   `ACTIVE` (règles installées, jumps présents et nombre de règles vérifié par
   famille), `EN ATTENTE` (configuration
   enregistrée, aucune interface cellulaire disponible) et `ERREUR` (application
   refusée, état précédent conservé).
3. **Activité** conserve l'historique des changements et de leurs résultats.
4. **Réglages** permet de changer le thème, le mode de blocage, la protection
   système, et d'accéder au diagnostic.

### Vérification manuelle rapide (sur appareil)

```
1. Bloquer YouTube dans CELLGUARD.
2. Désactiver le Wi-Fi, ouvrir YouTube  → aucune connexion cellulaire.
3. Réactiver le Wi-Fi, ouvrir YouTube   → fonctionne normalement.
4. Ouvrir Chrome (autorisé) en cellulaire → fonctionne normalement.
```

---

## 7. Récupération d'urgence

Trois moyens, du plus simple au plus radical :

1. **Application** : accueil → bouton **Urgence** (ou Réglages → Désactiver toutes
   les restrictions). Seules les chaînes CELLGUARD sont retirées.
2. **Magisk** : bouton d'action du module (`action.sh`) → arrêt immédiat.
3. **ADB / shell root** :
   ```sh
   su -c '/data/adb/modules/cellguard/bin/cellguardctl panic'
   ```

Détails et procédure de désinstallation complète :
[docs/RECUPERATION.md](docs/RECUPERATION.md).

---

## 8. Compilation depuis les sources

```bash
cd cellguard
export ANDROID_HOME=/chemin/vers/android-sdk
./gradlew :app:assembleRelease :app:testDebugUnitTest :app:collectDist
```

ou avec le script fourni :

```bash
cd cellguard && ANDROID_HOME=/chemin/vers/android-sdk ./tools/build-all.sh
```

Sorties :
- `app/build/outputs/apk/release/app-release.apk` — signé **uniquement** si
  `CELLGUARD_KEYSTORE` (ou `signing/keystore.properties`) est fourni ; sinon
  `app-release-unsigned.apk`
- `app/build/outputs/module/cellguard-module.zip`
- `dist/cellguard-<version>.apk`
- `dist/cellguard-module.zip`

La clé de release n'est **jamais** dans le dépôt. Fournir au build
`CELLGUARD_KEYSTORE`, `CELLGUARD_KEYSTORE_PASSWORD`, `CELLGUARD_KEY_ALIAS` et
`CELLGUARD_KEY_PASSWORD` (ou un `signing/keystore.properties` local ignoré par
Git). Sans clé, le script refuse de produire une release non signée. Détails :
[docs/SECURITY.md](docs/SECURITY.md).

---

## 9. Livrables et empreintes

| Fichier | Rôle |
|---|---|
| `dist/cellguard-1.0.12.apk` | Application signée (interface + installeur de module) — **version courante** |
| `dist/cellguard-module.zip` | Module Magisk (moteur root), `version=1.0.12` |
| `dist/SHA256SUMS` | Empreintes SHA-256 des deux fichiers |
| `dist/cellguard-1.0.7.apk` | Version précédente publiée, conservée pour l'historique |
| [Release GitHub](https://github.com/limonadeneon999-ux/wow/releases/tag/cellguard-v1.0.12) | Même APK et ZIP en pièces jointes téléchargeables |
| `docs/` | Documentation complète |
| `engine-tests/` | Harnais de test du moteur |
| `app/src/test/` | Tests unitaires JVM |

Les empreintes exactes sont dans [`dist/SHA256SUMS`](dist/SHA256SUMS) et
reproduites dans [docs/TESTS.md](docs/TESTS.md).

---

## 10. Documentation

| Document | Contenu |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Choix techniques, moteur, flux de données, sécurité |
| [docs/INSTALLATION.md](docs/INSTALLATION.md) | Installation, mise à jour, signature, compilation |
| [docs/UTILISATION.md](docs/UTILISATION.md) | Guide d'utilisation écran par écran |
| [docs/RECUPERATION.md](docs/RECUPERATION.md) | Arrêt d'urgence, désinstallation, dépannage |
| [docs/TESTS.md](docs/TESTS.md) | Rapport de tests honnête (faits / non faits) |
| [docs/SECURITY.md](docs/SECURITY.md) | Clé compromise, migration 1.0.0 → 1.0.1, politique de signature |
| [docs/LIMITES.md](docs/LIMITES.md) | Limites connues et compatibilité |
| [AGENTS.md](AGENTS.md) | Notes techniques pour les prochaines sessions de développement |

---

## 11. Limites principales

- **VPN** : le trafic relayé par un VPN peut échapper au filtrage par UID.
  L'application le signale dans le tableau de bord et le diagnostic.
- **UID partagés** : plusieurs applications partageant un UID sont filtrées ensemble
  (indiqué dans la liste et les détails).
- **Private DNS / DoT** n'est pas filtré séparément : le blocage se fait par UID,
  donc l'application bloquée perd bien tout accès.
- **Tests sur appareil physique non réalisés** dans cet environnement.
- **La 1.0.1 ne met pas à jour la 1.0.0 en place** (changement de clé de
  signature) : voir la procédure de migration dans [docs/SECURITY.md](docs/SECURITY.md).
- Interface en français uniquement (pas d'internationalisation).

Liste complète : [docs/LIMITES.md](docs/LIMITES.md).

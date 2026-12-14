# CELLGUARD — Architecture technique

## 1. Décision d'architecture

Deux options étaient possibles :

- **A. APK root pure** : l'application demande `su` et exécute iptables elle-même.
- **B. APK + module Magisk** : l'APK est l'interface, le module porte le moteur.

CELLGUARD combine les deux, avec une règle stricte : **un seul moteur**.

| Besoin | APK seul | Module seul | Combinaison retenue |
|---|---|---|---|
| Application des règles | possible | possible | moteur root unique |
| Persistance au boot | nécessite un service APK | native (`service.sh`) | module |
| Survie à la fermeture de l'APK | dépend du processus | oui (noyau + démon) | module |
| Interface riche | native | non | APK |
| Mise à jour de l'interface | simple | non | APK |
| Récupération d'urgence | app | bouton Magisk + script | les deux |

L'APK **ne touche jamais iptables**. Il écrit un état désiré et appelle le
moteur ; c'est le moteur qui construit, vérifie et persiste les règles. Il n'y a
donc aucun risque de deux moteurs qui se contredisent.

Le module est **embarqué dans l'APK** (`assets/cellguard-module.zip`, généré par
Gradle) : l'utilisateur peut installer le moteur depuis l'application, sans
passer par l'application Magisk. Le même ZIP est publié dans `dist/`.

---

## 2. Moteur de filtrage

### 2.1 Chaînes dédiées

```
filter/OUTPUT
 ├─ -j CELLGUARD4_A     (ou CELLGUARD4_B)   ← un seul jump actif par famille
 └─ … règles Android / netd / autres modules, jamais modifiées

CELLGUARD4_A / CELLGUARD4_B :
  -A CELLGUARD4_x -m owner --uid-owner 10123 -o rmnet_data0 -j REJECT --reject-with icmp-port-unreachable
  -A CELLGUARD4_x -m owner --uid-owner 10123 -o rmnet_data1 -j REJECT …
  -A CELLGUARD4_x -m owner --uid-owner 10500 -o rmnet_data0 -j REJECT …
  …

CELLGUARD6_A / CELLGUARD6_B : idem avec icmp6-port-unreachable
```

Points clés :

- **Aucune règle Android n'est lue, modifiée ou supprimée.** Le moteur ne fait
  qu'insérer/supprimer son propre jump dans `OUTPUT`.
- **Aucun `iptables -F` global**, aucune commande de vidage de chaîne système.
- Le jump est inséré en **position 1** de `OUTPUT` pour passer avant les règles
  qui pourraient accepter le trafic.
- Le match combine **UID** et **interface de sortie** : le trafic Wi-Fi
  (`wlan0`) ne correspond jamais, donc le Wi-Fi reste intact.

### 2.2 Double buffer et atomicité

Pour éviter un trou de filtrage pendant une mise à jour :

1. la chaîne inactive (`_B` si `_A` est active) est vidée puis reconstruite ;
2. le jump vers la nouvelle chaîne est inséré (les deux jumps coexistent un instant,
   donc union des règles — jamais de trou) ;
3. l'ancien jump est supprimé ;
4. l'ancienne chaîne est vidée.

La reconstruction est vérifiée (nombre de règles) **avant** la bascule.

### 2.3 Application et vérification

`cellguardctl apply` :

1. verrou fichier (`link(2)`, propriétaire `pid` + heure de démarrage) contre les
   applications concurrentes APK/démon ;
2. résolution des binaires (`iptables`, `ip6tables`, fallback `-legacy`) ;
3. lecture validée de `rules.conf` (en-tête `CELLGUARD 1`, `enabled`, `mode`,
   `blocked=UID` uniquement, UID applicatifs uniquement) ;
4. lecture des interfaces : `interfaces.conf` (rapportées par l'APK) **plus**
   découverte `/sys/class/net` (`rmnet*`, `ccmni*`, `pdp*`, `wwan*`, `seth*`,
   `v4-rmnet*`, `clat*`) ;
5. si désactivé → retrait propre ; si aucune interface → **avertissement**, règles
   existantes conservées (jamais de blocage d'interface inconnue) ;
6. si la signature `mode|uids|ifaces` est inchangée et que les règles sont
   intactes → retour immédiat (aucune écriture, aucun accès disque inutile) ;
7. sinon construction + bascule + vérification ;
8. écriture de `applied.sig`, `last_apply`, suppression de `last_error`.

Sortie standard : clé=valeur (`enabled=1`, `rules_v4=6`, `jump_v6=1`, …)
terminée par `RESULT=ok` ou `RESULT=error` + `ERROR=<code>`.

L'APK **recalcule** l'attendu (`uids × interfaces`) et compare aux compteurs
réellement présents. Une modification n'est déclarée réussie que si :

- `RESULT=ok` ;
- le nombre d'UID bloqués correspond ;
- `rules_v4 == rules_v6 == uids × interfaces` ;
- les deux jumps sont présents (famille disponible).

### 2.3.1 Mise à jour transactionnelle de la configuration

`cellguardctl sync <fichier>` ne remplace **jamais** `rules.conf` avant d'avoir
prouvé que le noyau a accepté la nouvelle configuration :

1. validation stricte du candidat (en-tête, `enabled`, `mode`, UID applicatifs) ;
2. copie du candidat dans `rules.pending` (fichier de staging en `0600`) ;
3. application **depuis le staging** : `rules.conf` reste intact ;
4. si le noyau accepte et que les compteurs correspondent →
   `mv rules.pending rules.conf` (promotion atomique) ;
5. sinon → suppression du staging, **ré-application de `rules.conf`** (retour à
   l'état précédent), sortie `RESULT=error`, `ERROR=<cause>`, `ROLLBACK=ok|failed`.

Cas couverts :

| Panne | Comportement |
|---|---|
| IPv4 échoue | aucune règle modifiée ; l'ancienne chaîne reste devant le trafic |
| IPv4 réussit, IPv6 échoue | la famille IPv6 est restaurée par ré-application ; les deux familles reviennent à l'état précédent |
| bascule du jump échoue | l'ancienne chaîne est toujours référencée par `OUTPUT` |
| `rules.conf` ne peut pas être écrit | les règles non validées sont **retirées** : le moteur ne garde jamais une configuration qu'il ne peut pas prouver |
| candidat orphelin (crash) | le démon ne lit que `rules.conf` et supprime tout `rules.pending` au prochain `apply` |

Le démon ne lit **que** `rules.conf` : une configuration rejetée ne peut donc
jamais être ré-appliquée plus tard.

En cas d'échec, l'APK restaure l'état précédent dans DataStore, vérifie que le
moteur correspond bien à cet état (`configMatches`) et affiche l'erreur :
l'interface ne ment jamais sur l'état du noyau.

### 2.3.2 États de protection : chacun doit être prouvé

L'interface n'affiche que des états dérivés du statut **vérifié**. La preuve
croise trois sources : la configuration enregistrée (DataStore), les
applications installées (UID réels) et le noyau (contenu des règles).

`ProtectionEvaluator.expectedUids(rules, apps)` calcule les UID **distincts**
réellement attendus : les applications installées dont le package est bloqué.
C'est la même fonction qui construit la liste envoyée au moteur — les deux ne
peuvent pas diverger. Une configuration désactivée ne demande **aucun** UID.

| État | Condition (toutes obligatoires) | Affichage |
|---|---|---|
| `CHECKING` | aucune vérification complète n'a encore abouti (démarrage, réouverture après erreur) | gris « VÉRIFICATION » |
| `ACTIVE` | moteur joignable et module installé ; `enabled=1` ; même mode que la demande ; au moins une interface cellulaire ; `blocked_uids == UID attendus` ; pour **chaque** famille : un seul jump depuis `OUTPUT` vers une chaîne CELLGUARD, aucune règle dans l'autre chaîne, et les règles de la chaîne active **identiques champ par champ** aux règles attendues (UID, interface, cible, `reject-with`, ordre) | turquoise « ACTIVE » |
| `PENDING` | configuration enregistrée mais moteur pas encore aligné (`enabled=0`), ou aucune interface cellulaire | ambre « EN ATTENTE » + explication |
| `ERROR` | dernier apply refusé, moteur injoignable, module absent alors que la protection est demandée, backend IPv4 **ou** IPv6 absent, mode divergent, nombre d'UID divergent, **règles différentes, manquantes, en trop, dupliquées, réordonnées ou illisibles**, jump absent/dupliqué/mal formé, règles résiduelles, désactivation non vérifiée | rouge « ERREUR » + explication précise |
| `OFF` | moteur joignable ; `enabled=0` ; `blocked_uids == 0` ; zéro règle IPv4 et IPv6 ; aucun jump CELLGUARD | gris « INACTIVE » |

Deux asymétries assumées, écrites ici pour ne pas les redécouvrir :

- **Famille absente = `ERROR`, jamais « sûr ».** Si `iptables` manque, le trafic
  IPv4 des applications bloquées ne serait pas filtré ; l'afficher `ACTIVE`
  serait un mensonge. Une famille manquante n'est acceptée que pour `OFF`, où
  elle prouve au contraire qu'aucune règle ne peut exister.
- **`OFF` n'est pas « je n'ai pas regardé ».** Moteur injoignable, ou règles
  résiduelles alors que la protection est désactivée ⇒ `ERROR`. Le module absent
  ne prouve rien par lui-même : `OFF` exige, **famille par famille**,
  `RuleVerifier.checkEmpty()` — backend joignable, listing lisible, aucune règle
  non analysée (`U|`), aucun jump CELLGUARD direct **ou indirect** (`F|`), aucune
  chaîne résiduelle. Si l'une de ces preuves manque : `ERROR`.

### 2.3.2.1 Une preuve ne survit pas à un changement de réseau (1.0.8)

La source de vérité est `EngineCoordinator.protection`, pas l'écran. Trois
règles garantissent qu'aucun état périmé ne peut y rester :

1. **Invalidation immédiate.** `onNetworkChanged()` incrémente
   `networkGeneration` et rétrograde `ACTIVE`/`OFF` en `CHECKING` avant même de
   lancer la vérification : un état qui décrit un réseau disparu n'est plus
   affiché.
2. **Preuve liée à une génération.** Chaque opération capture la génération à son
   entrée ; `publish()` refuse de publier `ACTIVE`/`OFF` si la génération a changé
   entre-temps (une réponse lente obtenue avant l'événement ne peut pas écraser
   une vérification plus récente).
3. **Un seul chemin réseau.** `AppContainer` appelle `refresh()` : `CHECKING` →
   synchronisation des interfaces → **nouveau statut moteur** (relu après la
   poussée) → réévaluation. La méthode publique `syncInterfaces()` a été
   supprimée pour qu'aucun appelant ne puisse synchroniser sans réévaluer.

Les événements rapprochés sont sérialisés par le `Mutex` du coordonnateur et par
`collectLatest` côté collecteur : la dernière vérification lancée est la dernière
à publier.

#### Une invalidation qui échoue détruit la preuve (1.0.12)

`NetworkEventPipeline` (1.0.10) sépare deux responsabilités : chaque événement
est **invalidé** par un collecteur dédié (aucun événement n'est perdu), puis la
dernière valeur seulement est **vérifiée**, par un `StateFlow` confiné. Il ne
disait rien de l'échec de l'invalidation. Un `onNetworkChanged()` qui lève
laissait la preuve précédente à l'écran : elle décrivait le réseau d'avant, et la
vérification suivante pouvait la republier.

Le pipeline publie désormais deux issues explicites :

- `onInvalidationFailed(info, error)` : l'événement n'est **pas** transmis au
  vérificateur (une vérification publierait un état que la preuve invalidée
  n'autorisait pas) ; le collecteur continue, l'événement suivant repart.
- `onVerificationFailed(info, error)` : une vérification qui lève ne laisse pas
  l'état sur `CHECKING` ; il devient `ERROR`.

`EngineCoordinator` traduit la première en `proofLost = true`,
`networkGeneration++`, `ERROR` / `NETWORK_INVALIDATION_FAILED` :

- `publish()` refuse toute publication tant que `proofLost` est vrai : une
  vérification déjà en vol, autorisée par la génération capturée **avant**
  l'échec, ne peut plus republier `ACTIVE`.
- `beginCheck()` remet `proofLost` à faux : une nouvelle vérification est une
  tentative neuve, qui décide par son propre résultat.

Une `CancellationException` n'est propagée que si le collecteur est réellement
annulé (`currentCoroutineContext().isActive` est faux) ; une annulation levée
*par* l'invalidation (délai imbriqué) est un échec ordinaire, pas un arrêt.

Chaque état `PENDING`/`ERROR` porte une `ProtectionIssue` (`MODE_MISMATCH`,
`RULES_MISMATCH`, `RULE_ORDER_MISMATCH`, `JUMP_DUPLICATED`,
`DISABLE_NOT_VERIFIED`, …) que l'interface traduit en une phrase. Le bandeau du
tableau de bord ajoute les compteurs réels du noyau quand ils expliquent
l'écart.

### 2.3.3 Comparaison exacte des règles

Compter les règles ne prouve pas leur contenu. Le moteur expose donc le contenu
réel de ses chaînes, dans un format canonique indépendant de la mise en forme
d'`iptables` :

```
RESULT=ok
proto=2                                   version du protocole (depuis 1.0.6)
R|<famille>|<chaîne>|<uid>|<interface>|<cible>|<reject-with>
J|<famille>|<origine>|<cible>|<position>|<action>|<condition>
F|<famille>|<origine>|<cible>|<position>  renvoi externe vers une chaîne CELLGUARD
C|<famille>|<chaîne>                      chaîne CELLGUARD réellement présente
U|<famille>|<chaîne>|<ligne brute>        règle de forme inconnue
rules_dump_<famille>=0|1                  le listing a-t-il pu être lu
END=ok                                    fin explicite de la réponse
```

La grammaire de `R|` est stricte : une règle dont la ligne `iptables -S` contient
une condition supplémentaire (`-s`, `-d`, `-p`, `!`, `--dport`…), une cible autre
que `REJECT`/`DROP` ou un `reject-with` incohérent n'est **pas** décrite : elle
est signalée en `U|` et rend sa famille non vérifiable. De même, `J|` porte la
position réelle du renvoi dans `OUTPUT` : un renvoi précédé d'une autre règle
n'est pas une protection (cette règle peut accepter le trafic sans passer par
CELLGUARD).

`cellguardctl` produit ces lignes en analysant sa propre sortie `iptables -S`
(awk, champ par champ) : l'application ne dépend jamais de l'espacement.

Côté application, `RuleVerifier` reconstruit les règles attendues avec la même
règle que le moteur (`RuleVerifier.expected` : UID puis interface, cible `REJECT`/`DROP`,
code ICMPv4/v6) et compare :

1. le protocole est v2 et la réponse se termine par `END=ok` ;
2. les deux backends (`iptables` **et** `ip6tables`) répondent — un backend
   absent n'est pas une famille vide, c'est une preuve manquante ;
3. la famille est lisible, aucune règle de forme inconnue ;
4. exactement un jump `OUTPUT -> CELLGUARDn_A|B`, **en position 1**, sans
   condition, et aucune chaîne `CELLGUARD*` inconnue ni renvoi externe ;
5. aucune règle dans l'autre chaîne (résidu) ;
6. même nombre de règles ;
7. même ensemble (détecte manquante, en trop, dupliquée, mauvais champ) ;
8. même ordre (une chaîne écrite par CELLGUARD est déterministe).

Toute différence ⇒ `ERROR`. `ACTIVE` n'est jamais atteint par approximation.

### 2.3.4 Transactions vérifiées

Une modification n'est promue dans DataStore qu'après preuve :

1. configuration candidate écrite dans le cache ;
2. `cellguardctl sync` valide, applique, puis promeut ;
3. l'application relit le statut complet (règles incluses) ;
4. `ApplyVerifier` (comptage) **et** `proven()` (structure) doivent réussir ;
5. seulement alors `rulesRepository.replace(next)`.

En cas d'échec, la configuration précédente est repoussée et **re-vérifiée
structurellement** : `restored` n'est vrai que si le noyau prouve l'état
précédent. Sinon le journal indique « RESTAURATION IMPOSSIBLE » et l'état reste
`ERROR`.

### 2.4 Démon `cellguardd`

Boucle de 15 s, volontairement légère :

- calcule une signature bon marché (liste `/sys/class/net`, `cksum` des fichiers
  de configuration) ;
- ré-applique uniquement si la signature change ;
- sinon vérifie/répare toutes les 4 itérations (~20 s), ce qui est un simple
  `iptables -S` quand tout est intact ;
- écrit un heartbeat au maximum une fois par minute (usure flash maîtrisée) ;
- s'arrête proprement sur `stop` (fichier sentinelle + TERM).

L'APK fournit aussi des événements : `ConnectivityManager.NetworkCallback`
déclenche `cellguardctl interfaces …` puis `apply` dès qu'une interface
cellulaire apparaît ou change.

### 2.5 Démarrage et persistance

| Moment | Action |
|---|---|
| `post-fs-data.sh` | crée `/data/adb/cellguard` (700) |
| `service.sh` | attend `sys.boot_completed`, +8 s pour la radio, démarre le démon, `apply force` |
| APK au lancement | `status`, `interfaces`, `sync` (réconciliation) |
| Changement réseau | callback → `interfaces` → `apply` |
| Installation/désinstallation d'app | `PackageMonitor` → recalcul des UID → `apply` |
| Écran éteint / app fermée | aucune action nécessaire : les règles sont dans le noyau |

### 2.6 Arrêt d'urgence

`cellguardctl panic` :

- supprime les jumps CELLGUARD des deux familles ;
- vide et supprime les quatre chaînes CELLGUARD ;
- passe `enabled=0` dans `rules.conf` ;
- supprime `applied.sig` ;
- **vérifie** qu'aucun jump CELLGUARD ne subsiste ;
- retourne `RESULT=ok` ou `ERROR=residual_rules`.

Aucune autre chaîne n'est touchée. L'APK remet également son propre drapeau
`enabled` à `false` pour éviter une réactivation au prochain rafraîchissement.

### 2.7 Installation / désinstallation du module

- `cellguard-install.sh` (extrait du ZIP par l'APK) : vérifie le SHA-256 fourni
  par l'APK, déplie dans `cellguard.new`, valide `module.prop`/binaires, arrête
  l'ancien moteur, échange les répertoires, redémarre, réapplique.
- `uninstall.sh` (Magisk) : `panic`, arrêt du démon, retrait de toute chaîne
  résiduelle, suppression de `/data/adb/cellguard`. L'appareil revient à l'état
  antérieur.

---

## 3. Application Android

### 3.1 Couches

```
core/model      Modèles immuables (AppEntry, RuleSet, EngineStatus, …)
core/engine     Construction/parsing du protocole texte du moteur (pur, testable)
core/util       Validation UID, applications critiques, requêtes de liste, erreurs
data/root       RootShell : unique point d'exécution su (timeout, capture)
data/engine     EngineRepository (pont) + EngineCoordinator (orchestration, vérif)
data/repo       AppRepository, RulesRepository, SettingsRepository,
                JournalRepository, PackageMonitor
data/net        NetworkMonitor (ConnectivityManager, LinkProperties, téléphonie)
di              AppContainer (composition manuelle, pas de framework DI)
ui/theme        Palette, typographies, thème Material 3 clair/sombre/dynamique
ui/components   Composants premium (cartes, switch, anneau, snackbar, barre)
ui/icons        Jeu d'icônes vectorielles local
ui/screens      dashboard, apps, activity, settings, diagnostics (+ ViewModels)
ui/navigation   Onglets, transitions, gestion du retour
```

Aucune dépendance à un framework d'injection : `AppContainer` instancie les
dépendances une fois par processus et les injecte aux ViewModels via une factory.

### 3.2 Flux d'une modification

```
Utilisateur touche l'interrupteur
  → AppsViewModel.toggle(entry, allow)
      → EngineCoordinator.mutate(apps) { rules -> rules +/− package }
          → lecture de la configuration validée (DataStore)
          → NetworkMonitor.cellularInterfaces()  (fraîcheur des interfaces)
          → EngineRepository.sync(candidat)      (staging + su)
              → cellguardctl sync <fichier>      (transaction, rollback moteur)
          → RuleTransaction.decide(...)          (commit ou restauration)
          → si vérifié : DataStore.replace(candidat)   ← seule écriture
          → sinon : DataStore inchangé, moteur déjà revenu à l'état précédent
      → si succès : journal + bandeau avec « Annuler »
      → si échec : message d'erreur + état précédent conservé
```

DataStore n'est écrit **qu'après** vérification : il n'existe plus de fenêtre où
l'interface annonce une règle que le moteur n'applique pas. Toute la chaîne est
sérialisée par un `Mutex` : deux modifications rapides ne peuvent pas se
chevaucher.

Adoption au démarrage : si DataStore est vide alors que le moteur applique encore
des règles (réinstallation, données effacées, migration de signature), l'app
relit `cellguardctl dump` et reprend les UID bloqués au lieu de les effacer.

### 3.3 Détection réseau

`NetworkMonitor` s'appuie sur `ConnectivityManager` :

- `NetworkCallback` (available/lost/capabilities/linkProperties) → flux `NetInfo` ;
- `NetworkCapabilities` → transport (cellulaire, Wi-Fi, VPN, Ethernet, Bluetooth) ;
- `LinkProperties` → interface active, adresses IPv4/IPv6 ;
- `TelephonyManager.dataNetworkType` → technologie affichée (5G/LTE/3G/2G) ;
- détection d'un VPN actif parmi tous les réseaux.

Les interfaces **cellulaires** sont collectées via
`allNetworks` + `TRANSPORT_CELLULAR` + `LinkProperties.interfaceName`, sans
supposer un nom particulier (`rmnet`, `ccmni`, `v4-rmnet`…).

### 3.3.1 Ce que le protocole doit contenir (1.0.8)

Un statut n'est utilisable que s'il est **complet** : toutes les clés
obligatoires présentes une seule fois, aucune valeur hors protocole. Depuis la
1.0.8, `snapshot` et `interfaces_source` en font partie :

| Clé | Valeurs acceptées | Pourquoi |
|---|---|---|
| `snapshot` | `stable`, `racy` | `racy` = listing pris hors verrou ; une valeur absente ou inconnue n'est **jamais** « stable » |
| `interfaces_source` | `app`, `sysfs`, `invalid` | valeurs réellement émises par `cellguardctl` ; `invalid` interdit `ACTIVE` |

Toute autre valeur atterrit dans `invalidKeys` et rend la réponse inutilisable
(`PROTOCOL_VALUE_INVALID`) au lieu d'être convertie en valeur par défaut. Les
compteurs doivent être des entiers positifs : `rules_v4=-1` ou `rules_v4=?` ne
valent pas zéro. Conséquence assumée : un module antérieur à la 1.0.6 est refusé
(`PROTOCOL_INCOMPLETE`).

### 3.4 Persistance locale

| Donnée | Stockage |
|---|---|
| Règles (activé, mode, packages bloqués) | DataStore Preferences `cellguard_rules` |
| Réglages UI | DataStore Preferences `cellguard_settings` |
| Journal d'activité | `filesDir/journal.jsonl` (JSON Lines, 500 entrées max) |
| Configuration moteur | `/data/adb/cellguard/` (root, 700/600) |

Aucune donnée personnelle, aucun identifiant, aucune télémétrie, aucun réseau
sortant : tout est local.

### 3.5 Sécurité applicative

- `RootShell` est le seul endroit qui exécute `su`. Les commandes sont des
  constantes ; les seules valeurs interpolées sont des chemins d'application
  vérifiés par expression régulière, des noms d'interface validés
  (`[A-Za-z0-9_.-]{1,15}`) et des UID entiers validés.
- Le contenu de `rules.conf` est généré par `RuleConfigBuilder` (UID triés,
  dédupliqués, filtrés) puis **revalidé** côté moteur.
- `CriticalApps` protège les composants indispensables et CELLGUARD lui-même ;
  tout UID non applicatif est verrouillé dans l'interface.
- R8/ProGuard activé en release ; export de fichiers via Storage Access Framework
  uniquement (pas de permission de stockage).
- Aucune permission réseau : l'application n'a pas `INTERNET`. Seules
  `QUERY_ALL_PACKAGES`, `ACCESS_NETWORK_STATE` et `READ_BASIC_PHONE_STATE`
  (permission normale, uniquement pour afficher 5G/LTE) sont demandées.
- **Source de vérité** : l'APK détient la configuration voulue (DataStore) ; le
  moteur conserve le dernier état appliqué dans `/data/adb/cellguard` pour
  survivre au redémarrage. Au lancement, l'APK réconcilie les deux (il réécrit
  la configuration du moteur).

---

### 3.6 Une commande annulée possède tout ce qu'elle a lancé (1.0.12)

`RootShell` exécute chaque commande root dans son propre processus et la marque
(`CELLGUARD_EXEC=<jeton>`, exporté). Une annulation ou un délai doit laisser la
table vide, pas seulement le processus principal.

Deux mécanismes, parce qu'aucun ne suffit seul :

1. **Le marqueur.** `/proc/<pid>/environ` contient l'environnement **reçu à
   `exec`**. Un processus qui n'a fait que `fork` (un sous-shell, un `cmd &`)
   hérite de la mémoire du parent mais pas de cette région : il ne porte jamais
   le marqueur. Le marqueur ne couvre donc que les descendants qui ont été
   `exec`és.
2. **L'arbre.** Les liens parent/enfant de `/proc/<pid>/stat` couvrent les
   descendants `fork`és — mais seulement tant que le parent existe : après sa
   mort ils sont réattachés au PID 1 et le lien est perdu.

L'ordre est donc imposé :

```
kill -STOP <pid>        # la commande ne peut plus créer de processus
  → résolution de l'arbre par PPID (lecture seule de /proc, sans fork)
  → kill -9 de l'arbre, puis des porteurs du marqueur
  → recomptage (ALIVE=<n>) : un survivant vivant (hors zombie) est compté
```

Le décompte est refait jusqu'à cinq fois à 100 ms d'intervalle avant de conclure,
pour ne pas confondre « tué » et « en train de mourir ». Le verdict est
`STOPPED` (`ALIVE=0`), `STILL_ALIVE` (`ALIVE=<n>`), `NOT_STOPPED` (la sonde
n'a pas rendu son verdict dans le budget) ou `UNKNOWN` (`ALIVE=?`, table
illisible). Seul `STOPPED` vaut `descendantsGone` ; tout le reste interdit de
lire la sortie de la commande comme son dernier mot.

Une commande qui se termine **d'elle-même** est exemptée : le processus
d'arrière-plan qu'elle a lancé volontairement (le démon) n'est pas un orphelin.

## 4. Pourquoi pas nftables ou eBPF ?

- **nftables** : présent sur certains noyaux récents mais pas exposé de façon
  fiable sur Android stock ; le parc dépend d'`iptables`/`ip6tables` (netd).
  L'implémenter aurait ajouté un second moteur à maintenir sans bénéfice de
  fiabilité sur le Pixel de référence.
- **eBPF / netd** : les programmes eBPF d'Android appartiennent à netd et sont
  rechargés par le système ; les modifier revient à s'attaquer à un composant
  système critique, avec un risque élevé de conflit et de casse. Cela viole la
  règle « ne jamais détruire les règles d'Android ».
- **iptables** reste l'interface stable, scriptable et réversible pour un filtrage
  `owner` + interface de sortie, avec un comportement identique en IPv4 et IPv6.

Le moteur vérifie la disponibilité des binaires au démarrage et signale
`no_iptables` plutôt que d'échouer silencieusement.

---

## 5. Modèle de défaillance

| Panne | Comportement |
|---|---|
| `su` refusé | statut `reachable=false`, message explicite, aucune règle appliquée |
| Module absent | carte d'installation, aucune commande moteur |
| `iptables` absent | `RESULT=error ERROR=no_iptables`, règles précédentes intactes |
| Interface cellulaire inconnue | avertissement `no_cell_interface`, **aucun blocage aveugle** |
| Échec partiel de construction | ancienne chaîne toujours active (bascule non effectuée) |
| Règles effacées par un tiers | démon détecte et réapplique (≤ 20 s) |
| APK tuée | aucune incidence, le noyau applique |
| Redémarrage | `service.sh` restaure, démon répare |
| Corruption de `rules.conf` | moteur retire ses règles et signale `config_*` |

---

## 6. Performances

- Aucun service Android permanent, aucun wake-lock, aucun polling réseau côté APK.
- Le démon dort **15 s** entre deux itérations, ne calcule la signature des
  fichiers de configuration qu'une fois par minute (mtime+taille, un seul fork)
  et ne vérifie l'intégrité des règles que toutes les 90 s. Le heartbeat est
  écrit une fois par minute. Les changements venant de l'application sont
  appliqués immédiatement par l'application elle-même : le démon n'est qu'un
  filet de sécurité.
- Un apply inchangé coûte deux `iptables -S` et zéro écriture.
- L'APK ne charge les icônes qu'à la demande, avec cache LRU (160 entrées).
- Le build release fait ~2,85 Mo (R8 + ressources réduites).

# Rapport de tests

Ce document distingue strictement :

1. ce qui a été **exécuté et réussi** dans l'environnement de développement ;
2. ce qui a été **vérifié statiquement** (compilation, inspection de l'APK) ;
3. ce qui **n'a pas pu être testé** faute de matériel.

> Aucun test sur téléphone physique n'a été réalisé : l'environnement de
> développement ne dispose d'aucun appareil Android ni d'émulateur avec noyau
> rooté et iptables. Les tests marqués « à valider sur appareil » dans la
> section 5 n'ont donc **pas** été exécutés.

---

## 1. Tests unitaires JVM (exécutés)

Commande :

```bash
./gradlew :app:testDebugUnitTest
```

Résultat : **280 tests, 280 réussis, 0 échec** (BUILD SUCCESSFUL, 1.0.14).

| Classe | Couverture |
|---|---|
| `UidValidatorTest` (4) | UID applicatifs, UID multi-utilisateur, rejet root/système/isolé, validation des noms d'interface |
| `RuleConfigBuilderTest` (4) | en-tête et drapeaux, configuration désactivée, tri/déduplication/validation des UID, terminaison des lignes |
| `EngineStatusParserTest` (28) | statut complet avec protocole 2, `END=ok`, chaînes et jumps positionnés ; réponse sans `END` ⇒ `complete=false` ; absence de `proto` ⇒ 0 ; mode inconnu/vide/absent ⇒ `null` (jamais deviné) ; jump avec position/action/condition ; **ancienne ligne `J` sans position ⇒ illisible** ; règle avec champ en trop, `reject-with` incohérent ou UID non applicatif ⇒ illisible ; règle `DROP` sans `reject-with` ; renvoi externe `F` ; ligne `C` inconnue ; parsing `RESULT`/`ERROR` |
| `AppQueryTest` (7) | tri alphabétique, recherche nom/package, filtres bloquées/autorisées, portée système/utilisateur, masquage des composants système, tris bloquées/autorisation d'abord, filtres combinés |
| `CriticalAppsTest` (4) | protection téléphonie/System UI/réseau/IMS, auto-protection, applications normales modifiables, GMS sensible mais non protégé |
| `ApplyVerifierTest` (11) | vérification post-application : comptage exact par UID et par interface, commande en échec, jump manquant, **famille absente ⇒ refusée**, état désactivé sans chaîne résiduelle, zéro UID, **aucune interface n'est pas une preuve**, réponse incomplète ou protocole ancien refusés, nombre d'UID incohérent |
| `RuleTransactionTest` (8) | décision transactionnelle : candidat vérifié → commit ; échec IPv4 avec moteur déjà revenu à l'état précédent → pas de seconde poussée ; jump IPv6 manquant ou application partielle → restauration explicite demandée ; changement de mode non appliqué → restauration ; désactivation attendant zéro règle ; cohérence `enabled`/`mode`/nombre d'UID **et** règles réellement installées |
| `ProtectionStateTest` (59) | état initial `CHECKING` ; `ACTIVE` exige : même mode, `blocked_uids == UID attendus`, et **règles structurellement identiques** dans les deux familles ; une règle fausse, manquante, réordonnée ou illisible → `ERROR` ; une seule famille incorrecte suffit ; changement d'interface ou d'UID → `ERROR` ; mode divergent, backend absent, désactivation non vérifiée, moteur injoignable → `ERROR` avec la bonne `ProtectionIssue` ; `OFF` seulement si `enabled=0`, zéro UID, zéro règle et aucun jump ; module absent ⇒ `ERROR` si protection demandée, et `OFF` **seulement** sur un noyau prouvé propre (deux familles lisibles, aucune règle/chaîne/jump) ; liste d'interfaces du moteur invalide ⇒ `INTERFACE_SOURCE_INVALID` ; valeur hors protocole ⇒ `PROTOCOL_VALUE_INVALID` ; reprise après redémarrage du démon ; **réponse incomplète, module trop ancien, jump non prioritaire, chaîne CELLGUARD inconnue, interfaces non confirmées ⇒ `ERROR`** |
| `RuleVerifierTest` (24) | comparaison exacte : règle manquante, en trop, dupliquée, mauvais UID, mauvaise interface, mauvaise cible, mauvais `reject-with`, mauvaise chaîne, ordre différent, REJECT↔DROP croisés, jump absent/dupliqué/mal formé, règle résiduelle dans la chaîne inactive, famille illisible, forme de règle inconnue, code ICMPv6, `checkEmpty` (noyau propre, résiduel, **backend absent ⇒ refus**, listing illisible) |
| `EngineDumpParserTest` (6) | extraction des UID bloqués du `dump` (section config uniquement) ; section absente, dump tronqué, entrée malformée, doublon, UID non applicatif ou ligne inconnue ⇒ **inconnu** (`null`), jamais une liste vide ; configuration réellement vide ⇒ liste vide |
| `ProtocolStrictnessTest` (13) | réponse complète ⇒ `ACTIVE` ; clé dupliquée, clé obligatoire absente, réponse tronquée ⇒ `PROTOCOL_INCOMPLETE` ; protocole supérieur ⇒ `PROTOCOL_UNSUPPORTED` (jamais interprété), protocole inférieur ou absent ⇒ `MODULE_OUTDATED` ; `config_error` ⇒ `CONFIG_INVALID` ; `snapshot=racy` ⇒ `SNAPSHOT_UNSTABLE` ; famille illisible jamais comptée vide ; source des interfaces exposée |
| `EngineRepositoryInstallTest` (7) | verdict de l'installeur : succès complet accepté ; sortie tronquée, expiration, code non nul ou réponse ambiguë ⇒ échec ; commande annulée dont un descendant survit ⇒ `descendants_still_alive`, jamais un succès |
| `RootShellCleanupTest` (15) | nettoyage d'arbre : l'identité du processus est celle lue **au lancement** (vide ou non numérique ⇒ jamais comparée, aucun gel) ; `IDENTITY=gone` (finie d'elle-même) et `IDENTITY=0` (numéro réutilisé, ni gelé ni tué) laissent le balayage par marqueur faire la preuve ; `IDENTITY=?`, gel raté, table illisible ou sonde inachevée ⇒ jamais `STOPPED` ; un processus étranger dont le numéro a été réutilisé survit ; un porteur du marqueur est balayé quand la racine a disparu ; un code de sortie 0 **sans** option ne conserve rien, **avec** option conserve et le nomme, un échec ne conserve jamais rien, une annulation non plus |
| `NetworkMonitorTest` (6) | refus d'enregistrement du `NetworkCallback` **signalé** (jamais avalé), nouvelle tentative puis reprise avec relevé frais, désenregistrement à l'annulation, événements transmis, relevé illisible ⇒ `readFailed`, liste d'interfaces illisible ⇒ `null` |
| `EngineCoordinatorTest` (31) | coordonnateur avec moteur simulé : liste d'interfaces **toujours** relue du moteur (cache jamais une preuve), correction d'un `interfaces.conf` modifié, poussée après réinstallation du module, synchronisation non confirmée ⇒ `ERROR`, statut incomplet ⇒ `ERROR`, relevé `racy` jamais stable, `mutate` refusé si les interfaces ne sont pas confirmées, candidat rejeté ⇒ configuration conservée, `restartDaemon` exige un statut complet, abonnement réseau perdu ⇒ `ERROR` puis `CHECKING` |

Ce que ces tests garantissent : la génération du fichier de configuration est
déterministe et sûre, le parsing du protocole moteur est tolérant et correct,
la logique de liste (recherche/tri/filtres) est exacte, et les garde-fous
applicatifs fonctionnent.

Ce qu'ils ne garantissent pas : le comportement réel du noyau.

---

## 2. Tests du moteur (exécutés)

Harnais : `engine-tests/run.sh` + `engine-tests/seed.py`, avec de faux binaires
`iptables`/`ip6tables` qui simulent des tables réelles (chaînes, jumps, règles
`owner`/`-o`), un faux `/sys/class/net`, et un répertoire d'état temporaire
(`CELLGUARD_MODDIR`, `CELLGUARD_STATE`, `CELLGUARD_SYSFS`, `CELLGUARD_IPT*`).

```bash
cd cellguard/engine-tests && ./run.sh
```

Résultat : **652 assertions, 652 réussies, 0 échec** (108 sections, 1.0.14).

Le faux `iptables` accepte une injection de panne (`FAKE_FAIL="N:CELLGUARD4_B,I:OUTPUT,…"`)
qui permet de tester réellement les chemins d'échec : création de chaîne,
écriture de règle, bascule du jump.

Couverture des scénarios :

| Scénario | Vérifications |
|---|---|
| T01 statut initial | module, démon, iptables/ip6tables, compteurs à zéro |
| T02 application de règles | chaînes créées, jump en tête d'OUTPUT, nombre exact de règles IPv4 et IPv6 |
| T03 changement de configuration | double buffer, ancienne chaîne vidée, aucun jump orphelin |
| T04 désactivation | jumps et règles supprimés, chaînes retirées |
| T05 règles préservées | les règles d'Android/netd présentes avant l'application le restent |
| T06 idempotence | second `apply` sans changement : aucune réécriture, compteurs identiques |
| T07 configuration invalide | en-tête/UID/mode invalides rejetés, aucune règle construite |
| T08 interface inconnue | `no_cell_interface`, aucune règle posée sur une interface devinée |
| T09 autorité des interfaces | liste vide = « aucune interface » (sysfs ignoré), liste applicative prioritaire, ligne invalide ou fichier illisible ⇒ refus |
| T09b IPv6 | chaînes `CELLGUARD6_*`, `icmp6-port-unreachable` |
| T10 mode silencieux | cible `DROP` |
| T11 `panic` | plus aucun jump/chaîne CELLGUARD, règles netd intactes |
| T12 auto-test | support `--uid-owner` + `-o` détecté, chaîne de test supprimée |
| T13 statut | `last_error`, `warnings`, compteurs d'UID et d'interfaces |
| T14 désinstallation | aucune trace CELLGUARD, répertoire d'état supprimé |
| T15 configuration refusée | `sync` invalide : `rules.conf` et table noyau **inchangés**, aucun candidat résiduel |
| T16 panne IPv4 | `-N`/`-A` en échec : `RESULT=error`, `ROLLBACK=ok`, règles précédentes toujours effectives, UID du candidat toujours autorisé |
| T17 panne IPv6 après succès IPv4 | les deux familles reviennent à l'état précédent (2 règles chacune), configuration inchangée |
| T18 panne de bascule du jump | `-I OUTPUT` en échec : un seul jump, chaîne précédente toujours devant le trafic |
| T19 échec de promotion | le noyau a accepté mais `rules.conf` n'a pas pu être écrit : les règles non validées sont **retirées**, `ERROR=write_failed` |
| T20 candidat non validé | un `rules.pending` résiduel n'est jamais appliqué par le démon, qui le supprime et réapplique la configuration validée |
| T21 mises à jour rapides | 5 `sync` successifs : état final = dernière configuration, aucun orphelin, un seul jump |
| T22 absence d'interface | configuration acceptée et marquée `no_cell_interface`, aucune règle ; application dès le retour de l'interface |
| T23 mise à jour du module | `rules.conf` identique octet pour octet, `enabled`/`mode`/nombre d'UID préservés, mode `drop` toujours effectif |
| T24 mise à jour en échec | somme de contrôle refusée, ancien moteur et ses règles intacts, démon redémarré |
| T25 restauration non prouvable | chaîne active vidée par un tiers + `-N` en échec : `ROLLBACK=failed`, configuration inchangée, dommage visible dans `rules_v4` |
| T26 condition supplémentaire | `-s`, `!`, `-p tcp`, cible `ACCEPT` : la règle n'est **pas** décrite comme CELLGUARD (`R|`=0), elle est signalée `U|`, `unparsed_v4=1` |
| T27 jump non prioritaire | jump déplacé après un `ACCEPT` : `jump_v4=0`, position 3 rapportée, `apply` le remet en tête, règle étrangère préservée |
| T28 chaîne CELLGUARD inconnue | `CELLGUARD4_C` détectée, `apply` refuse de déclarer un succès, contenu intact ; succès dès qu'elle disparaît |
| T29 famille illisible | `-S` en échec : `rules_dump_4=0`, `jump_v4=0` (jamais « vide »), `apply` échoue |
| T30 auto-test non destructif | chaîne `CELLGUARD_TEST` préexistante intacte, aucune chaîne temporaire résiduelle |
| T31 `panic` vérifié | chaîne résiduelle ⇒ `RESULT=error` ; table propre ⇒ `ok`, plus aucune trace, configuration désactivée ; backend absent ⇒ `error` |
| T32 configuration corrompue | `GARBAGE`, `mode` inconnu, `mode` dupliqué, UID invalide : `apply` échoue, **les règles en place restent effectives** |
| T33 protocole | `proto=2` et `END=ok` présents, `END` termine la liste |
| T34 dérive à effectif constant | règle remplacée par un autre UID (même nombre) : le démon détecte et répare, l'UID étranger disparaît |
| T35 double buffer prouvé | `-S` de la famille en échec après la bascule : la chaîne précédente n'est **jamais** vidée avant la preuve, l'ancien blocage reste effectif, le candidat n'est pas appliqué |
| T36 OUTPUT illisible | aucun changement n'est tenté, les règles précédentes restent en place et prouvées |
| T37 `panic` par famille | IPv6 indisponible : IPv4 est quand même nettoyé et prouvé, `RESULT=error`, `v4=1 v6=0` |
| T38 validation stricte | en-tête suffixé ou `CELLGUARD 10`, second en-tête, `enabled`/UID dupliqués, champ inconnu, fichier vide : chaque cas a son code d'erreur précis, aucun n'est appliqué |
| T39 statut concurrent | 8 `status` simultanés : chacun complet et identique ; famille illisible rapportée `?`, jamais `0` |
| T40 verrou orphelin | verrou laissé par un processus mort : cassé immédiatement ; verrou ancien sans PID : cassé après le délai ; verrou vivant : jamais préempté |
| T41 `selftest` par famille | IPv6 absent : `RESULT=error`, IPv4 toujours prouvé, `v6-no-backend` nommé ; `--family 6` n'invente pas de succès |
| T42 activation | `enable` reconstruit les règles et préserve le mode `drop` |
| T43 état précédent irrécupérable | chaîne vidée par un tiers **et** création de chaîne en panne : `ROLLBACK=failed`, configuration conservée, UID du candidat jamais bloqué |
| T44 candidat rejeté | chaîne alternative impossible à construire : configuration précédente toujours active et prouvée, puis réapplication réussie une fois la panne levée |

---

## 3. Vérifications de compilation et d'artefacts (exécutées)

Les lignes marquées **1.0.8** ont été réexécutées après les corrections D26–D28 ;
les autres décrivent les builds publiés jusqu'à la 1.0.7 et restent valables pour
la 1.0.7 (aucun de ces contrôles n'a changé).

| Vérification | Résultat |
|---|---|
| `:app:compileDebugKotlin` | succès (**1.0.8**) |
| `:app:lintRelease` | succès, **0 erreur / 3 avertissements** (**1.0.8**) |
| `:app:assembleDebug` | succès, APK `versionCode 9` / `versionName 1.0.8-debug` (**1.0.8**) |
| `:app:assembleRelease` (R8 + shrink) | succès — APK **signé** avec la clé de release (**1.0.13**) |
| `:app:packageMagiskModule` | succès, ZIP avec `version=1.0.13` (**1.0.13**) |
| `:app:collectDist` | exécuté par `tools/build-all.sh` : `dist/` publié après vérification d'identité (**1.0.13**) |
| Signature APK (`apksigner verify`) | schéma V2, certificat `CN=CELLGUARD`, empreinte `6e69a381…fd92be` — **1.0.13 publiée** |
| `minSdkVersion` / `targetSdkVersion` | 30 / 37 |
| `versionCode` / `versionName` | 14 / 1.0.13 |
| Permissions déclarées | `QUERY_ALL_PACKAGES`, `ACCESS_NETWORK_STATE`, `READ_BASIC_PHONE_STATE` (pas d'`INTERNET`) |
| Contenu de l'APK | `assets/cellguard-module.zip` présent et **identique octet pour octet** au ZIP livré |
| Contenu du ZIP module | 11 fichiers : `module.prop`, `customize.sh`, `post-fs-data.sh`, `service.sh`, `uninstall.sh`, `action.sh`, `bin/cellguardctl`, `bin/cellguardd`, `bin/cellguard-install.sh`, `bin/cellguard-proof.sh`, `bin/cellguard-mutex.sh` (T81) |
| Déterminisme du ZIP | horodatage fixe, ordre trié : deux builds produisent un ZIP identique octet pour octet |
| Clone frais du dépôt | `git clone` de la branche → `testDebugUnitTest` + `assembleRelease` + `collectDist` : BUILD SUCCESSFUL |
| Reproductibilité de l'APK | taille identique, empreinte différente d'un build à l'autre (horodatage de signature) : l'empreinte publiée fait foi |

---

## 4. Tests réseau prévus par le cahier des charges — état

| Test | Description | État |
|---|---|---|
| A | Application autorisée utilise les données mobiles | **Non exécuté** (pas d'appareil) |
| B | Application bloquée n'a plus d'accès cellulaire | **Non exécuté** |
| C | Wi-Fi préservé pour l'application bloquée | **Non exécuté** |
| D | Isolation : les autres applications ne sont pas affectées | **Non exécuté** |
| E | Persistance après redémarrage | **Non exécuté** |
| F | Récupération : règles Android et autres modules intacts | Partiellement couvert par T05/T11 (simulation) |

La logique de ces tests est couverte au niveau du moteur par le harnais
(T02/T03/T05/T09/T10/T11), mais **la validation réelle sur noyau Android reste
à faire**.

---

## 5. Tests à exécuter sur appareil (procédure fournie)

### TEST A — application autorisée

```bash
adb shell svc wifi disable
adb shell am start -n com.android.chrome/com.google.android.apps.chrome.Main
# naviguer : l'accès cellulaire doit fonctionner
```

### TEST B — application bloquée

```bash
adb shell svc wifi disable
# bloquer YouTube dans CELLGUARD, puis ouvrir YouTube
# attendu : aucune connexion, erreur réseau immédiate (mode REJECT)
```

Vérification côté noyau :

```bash
adb shell su -c 'iptables -S OUTPUT | head'
adb shell su -c 'iptables -S CELLGUARD4_A'
```

### TEST C — préservation du Wi-Fi

```bash
adb shell svc wifi enable
# YouTube doit fonctionner à nouveau, sans intervention dans CELLGUARD
```

### TEST D — isolation

Ouvrir Chrome (autorisé) en cellulaire pendant que YouTube est bloqué :
Chrome doit fonctionner normalement.

### TEST E — persistance

```bash
adb reboot
# après démarrage, attendre ~15 s puis :
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl status'
# attendu : enabled=1, rules_v4 > 0, jump_v4=1, daemon=1
```

### TEST F — récupération

```bash
adb shell su -c '/data/adb/modules/cellguard/bin/cellguardctl panic'
adb shell su -c 'iptables -S OUTPUT'
# attendu : aucune ligne CELLGUARD, règles Android/netd toujours présentes
```

### Tests complémentaires

| Test | Procédure |
|---|---|
| Passage 4G/5G | `adb shell settings put global preferred_network_mode 11` puis 9 ; vérifier `cell_ifaces` et que les règles suivent |
| Mode avion | activer/désactiver ; vérifier `no_cell_interface` puis réapplication |
| Perte de signal | coupure opérateur simulée ; le démon doit réparer au retour |
| Modification successive | bloquer/débloquer 10 applications rapidement ; aucune incohérence |
| Fermeture forcée de l'APK | `adb shell am force-stop dev.cellguard.app` ; le blocage doit rester actif |
| Redémarrage du moteur | `cellguardctl daemon restart` puis `status` |
| VPN actif | activer un VPN ; l'app doit afficher l'avertissement |
| Mise à jour d'app | `adb install -r` d'une app bloquée ; l'UID doit être resynchronisé |
| Double SIM | changer de SIM de données ; vérifier les interfaces et les règles |
| eSIM | activer une eSIM ; idem |

---

## 6. Empreintes des fichiers livrés

```
bbc3ff97caa9a63a24d49c90906ae2aff4e22c376a8eea7f1ceec8dbb01030d6  cellguard-1.0.12.apk
d71d51213a9b3af88b3656e4189fa14465290d5869897013b238b13cb94aff41  cellguard-module.zip
```

Livraison précédente (1.0.11, toujours publiée) :

```
e1d9247b2eb425f3d804179ba8e5ce9a4ba53b2d717a0ee7315c370f5a8c36f3  cellguard-1.0.11.apk
63270da8c9ca24315b810939d18263f84329746f7f823b8fd375a7dd939d11af  1.0.11 module
```

Livraison 1.0.7 (toujours publiée) :

```
d4fb634845043c6cde2c1cdfcf7e26d57b678961ddf1e4106b5e48113c6293e0  cellguard-1.0.7.apk
16357330acbe989b12722d6a431a6e9ffb367d4b355247bdf3d919f4170c25d2  cellguard-1.0.7 module
```

Les empreintes sont recalculées par `tools/build-all.sh` à chaque build : elles
changent d'un build à l'autre (horodatage de signature), seules celles publiées
dans la release font foi.

Empreintes des livraisons précédentes (toujours publiées) :

```
37acf7d20dbe45ff130c9019774d66a3110d110517b68f9cc59c2778e4a24a2f  cellguard-1.0.6.apk
2095cf28e559f1b9a23e4a1c75709aed82ae9f851b1219b126342e81705fcefb  cellguard-1.0.6 module
5a4e533d0bb4c2c8faa13418faa3690fc0a5bc1f8d98df78ece3dee8ac10a085  cellguard-1.0.5.apk
3489bb2e6a14c628e6ec639754ae35abba8798d69e343e86221dabc1f9983db9  cellguard-1.0.5 module
729b8fd2189f5096b22606acdffa7c0fa8a7b94d6af312adc73367bab3a48614  cellguard-1.0.4.apk
4b42e6d14cfb1ca91431b7f77c2bf556337dbbb5bc0ed433d09491337b598031  cellguard-1.0.1.apk
5fc9798eb2db4fd7d38c9127832ab131a68625ba54b313ff0fdd80ab26acabbd  cellguard-1.0.2.apk
a22feea53e1447494be9ce26d924974df82513ae769b9a0195e78c81aa636dad  cellguard-1.0.2 module
0bfab2d9dc38f204b11dd79e63823cf693d8ff862096270271629b34a49594af  cellguard-1.0.3.apk
45c53fa75aa3db041dce662fd7a378cf7c9b2af07f5bdd4910bdf946a1dffd29  cellguard-1.0.3 module
```

Empreinte du certificat de signature :
`6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be` (à vérifier
avec `apksigner verify --print-certs`).

Fichier machine : [`dist/SHA256SUMS`](../dist/SHA256SUMS). Vérification :

```bash
cd cellguard/dist && sha256sum -c SHA256SUMS
```

---

## 6.1 Vérification de l'état affiché (1.0.2)

`ProtectionEvaluator` ne se contente plus de vérifier la présence des jumps :
pour chaque famille disponible, il compare `rulesV4`/`rulesV6` au nombre attendu
(`UID bloqués × interfaces cellulaires`). Une seule famille incomplète suffit à
retirer `ACTIVE`.

| Situation simulée | État | Test |
|---|---|---|
| configuration entièrement valide | `ACTIVE` | `verified rules are ACTIVE`, `fully valid configuration with two interfaces` |
| IPv4 incomplet | `ERROR` | `incomplete IPv4 rule set is never ACTIVE` |
| IPv6 incomplet | `ERROR` | `incomplete IPv6 rule set is never ACTIVE` |
| jump absent | `ERROR` | `missing jump is ERROR` |
| nombre de règles faux | `ERROR` | `wrong rule count is ERROR even with both jumps` |
| nombre d'interfaces incohérent | `ERROR` | `rule count is checked against the interface count` |
| moteur avec une autre configuration | `ERROR` | `engine configuration diverging from the app is ERROR` |
| aucune interface cellulaire | `PENDING` | `no cellular interface is PENDING, never ACTIVE` |
| règles résiduelles alors que rien n'est bloqué | `ERROR` | `stale rules while nothing is blocked is ERROR` |

L'écart entre noyau et configuration est distingué d'un refus d'application dans
l'interface : sans `lastError`, le message parle de règles incomplètes et de
réparation automatique, pas d'un échec de la dernière modification.

---

## 6.2 Cohérence DataStore / moteur / noyau (1.0.3)

L'audit de cohérence vérifie que l'écran ne peut pas annoncer un état que le
noyau ne confirme pas. Chaque cas est couvert par un test unitaire :

| Cas | Attendu | Test |
|---|---|---|
| REJECT demandé, DROP appliqué | `ERROR` · `MODE_MISMATCH` | `REJECT requested but DROP applied is ERROR` |
| DROP demandé, REJECT appliqué | `ERROR` · `MODE_MISMATCH` | `DROP requested but REJECT applied is ERROR` |
| Moteur désactivé mais règles présentes | `ERROR` · `DISABLE_NOT_VERIFIED` | `residual rules after a disable request are ERROR` |
| Moteur encore actif après une demande de désactivation | `ERROR` · `DISABLE_NOT_VERIFIED` | `engine still enabled while protection is disabled is ERROR` |
| Moteur injoignable pendant la désactivation | `ERROR` · `ENGINE_UNREACHABLE` | `unreachable engine while disabling is ERROR, not OFF` |
| Nombre d'UID incorrect après actualisation | `ERROR` · `UID_MISMATCH` | `wrong UID count after a refresh is ERROR` |
| Backend IPv4 absent | `ERROR` · `IPV4_BACKEND_MISSING` | `missing IPv4 backend is ERROR, never assumed safe` |
| Backend IPv6 absent | `ERROR` · `IPV6_BACKEND_MISSING` | `missing IPv6 backend is ERROR, never assumed safe` |
| Configuration entièrement cohérente | `ACTIVE` | `fully coherent configuration is ACTIVE` |
| Reprise après redémarrage du démon | `ACTIVE` | `state is restored after a daemon restart` |
| Redémarrage ayant perdu les règles | `ERROR` | `daemon restart that lost the rules is ERROR` |

Côté moteur, deux scénarios ont été ajoutés au harnais (T4b) : une configuration
désactivée est acceptée, ne pose ni règle ni jump, et un UID conservé dans le
fichier n'est **pas** compté tant que `enabled=0` (`blocked_uids` reflète l'état
effectif, pas la liste stockée). Le vrai redémarrage du démon est couvert par la
section « daemon restart after failure » du harnais.

---

## 6.3 Vérification structurelle des règles (1.0.4)

Le moteur expose désormais le contenu réel des chaînes, pas seulement leur
nombre de règles. `cellguardctl status` ajoute une section canonique :

```
R|4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable
J|4|OUTPUT|CELLGUARD4_A
U|4|CELLGUARD4_A|-A CELLGUARD4_A -j LOG      (forme inconnue => non vérifiable)
rules_dump_4=1
```

L'application reconstruit les règles attendues avec la même règle de
construction que le moteur (UID puis interface, même cible, même code ICMP) et
compare **champ par champ**, en ensemble **et** dans l'ordre. Toute différence
donne `ERREUR`, jamais `ACTIVE`.

| Cas | Attendu | Test |
|---|---|---|
| UID incorrect | `ERREUR · RULES_MISMATCH` | `a wrong uid is detected` |
| Interface incorrecte | `ERREUR · RULES_MISMATCH` | `a wrong interface is detected` |
| Cible incorrecte (ACCEPT) | `ERREUR · RULES_MISMATCH` | `a wrong target is detected` |
| `reject-with` incorrect | `ERREUR · RULES_MISMATCH` | `a wrong reject-with is detected` |
| Règle manquante | `ERREUR · RULES_MISMATCH` | `a missing rule is detected` |
| Règle supplémentaire | `ERREUR · RULES_MISMATCH` | `an extra rule is detected` |
| Règle dupliquée | `ERREUR · RULES_MISMATCH` | `a duplicated rule is detected` |
| Ordre inattendu | `ERREUR · RULE_ORDER_MISMATCH` | `a reordered chain is detected` |
| Jump absent | `ERREUR · JUMP_MISSING` | `a missing jump is detected` |
| Jump vers une chaîne étrangère | `ERREUR · JUMP_MISMATCH` | `a jump to a foreign chain is detected` |
| Deux jumps | `ERREUR · JUMP_DUPLICATED` | `two jumps are detected` |
| Règle dans la chaîne inactive | `ERREUR · RESIDUAL_RULES` | `rules left in the inactive chain are detected` |
| Listing illisible / forme inconnue | `ERREUR · RULES_UNREADABLE` | `an unreadable family is never validated`, `an unknown rule shape makes the family unverifiable` |
| REJECT attendu, DROP installé | `ERREUR · RULES_MISMATCH` | `REJECT requested but DROP installed is detected` |
| DROP attendu, REJECT installé | `ERREUR · RULES_MISMATCH` | `DROP requested but REJECT installed is detected` |
| IPv4 seule incorrecte | `ERREUR` | `only IPv4 wrong is still ERROR` |
| IPv6 seule incorrecte | `ERREUR` | `only IPv6 wrong is still ERROR` |
| Interface ajoutée sans règle | `ERREUR` | `an interface change without new rules is ERROR` |
| UID modifié après actualisation | `ERREUR · UID_MISMATCH` | `a uid change after a refresh is ERROR` |
| Noyau propre, rien de bloqué | `ACTIVE` | `nothing blocked with a clean kernel is ACTIVE` |
| Démarrage | `CHECKING` | `the coordinator starts in CHECKING, never in OFF` |

Côté moteur (harnais), deux sections couvrent le contrat de sortie :
`T4c` vérifie la liste canonique (champs, code ICMPv6, mode DROP, interface
retirée, règle étrangère visible, forme inconnue signalée `U|`) et `T25` vérifie
qu'une restauration impossible est rapportée `ROLLBACK=failed`, jamais `ok`.

---

## 6.4 Audit 1.0.5 — défauts reproduits puis corrigés

Chaque défaut ci-dessous a d'abord été **reproduit** contre les scripts 1.0.4 et
un faux `iptables`, avant d'être corrigé puis couvert par une assertion du
harnais. Aucun n'a été déclaré corrigé sans un test qui échoue sur l'ancien code.

| # | Défaut 1.0.4 | Reproduit par | Corrigé par | Test de non-régression |
|---|---|---|---|---|
| D1 | `checkEmpty` : backend absent ⇒ famille « vide » ⇒ `ACTIVE` alors que rien n'est vérifiable | `status` avec `iptables=0` | `common()` exige un backend et un listing lisibles | `checkEmpty refuses a missing backend`, T29 |
| D2 | `ApplyVerifier` : une famille absente suffisait pour valider l'application | `iptables=1, ip6tables=0` | les deux backends sont obligatoires | `a missing family is never tolerated` |
| D3 | `mode=` absent ou invalide ⇒ repli silencieux sur `reject` | `rules.conf` sans `mode` | `read_conf` exige un mode valide, unique | `config without mode rejected`, T32 |
| D4 | `mode` dupliqué accepté (le dernier gagnait) | `mode=reject` + `mode=drop` | `CFG_ERROR=duplicate_mode` | `duplicate mode is rejected`, T32 |
| D5 | Une règle `-s 10.0.0.1 … -j REJECT` était comptée comme règle CELLGUARD valide | règle enrichie à la main | grammaire stricte : toute condition supplémentaire ⇒ `U\|` ⇒ illisible | T26 |
| D6 | Le jump était compté présent même après un `ACCEPT` placé avant lui | `-I OUTPUT 1 -j ACCEPT` | position vérifiée, `JUMP_NOT_FIRST` | T27 |
| D7 | Une chaîne `CELLGUARD4_C` étrangère était ignorée | `-N CELLGUARD4_C` | `chains` listées, `FOREIGN_CHAIN` | T28 |
| D8 | `-S` en échec ⇒ 0 règle ⇒ « rien d'installé » | `FAKE_FAIL=S:OUTPUT` | `rules_dump_N=0` ⇒ illisible ⇒ jamais vide | T29 |
| D9 | `selftest` supprimait une chaîne `CELLGUARD_TEST` qui ne lui appartenait pas | chaîne préexistante | nom de chaîne unique par PID + refus d'écraser | T30 |
| D10 | `panic` annonçait `ok` même si une chaîne CELLGUARD subsistait | `-N CELLGUARD4_Z` | vérification `chains` + `checkEmpty` des deux familles | T31 |
| D11 | `configMatches`/démon : vérification par **nombre** de règles, aveugle à un changement de contenu | règle remplacée par un autre UID (même compte) | comparaison structurelle dans `apply_all` | T34 |
| D12 | Échec d'écriture DataStore après succès noyau : divergence silencieuse | — (couvert par test unitaire de la transaction) | `STORE_FAILED` + réapplication de la configuration précédente | `STORE_FAILED` (ProtectionStateTest) |
| D13 | Reprise d'une configuration moteur partielle : UID non mappés perdus | — | `ADOPTION_INCOMPLETE`, reprise refusée | — (journal) |
| D14 | Interfaces cellulaires : liste vide sur erreur Android ⇒ règles retirées | — | `cellularInterfaces()` renvoie `null` ⇒ aucune poussée | `INTERFACE_READ_FAILED` |
| D15 | L'interface pouvait être poussée sans confirmation du moteur | — | liste relue dans le statut et comparée | `INTERFACE_SYNC_FAILED` |

Note sur D12–D15 : ces quatre défauts ont été identifiés par relecture du code,
pas reproduits par un script (ils dépendent de DataStore ou de
`ConnectivityManager`). Ils sont couverts par des tests unitaires, pas par le
harnais shell.

---

## 6.5 Audit 1.0.6 — défauts reproduits puis corrigés

Même méthode que pour 1.0.5 : chaque défaut moteur a été **reproduit** contre
l'archive 1.0.5 (`git archive HEAD cellguard/magisk`, exécutée par le même
harnais via `CELLGUARD_SRC`) avant d'être corrigé. La reproduction 1.0.5 donne
**28 assertions en échec** ; la version corrigée donne **274/274**.

| # | Défaut 1.0.5 | Reproduit par | Corrigé par | Test |
|---|---|---|---|---|
| D1 | La chaîne précédente était vidée **avant** la preuve de la nouvelle : tout échec après la bascule laissait le trafic cellulaire **non filtré** | `FAKE_FAIL=S:TABLE` sur `sync` : plus aucune règle active, trafic `ACCEPT` | ordre prouvé → puis nettoyage ; retour arrière depuis un instantané de la chaîne précédente | T35 |
| D2 | `panic` abandonnait le nettoyage IPv4 quand IPv6 était indisponible | `CELLGUARD_IPT6` absent : 2 règles IPv4 subsistaient | nettoyage par famille, résultat global `error` tant qu'une famille n'est pas prouvée propre | T37 |
| D3 | Liste d'interfaces vide ou illisible : les interfaces étaient **inventées** depuis sysfs (ou la liste vide acceptée) | `interfaces.conf` vide ou `chmod 000` : 2 règles posées, refus attendu | une liste applicative est autoritaire ; un fichier illisible est `invalid` ⇒ refus | T9 |
| D4 | En-tête laxiste (`CELLGUARD 1x`, `CELLGUARD 10`, second en-tête), UID dupliqué accepté, fichier vide classé `bad_header` | 6 configurations hostiles | analyseur unique et strict, un code d'erreur par cas | T38 |
| D5 | `status` utilisait des fichiers temporaires **fixes** (`.snap4`/`.snap6`) : deux requêtes simultanées se corrompaient | 8 `status` concurrents : 7 réponses incohérentes | `mktemp` privé par appel | T39 |
| D6 | Famille illisible comptée `0` règle au lieu de `?` | `FAKE_FAIL=S` | `rules_vN=?`, `rules_dump_N=0`, jamais « vide » | T39 |
| D7 | Verrou orphelin (processus mort entre `mkdir` et l'écriture du PID) bloquait **toutes** les commandes | verrou sans PID laissé en place | cassure d'un verrou mort ou ancien, jamais d'un verrou vivant | T40 |
| D8 | `selftest` ne distinguait pas les familles : IPv6 absent ⇒ aucun verdict sur IPv4 | `CELLGUARD_IPT6` absent | verdict par famille (`v4`, `v6`, `v6-no-backend`), `RESULT=error` si une famille manque | T41 |

Défauts côté application (identifiés par relecture et couverts par tests JVM,
non reproductibles par le harnais shell) :

| # | Défaut 1.0.5 | Corrigé par | Test |
|---|---|---|---|
| D9 | Une clé **dupliquée** dans la réponse du moteur était acceptée (la dernière gagnait) | `duplicateKeys`, réponse déclarée incomplète | `a duplicated key is refused` |
| D10 | Une clé obligatoire absente retombait sur une valeur par défaut (`false`, `0`) | `missingKeys` + liste de clés exigées ⇒ `PROTOCOL_INCOMPLETE` | `a missing mandatory key is refused` |
| D11 | `proto > 2` était interprété comme `proto == 2` : la sémantique d'un module futur était devinée | `PROTOCOL_UNSUPPORTED`, refus explicite | `a newer protocol is refused instead of guessed` |
| D12 | `config_error` du moteur ignoré : l'application pouvait annoncer `ACTIVE` sur une configuration que le moteur n'avait pas su lire | `CONFIG_INVALID` | `an unreadable engine configuration is an error, not pending` |
| D13 | `snapshot=racy` ignoré : un relevé pris pendant une bascule servait de preuve | `SNAPSHOT_UNSTABLE` | `a listing taken without the lock proves nothing` |
| D14 | `dump` tronqué ou sans section ⇒ liste **vide** : la reprise aurait pu effacer les règles encore appliquées | `blockedUids()` renvoie `null` (inconnu), reprise refusée | `a truncated dump is unknown` |
| D15 | `restartDaemon` annonçait un succès sur le seul code de sortie | succès exigé **et** `daemon=1` dans le statut suivant | relecture + tests de transaction |
| D16 | La synchronisation des interfaces se fiait au cache de l'application, pas à la liste du moteur | comparaison avec `cell_ifaces` du moteur ; cache = indice seulement | `INTERFACE_SYNC_FAILED` |
| D17 | `RootShell` lisait la sortie sans borne et son délai ne couvrait pas le lecteur (pipe gardé ouvert par un petit-fils) | plafond de 1 Mio (`truncated`), délai couvrant `waitFor` **et** le lecteur | relecture |
| D18 | `cellularInterfaces()` renvoyait une liste **partielle** si les capacités d'un réseau étaient illisibles | lecture partielle ⇒ `null` (inconnu), aucune poussée | relecture + `INTERFACE_READ_FAILED` |

Les points D15–D18 dépendent d'Android (`ConnectivityManager`, `su`) et ne
peuvent pas être exercés par le harnais : ils sont documentés comme vérifiés
par relecture et par les tests unitaires disponibles, pas par un test système.

---

## 6.6 Audit 1.0.7 — défauts reproduits puis corrigés

Même méthode que pour 1.0.6 : chaque défaut a d'abord été **reproduit** en
réintroduisant la logique 1.0.6 dans le code courant (le correctif retiré), puis
le test correspondant est exécuté : il doit échouer. Le correctif restauré, il
repasse au vert. Reproduction exécutée pour les sept défauts ci-dessous.

| # | Défaut 1.0.6 | Reproduction (logique 1.0.6 réintroduite) | Corrigé par | Tests |
|---|---|---|---|---|
| D19 | `NetworkMonitor.observe()` ignorait le refus d'enregistrement du `NetworkCallback` : plus aucun changement de réseau n'était signalé, l'interface gardait un réseau périmé | `observe()` en un seul coup, `register()` non vérifié ⇒ 2 échecs (`a refused registration is reported`, retry jamais exécuté) | `subscriptionFailed` explicite, nouvelle tentative toutes les 5 s, re-vérification au rétablissement, bannière tableau de bord + ligne diagnostic | `NetworkMonitorTest` (6), `a dead network subscription stops every claim…` |
| D20 | `syncInterfacesLocked` décidait « rien à faire » à partir de `knownInterfaces` (liste poussée par l'application) quand le statut moteur n'était pas exploitable : un module réinstallé ou un `interfaces.conf` modifié passait inaperçu | raccourci `interfaces == lastConfirmedInterfaces` ⇒ 2 échecs | liste **toujours** relue du moteur (`usable()`), statut renvoyé par la commande vérifié, cache informatif seulement | `the list this app pushed last is never used as proof`, `a stale cache does not hide a needed push` |
| D21 | `interfaces_source=invalid` (le moteur refuse d'appliquer sur une liste illisible) était ignoré : l'application pouvait annoncer `ACTIVE` sur des règles périmées | contrôle retiré ⇒ 1 échec | `INTERFACE_SOURCE_INVALID` | `an invalid engine interface list forbids ACTIVE` |
| D22 | Module absent + protection désactivée ⇒ `OFF` sans preuve : des chaînes résiduelles restaient invisibles | retour à `if (enabled) ERROR else OFF` ⇒ 5 échecs | `offWithoutModule()` : deux familles lisibles, aucun règle/chaîne/jump, statut complet et stable, sinon `RESIDUAL_RULES`/`RULES_UNREADABLE`/`MODULE_MISSING` | 6 tests `missing module…` / `residual rules…` |
| D23 | Une valeur hors protocole (`enabled=2`, `rules_v4=?`, `mode=none`) était lue comme `false`/`0` : « illisible » devenait « vide » | `flag(key) = map[key] == "1"` ⇒ 1 échec | `invalidKeys`, valeur jamais convertie en faux/zéro, `PROTOCOL_VALUE_INVALID` | `a flag that is not 0 or 1 is invalid…`, `an unreadable count is invalid…`, `a non numeric count is a protocol value error` |
| D24 | Une clé répétée **à l'identique** n'était pas un doublon ; un `RESULT=ok` accompagné d'un `ERROR` ou répété était un succès | ancienne politique ⇒ 2 échecs | toute répétition est ambiguë ; `result()` refuse `RESULT` répété, absent ou contredit par `ERROR` | `a repeated key is a duplicate even with the same value`, `an ambiguous command reply is never a success` |
| D25 | Sortie d'installation tronquée (plafond 1 Mio) ou expirée lue comme un succès si elle contenait `RESULT=ok` avant la coupure | `truncated` ignoré ⇒ 1 échec | `installOutcome()` : `truncated`/`timeout`/code non nul ⇒ échec, jamais de succès partiel | `EngineRepositoryInstallTest` (6) |

Contrôles de statut après application (relecture + tests) : `refresh`, `mutate`,
`reconcile`, `panic` et `restartDaemon` n'acceptent désormais que des réponses
`factStatus()` (complètes, non ambiguës, compatibles, stables, hors verrou
seulement si `snapshot=stable`). Un relevé `racy` reste `SNAPSHOT_UNSTABLE`.

Total : **174 tests JVM** (132 en 1.0.6, +42) et **274 assertions moteur**.

---

## 6.7 Audit 1.0.8 — défauts D26 à D28 reproduits puis corrigés

Même méthode : le comportement 1.0.7 est réintroduit dans une copie de travail,
les nouveaux tests sont exécutés et **doivent échouer** ; le correctif restauré,
ils repassent au vert. Aucune réécriture d'historique.

| # | Défaut 1.0.7 | Reproduction (logique 1.0.7 réintroduite) | Correctif | Tests |
|---|---|---|---|---|
| D26 | Un événement réseau ordinaire ne déclenchait qu'une synchronisation d'interfaces : `interfaceIssue` pouvait changer sans que l'état publié soit invalidé, et un `ACTIVE` antérieur restait affiché | retrait de l'invalidation immédiate, du compteur de génération et du garde-fou de `publish()` ⇒ **4 échecs** | `onNetworkChanged` incrémente `networkGeneration` et rétrograde `ACTIVE`/`OFF` en `CHECKING` immédiatement ; `publish()` refuse `ACTIVE`/`OFF` si la preuve précède un événement ; le chemin réseau appelle `refresh()` (CHECKING → synchro → **nouveau statut** → réévaluation) ; `syncInterfaces()` public supprimé pour qu'il n'existe qu'un seul chemin | `EngineCoordinatorTest` : `a network event withdraws ACTIVE…`, `…withdraws OFF as well`, `a proof obtained before a network event is never published as ACTIVE`, `…cannot resurrect ACTIVE`, `a network change whose sync is refused is ERROR`, `an unreadable interface list…`, `the status read after a successful sync must itself be complete`, `rapid network events…` |
| D27 | `offWithoutModule()` ne vérifiait ni `foreignJumps` ni `unparsedRules`, et nommait `MODULE_MISSING` un backend absent : une famille non inspectable pouvait passer pour propre | retour à l'ancien corps ⇒ **7 échecs** | la preuve `OFF` réutilise `RuleVerifier.checkEmpty(4/6)` : backend, lisibilité, règle non analysée, jump direct **et indirect**, chaîne résiduelle, `snapshot`, `config_error` | `ProtectionStateTest` : 10 tests `module absent plus …` + `module absent with two readable clean families is OFF` |
| D28 | `snapshot` et `interfaces_source` n'étaient pas obligatoires ; une valeur absente ou inconnue de `snapshot` valait « stable » | retour au parseur 1.0.7 ⇒ **6 échecs** | les deux clés rejoignent `REQUIRED_KEYS` ; `snapshot ∈ {stable, racy}`, `interfaces_source ∈ {app, sysfs, invalid}` (valeurs réellement émises par `cellguardctl`) ; `racySnapshot = snapshot != "stable"` ; valeur hors protocole ⇒ `invalidKeys` | `EngineStatusParserTest` : `snapshot stable is accepted…`, `a reply without snapshot…`, `an unknown snapshot value…`, `a reply without interfaces_source…`, `an unknown interfaces_source value…`, `every value the engine really emits is accepted`, `a negative or malformed count is refused`, `a missing mandatory key is never replaced by a default` |

Conséquence de compatibilité : un module antérieur à la 1.0.6 (qui n'émet pas
`snapshot`/`interfaces_source`) est désormais refusé en `PROTOCOL_INCOMPLETE`
plutôt qu'interprété. C'est le comportement voulu : l'application ne peut pas
prouver un état qu'elle ne sait pas lire.

Total après 1.0.8 : **202 tests JVM** (174 en 1.0.7) et **274 assertions moteur**.

---

## 6.8 Audit 1.0.9 — défauts D29 à D38 reproduits puis corrigés

La 1.0.8 savait refuser une preuve périmée, mais elle laissait passer des
preuves **incomplètes** : un relevé partiel, un compteur qui ne correspond pas à
la liste, un horodatage illisible, un démon mort. Dix défauts ont été traités
selon la même méthode : reproduire en réintroduisant la logique 1.0.8, observer
l'échec, corriger, couvrir.

| # | Défaut 1.0.8 | Reproduction (logique 1.0.8 réintroduite) | Correctif | Tests |
|---|---|---|---|---|
| D29 | Un `snapshot=stable` était cru même quand la liste était reconstruite hors verrou, et le compteur de génération ne couvrait pas le relevé lui-même | moteur 1.0.8 relancé via `CELLGUARD_SRC` ⇒ **4 échecs** T45/T46 (`apply`/`sync`/`panic`/`dump` listaient hors verrou) | `fakebin/iptables` note si le verrou moteur existait pendant le listing ; `cellguardctl` refuse d'annoncer `stable` sans preuve de verrou ; l'application exige `snapshot=stable` **et** `END=ok` | `ReliabilityTest` : `a partial reply is never active…`, `a listing without its marker is unreadable` ; moteur T45, T46 |
| D30 | `last_apply` vide, non numérique ou négatif était accepté : « jamais appliqué » et « illisible » se confondaient | parseur 1.0.8 remis ⇒ **3 échecs** | `last_apply` exige un entier > 0 ou une chaîne vide explicite ; toute autre valeur ⇒ `invalidKeys` **et** `lastApplyAt = null` ; clé absente ⇒ `PROTOCOL_INCOMPLETE` | `ReliabilityTest` : `an empty last_apply…`, `a non numeric last_apply…`, `a reply without last_apply is not complete` |
| D31 | Le parseur ignorait silencieusement une ligne qu'il ne comprenait pas, et les compteurs annoncés n'étaient jamais confrontés à la liste | parseur 1.0.8 remis ⇒ **8 échecs**, dont `expected ERROR but was ACTIVE` sur trois compteurs incohérents | tout enregistrement est collecté (`R\|`,`J\|`,`C\|`,`F\|`,`U\|`,`E\|`) dans l'ordre ; une ligne inconnue devient `?\|` ; un enregistrement après son marqueur est refusé ; `RuleVerifier.counters()` compare `rules_*`, `chains_*`, `foreign_jumps_*`, `unparsed_*` et le marqueur au listing ⇒ `COUNTER_MISMATCH` | `ReliabilityTest` : 8 tests D29/D31 ; moteur T46, T47–T49 |
| D32 | L'installeur ne vérifiait ni le contenu de l'arborescence extraite, ni que le nouveau moteur démarrait avant de supprimer l'ancien | `CELLGUARD_SRC=…/1.0.8` ⇒ **9 échecs** T52–T54 : moteur cassé installé sans retour arrière, `evil.sh` et lien symbolique installés, ni `APPLY=` ni `VERSION=` | liste blanche des entrées de premier niveau, refus des liens symboliques, fichiers critiques non vides, `cellguardctl version` exécuté **avant** la bascule, retour arrière et redémarrage de l'ancien moteur sinon, `APPLY=`/`APPLY_ERROR=` rapportés | moteur T52, T53, T54 |
| D33 | Une commande root annulée (changement de réseau, écran fermé) pouvait continuer à tourner ; un petit-fils gardant le tube bloquait la réponse 30 s | corps 1.0.8 remis (`waitFor` + `reader.join()` sans borne) ⇒ **3 échecs** : réponse en **30 005 ms**, processus toujours vivant après `cancel()`, délai jamais signalé | lecture par thread démon (jamais jointe sans borne), attente par sondage annulable, `destroy` → `destroyForcibly` bornés en `NonCancellable`, tube jamais fermé (sa fermeture draine), plafond de sortie ⇒ `truncated` | `ReliabilityTest` : `cancelling a command kills the process`, `a grandchild holding the output pipe…`, `a command that never ends…`, `a huge reply is truncated…` |
| D34 | Le démon était réputé vivant d'après un PID recyclé, et `stop` pouvait rendre la main avant sa mort | moteur 1.0.8 ⇒ **4 échecs** T43/T44 | `is_live` lit l'état dans `/proc/<pid>/stat` (zombie exclu) ; `wait_pid_gone` attend la disparition réelle ; l'application refuse `ACTIVE` sans `daemon=1` | `ReliabilityTest` : `correct rules without a running daemon…`, `a daemon value that is not a flag is invalid` ; moteur T43, T44 |
| D35 | Les événements réseau étaient traités en `collectLatest` : un nouvel événement annulait la commande root en cours, et deux états pouvaient se publier | retour à `collectLatest` ⇒ 3 échecs | `conflate()` : un événement pendant une vérification est coalescé, jamais annulé ; la génération réseau invalide toujours la preuve publiée | `EngineCoordinatorTest` : `a network event during a running verification cannot resurrect ACTIVE`, `rapid network events…`, `a dead network subscription…` |
| D36 | Une configuration moteur orpheline (DataStore vide) était adoptée depuis un `dump` non vérifié | `EngineDumpParser` + `EngineCoordinator` 1.0.8 remis ⇒ **4 échecs** (dump tronqué, clé dupliquée, UID système, ligne inconnue) | `EngineDumpParser` strict (en-tête, clés uniques, mode connu, UID système refusé, ligne inconnue refusée, marqueur final) ; adoption seulement si statut **stable**, dump complet, UID tous connus et accord dump/statut ; sinon `refuseAdoption` | `ReliabilityTest` : 8 tests de dump ; `EngineCoordinatorTest` : adoption refusée sur statut racy |
| D37 | La chaîne de vérification annonçait un succès à partir d'une sortie tronquée, et un dépassement de délai n'était pas distingué d'un code de sortie | retour à l'ancien `execute()` ⇒ 2 échecs | `timedOut` et `truncated` remontés jusqu'à `CommandResult` ; une sortie tronquée n'est jamais analysée ; `spawn_failed` distinct de `command_failed` | `EngineRepositoryInstallTest` : `a truncated install is refused…`, `a timed out install is refused` |
| D38 | `ACTIVE` pouvait être publié avec des règles correctes mais un moteur incapable de les réappliquer (démon mort, config refusée) | évaluateur 1.0.8 remis ⇒ **1 échec** `expected PENDING but was ACTIVE` | `ProtectionEvaluator` exige `daemonRunning`, `complete`, `snapshot=stable`, `config_error` vide et des compteurs cohérents avant tout `ACTIVE` | `ReliabilityTest` : `correct rules without a running daemon are never active` |

Effet de bord assumé : un module antérieur à la 1.0.9 n'émet pas les marqueurs
`E|f|n` ni `chains_*` ; il est refusé en `RULES_UNREADABLE` au lieu d'être
interprété. L'application ne peut pas prouver un état qu'elle ne sait pas lire,
et la mise à jour du module est proposée depuis l'écran Paramètres.

Reproductions effectivement exécutées le 2026-12-07 : parseur/vérificateur/
évaluateur/`RootShell` 1.0.8 remis en place ⇒ **15 échecs** dans
`ReliabilityTest` ; moteur 1.0.8 via `CELLGUARD_SRC` ⇒ **13 échecs** (T43–T46,
T52–T54) ; après restauration, **229 tests JVM et 339 assertions moteur au
vert**. Les fichiers 1.0.9 ont été restaurés avec `git checkout` (aucune
réécriture d'historique).

Total après 1.0.9 : **229 tests JVM** (202 en 1.0.8) et **339 assertions moteur**
(274 en 1.0.8). Les fixtures de statut sont désormais dérivées d'un producteur
unique (`StatusFacts.kt`) pour qu'un test ne puisse plus décrire une réponse que
le moteur ne sait pas produire.

---
## 6.9 Audit 1.0.10 — défauts D39 à D45 reproduits puis corrigés

La 1.0.9 refusait une preuve incomplète ; elle acceptait encore une preuve qui
appartenait à **une autre configuration**, et trois courses subsistaient autour
du démon, des événements réseau et des commandes annulées. Sept défauts ont été
traités avec la même méthode : reproduire (logique 1.0.9 réintroduite ou moteur
1.0.9 exécuté), observer l'échec, corriger, couvrir.

| # | Défaut 1.0.9 | Reproduction | Correctif | Tests |
|---|---|---|---|---|
| D39 | Le statut et le `dump` étaient deux commandes distinctes : l'application pouvait adopter la configuration d'une **autre génération**, ou une liste d'UID de même effectif mais différente | moteur 1.0.9 via `CELLGUARD_SRC` ⇒ **4 échecs** T67–T69 ; contrôle d'adoption 1.0.9 remis (comparaison de compteurs) ⇒ **2 échecs** `EngineCoordinatorTest` | le moteur publie `config_gen` (nombre d'UID + somme) dans le statut **et** dans le `dump`, pris sous le verrou (`snapshot=stable|racy`) ; l'adoption exige la même génération, **exactement** les mêmes UID, et une confirmation après relecture ; un `dump` sans génération n'est jamais adopté | `EngineCoordinatorTest` : 4 tests d'adoption ; `EngineDumpParserTest` : génération absente/`racy`/`none` ; moteur T67–T69 |
| D40 | `conflate()` était appliqué **avant** l'invalidation : une rafale d'événements perdait les invalidations intermédiaires, et l'invalidation attendait la fin de la commande root en cours | pipeline 1.0.9 remis (`source.conflate().collect { invalider; vérifier }`) ⇒ **1 échec** `every event invalidates…` | `NetworkEventPipeline` : un collecteur dédié invalide **chaque** événement, puis publie la dernière valeur dans un `StateFlow` consommé avec `conflate()` pour la vérification | `NetworkEventPipelineTest` : 3 tests |
| D41 | `daemon stop` ne prenait pas le verrou, et `restart` le prenait deux fois séparément : un arrêt concurrent pouvait tuer le démon au milieu d'un `apply`, et un arrêt pouvait supprimer le fichier PID d'une instance plus récente | moteur 1.0.9 ⇒ **6 échecs** T70/T71 | `stop` et `restart` prennent le verrou (`lock_acquire 20`, sinon `ERROR=busy`) ; `restart` le tient du début à la fin (verrou réentrant avec compteur de profondeur) ; `stop` ne supprime le fichier PID que s'il nomme encore le processus arrêté | moteur T70–T72 |
| D42 | `.daemon.lock` était honoré sur un simple `kill -0` : un PID réutilisé par un autre processus bloquait le moteur **définitivement** | moteur 1.0.9 ⇒ **3 échecs** T73 | le détenteur doit être **encore** un `cellguardd` (`/proc/<pid>/cmdline`) ; sinon le verrou est périmé et repris ; un verrou sans PID n'est abandonné qu'après 5 s | moteur T73, T74 |
| D43 | Une commande annulée tuait le `su` mais laissait ses descendants appliquer des règles | `killMarkedProcesses` neutralisé ⇒ **2 échecs** `ReliabilityTest` | chaque commande exporte `CELLGUARD_EXEC=<jeton>` (hérité par les enfants) ; une annulation ou un délai tue tout l'arbre via `/proc/*/environ` puis **prouve** `ALIVE=0` ; sinon `descendantsGone=false` ⇒ `not_stopped`, jamais un succès ; une sortie normale conserve le processus lancé volontairement | `ReliabilityTest` : 3 tests ; `EngineRepositoryInstallTest` : `an install whose command never stopped is refused` |
| D44 | L'installeur 1.0.9 pouvait annoncer un succès après un remplacement dont le moteur ne démarrait pas, et ne nommait pas l'étape en échec | moteur 1.0.9 via `CELLGUARD_SRC` ⇒ **24 échecs** T52, T54–T60 (`install refused expected error got ok`, `rollback proven`, `previous engine restored`) | validation par étape (version, démon, statut, application réelle), `FAILED_STEP=`, retour arrière prouvé, moteur défaillant conservé pour diagnostic | moteur T52–T60 |
| D45 | `action.sh` se fiait à `panic` pour annoncer un succès ; il n'existait pas de `uninstall.sh` | action/uninstall 1.0.9 remis ⇒ **17 échecs** T61–T65 | relecture indépendante des deux familles après nettoyage ; désinstallation qui ne supprime l'état que si le noyau est prouvé propre ; backend absent signalé `absent`, jamais `clean` | moteur T61–T65 |

Reproductions effectivement exécutées le 2026-12-07 :

1. **Moteur 1.0.9** (`git archive HEAD cellguard/magisk`, `CELLGUARD_SRC=…/1.0.9/bin`)
   avec `action.sh` et `uninstall.sh` 1.0.9 remis en place ⇒ **58 échecs**
   (T24, T52, T54–T65, T67–T71, T73), dont tous les `install refused expected
   error got ok` et tous les `rollback proven`. Fichiers 1.0.10 restaurés ensuite.
2. **Contrôle d'adoption** remis à la comparaison de compteurs ⇒ **2 échecs**
   (`a dump from another generation is never adopted`, `a status without a
   configuration generation is never adopted`). Le test « même effectif, UID
   différents » reste vert avec la mutation : il documente un chemin de refus
   déjà couvert par `unmapped`, il ne prouve pas à lui seul D39.
3. **Pipeline réseau** remis à `conflate()` avant invalidation ⇒ **1 échec**
   (`every event invalidates, even while a verification is in flight`).
4. **`RootShell`** : `killMarkedProcesses` neutralisé ⇒ **2 échecs**
   (`a cancelled command takes its grandchildren with it`,
   `a timed-out command takes its grandchildren with it`) ; le test « une sortie
   normale conserve le processus d'arrière-plan » reste vert, c'est sa fonction.
5. **Garde de signature** : `OFFICIAL_SHA256` remplacé par l'empreinte QA ⇒
   `tools/verify-apk.sh dist-qa/cellguard-1.0.10-qa.apk` retourne **0** au lieu
   de **3** (l'APK QA serait accepté comme production). Restauré, il retourne 3.

Après restauration : **242 tests JVM** et **422 assertions moteur** au vert.

### Artefacts 1.0.10 et identité de signature

| Fichier | SHA-256 | Identité |
|---|---|---|
| `dist-qa/cellguard-1.0.10-qa.apk` | `f6dc1d54…9500dede` | `CN=CELLGUARD QA` — `85b713b9…02886619` (**non officielle**) |
| `dist-qa/cellguard-module-1.0.10.zip` | `e9b07b8e…8d5f968` | sans objet (ZIP non signé) |
| `dist/cellguard-1.0.7.apk` (inchangé) | voir `dist/SHA256SUMS` | `CN=CELLGUARD` — `6e69a381…fd92be` (**officielle**) |

Le module embarqué dans l'APK QA est **identique octet pour octet** au ZIP
autonome (`assets/cellguard-module.zip` = `e9b07b8e…8d5f968`), vérifié par
`sha256sum`. `dist/` n'a pas été touché : aucun artefact non officiel n'y entre.

### Ce que la 1.0.10 ne prouve pas

- Aucun test sur appareil réel : le comportement du noyau Pixel 8 Pro / Android 17
  (netd, eBPF, changements d'interface réels) reste **non validé**.
- Le test « même effectif, UID différents » ne discrimine pas la mutation : il
  est conservé comme garde, pas comme preuve de D39.
- `descendantsGone` s'appuie sur `/proc/<pid>/environ`. Sur un appareil où `/proc`
  masque l'environnement des processus d'un autre UID, la preuve échoue et le
  résultat vaut `not_stopped` : c'est un refus honnête, pas une régression, mais
  il n'a pas été observé sur matériel.

---


## 6.10 Audit 1.0.11 — défauts D46 à D52 reproduits puis corrigés

Chaque défaut a d'abord été reproduit par une assertion rouge sur le code 1.0.10,
puis corrigé jusqu'à ce que la suite complète soit verte (467 assertions).

| # | Défaut (1.0.10) | Preuve | Correction |
|---|---|---|---|
| D46 | Le verrou était un *répertoire* : `link(2)` copie un fichier **dans** un répertoire, donc une revendication pouvait réussir à l'intérieur d'un verrou existant, et un verrou orphelin bloquait le moteur sans fin | T40, T73 | verrou fichier `pid` + heure de démarrage, posé par `link(2)` ; refus explicite de toute destination qui est un répertoire |
| D47 | `daemon stop` tuait le PID du fichier sans vérifier que ce PID était encore *ce* démon | T49, T74 | comparaison de l'heure de démarrage `/proc/<pid>/stat` ; `ERROR=pid_reused` sinon |
| D48 | Un second démon pouvait démarrer sur un démon vivant (fenêtre entre le test et le `nohup`) | T74 | `daemon start` prend le verrou avant de tester puis de lancer |
| D49 | `action.sh` pouvait imprimer deux `RESULT=` (dont un vide) : un lecteur strict y voit une réponse ambiguë | T61, T62 | un seul `RESULT=`, plus `PANIC_RESULT=`, `CLEAN_V4/V6` issus de la preuve |
| D50 | `uninstall.sh` supprimait l'état sans preuve indépendante, et ne distinguait pas « démon arrêté » de « démon impossible à arrêter » | T63, T64, T79 | `bin/cellguard-proof.sh` consommé par le désinstalleur ; refus `daemon_running` / `cleanup_not_verified` / `state_not_removed` |
| D51 | L'installeur pouvait perdre un `.old` d'une installation interrompue | T60, T80 | `$STATE/rescue/backup.<ts>.<pid>`, trois copies conservées, jamais écrasées |
| D52 | La fixture de test ne contenait pas tous les scripts du module, et un démon résiduel recréait le répertoire d'état derrière les tests | T63 (faux positif) | `reset_env` copie tout `magisk/bin/`, `kill_stray_daemons` n'arrête que les démons du fixture |

Nouveaux scénarios : T75 (installation neuve prouvée), T76 (mise à jour réelle,
le nouveau démon tourne), T77 (UID invalide refusé avant permutation), T78 (archive
modifiée après annonce de son empreinte), T79 (désinstallation refusée quand le
démon ne peut pas être arrêté), T80 (sauvegarde d'un `.old` orphelin), T81 (le ZIP
publié contient le script de preuve dont il dépend).

---

## 6.11 Audit 1.0.12 — défauts D53 à D59 reproduits puis corrigés

Chaque défaut a d'abord été reproduit par une assertion rouge, puis corrigé
jusqu'à ce que la suite complète soit verte (**531 assertions**, 93 sections,
**255 tests unitaires**).

| # | Défaut (1.0.11) | Preuve | Correction |
|---|---|---|---|
| D53 | `daemon_state` ne connaissait que « vivant » et « mort » : un PID dont `/proc/<pid>/cmdline` ou `/proc/<pid>/stat` était illisible était traité comme mort, et l'installeur écrasait un moteur dont le démon pouvait encore tourner | T86, T87 (fixture `/proc` illisible via `CELLGUARD_PROC`) | trois réponses `alive` / `dead` / `unknown` ; `old_daemon_unknown` et `stop_new_unknown` refusent la permutation et la restauration ; un zombie (`Z`) est mort, un état illisible ne l'est pas |
| D54 | L'installeur pouvait annoncer `RESULT=ok` avec une famille sans backend, ou avec un binaire présent mais inutilisable | T83, T86 (`iptables=` absent, `selftest` en échec) | étapes `backends` (nomme `v4_backend_missing` / `v6_backend_missing` avant toute écriture, réponse devant être complète : `END=ok`) et `selftest` (`owner_match_v*`, `oif_match_v*` ⇒ `v4_backend_unusable`) |
| D55 | La cause de l'échec du nouveau moteur était écrasée par la revalidation de l'ancien pendant le retour arrière | T86 (`VERIFY_ERROR=` vide) | `failed_verr` capturé avant la restauration, publié en `VERIFY_ERROR=` |
| D56 | `cellguard-proof.sh` lisait la première occurrence de chaque clé : une réponse dupliquée ou incomplète pouvait être acceptée, et une famille illisible pouvait être annoncée `clean` | T65, T83 (mutant « premier occurrence » : le test doit échouer sur le mutant) | liste `REQ_KEYS`, `pair_count` = 1, `dup_keys`, `missing_key`, `unknown_lines`, `END=ok`, `snapshot=stable` ; une famille illisible est `absent` |
| D57 | Un événement réseau dont l'invalidation échouait laissait la preuve précédente affichée comme courante, et la vérification suivante pouvait republier `ACTIVE` | `EngineCoordinatorTest` : `a lost proof is ERROR and an in-flight verification cannot restore ACTIVE`, `a failed verification is ERROR, not a lingering CHECKING`, `the next verification decides again after a lost proof` | `proofLost` (volatile) + incrément de `networkGeneration` + `ERROR` / `NETWORK_INVALIDATION_FAILED` ; `publish()` refuse toute publication tant que la preuve est perdue ; `beginCheck()` repart d'une tentative neuve |
| D58 | Reprise d'un verrou : `check` puis `rm` n'est pas atomique, l'ancien propriétaire pouvait supprimer le verrou d'un nouveau | T73, T74 (course reprise/relâchement) | `lock_takeover_stale` / `takeover_stale` : `rename(2)` d'abord (un seul gagnant), identification du fichier déplacé, remise en place si le verrou a changé de main ; `lock_release` suit la même règle |
| D59 | `/proc/<pid>/environ` est l'environnement **reçu à `exec`** : un sous-shell issu d'un `fork` n'y porte pas le marqueur et survivait à l'annulation d'une commande root | `ReliabilityTest` : `a grandchild cannot write after the cancelled command returned` (marqueur écrit 600 ms après l'annulation) | l'arbre est résolu par les liens parent/enfant de `/proc/<pid>/stat`, la commande est **gelée** (`SIGSTOP`) avant le balayage, l'arbre **et** les porteurs du marqueur sont tués, puis recomptés (`ALIVE=0`) ; verdict `STOPPED` / `STILL_ALIVE` / `NOT_STOPPED` / `UNKNOWN` |

Nouveaux tests unitaires : `NetworkEventPipelineTest` (7), `ReliabilityTest`
(+3 : descendant d'une commande annulée, sonde illisible ⇒ `UNKNOWN`, sortie
normale d'un démon conservée), `EngineCoordinatorTest` (+9 : preuve perdue,
génération, identité de l'ensemble d'UID), `EngineRepositoryInstallTest`
(`descendants_still_alive`).

Nouvelles sections du harnais : T82–T85 (la preuve refuse un relevé instable, une
clé dupliquée, une clé manquante, une ligne inconnue, un backend absent), T86–T87
(l'installeur exige les deux familles prouvées et un backend qui passe `selftest`),
T88 (`daemon_state` inconnu), T89–T91 (reprise de verrou : un ancien propriétaire
n'efface jamais un verrou qui a changé de main, cycle de vie du démon cohérent).

---

## 6.12 Audit 1.0.13 — défauts C1, C2, C6, C7 reproduits puis corrigés

Chaque défaut a d'abord été **reproduit** (test rouge, ou mutant réintroduisant la
logique 1.0.12), puis corrigé, puis le test est repassé au vert.

| Défaut | Reproduit par | Ce que le test vérifie |
|---|---|---|
| **C7** — `su -c` rejoint tous ses arguments en une seule chaîne (Magisk 31.0), donc le nettoyage d'arbre recevait `$1` vide et annonçait « 0 vivant » | `MagiskSuInvocationTest` (JVM) simule la jointure d'arguments de `su` ; `ReliabilityTest` couvre les verdicts `PROVEN` / `NOT_STOPPED` / `STILL_ALIVE` | la commande est passée en **une** chaîne, le jeton `CELLGUARD_EXEC` est aléatoire par exécution, un descendant survivant n'est jamais un succès |
| **C2** — la preuve ignorait le code de sortie de `iptables -S` et ne comptait pas les enregistrements par famille | T94 (analyseur de champs, marqueurs `E\|fam\|n`, flux malformé) | un listing en échec est `unverified` (`listing_failed_v4:1`) ; une famille dont le marqueur ne correspond pas à ses enregistrements est `unverified` ; un enregistrement d'une autre famille ne salit pas celle qu'on prouve |
| **C1** — un retour arrière validait l'ancien moteur avec la règle 1.0.12 (une seule famille suffisait) | T101 / T102 / T103 | un ancien moteur sans IPv6 ⇒ `ROLLBACK=failed`, `ROLLBACK_STEP=verify_old_failed`, `ROLLBACK_VERIFY_ERROR=v6_backend_missing` ; avec la règle 1.0.12 réintroduite (mutant) le même moteur est accepté (`ROLLBACK=ok`) ; des règles différentes ⇒ `ROLLBACK=failed` |
| **C6** — la reprise d'un verrou mort n'était pas sous exclusion mutuelle ; un fichier d'arrêt pouvait être effacé par un démarrage concurrent | T96 à T100 | sans mutex prouvé (binaire absent ou `flock` qui accepte tout) **aucune** reprise n'est tentée ; pendant la section critique le mutex est réellement tenu (`flock -n` échoue) et aucun verrou n'est déplacé ; deux démarrages / deux arrêts simultanés laissent exactement un démon ; un arrêt visant une autre instance ne tue pas le démon en cours |

Sections ajoutées : T96 (mutex absent ou menteur), T97 (A/B sur la reprise d'un
verrou mort + mutant sans mutex), T98 (un démarrage n'efface pas l'arrêt du démon
en cours), T99 (arrêt adressé à une autre instance), T100 (deux démarrages et deux
arrêts simultanés), T101–T103 (retour arrière prouvé dans les deux familles),
T94 (preuve : code de sortie et analyseur par famille).

## 6.13 Audit 1.0.14 — les trois restes (C2, C6, C7), reproduits par mutation

L'audit de la 1.0.13 avait laissé trois points ouverts. Pour chacun, le test
**échoue sur le code d'avant** : le harnais réinjecte le défaut (`engine-tests/mutate.py`,
ou un mutant écrit à côté) et vérifie que le test le voit. Un test qui ne passe
que sur le code corrigé ne prouve rien du défaut.

| Défaut | Reproduit par | Ce que le test vérifie |
|---|---|---|
| **C2** — une table partielle, avec un code de sortie 0, pouvait être déclarée `clean` | T105 (liste partielle + statut 0), T92 (statut ≠ 0), T93 (réponse vide nommée), T94 (comptage par famille), T95 (seuls les résidus CELLGUARD salissent) | une liste partielle ou vide est `unverified`, jamais `clean` ; une famille dont le marqueur `E\|fam\|n` ne correspond pas à ses enregistrements est `unverified` ; une règle d'Android/netd/VPN ne salit pas la famille |
| **C6** — la libération du verrou ne passait pas par le mutex partagé ; un propriétaire sortant pouvait effacer le verrou d'une instance plus récente | T97 (A/B sur la reprise d'un verrou mort, **mutant sans mutex**), T100 (deux démarrages et deux arrêts simultanés) | sans mutex prouvé aucune reprise n'est tentée ; pendant la section critique le mutex est réellement tenu ; deux départs simultanés laissent exactement un démon |
| **C6** — un démarrage pouvait effacer l'arrêt du démon en cours | T98 (l'arrêt nomme l'instance), T108 (une demande périmée n'atteint jamais l'instance suivante) | une demande nommant une autre date de démarrage, un PID seul, une date non numérique ou une ligne en trop ne sont pas des demandes ; l'instance qui possède le verrou efface les demandes périmées |
| **C7** — l'identité du processus était relue au moment du nettoyage (PID réutilisé ⇒ comparaison avec le nouveau propriétaire) | T106 (quatre demandes qui ne nomment pas l'instance, puis **mutant 1.0.13** de `stop_requested`), `RootShellCleanupTest` (JVM) | une identité lue au lancement est transportée telle quelle ; `start=` vide ou non numérique n'est jamais comparé ; `IDENTITY=0` n'est ni gelé ni tué ; `IDENTITY=gone` laisse le balayage par marqueur faire la preuve ; `IDENTITY=?` ne prouve rien |
| **C7** — un code de sortie 0 excusait tout processus survivant | T107 (**mutant 1.0.13** de l'ordre d'écriture : la demande est écrite avant la vérification d'identité), `RootShellCleanupTest` | une commande qui échoue ne conserve rien, même avec l'option ; un code 0 sans option balaie le survivant ; l'option garde le processus et le verdict le nomme |

Tests JVM ajoutés : `RootShellCleanupTest` (15) — identité construite avec la
valeur lue au lancement, identité vide ou non numérique jamais comparée, verdicts
`gone` / `0` / `?` / gel raté / table illisible / sonde inachevée, processus
étranger dont le numéro a été réutilisé ni gelé ni tué, porteur du marqueur balayé
quand la racine a disparu, sortie propre sans option, échec avec option,
annulation avec option, commande ordinaire toujours comptée.

Sections du harnais ajoutées ou réécrites : T92–T95 (preuve par famille), T97
(reprise de verrou déterministe, mutant sans mutex), T100 (concurrence),
T105 (table partielle + statut 0), T106 (une demande nomme l'instance, mutant
1.0.13), T107 (un refus ne laisse pas de demande, mutant d'ordre), T108 (une
demande périmée n'atteint pas l'instance suivante). T10 et T34 ont été mis à jour :
un fichier d'arrêt **vide** n'est plus une demande, l'arrêt passe par
`cellguardctl daemon stop` et attend la réponse du moteur.

## 6.15 Audit 1.0.16 — ce qui n'a pas été prouvé n'est pas un succès

La 1.0.15 laissait trois silences : un démon déclaré vivant sur un fichier
illisible, une libération de verrou « réussie » alors qu'elle avait échoué, et un
balayage de processus qui confondait « mort » et « illisible ».

| Défaut | Reproduit par | Ce que le test vérifie |
|---|---|---|
| **C6** — un démon était dit vivant dès que le fichier PID était lisible, et `daemon=1` ne distinguait pas « vérifié » de « supposé » | T110 §1–4 | un fichier PID malformé, un fichier réduit au PID, ou un battement de cœur illisible donnent `daemon_state=unknown` et `daemon=0` ; `daemon start` refuse (`daemon_unverifiable`) avec `REASON=pid_malformed` / `starttime_missing` et **garde** le fichier ; `daemon stop` refuse de même ; un PID étranger est `dead`, jamais `alive` |
| **C6** — une libération de verrou qui échouait était indiscernable d'une réussie | T110 §5 (crochet `FAKE_IPT_HOOK` qui retire le binaire `flock` pendant que la commande tient le verrou) | le verrou est **conservé**, `last_error=lock_release_failed:no_mutex`, `status` le publie, et la commande suivante reprend le verrou d'un propriétaire mort |
| **C7** — un processus absent et un processus illisible donnaient le même verdict | `RootShellCleanupTest` (JVM, arbre `/proc` simulé) | `IDENTITY=gone` pour une racine absente (preuve par marqueur), `IDENTITY=?` + `UNKNOWN=1` pour une racine présente mais illisible, `IDENTITY=?` pour une identité jamais lue, `IDENTITY=0` pour une date de démarrage différente |
| **C7** — un balayage pointé ailleurs pouvait signaler un processus hôte | `RootShellCleanupTest` | avec `CELLGUARD_PROC` sur un arbre simulé, aucun signal n'est envoyé : un `sleep` hôte dont le numéro est réclamé par l'arbre survit |

Détail du balayage : `stat_of` distingue désormais l'absence (`return 1`) de
l'illisibilité (`return 2`), un dernier enregistrement sans retour à la ligne
n'est plus pris pour une absence (`read` sort en 1 à EOF même quand il a lu), et
la décision d'identité se lit dans cet ordre : absent → `gone`, illisible →
`?`/`unknown`, identité jamais lue → `?`, sinon comparaison.

Tests JVM : `RootShellCleanupTest` passe de 15 à **21** tests (arbre simulé,
identité absente/illisible/différente, identité vide, processus hôte préservé).
Harnais : **715 assertions**, `PASS: 715 FAIL: 0`.

## 6.16 Audit 1.0.16 (correctifs) — la table des processus est lue, pas supposée

Trois défauts précis restaient après la 1.0.16 : la table des processus de
`cellguardctl` n'était pas vérifiable, les erreurs du balayage côté application
n'étaient pas détectées explicitement, et le moteur annonçait une version
différente de celle du module.

| Défaut | Reproduit par | Ce que le test vérifie |
|---|---|---|
| **C6** — `/proc` était écrit en dur : la seule façon de tester les décisions « mort / vivant / inconnu » était de lire le vrai `/proc` | T111 §1–3, et deux mutations (`ctl-ignore-proc-env`, `ctl-no-root-guard`) | `CELLGUARD_PROC` choisit la table ; une table **absente** ou **illisible** donne `daemon_state=unknown` et `daemon_reason=proc_unavailable`, jamais `dead` ; la mutation réinjecte la 1.0.16 et répond `dead`, ce qui rend le test rouge |
| **C6** — un PID présent mais illisible (stat, cmdline, ou répertoire non traversable) pouvait être conclu mort | T111 §5–6 | `daemon_state=unknown` avec `stat_unreadable` / `cmdline_unreadable` ; `daemon start` et `daemon stop` refusent (`proc_unavailable`), aucun démon n'est lancé, le fichier PID est conservé |
| **C6** — un PID réutilisé, un fichier malformé, un fichier sans date de démarrage | T111 §4, 7–9 | `dead` pour un processus étranger ou une date de démarrage différente, `unknown` + `pid_malformed` / `starttime_missing` sinon |
| **C6** — l'indirection ne devait rien changer sur l'appareil | T111 §14 | la vraie table prouve encore le démon (`alive`) et le stoppe |
| **C7** — une erreur de `grep` sur un fichier lisible (SELinux, hidepid) laissait le balayage aveugle et le verdict `STOPPED` | `RootShellCleanupTest` — *an error about a file that is still there is a missing proof* | une réponse partielle (des correspondances **et** une erreur) donne `UNKNOWN=1` et le verdict `UNKNOWN` ; la 1.0.16 exigeait `-O && !-r` et rendait `STOPPED` |
| **C7** — une erreur sur un fichier disparu est une course, pas un aveuglement | *an error about a file that has gone is a process race* | `UNKNOWN=0`, verdict `STOPPED` |
| **C7** — un `grep` qui échoue sans nommer de fichier | *a grep that failed without naming a file is not a proof* | `UNKNOWN=1` |
| **C7** — un marqueur qui ne peut pas être relu | *a marked process whose marker cannot be re-read is neither killed nor stopped* (vrai `grep`, vrai processus hôte) | `UNKNOWN=1`, verdict `UNKNOWN`, et le processus n'est **pas** signalé : `marker_of` répond 0 (marqueur), 1 (pas de marqueur) ou 2 (illisible) |
| **C7** — un environnement illisible sur un vrai système de fichiers | *a real grep that cannot read an environ is a missing proof* | `UNKNOWN=1` |
| **C7** — le budget du balayage | *a marked process that cannot be stopped is reported alive, not stopped* | cinq passes, puis `ALIVE=1` et le verdict `STILL_ALIVE`, jamais `STOPPED` |
| **C7** — une table illisible pendant le balayage | *a table that cannot be read is never a stopped sweep* | `UNKNOWN=1` |
| **Version** — `cellguardctl` annonçait 1.0.15 dans un module 1.0.16 | T112 | `cellguardctl version`, `status` et `module.prop` donnent la même chaîne, `1.0.16` |

Portée de l'erreur : une erreur de `grep` n'est une preuve manquante que pour un
fichier appartenant à un processus **du même utilisateur** que le balayage — la
seule population qui peut porter le marqueur de cette exécution. Un fichier
d'un autre utilisateur, ou un fichier disparu, n'aveugle pas le balayage ; sans
cette portée, un balayage non privilégié serait `UNKNOWN` en permanence sur un
système multi-utilisateur.

Tests JVM : `RootShellCleanupTest` passe de 21 à **28** tests ; total JVM
**293** tests, `failures 0 errors 0`. Harnais : **748 assertions**,
`PASS: 748 FAIL: 0` (deux vérifications conditionnelles de la course
démarrage/arrêt de T109 ne s'exécutent que si un démon survit à la course).

## 6.17 Audit de `cdeaad0` — deux écarts précis, reproduits puis corrigés

| Défaut | Reproduit par | Ce que le test vérifie |
|---|---|---|
| **C6** — un fichier PID existant dont la première ligne est vide était lu comme « démon arrêté » | T113 §2–3, mutant `ctl-empty-pid-dead` | `daemon_state=unknown`, `daemon_reason=pid_empty`, `daemon=0`, `warnings=daemon_unknown` ; `daemon start` refuse (`daemon_unverifiable`), aucun démon n'est lancé ; `daemon stop` refuse (`pid_unverifiable`), le fichier est **conservé** et son `cksum` est identique ; aucune demande d'arrêt n'est écrite. Le mutant, qui remet `DAEMON_STATE=dead`, répond `dead` et rend le test rouge |
| **C6** — `daemon stop` supprimait ce fichier et annonçait un succès | T113 §2–3, mutant `ctl-stop-erases-empty` | `RESULT=error` + `ERROR=pid_unverifiable` + `REASON=pid_empty`, fichier présent et inchangé. Le mutant, qui remet le `rm -f` et `RESULT=ok`, supprime le fichier et rend le test rouge |
| **C6** — un fichier existant mais illisible n'était pas distingué de son absence | T113 §5 | `unknown` + `pidfile_unreadable`, refus au démarrage et à l'arrêt, fichier conservé |
| **C6** — un fichier malformé restait refusé (non-régression) | T113 §4 | `unknown` + `pid_malformed`, refus des deux commandes, fichier inchangé |
| **C6** — l'absence réelle de fichier doit rester un arrêt normal | T113 §1, §6 | sans fichier : `RESULT=ok`, `daemon=0` ; avec un PID prouvé disparu : `dead`, arrêt `ok`, fichier périmé effacé |
| **C7** — une erreur `grep` sur un fichier **appartenant à un autre utilisateur** était excusée par `-O` | `RootShellCleanupTest` — *an error about another user's file is not proof of absence* (fichier réel : un `/proc/<pid>/environ` étranger, ou `chown` quand le harnais est root) | `UNKNOWN=1`, verdict `UNKNOWN`, aucun signal envoyé (un `sleep` témoin survit) |
| **C7** — c'est bien `-O` qui produisait le faux `STOPPED` | `RootShellCleanupTest` — *the ownership exception is what turned a blind sweep into stopped* (mutation en mémoire du script généré : `-O`, `foreign=0` et la tolérance `foreign` réintroduits) | le script corrigé ne contient plus `-O` ; le mutant, avec la **même** réponse de `grep`, rend `STOPPED` |
| **C7** — un `grep` sans correspondance est une réponse complète | *a grep that found nothing is an answer, not a doubt* | `UNKNOWN=0`, verdict `STOPPED` |
| **C7** — un `stat` illisible est une preuve manquante, quel que soit son propriétaire | *a stat that cannot be read is a missing proof, whoever owns it* | `UNKNOWN=1`, verdict `UNKNOWN` |

Portée de la règle C7 : toute erreur sur un fichier encore présent rend le
balayage `UNKNOWN`, sans consulter `-O` ni les permissions approximatives. Une
erreur sur un fichier réellement disparu reste une course, mais seulement après
avoir vérifié la disparition (`[ -e ]`). `marker_of` garde ses trois réponses
(0 marqueur, 1 absence prouvée ou processus disparu, 2 indéterminable) et un
`2` n'est jamais signalé.

Harnais JVM : `RootViewShell` place sur `PATH` un `grep` qui ne voit que les
environnements de l'utilisateur du harnais — la population que root voit sur un
appareil. Sans lui, un harnais non privilégié répondrait `UNKNOWN` pour chaque
commande, ce qui est vrai du harnais mais ne dit rien du moteur.

Tests JVM : **297** tests, `failures 0 errors 0` (dont `RootShellCleanupTest`
28 → **32**). Harnais : **800 assertions**, `PASS: 800 FAIL: 0` — T113 en ajoute
**50**, et les deux vérifications conditionnelles de la course démarrage/arrêt
de T109, absentes des deux exécutions précédentes, ont couru cette fois.

## 6.18 Dernière vérification C6 — zéro n'est pas un PID

`case "$pid" in ''|*[!0-9]*)` acceptait `0` : les chiffres étaient là, la
positivité n'était pas vérifiée. Le moteur cherchait ensuite `/proc/0`, ne le
trouvait pas, et concluait `dead` — donc `daemon start` effaçait le fichier et
lançait un second démon, et `daemon stop` le supprimait en annonçant un succès.

La règle est maintenant écrite une fois, dans `valid_pid()` : un entier
strictement positif, au plus dix chiffres. Elle est appelée par `pid_state()`
(`bad_pid`), `daemon_state()` (`pid_malformed`) et `cmd_daemon stop`
(`pid_unverifiable` + `pid_malformed`). Les zéros de tête sont retirés avant le
test, ce qui rend `0`, `00` et `0000` identiques — la chaîne vide de chiffres
significatifs.

| Cas | Attendu |
|---|---|
| `0`, `00`, `0000` | `daemon_state=unknown`, `daemon_reason=pid_malformed`, `warnings=daemon_unknown`, `daemon=0` |
| `daemon start` sur ces valeurs | `ERROR=daemon_unverifiable`, `REASON=pid_malformed`, aucun démon lancé |
| `daemon stop` sur ces valeurs | `ERROR=pid_unverifiable`, `REASON=pid_malformed`, aucun signal, aucune demande d'arrêt, fichier conservé (cksum identique) |
| PID positif disparu (`999999`) | `dead`, arrêt `ok`, fichier périmé effacé — comportement inchangé |
| Démon réel | `alive`, démarrage et arrêt normaux |

**T114** (44 vérifications) couvre les trois orthographes de zéro, un témoin
`sleep` qui doit survivre (aucun signal), le PID positif disparu, un vrai
démon, et trois vérifications de mutation. **Mutation** `ctl-zero-pid-valid`
remet `rest=${1}` dans `valid_pid()` : tout chiffre redevient un PID, le mutant
répond `dead` pour `0` et efface le fichier — les vérifications « PID 0 is
unknown » et « the PID 0 file is kept » deviennent rouges.

Le test JVM `ReliabilityTest` sur les descendants d'une commande expirée a été
rendu déterministe : un hôte chargé peut affamer le budget de six secondes du
balayage et laisser la réponse vide, ce qui donne `UNKNOWN` (le moteur refuse
d'annoncer ce qu'il n'a pas pu prouver). La vérification de survie s'exécute à
chaque tour ; seul l'aveu de preuve est retenté une fois, sur un scénario neuf.

Harnais : **844 assertions**, `PASS: 844 FAIL: 0` (T114 = 44). JVM : **297**
tests, `failures 0 errors 0`.

## 6.19 Dernier contrôle C6 — un PID est canonique ou ce n'est pas un PID

`valid_pid()` retirait les zéros de tête dans une variable temporaire `rest`
sans jamais réécrire la valeur utilisée par les appelants. `000123` passait donc
comme PID positif, puis `pid_state()` cherchait `$PROC/000123` — qui n'existe
pas — et répondait `dead`. Défaut reproduit sur un faux `/proc` contenant un
processus **123** vivant (`cellguardd`) : avec un fichier PID `000123`, le
moteur répondait `daemon_state=dead` et `daemon start` effaçait le fichier.

La règle est désormais un **format canonique** : `[1-9]` suivi de 0 à 6
chiffres, valeur ≤ 4194304 (plafond du noyau). Aucune réécriture : un PID non
canonique est refusé, jamais converti. Comme le démon écrit le sien avec `$$`,
aucune autre orthographe n'est légitime.

| Entrée | `valid_pid` | `daemon_state` | `start` / `stop` |
|---|---|---|---|
| `123` (canonique) | oui | `alive` si le processus est là | normal |
| `0`, `00`, `0000` | non | `unknown` / `pid_malformed` | refus |
| `00123`, `000123`, `00000000001` | non | `unknown` / `pid_malformed` | refus |
| vide (fichier présent) | non | `unknown` / `pid_empty` | refus |
| `abc`, `12a` | non | `unknown` / `pid_malformed` | refus |
| `4194305` et au-delà | non | `unknown` / `pid_malformed` | refus |

**T115** (44 vérifications) monte un faux `/proc` où **123** est un `cellguardd`
vivant, puis vérifie que `00123`, `000123` et `00000000001` donnent `unknown` +
`pid_malformed` + `warnings=daemon_unknown` + `daemon=0`, que `start` et `stop`
refusent, qu'aucun démon n'est lancé, qu'aucun signal n'est envoyé (témoin
`sleep`), que le fichier est conservé à l'octet près et qu'aucune demande
d'arrêt n'est écrite. Le même arbre prouve que `123` est `alive` : le fichier
`000123` ne peut donc pas être lu comme la preuve d'une disparition. Le cas
canonique est rejoué de bout en bout sur la vraie table (démarrage + arrêt).

**Mutation** `ctl-leading-zero-pid-valid` rétablit l'ancienne règle (zéros de
tête retirés pour le test seul). Contre **le même arbre**, le mutant répond
`dead` pour `000123`, efface le fichier et annonce `RESULT=ok` — les
vérifications « 000123 is unknown » et « the 000123 file is kept » deviennent
rouges. La mutation `ctl-zero-pid-valid` a été réécrite pour la nouvelle règle
(elle rétablit « des chiffres suffisent », donc `0` accepté).

Harnais : **888 assertions**, `PASS: 888 FAIL: 0` (T115 = 44).

## 6.17 Audit 1.0.17 — un candidat ne remplace jamais une preuve par une supposition

L'audit de la 1.0.16 a cherché les chemins où un **succès** pouvait être publié
sans que l'état correspondant ait été prouvé. Sept corrections, chacune couverte
par un test de régression :

1. **Validation identique au boot et au candidat.** `validate_config_file()`
   délègue à `parse_config` ; un candidat ne peut plus être accepté par une
   grammaire plus laxiste. T38 rejoue la grammaire stricte sur `sync`.
2. **Retour arrière sans configuration validée.** `restore_validated()` retire
   les règles puis **prouve** l'absence de chaîne, règle ou saut CELLGUARD ;
   `ROLLBACK=failed` si un résidu subsiste. T121 crée un résidu `CELLGUARD4_C`
   que `remove_family` ne possède pas et vérifie que le retour arrière n'est pas
   annoncé comme réussi.
3. **Instantané illisible ≠ chaîne vide.** `chain_snapshot()` renvoie `2` quand
   la chaîne existe mais ne peut être lue ; `apply_all` s'arrête avec
   `snapshot_failed` au lieu de restaurer depuis un fichier vide. T116.
4. **Pas d'interface : différer seulement s'il y a des UID.** Une configuration
   active sans UID (ou une désactivation) retire les règles héritées même sans
   interface. T8/T9/T22 vérifient le cas avec UID ; le cas sans UID est couvert
   par la condition `[ -n "$CFG_UIDS" ]`.
5. **Démon vivant sans battement.** `daemon start` refuse (`heartbeat_missing`)
   au lieu d'effacer le fichier d'un pair vivant. T118.
6. **`panic` sans configuration.** Le fichier `enabled=0` est recréé ; un échec
   d'écriture est `config_write_failed`, distinct d'un noyau non nettoyé. T119.
7. **Saut étranger = sale, pas illisible.** Les enregistrements `F|` sont lus et
   comptés ; `foreign_jumps_v4=1` donne `dirty` + `residue_v4`. T120 (le test
   attend `DETAIL_V4`, pas `PROOF_ERROR` : un verdict sale n'est pas une réponse
   inutilisable).

Côté JVM : `ApplyVerifier.deferred()` exige l'identité de la configuration
(activée, mode, nombre exact d'UID) et une réponse complète/stable sans
interface ; `setInterfaces` refuse une liste invalide au lieu de la rétrécir ;
une poussée d'interfaces qui échoue conserve l'état observé ; les backends
absents sont des défauts visibles ; une liste d'applications vide n'est jamais
appliquée. `ApplyVerifierTest`, `EngineCoordinatorTest`, `ProtectionStateTest` et
`RuleTransactionTest` couvrent ces règles.

Harnais : **916 assertions**, `PASS: 916 FAIL: 0`. JVM : **308 tests**, 0 échec.

## 7. Ce qui n'a pas été testé et pourquoi

- **Aucun APK signé 1.0.8 produit** : la clé de signature (identité
  `6e69a381…fd92be`, 1.0.1 et suivantes) n'est pas présente dans
  l'environnement de développement, et le dépôt ne la contient pas — c'est
  volontaire. `assembleRelease` compile et produit un APK **non signé**, mais
  aucune release 1.0.8 n'a été publiée : publier un APK signé avec une autre clé
  casserait la mise à jour en place et l'identité de l'application. La 1.0.7
  publiée reste donc la dernière version installable.
- **Aucun appareil Android** dans l'environnement : pas de Pixel 8 Pro, pas de
  Magisk réel, pas de noyau Android. Les tests noyau sont donc simulés.
- **Aucun émulateur rooté** disponible : un émulateur standard ne fournit ni
  `su` ni iptables exploitables pour un test représentatif.
- **Android 17** n'a pas pu être exécuté : la compilation cible bien l'API 37,
  mais le comportement runtime d'Android 17 (netd, règles par défaut) n'a pas
  été observé.
- **Consommation batterie réelle** non mesurée ; les choix sont documentés
  (démon à 15 s, vérification d'intégrité toutes les 90 s, heartbeat par minute,
  écritures limitées) mais non profilés sur appareil.
- **Le noyau Android n'est pas simulé fidèlement** : le faux `iptables` modélise
  les chaînes, jumps et règles `owner`/`-o`, mais pas netd, les tables
  `mangle`/`raw`, les priorités de `-I`, ni le comportement de `-j REJECT` sur
  un vrai noyau. Les tests prouvent la logique du moteur, pas le noyau.

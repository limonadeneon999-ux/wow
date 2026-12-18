# Limites connues et compatibilité

Ce document liste ce que CELLGUARD **ne fait pas** ou **ne garantit pas**, afin
d'éviter toute attente erronée.

---

## 1. Réseau

### Backend manquant = protection partielle affichée en erreur
Si `iptables` (IPv4) ou `ip6tables` (IPv6) est absent du système, la famille
correspondante n'est **pas** filtrée. L'application refuse alors d'afficher
`ACTIVE` et affiche `ERREUR` avec la cause exacte (`IPV4_BACKEND_MISSING` ou
`IPV6_BACKEND_MISSING`). C'est volontaire : annoncer « protégé » alors qu'une
famille passe librement serait faux. Sur Android 17 stock, les deux backends
sont présents ; cette limite ne concerne que des systèmes modifiés.

### Descendants d'une commande root annulée (1.0.12)
Une commande root annulée est tuée avec **tout l'arbre** qu'elle a lancé : les
liens parent/enfant sont résolus pendant que la commande est gelée (`SIGSTOP`),
puis l'arbre et les porteurs du marqueur `CELLGUARD_EXEC` sont tués et recomptés.
Deux cas restent hors de portée, et sont signalés plutôt que masqués :

- **Un processus qui s'est détaché avant l'annulation** (`setsid`, double
  `fork`, ou réattachement au PID 1 après la mort de son parent) n'est plus
  relié à la commande. S'il n'a pas été `exec`é avec le marqueur, il n'est pas
  retrouvable par le noyau à partir de l'application.
- **Un `/proc` illisible** (SELinux, `hidepid`, noyau modifié) ne permet pas de
  prouver l'arrêt : le verdict est `UNKNOWN`, jamais « arrêté ». L'appelant
  traite `UNKNOWN` comme un échec (`descendants_unknown`).

Aucune commande du moteur ne se détache volontairement, sauf `daemon start`
(qui lance le démon en arrière-plan et se termine normalement : ce cas est
exempté, la sortie propre n'est pas une annulation).

### UID effectifs
`blocked_uids` renvoyé par le moteur compte les UID **effectivement appliqués** :
une configuration désactivée rapporte `0`, même si le fichier conserve la liste
pour que `cellguardctl enable` puisse la restaurer. L'application, elle, envoie
zéro UID quand la protection est désactivée : le fichier du moteur et l'état
affiché ne peuvent pas se contredire.

### Qui vérifie quoi
Depuis la 1.0.5, **le moteur et l'application vérifient la structure**, pas les
compteurs.

- Le démon (`cellguardd`) appelle `cellguardctl apply` à chaque réveil ; `apply`
  compare désormais la chaîne réelle à la configuration attendue (chaîne
  présente, renvoi unique en position 1, jeu de règles exact, autre chaîne vide)
  et reconstruit la chaîne dès qu'un champ diffère. Il répare donc aussi une
  dérive de contenu, y compris à effectif constant (une règle remplacée par un
  autre UID). Coût : quelques appels `iptables -S` par cycle, pas par seconde.
- L'application refait cette comparaison **champ par champ** à chaque lecture,
  avec sa propre implémentation (`RuleVerifier`), et refuse `ACTIVE` au moindre
  écart.

Une divergence introduite par un autre outil est donc réparée au cycle suivant
du démon, et signalée en `ERREUR` en attendant.

### Version du module et de l'application
Le protocole de vérification est passé en **v2** avec la 1.0.5 (positions des
renvois, chaînes présentes, lignes illisibles, `END=ok`). Un module 1.0.4
installé avec l'application 1.0.5 est détecté (`proto` absent) et affiché
`ERREUR · Module trop ancien` : l'application refuse de déclarer une protection
qu'elle ne peut pas prouver. Il suffit de réinstaller le module depuis
l'application (Paramètres → Module). Inversement, un module 1.0.5 accepte sans
risque une application plus ancienne (elle ignore simplement les champs
supplémentaires).

### VPN
Le filtrage s'applique aux sockets créés par l'application bloquée, en
correspondance avec l'interface de sortie cellulaire. Lorsqu'un VPN est actif,
le trafic est encapsulé et émis par l'application VPN (autre UID) à destination
de l'interface cellulaire : **il peut donc échapper au blocage**.

- L'application détecte un VPN actif et affiche un avertissement sur l'accueil
  et dans le diagnostic.
- Aucune tentative de contournement du VPN n'est faite (ce serait intrusif et
  fragile).

### Partage de connexion (hotspot / USB / Bluetooth)
Le trafic des clients connectés n'appartient pas à l'UID de l'application
partageuse : il **n'est pas filtré** par les règles par application.

### Wi-Fi, Ethernet, Bluetooth
Volontairement non filtrés. Une application bloquée en cellulaire conserve un
accès complet en Wi-Fi/Ethernet. C'est une exigence du produit, pas un défaut.

### IPv6 et CLAT
IPv4 et IPv6 sont filtrés. Les interfaces `clat*` (464xlat, IPv4 sur réseau
IPv6-only) sont incluses dans le filtrage, ce qui évite une fuite IPv4 sur les
réseaux sans IPv4 natif.

### DNS
Le filtrage est par UID, pas par destination : une application bloquée ne peut
joindre **aucun** serveur, y compris DNS. Il n'y a pas de blocage sélectif de
domaines (ce n'est pas un Pi-hole).

---

## 2. Applications et UID

### UID partagés
Plusieurs applications peuvent partager un UID (`sharedUserId`, applications
système, certaines applications d'un même éditeur). Bloquer l'une bloque
l'ensemble. L'interface affiche le badge « UID partagé » et l'explique dans la
fiche.

### Processus isolés
Les processus isolés (`isolated_app`, UID 90000+) ne sont pas des UID
applicatifs : le moteur les **refuse explicitement** (garde-fou) et ils ne sont
pas listés. Ils ne sont donc pas filtrés.

### Applications système critiques
`android`, `com.android.phone`, System UI, providers téléphonie, network stack,
IMS, Bluetooth et CELLGUARD lui-même sont protégés et ne peuvent pas être
bloqués. La protection des autres applications système peut être désactivée dans
les réglages, à vos risques.

### Multi-utilisateur et profils de travail
L'application liste les paquets de l'utilisateur courant. Les UID des autres
utilisateurs (`userId × 100000 + appId`) sont acceptés par le moteur mais ne sont
pas énumérés par l'interface. Les applications d'un profil de travail peuvent
apparaître avec un UID distinct ; le comportement dépend du constructeur.

### UID qui changent
Les UID sont résolus à chaque application des règles à partir de
`PackageManager`. Un changement d'UID (mise à jour, réinstallation) est donc
absorbé. Le `PackageMonitor` déclenche une resynchronisation automatique après
installation/désinstallation/mise à jour.

---

## 3. Système et compatibilité

### Android 17
Compilation et cible : API 37. **Aucun test runtime sur Android 17** n'a été
effectué (pas d'appareil). Les mécanismes utilisés (`iptables`, `owner`,
`-o`, Magisk `service.sh`) sont stables depuis Android 8 et ne dépendent pas
d'API récentes, mais une validation sur appareil reste nécessaire.

### Appareils autres que le Pixel 8 Pro
Le moteur ne suppose aucun nom d'interface : il combine les interfaces rapportées
par `ConnectivityManager` et une découverte `/sys/class/net`
(`rmnet*`, `ccmni*`, `pdp*`, `wwan*`, `seth*`, `v4-rmnet*`, `clat*`). Les
appareils dont les interfaces portent d'autres noms peuvent nécessiter un ajout
au motif de découverte.

### Noyaux sans `owner` ou sans `-o`
Certains noyaux personnalisés compilent iptables sans le module `xt_owner`.
L'auto-test le détecte et signale l'échec ; le filtrage par UID est alors
impossible.

### nftables / eBPF
Non utilisés (voir [ARCHITECTURE.md](ARCHITECTURE.md#4-pourquoi-pas-nftables-ou-ebpf)).
Sur un appareil où `iptables` serait un simple shim nftables, le comportement
dépend du shim.

### Autres modules réseau
CELLGUARD n'insère qu'un jump en tête de `OUTPUT`. Un autre module qui réécrit
`OUTPUT` ou vide les chaînes peut neutraliser les règles ; le démon les répare
au cycle suivant (≤ 20 s), mais un conflit permanent est possible.

### Intégrité des applications bancaires
Comme tout appareil rooté, certaines applications (banque, paiement, streaming
DRM) peuvent refuser de fonctionner. CELLGUARD n'y change rien et ne cherche pas
à masquer le root.

---

## 4. Fonctionnement de l'application

- **Langue** : français uniquement (aucune internationalisation).
- **Thème dynamique** : nécessite Android 12+ ; désactivé par défaut.
- **Export** : via le sélecteur de fichiers Android (SAF). Aucune permission de
  stockage n'est demandée.
- **Journal** : limité aux 500 dernières entrées, stocké localement, effaçable.
- **Aucune synchronisation cloud**, aucun compte, aucune publicité, aucune
  télémétrie, aucun accès Internet (permission `INTERNET` absente du manifeste).

---

## 5. Démon

Le démon `cellguardd` est un processus shell lancé par Magisk :

- il n'est pas supervisé par Android (pas de `init` service) : si le low-memory
  killer le tue, **les règles restent actives** (elles vivent dans le noyau) mais
  la réparation automatique s'arrête jusqu'au prochain lancement de l'application
  ou redémarrage ;
- il n'écrit sur le disque que sur changement d'état ou une fois par minute ;
- il ne consomme pas de CPU entre deux cycles (sommeil de 15 s, vérification d'intégrité toutes les 90 s).

---

## 6. Ce qui n'est pas implémenté

- Blocage par domaine ou par adresse IP.
- Statistiques de trafic par application.
- Planification horaire des règles.
- Profils multiples (jeux de règles nommés).
- Filtrage du partage de connexion.
- Prise en charge des UID des autres utilisateurs dans l'interface.
- Sauvegarde/restauration de la configuration vers un fichier.

---

## Limites introduites par l'audit 1.0.10

- **Preuve d'extinction des descendants (D43).** Après une annulation ou un
  délai, `RootShell` tue l'arbre de la commande en lisant
  `/proc/<pid>/environ` et ne considère l'opération terminée que s'il peut
  prouver `ALIVE=0`. Sur un appareil où `/proc` masque l'environnement des
  processus d'un autre UID, la preuve échoue : le résultat vaut `not_stopped`
  (échec explicite) au lieu d'un succès non prouvé. Ce comportement n'a pas été
  observé sur un appareil réel.
- **Adoption d'une configuration orpheline.** L'application exige désormais que
  le `dump` et le statut portent la **même** `config_gen`. Un module antérieur à
  la 1.0.10 n'émet pas cette empreinte : l'adoption est refusée
  (`ADOPTION_INCOMPLETE`) et la mise à jour du module est proposée. Aucune règle
  n'est perdue : le moteur conserve `rules.conf`, et l'adoption redevient
  possible après la mise à jour du module.
- **Verrou du démon.** Un `.daemon.lock` dont le PID appartient à un processus
  vivant qui n'est pas un `cellguardd` est considéré comme périmé. Si un
  `cellguardd` légitime mais bloqué détenait le verrou, un second démarrage est
  refusé par le verrou du moteur (`ERROR=busy`), jamais par une double instance.

---

## Limite de mise à jour : changement de clé de signature (1.0.0 → 1.0.1)

La clé de signature de la 1.0.0 a été publiée par erreur dans le dépôt et doit
être considérée comme compromise. La 1.0.1 utilise une nouvelle identité.

Conséquence : Android refuse d'installer la 1.0.1 par-dessus la 1.0.0
(signatures différentes). Il faut désinstaller l'application puis réinstaller.
Le module Magisk et `rules.conf` ne sont pas concernés : la protection continue
pendant l'opération, et la 1.0.1 ré-adopte la configuration existante au premier
lancement. Procédure : [SECURITY.md](SECURITY.md#4-procédure-de-migration-100--101).

## Coût du balayage après commande (depuis la 1.0.15)

Depuis la 1.0.14, chaque commande root se termine par un balayage de `/proc`
qui prouve qu'elle n'a rien laissé derrière elle (C7). La 1.0.15 l'a ramené à
**un seul `grep`** sur tous les `/proc/<pid>/environ` plus une lecture de
`/proc/<pid>/stat` par processus, sans fork : mesuré **≈ 40 ms** sur 335
processus (contre ≈ 400 ms avec un `grep` par PID), et un processus de plus
(la sonde) par commande. Sur un téléphone qui compte ~700 processus, compter
le double. C'est le prix de la garantie « une commande qui se termine ne peut
pas laisser un processus vivant sans que ce soit dit » ; il n'y a pas de
surveillance permanente, seulement ce balayage borné à la fin de chaque
commande.

## Un état non prouvé est signalé, jamais deviné (depuis la 1.0.16)

Trois situations n'ont pas de réponse certaine, et la 1.0.16 les nomme au lieu de
les trancher :

- **Fichier PID illisible ou incomplet** — `daemon_state=unknown`, `daemon=0`,
  avertissement `daemon_unknown`. `daemon start` refuse (`daemon_unverifiable`)
  pour ne pas lancer un second moteur, et `daemon stop` refuse
  (`pid_unverifiable`) pour ne pas écrire une demande d'arrêt qui pourrait viser
  un autre processus. Le fichier est **conservé** : c'est la seule preuve
  disponible, et la supprimer rendrait le diagnostic impossible. La reprise se
  fait à la main (`cellguardctl daemon restart` après avoir vérifié
  `cellguardctl status`).
- **Libération de verrou impossible** — le verrou est conservé et
  `last_error=lock_release_failed:<raison>` est publié par `status`. La commande
  suivante reprend le verrou d'un propriétaire mort : la fuite est visible et se
  répare seule, mais elle n'est pas effacée.
- **Racine d'une commande absente avant d'avoir été identifiée** — le verdict est
  `gone` et la preuve repose sur le balayage par marqueur `CELLGUARD_EXEC`, qui
  ne demande aucune identité. Un descendant qui a effacé son environnement
  (`env -i`) reste hors de portée, comme avant.

### Une erreur de balayage n'est jamais excusée par le propriétaire (1.0.16, correctifs)
Toute erreur de lecture pendant le balayage après commande, portant sur un
fichier `/proc/<pid>/environ` **encore présent**, rend le verdict `UNKNOWN` —
que le fichier nous appartienne ou non. Seule la disparition réelle du fichier
(vérifiée, pas supposée) est traitée comme une course de processus. Conséquence
assumée : un balayage non privilégié sur un système multi-utilisateur répond
`UNKNOWN` pour chaque commande, parce qu'il ne peut pas prouver qu'il a tout lu.
C'est le comportement voulu — le moteur tourne sous `su`, donc en root, où tous
les environnements des processus qu'il doit rendre compte sont lisibles. Le
harnais JVM, lui, n'est pas root : il emprunte la vue de root (`RootViewShell`,
voir `AGENTS.md`), sinon chaque test répondrait `UNKNOWN`.

### Un PID est canonique (1.0.16, correctifs)
Un PID valide est `[1-9]` suivi de 0 à 6 chiffres, valeur ≤ 4194304. `0`, `00`,
`00123`, `000123`, `00000000001`, toute chaîne non numérique ou trop longue
sont malformés : `daemon_state=unknown`, `daemon_reason=pid_malformed`,
`daemon=0`, `warnings=daemon_unknown`. La valeur n'est **jamais** réécrite : un
PID non canonique est refusé, pas converti, parce que les appelants le cherchent
littéralement sous `$PROC/<pid>` et que `$PROC/000123` n'existe pas là où
`$PROC/123` peut exister. Un fichier vide garde sa raison propre (`pid_empty`),
qui n'est pas `dead` non plus.

### Zéro n'est pas un PID (1.0.16, correctifs)
Un PID doit être un entier strictement positif. `0`, `00`, `0000` et toute
chaîne de zéros sont traités comme malformés : `daemon_state=unknown`,
`daemon_reason=pid_malformed`, `daemon=0`, `warnings=daemon_unknown`. Sans cette
règle, `/proc/0` n'existe pas, la réponse était `dead`, et `daemon start`
effaçait le fichier pour lancer un second moteur. Plus de dix chiffres sont
aussi refusés : aucun noyau n'attribue un tel PID.

### Hôte chargé et balayage après commande (harnais JVM)
Le balayage dispose de six secondes (`CLEANUP_BUDGET_MS`). Sur une machine de
test saturée (quatre cœurs partagés), il peut ne pas rendre de réponse : la
sortie du script arrive vide ou tronquée et le verdict est `UNKNOWN`. C'est le
moteur qui refuse de conclure, pas un descendant survivant — la vérification de
survie, elle, passe toujours. Sur un appareil, ce balayage prend quelques
dizaines de millisecondes ; la limite est celle du harnais, pas du produit.

### Fichier PID existant mais vide (1.0.16, correctifs)
Un fichier PID qui existe et dont la première ligne est vide ne prouve pas que
le démon est arrêté : `daemon_state=unknown`, `daemon_reason=pid_empty`,
`daemon=0`, avertissement `daemon_unknown`. `daemon start` refuse
(`daemon_unverifiable`) pour ne pas lancer un second moteur, `daemon stop` refuse
(`pid_unverifiable`) sans écrire de demande d'arrêt, et le fichier est conservé
tel quel. Seul un fichier **absent** signifie « aucun démon ». Un fichier
illisible donne `pidfile_unreadable`, un contenu non numérique `pid_malformed`.

### `Process.pid()` selon le niveau d'API
Le PID du processus lancé est lu par réflexion (`pidOf`) : la méthode
`Process.pid()` n'existe pas sur tous les niveaux d'API supportés (`minSdk` 30),
et un appel direct provoquerait `NoSuchMethodError`. Si la méthode et le champ
`pid` de libcore sont tous deux absents, le PID est `-1`, l'identité est inconnue
et le balayage devient conservateur (`UNKNOWN`, jamais « arrêté »). Ce chemin de
repli n'a pas été exécuté sur un appareil API 30–36 : il est couvert par la
réflexion sur JVM, pas par un test matériel.

# Guide d'utilisation

## 1. Accueil (tableau de bord)

- **CELLGUARD / Pare-feu cellulaire par application** : en-tête et état du root.
- **Carte de protection** :
  - interrupteur maître : active ou coupe la protection ;
  - état réel : `ACTIVE` (règles vérifiées dans le noyau), `EN ATTENTE`
    (protection demandée mais non effective), `INACTIVE` ;
  - anneau : proportion d'applications bloquées ;
  - « Moteur opérationnel / inactif » : état du démon ;
  - boutons **Synchroniser** (relit l'état) et **Appliquer** (réapplique et vérifie).
- **Compteurs** : autorisées, bloquées, total.
- **Réseau actuel** : transport (cellulaire, Wi-Fi, VPN), technologie (5G, LTE…),
  opérateur, interface, IPv4, IPv6.
- **Moteur de filtrage** : module, démon, nombre de règles IPv4/IPv6, dernière
  synchronisation, dernière erreur, boutons **Diagnostic** et **Urgence**.
- Cartes contextuelles : root refusé, module manquant, aucune interface
  cellulaire, VPN actif.

> Les valeurs affichées proviennent du moteur (`cellguardctl status`), pas d'un
> état supposé : si une règle n'est pas présente dans le noyau, l'interface
> l'indique.

## 2. Applications

- **Recherche** : nom ou nom de package, instantanée.
- **Filtres** : Toutes / Bloquées / Autorisées.
- **Tri** (icône) : nom A-Z, bloquées d'abord, autorisées d'abord.
- **Portée** (icône) : toutes, utilisateur, système.
- **Interrupteur** : vert = données mobiles autorisées, rouge = bloquées.
  La modification est appliquée immédiatement et vérifiée.
- **Appui simple** : fiche de l'application (package, UID, version, targetSdk,
  état, UID partagé, protection).
- **Appui long** : mode sélection multiple. Barre d'actions : Tout / Bloquer /
  Autoriser / Fermer.
- **Menu ⋮** : Tout autoriser, Tout bloquer, Sélection multiple.
- **Bandeau après modification** : bouton **Annuler** pour revenir en arrière.

Badges :

| Badge | Signification |
|---|---|
| `Système` | application système |
| `UID partagé` | plusieurs applications partagent l'UID : la règle les concerne toutes |
| cadenas | composant protégé, non modifiable |

## 3. Activité

- Historique horodaté : application, action (bloquée / autorisée / urgence /
  module / paquets), résultat, détail, heure.
- Filtres : Tout / Succès / Échecs.
- Groupement par jour (Aujourd'hui, Hier, date).
- **Exporter** (icône partage) : fichier texte via le sélecteur Android.
- **Effacer** : vide l'historique local.

## 4. Réglages

| Section | Réglage |
|---|---|
| Apparence | thème Système / Clair / Sombre, couleurs dynamiques (Android 12+) |
| Moteur | mode de blocage (Rejet immédiat / Silencieux), protection des applications système, affichage des composants système, confirmation des actions groupées |
| Synchronisation | Appliquer les règles, Redémarrer le démon, Auto-test, Diagnostic |
| Récupération | arrêt d'urgence avec confirmation |
| À propos | version application et moteur, mode de fonctionnement |

### Mode de blocage

- **Rejet immédiat (`REJECT`)** : l'application reçoit immédiatement une erreur
  réseau. Comportement le plus proche d'une absence de réseau ; recommandé.
- **Silencieux (`DROP`)** : les paquets sont ignorés sans réponse. Les
  applications attendent un délai d'expiration. Utile si une application
  réagit mal au rejet.

## 5. Diagnostic

- État du moteur (root, module, démon, iptables, ip6tables, jumps, compteurs).
- Interfaces cellulaires détectées et réseau actif (IPv4/IPv6/VPN).
- Dernière synchronisation, dernière erreur, avertissements.
- **Auto-test** : crée une chaîne de test temporaire et vérifie le support
  `--uid-owner` et `-o` en IPv4 et IPv6, puis la supprime.
- **Rapport** : dump brut du moteur (configuration, interfaces, chaînes, journal).
- **Exporter** : fichier texte complet via le sélecteur Android.

## 6. Bonnes pratiques

- Ne pas bloquer les applications de téléphonie, System UI, réseau ou IMS :
  elles sont déjà verrouillées.
- Après une mise à jour d'application, vérifier l'état : les UID sont
  resynchronisés automatiquement, mais l'interface peut nécessiter un
  rafraîchissement (tirer/relancer l'écran Applications).
- En cas de doute après une modification système (autre module réseau), ouvrir
  le diagnostic et lancer **Auto-test**, puis **Appliquer les règles**.

---

## Comprendre l'état affiché

L'accueil n'affiche jamais un état supposé : il reflète le résultat vérifié de la
dernière application.

| État | Signification | Ce que vous devez faire |
|---|---|---|
| **VÉRIFICATION** (gris) | L'application lit le noyau ; aucun état n'est encore prouvé (premier lancement, réouverture après erreur, **ou changement de réseau** : l'ancien état ne décrit plus le réseau courant). | Patienter une seconde. |
| **ACTIVE** (turquoise) | Les règles installées **et leur contenu** ont été comparés aux règles attendues, dans les deux familles. | Rien. |
| **EN ATTENTE** (ambre) | La configuration est enregistrée mais aucune interface cellulaire n'est disponible (Wi-Fi seul, mode avion, pas de SIM). | Rien : les règles s'appliqueront dès la connexion cellulaire. |
| **ERREUR** (rouge) | La protection n'est **pas prouvée** : refus du moteur, règle contournée ou modifiée, backend manquant, module trop ancien, interfaces non confirmées. La configuration précédente est conservée. | Ouvrir Diagnostic → **Intégrité du noyau** : la ligne en rouge donne la cause exacte. |
| **INACTIVE** (gris) | Vous avez désactivé la protection **et** le noyau ne contient plus aucune règle CELLGUARD. | Réactiver l'interrupteur pour protéger. |

Les causes d'erreur les plus fréquentes, telles qu'affichées :

| Message | Cause réelle |
|---|---|
| Renvoi pare-feu contournable | Une règle a été insérée avant le renvoi CELLGUARD dans `OUTPUT` (autre module, VPN, outil manuel). |
| Règles du noyau non conformes | Le contenu d'une chaîne CELLGUARD ne correspond plus à la configuration (UID, interface, cible). |
| Module trop ancien | Le module installé est antérieur à la 1.0.7 (ou, depuis la 1.0.8, n'émet pas `snapshot`/`interfaces_source`) : réinstaller le module depuis l'application. |
| Réponse du moteur incomplète | `cellguardctl` a été interrompu (mémoire, délai) : relancer la vérification. |
| Interfaces non confirmées | Le moteur n'a pas enregistré la liste d'interfaces envoyée : vérifier l'espace disque de `/data/adb/cellguard`. |
| Chaîne CELLGUARD inconnue | Une chaîne `CELLGUARD*` a été créée par autre chose : l'application refuse de la supprimer d'elle-même. |

Dans la liste des applications, une application bloquée affiche
« Blocage en attente du réseau cellulaire » tant que l'état global est
`EN ATTENTE` : l'interrupteur décrit votre choix, le sous-titre décrit la
réalité du filtrage.

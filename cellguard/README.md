# CELLGUARD

**Pare-feu cellulaire par application pour Android rooté (Magisk).**

CELLGUARD permet de choisir, application par application, lesquelles ont le droit
d'utiliser les **données mobiles**. Une application bloquée perd tout accès
Internet par le réseau cellulaire (4G/5G), mais **conserve son accès Wi-Fi**.
Les autres applications ne sont jamais affectées et le téléphone garde son accès
réseau normal.

> **Dépôt** : <https://github.com/limonadeneon999-ux/wow>
> **Branche** : [`feature/cellguard-android-firewall`](https://github.com/limonadeneon999-ux/wow/tree/feature/cellguard-android-firewall)
> **Release** : [`cellguard-v1.0.7`](https://github.com/limonadeneon999-ux/wow/releases/tag/cellguard-v1.0.7)
> **Version du code** : 1.0.9 (`versionCode` 10) — **non publiée**, voir ci-dessous

> ⚠️ **La 1.0.9 n'est pas publiée.** Le code et les tests sont prêts, mais la clé
> de signature (identité `6e69a381…fd92be`, partagée par 1.0.1 → 1.0.7) n'est pas
> disponible dans l'environnement de build, et elle n'est pas versionnée — par
> conception. Publier un APK signé avec une autre clé empêcherait la mise à jour
> en place et changerait l'identité de l'application. La 1.0.7 reste donc la
> dernière version installable. Procédure de publication :
> [docs/SECURITY.md](docs/SECURITY.md) §9.

Téléchargements directs (dernière version publiée, 1.0.7) :

- APK : <https://github.com/limonadeneon999-ux/wow/releases/download/cellguard-v1.0.7/cellguard-1.0.7.apk>
- Module Magisk : <https://github.com/limonadeneon999-ux/wow/releases/download/cellguard-v1.0.7/cellguard-module.zip>

> ⚠️ **Sécurité — la clé de signature de la 1.0.0 est compromise** (elle était
> versionnée dans ce dépôt public). La 1.0.1 est signée avec une **nouvelle
> identité** et **ne peut pas remplacer la 1.0.0 en place** : il faut désinstaller
> puis réinstaller, sans perdre les règles (le moteur les conserve). Les versions
> 1.0.1 à 1.0.7 partagent cette identité : elles se mettent à jour normalement.
> La 1.0.9 devra être signée avec la clé de release (identité 1.0.1+) pour se
> mettre à jour en place par-dessus la 1.0.7. L'APK QA de `dist/` utilise une
> autre identité : désinstaller avant de l'installer.
> Procédure et vérification : [docs/SECURITY.md](docs/SECURITY.md).

### Artefacts 1.0.9 (dans `dist/`)

| Fichier | Nature | Remarque |
|---|---|---|
| `cellguard-1.0.9-qa.apk` | APK **release** (R8, 2,9 Mo), signé avec une clé **QA jetable** (`CN=CELLGUARD QA`) | Installable, mais **identité de signature différente** de la 1.0.7 : désinstaller l'ancienne version avant d'installer celle-ci. Ce n'est pas l'artefact de production — celui-ci exige la clé de release, absente de l'environnement (voir §Limites). |
| `cellguard-module-1.0.9.zip` | Module Magisk (`VERSION=1.0.9`, `versionCode 10`) | Flasheable via Magisk ou installable depuis l'écran Paramètres de l'application. |
| `SHA256SUMS` | Empreintes SHA-256 | Vérifier avant installation : `sha256sum -c SHA256SUMS`. |

L'APK embarque le ZIP du module : l'écran Paramètres peut (ré)installer le
moteur sans redémarrer en recovery, et vérifie l'empreinte avant de l'exécuter.

### Nouveautés 1.0.9 — une preuve incomplète n'est pas une preuve

La 1.0.8 refusait une preuve périmée ; elle acceptait encore une preuve
partielle. La 1.0.9 ferme dix voies par lesquelles une réponse tronquée, un
compteur incohérent, un horodatage illisible, un démon mort, une commande root
annulée ou un `dump` non vérifié pouvaient devenir un état affiché.

- le relevé du noyau est publié par famille, avec un marqueur de fin : un
  enregistrement manquant, dupliqué ou arrivé après son marqueur rend la liste
  illisible au lieu d'être silencieusement ignoré ;
- les compteurs annoncés (`rules_*`, `chains_*`, `foreign_jumps_*`,
  `unparsed_*`) sont confrontés au listing : un écart donne `COUNTER_MISMATCH` ;
- `last_apply` vide, négatif ou non numérique est refusé (`invalidKeys`) au lieu
  de valoir « jamais appliqué » ;
- `ACTIVE` exige un démon vivant, un relevé stable et complet, et une
  configuration acceptée par le moteur ;
- une commande root annulée est réellement tuée, et une commande dont un
  sous-processus garde le tube ne bloque plus la réponse ;
- l'installeur refuse une archive qui contient une entrée inattendue ou un lien
  symbolique, exécute le nouveau moteur **avant** de supprimer l'ancien, et
  revient en arrière s'il ne répond pas ; il rapporte séparément `APPLY=` (la
  configuration a-t-elle pu être appliquée ?) ;
- l'adoption d'une configuration moteur orpheline n'a lieu qu'avec un `dump`
  complet, des UID tous connus et un statut stable.

Détail des défauts, reproductions et tests : `docs/TESTS.md` §6.8.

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
| Application Android (Kotlin / Jetpack Compose / Material 3) | Compilée ; APK release signé en 1.0.7 (clé de release) et APK release 1.0.9 signé avec une clé **QA jetable** (clé de release absente de l'environnement) |
| Moteur de filtrage root (iptables / ip6tables) | Écrit, testé par harnais automatisé |
| Module Magisk (installation, démarrage, désinstallation, action d'urgence) | Complet, ZIP produit |
| Tests unitaires JVM | 202 tests, tous verts |
| Tests du moteur (harnais shell avec faux iptables) | 274 assertions, toutes vertes (46 scénarios, dont pannes IPv4/IPv6/bascule/écriture injectées, liste canonique des règles, jump déplacé, règle conditionnelle, chaîne étrangère, `-S` illisible, `panic` vérifié et dérive à effectif constant) |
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
| `dist/cellguard-1.0.7.apk` | Application signée (interface + installeur de module) — **dernière version publiée** |
| `dist/cellguard-module.zip` | Module Magisk (moteur root) |
| `dist/SHA256SUMS` | Empreintes SHA-256 des deux fichiers |
| [Release GitHub](https://github.com/limonadeneon999-ux/wow/releases/tag/cellguard-v1.0.7) | Même APK et ZIP en pièces jointes téléchargeables |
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

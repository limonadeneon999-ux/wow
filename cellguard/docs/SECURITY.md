# CELLGUARD — Sécurité et identité de signature

## 1. Avertissement : la clé de la version 1.0.0 est compromise

La version 1.0.0 de CELLGUARD a été signée avec le fichier
`signing/cellguard-release.jks` **versionné dans un dépôt GitHub public**, avec un
mot de passe trivial (`cellguard`) et l'alias `cellguard`.

Ce fichier doit être considéré comme **publiquement compromis** :

- n'importe qui a pu le télécharger et signer un APK qui se présente comme une
  mise à jour légitime de CELLGUARD ;
- Android accepterait une telle mise à jour si elle porte le même
  `applicationId` et une `versionCode` supérieure ;
- aucune analyse de l'APK 1.0.0 ne permet de savoir s'il provient bien de la
  version publiée ici.

**Ne jamais installer une mise à jour de CELLGUARD 1.0.0 depuis une source qui
n'est pas cette release**, et ne jamais faire confiance à un APK dont l'empreinte
SHA-256 ne figure pas dans `dist/SHA256SUMS` ou dans la release GitHub.

## 2. Ce qui change en 1.0.1

| Élément | 1.0.0 | 1.0.1 |
|---|---|---|
| Clé de signature | versionnée, mot de passe `cellguard` | nouvelle clé RSA 4096, générée hors du dépôt |
| Emplacement de la clé | `signing/cellguard-release.jks` (dans Git) | jamais dans Git |
| Source de la clé au build | fichier versionné | variables d'environnement ou fichier local ignoré par Git |
| Repli sur la clé debug | possible | supprimé : pas de clé, pas de build release |
| Certificat (SHA-256) | `…` (compromis) | `6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be` |

Les versions **1.0.1 et ultérieures** (dont 1.0.7) partagent cette nouvelle
identité : elles se mettent à jour les unes les autres sans désinstallation. La
1.0.8 devra être signée avec la **même** clé.

L'ancien certificat n'est volontairement pas reproduit ici : il ne doit plus
servir de référence. La nouvelle identité est vérifiable avec :

```bash
apksigner verify --print-certs dist/cellguard-1.0.1.apk
# Signer #1 certificate SHA-256 digest: 6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be
```

## 3. Conséquences de la rotation de clé

Android n'autorise pas une mise à jour dont la signature diffère de celle de
l'application installée. **La 1.0.1 ne peut donc pas remplacer la 1.0.0 en
place.** C'est voulu : c'est la seule façon de sortir d'une identité compromise.

Il faut désinstaller l'application 1.0.0 avant d'installer la 1.0.1. La
procédure de migration (section 4) conserve les règles.

## 4. Procédure de migration 1.0.0 → 1.0.1

La configuration du pare-feu n'est pas stockée dans l'application : elle vit dans
`/data/adb/cellguard/rules.conf`, géré par le module Magisk. Désinstaller l'APK
n'efface donc **ni le module, ni les règles, ni la protection en cours**.

1. **Noter l'état** (facultatif) : capture d'écran de l'onglet Applications.
2. **Désinstaller l'application 1.0.0** :
   ```bash
   adb uninstall dev.cellguard.app
   ```
   Le module continue de filtrer : les applications bloquées le restent.
3. **Installer la 1.0.1** :
   ```bash
   adb install dist/cellguard-1.0.1.apk
   ```
4. **Ouvrir CELLGUARD**. Au premier lancement, l'application détecte que le
   moteur applique déjà une configuration et l'adopte (UID bloqués → paquets) au
   lieu de la remplacer. Le journal affiche une entrée `ADOPT`.
5. **Vérifier** dans Diagnostic : `enabled`, `mode`, `blocked_uids` doivent
   correspondre à l'état d'avant la migration.

Si l'étape 4 n'adopte rien (par exemple après un `panic` antérieur), il suffit de
re-sélectionner les applications ; aucune règle n'a été perdue côté moteur.

> Variante sans adb : désinstaller depuis les paramètres Android, puis installer
> l'APK 1.0.1. Le résultat est identique.

## 5. Politique de signature pour les prochaines versions

La clé de release est fournie au build par l'environnement, jamais par le dépôt :

```bash
export CELLGUARD_KEYSTORE=/chemin/hors/depot/cellguard-release.jks
export CELLGUARD_KEYSTORE_PASSWORD='…'
export CELLGUARD_KEY_ALIAS=cellguard
export CELLGUARD_KEY_PASSWORD='…'
./tools/build-all.sh
```

Alternative locale : créer `signing/keystore.properties` (déjà ignoré par Git) :

```properties
storeFile=/chemin/hors/depot/cellguard-release.jks
storePassword=…
keyAlias=cellguard
keyPassword=…
```

En CI, ces quatre valeurs doivent être des secrets (GitHub Actions → *Secrets and
variables* → *Actions*), jamais des variables en clair dans le workflow :

```yaml
- run: |
    echo "$CELLGUARD_KEYSTORE_BASE64" | base64 -d > "$RUNNER_TEMP/release.jks"
    CELLGUARD_KEYSTORE="$RUNNER_TEMP/release.jks" ./tools/build-all.sh
  env:
    CELLGUARD_KEYSTORE_BASE64: ${{ secrets.CELLGUARD_KEYSTORE_BASE64 }}
    CELLGUARD_KEYSTORE_PASSWORD: ${{ secrets.CELLGUARD_KEYSTORE_PASSWORD }}
    CELLGUARD_KEY_ALIAS: cellguard
    CELLGUARD_KEY_PASSWORD: ${{ secrets.CELLGUARD_KEY_PASSWORD }}
```

Règles à respecter :

- ne jamais committer `*.jks`, `*.keystore`, `keystore.properties` (présents dans
  `.gitignore`) ;
- ne jamais réutiliser l'ancienne clé 1.0.0 ;
- publier les empreintes SHA-256 de chaque livraison ;
- sauvegarder la nouvelle clé hors ligne (deux copies, dont une hors site) :
  sans elle, plus aucune mise à jour signée n'est possible.

## 6. Vérifier un APK avant installation

```bash
sha256sum -c dist/SHA256SUMS          # empreintes des fichiers livrés
apksigner verify --print-certs dist/cellguard-1.0.1.apk
```

L'empreinte du certificat doit être
`6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be`. Toute autre
valeur signifie que l'APK n'a pas été signé par l'identité officielle de la 1.0.1.

## 7. Autres surfaces sensibles

- **Commandes root** : l'application n'exécute que des commandes constantes,
  avec des chemins validés par expression régulière, des noms d'interface
  validés et des entiers. Aucune entrée utilisateur n'est concaténée dans une
  commande shell.
- **Chaînes iptables** : uniquement `CELLGUARD4_A/B` et `CELLGUARD6_A/B` ; aucun
  vidage global, aucune modification des chaînes Android.
- **Fichiers d'état** : `rules.conf`, `interfaces.conf` et `rules.pending` sont
  en `0600` dans `/data/adb/cellguard` (accès root uniquement).
- **Aucune connexion réseau** : l'application ne déclare pas la permission
  `INTERNET` et n'envoie aucune donnée.

## 8. Modèle de vérification fail-closed (1.0.5, étendu en 1.0.6, 1.0.7 et 1.0.8)

L'état affiché n'est jamais une intention : il est calculé à partir d'une
lecture structurelle du noyau. Une preuve manquante produit `ERROR`, jamais
`ACTIVE`.

Invariants vérifiés avant d'annoncer une protection active :

| Invariant | Conséquence si violé |
|---|---|
| Le moteur parle le protocole 2 (`proto=2`) et termine sa réponse par `END=ok` | `MODULE_OUTDATED` / `PROTOCOL_INCOMPLETE` |
| `iptables` **et** `ip6tables` répondent | `IPV4_BACKEND_MISSING` / `IPV6_BACKEND_MISSING` |
| Chaque famille a été listée (`rules_dump_N=1`) | `RULES_UNREADABLE` |
| Aucune ligne de règle inconnue (condition supplémentaire, négation, cible, reject-with) | `RULES_UNREADABLE` |
| Une seule chaîne `CELLGUARD4_A/B` (resp. `6`) existe | `FOREIGN_CHAIN` |
| Aucun renvoi vers une chaîne CELLGUARD depuis une autre chaîne | `FOREIGN_JUMP` |
| Un seul renvoi, depuis `OUTPUT`, cible `_A` ou `_B`, sans condition | `JUMP_MISSING` / `JUMP_DUPLICATED` / `JUMP_MISMATCH` / `JUMP_CONDITIONAL` |
| Le renvoi est la **première** règle de `OUTPUT` | `JUMP_NOT_FIRST` |
| Les règles installées correspondent champ par champ (UID, interface, cible, reject-with, ordre) | `RULES_MISMATCH` / `RULE_ORDER_MISMATCH` |
| L'autre chaîne CELLGUARD est vide | `RESIDUAL_RULES` |
| La liste d'interfaces cellulaires a été lue **et** confirmée par le moteur | `INTERFACE_READ_FAILED` / `INTERFACE_SYNC_FAILED` |

Règles de sécurité qui en découlent :

- une famille illisible n'est **jamais** considérée comme vide : un backend
  absent ne prouve rien (c'était le défaut corrigé en 1.0.5) ;
- **1.0.6** : une réponse contenant une clé dupliquée ou privée d'une clé
  obligatoire est incomplète ; un `proto` supérieur à 2 est refusé
  (`PROTOCOL_UNSUPPORTED`) au lieu d'être interprété comme la version 2 ; un
  `config_error` du moteur ou un relevé pris hors verrou (`snapshot=racy`)
  interdisent toute affirmation d'état ; un `dump` tronqué est « inconnu » et
  bloque la reprise ; côté moteur, la chaîne précédente n'est vidée qu'après
  preuve de la nouvelle ;
- un renvoi qui n'est pas en tête de `OUTPUT` ne protège rien : une règle placée
  avant lui peut accepter le trafic sans passer par le filtre ;
- une règle avec une condition supplémentaire (`-s`, `-p`, `!`, …) n'est pas une
  règle CELLGUARD : elle est signalée comme illisible, pas comptée comme valide ;
- après un échec, le moteur retire lui-même la chaîne à moitié construite
  (`revert_family`) pour que l'état précédent reste exactement en place ;
- si le noyau a accepté les règles mais que l'application n'a pas pu les
  enregistrer, la configuration précédente est réappliquée (`STORE_FAILED`) :
  les deux sources ne peuvent pas diverger silencieusement ;
- la reprise d'une configuration existante est refusée (`ADOPTION_INCOMPLETE`)
  si le moteur contient des UID qui ne correspondent à aucune application
  installée : reconstruire une liste partielle débloquerait les autres.
- **1.0.7** : une preuve ne peut pas reposer sur un cache (la liste d'interfaces
  est toujours relue du moteur) ; un abonnement réseau perdu est signalé et
  interdit tout état ; une valeur hors protocole (`enabled=2`, `rules_v4=?`) ou
  une réponse ambiguë (`RESULT=ok` contredit par `ERROR`) n'est jamais un succès ;
- **1.0.8** : un changement de réseau **invalide immédiatement** `ACTIVE`/`OFF`
  (rétrogradation en `CHECKING`) et une preuve construite avant l'événement ne
  peut plus être publiée (`networkGeneration`) ; la preuve `OFF` sans module
  réutilise `RuleVerifier.checkEmpty()` (jumps indirects et règles non analysées
  compris) ; `snapshot` et `interfaces_source` sont obligatoires, une valeur
  absente ou inconnue de `snapshot` n'est jamais « stable ».

## 9. Publier une version quand la clé est absente

La clé privée n'est jamais versionnée. Sur une machine qui ne la possède pas,
`assembleRelease` produit un APK **non signé** et `tools/build-all.sh` refuse de
continuer : c'est le comportement voulu. Pour publier :

```bash
export CELLGUARD_KEYSTORE=/chemin/cellguard-release.jks
export CELLGUARD_KEYSTORE_PASSWORD=…      # jamais dans l'historique Git
export CELLGUARD_KEY_ALIAS=cellguard
export CELLGUARD_KEY_PASSWORD=…
./tools/build-all.sh                       # tests + APK signé + ZIP + SHA256SUMS
apksigner verify --print-certs dist/cellguard-<version>.apk | grep SHA-256
# doit afficher 6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be
```

Tant que cette clé n'est pas disponible, **aucune release ne doit être
publiée** : un APK signé par une autre clé ne peut pas remplacer l'application
installée et changerait l'identité du produit.

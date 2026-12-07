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

Résultat : **35 tests, 35 réussis, 0 échec** (BUILD SUCCESSFUL).

| Classe | Couverture |
|---|---|
| `UidValidatorTest` (4) | UID applicatifs, UID multi-utilisateur, rejet root/système/isolé, validation des noms d'interface |
| `RuleConfigBuilderTest` (4) | en-tête et drapeaux, configuration désactivée, tri/déduplication/validation des UID, terminaison des lignes |
| `EngineStatusParserTest` (8) | statut complet, module absent, jump manquant, moteur sans UID bloqué, moteur désactivé, parsing `RESULT`/`ERROR`, lignes invalides |
| `AppQueryTest` (7) | tri alphabétique, recherche nom/package, filtres bloquées/autorisées, portée système/utilisateur, masquage des composants système, tris bloquées/autorisation d'abord, filtres combinés |
| `CriticalAppsTest` (4) | protection téléphonie/System UI/réseau/IMS, auto-protection, applications normales modifiables, GMS sensible mais non protégé |
| `ApplyVerifierTest` (9) | vérification post-application : comptage exact par UID et par interface, commande en échec, jump manquant, famille absente tolérée, état désactivé, zéro UID, aucune interface, nombre d'UID incohérent |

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

Résultat : **81 assertions, 81 réussies, 0 échec**.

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
| T09 IPv6 | chaînes `CELLGUARD6_*`, `icmp6-port-unreachable` |
| T10 mode silencieux | cible `DROP` |
| T11 `panic` | plus aucun jump/chaîne CELLGUARD, règles netd intactes |
| T12 auto-test | support `--uid-owner` + `-o` détecté, chaîne de test supprimée |
| T13 statut | `last_error`, `warnings`, compteurs d'UID et d'interfaces |
| T14 désinstallation | aucune trace CELLGUARD, répertoire d'état supprimé |

---

## 3. Vérifications de compilation et d'artefacts (exécutées)

| Vérification | Résultat |
|---|---|
| `:app:compileDebugKotlin` | succès |
| `:app:lintRelease` | succès (0 erreur) |
| `:app:assembleRelease` (R8 + shrink) | succès, APK 2,83 Mo |
| `:app:collectDist` | APK + ZIP copiés dans `dist/` |
| Signature APK (`apksigner verify`) | schéma V2, certificat `CN=CELLGUARD` |
| `minSdkVersion` / `targetSdkVersion` | 30 / 37 |
| Permissions déclarées | `QUERY_ALL_PACKAGES`, `ACCESS_NETWORK_STATE`, `READ_BASIC_PHONE_STATE` (pas d'`INTERNET`) |
| Contenu de l'APK | `assets/cellguard-module.zip` présent (9 719 octets) |
| Contenu du ZIP module | 9 fichiers : `module.prop`, `customize.sh`, `post-fs-data.sh`, `service.sh`, `uninstall.sh`, `action.sh`, `bin/cellguardctl`, `bin/cellguardd`, `bin/cellguard-install.sh` |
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
dbac80796333211cceb9e104232ed15b7a41b089288e7122af22024f00130c4f  cellguard-1.0.0.apk
771d027f5f255a566256d3da8947175fc181b6d37e61b870dc8a6e3474d86cbf  cellguard-module.zip
```

Fichier machine : [`dist/SHA256SUMS`](../dist/SHA256SUMS). Vérification :

```bash
cd cellguard/dist && sha256sum -c SHA256SUMS
```

---

## 7. Ce qui n'a pas été testé et pourquoi

- **Aucun appareil Android** dans l'environnement : pas de Pixel 8 Pro, pas de
  Magisk réel, pas de noyau Android. Les tests noyau sont donc simulés.
- **Aucun émulateur rooté** disponible : un émulateur standard ne fournit ni
  `su` ni iptables exploitables pour un test représentatif.
- **Android 17** n'a pas pu être exécuté : la compilation cible bien l'API 37,
  mais le comportement runtime d'Android 17 (netd, règles par défaut) n'a pas
  été observé.
- **Consommation batterie réelle** non mesurée ; les choix sont documentés
  (démon à 5 s, écritures limitées) mais non profilés sur appareil.
